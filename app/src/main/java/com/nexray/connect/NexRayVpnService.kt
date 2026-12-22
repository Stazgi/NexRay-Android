package com.nexray.connect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import go.Seq
import hev.htproxy.TProxyService
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.URLDecoder

class NexRayVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.nexray.connect.START"
        const val ACTION_STOP = "com.nexray.connect.STOP"
        const val ACTION_STATE_CHANGED = "com.nexray.connect.VPN_STATE_CHANGED"
        const val EXTRA_IS_RUNNING = "is_running"
        const val EXTRA_ERROR = "error"
        @Volatile var isRunning = false

        fun buildSingleOutboundJson(urlStr: String): String? {
            return try {
                val uri = URI(urlStr.trim())
                val uuid = uri.userInfo ?: return null
                val host = uri.host ?: return null
                val port = if (uri.port != -1) uri.port else 443

                val query = mutableMapOf<String, String>()
                uri.rawQuery?.split("&")?.forEach { pair ->
                    val parts = pair.split("=", limit = 2)
                    if (parts.size == 2) query[parts.first()] = URLDecoder.decode(parts.last(), "UTF-8")
                }

                val network = query["type"] ?: "tcp"
                val security = query["security"] ?: "none"
                val sni = query["sni"] ?: host
                val fp = query["fp"] ?: "chrome"
                val pbk = query["pbk"] ?: ""
                val sid = query["sid"] ?: ""
                val flow = query["flow"] ?: ""

                val stream = JSONObject().put("network", network).put("security", security)
                if (security == "reality") {
                    stream.put("realitySettings", JSONObject()
                        .put("show", false).put("fingerprint", fp).put("serverName", sni)
                        .put("publicKey", pbk).put("shortId", sid))
                } else if (security == "tls") {
                    stream.put("tlsSettings", JSONObject().put("serverName", sni).put("fingerprint", fp))
                }

                if (network == "ws") {
                    stream.put("wsSettings", JSONObject()
                        .put("path", query["path"] ?: "/")
                        .put("headers", JSONObject().put("Host", query["host"] ?: sni)))
                } else if (network == "grpc") {
                    stream.put("grpcSettings", JSONObject().put("serviceName", query["serviceName"] ?: ""))
                }

                val user = JSONObject().put("id", uuid).put("encryption", "none")
                if (flow.isNotEmpty()) user.put("flow", flow)

                val proxyOutbound = JSONObject()
                    .put("tag", "proxy")
                    .put("protocol", "vless")
                    .put("settings", JSONObject().put("vnext", JSONArray().put(
                        JSONObject().put("address", host).put("port", port).put("users", JSONArray().put(user))
                    )))
                    .put("streamSettings", stream)

                JSONObject()
                    .put("log", JSONObject().put("loglevel", "none"))
                    .put("outbounds", JSONArray().put(proxyOutbound))
                    .toString()
            } catch (_: Exception) {
                null
            }
        }
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var coreController: CoreController? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isReceiverRegistered = false
    private var currentServerName: String = "Туннель активен"
    @Volatile private var speedMonitorRunning = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (
                intent.action == Intent.ACTION_SCREEN_OFF &&
                NexRayStore.getBool(this@NexRayVpnService, "disconnect_on_lock", false) &&
                isRunning
            ) {
                stopVpn()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        try {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isReceiverRegistered = true
        } catch (_: Exception) {
            isReceiverRegistered = false
        }
    }

    override fun onDestroy() {
        if (isReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            isReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }

        val vlessUrl = intent?.getStringExtra("vless_url") ?: return START_NOT_STICKY
        currentServerName = intent.getStringExtra("server_name")?.takeIf { it.isNotBlank() } ?: "Туннель активен"
        val subUrl = intent?.getStringExtra("sub_url").orEmpty()
        startForegroundNotification()
        Thread {
            stopTunnelResources()
            startVpn(vlessUrl, subUrl)
        }.start()
        return START_STICKY
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    private fun setRunning(running: Boolean, error: String? = null) {
        val stateChanged = isRunning != running
        isRunning = running
        if (stateChanged) NexRayStore.appendTunnelLog(this, if (running) "Туннель подключён" else "Туннель отключён")
        if (!error.isNullOrBlank()) NexRayStore.appendTunnelLog(this, "Ошибка: $error")
        sendBroadcast(
            Intent(ACTION_STATE_CHANGED)
                .setPackage(packageName)
                .putExtra(EXTRA_IS_RUNNING, running)
                .putExtra(EXTRA_ERROR, error)
        )
    }

    private fun buildTunnelNotification(contentText: String): Notification {
        val channelId = "nexray_vpn"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "NexRay Tunnel", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, NexRayVpnService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("NexRay • $currentServerName")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Пауза",
                stopPendingIntent
            )
            .build()
    }

    private fun startForegroundNotification() {
        val notif = buildTunnelNotification("↓ 0 Б/с • ↑ 0 Б/с")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notif)
        }
    }

    private fun startSpeedNotificationLoop() {
        if (speedMonitorRunning) return
        speedMonitorRunning = true
        Thread {
            var prevRx = TrafficStats.getTotalRxBytes()
            var prevTx = TrafficStats.getTotalTxBytes()
            val nm = getSystemService(NotificationManager::class.java)
            while (speedMonitorRunning && isRunning) {
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {
                    break
                }
                if (!speedMonitorRunning || !isRunning) break
                val nowRx = TrafficStats.getTotalRxBytes()
                val nowTx = TrafficStats.getTotalTxBytes()
                val rxSpeed = maxOf(0L, nowRx - prevRx)
                val txSpeed = maxOf(0L, nowTx - prevTx)
                prevRx = nowRx
                prevTx = nowTx

                val speedLine = "↓ ${NexRayStore.formatBytes(rxSpeed)}/с • ↑ ${NexRayStore.formatBytes(txSpeed)}/с"
                nm?.notify(1, buildTunnelNotification(speedLine))
            }
        }.start()
    }

    private fun startVpn(vlessUrl: String, subUrl: String = "") {
        try {
            val ctx = applicationContext
            val useWakeLock = NexRayStore.getBool(ctx, "wake_lock", false)
            val proxyOnly = NexRayStore.getBool(ctx, "proxy_only", false)
            val ipMode = NexRayStore.getStr(ctx, "ip_mode", "ipv4")
            val mtu = NexRayStore.getInt(ctx, "mtu_val", 1500).coerceIn(1280, 1500)
            val blockUdp = NexRayStore.getBool(ctx, "block_udp", false)
            val socksPort = NexRayStore.getInt(ctx, "socks_port", 10808)
            val socksAuth = NexRayStore.getBool(ctx, "socks_auth", false)
            val socksUser = NexRayStore.getSocksUser(ctx)
            val socksPass = NexRayStore.getSocksPass(ctx)

            if (useWakeLock) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NexRay::TunnelLock").apply {
                    acquire(24 * 60 * 60 * 1000L)
                }
            }

            val configJson = buildXrayConfig(vlessUrl) ?: run {
                stopVpn("Не удалось разобрать конфигурацию сервера")
                return
            }

            val appMode = NexRayStore.getStr(ctx, "app_route_mode", "all")
            val selectedApps = NexRayStore.getSelectedApps(ctx)
            val appsToAllow = selectedApps.filter { it != packageName }
            if (appMode == "include" && appsToAllow.isEmpty() && !proxyOnly) {
                stopVpn("Выберите хотя бы одно приложение для режима «Только выбранные»")
                return
            }

            Seq.setContext(ctx)
            Libv2ray.initCoreEnv(filesDir.absolutePath, "")

            coreController = Libv2ray.newCoreController(object : CoreCallbackHandler {
                override fun onEmitStatus(p0: Long, p1: String?): Long {
                    if (!p1.isNullOrBlank()) NexRayStore.appendTunnelLog(ctx, p1)
                    return 0
                }
                override fun shutdown(): Long = 0
                override fun startup(): Long = 0
            })

            val controller = coreController
            Thread {
                runCatching { controller?.startLoop(configJson, 0) }
                    .onFailure {
                        if (coreController === controller) {
                            stopVpn("Не удалось запустить Xray: ${it.localizedMessage}")
                        }
                    }
            }.start()

            Thread.sleep(250)

            if (proxyOnly) {
                setRunning(true)
                startSpeedNotificationLoop()
                return
            }

            val dnsList = resolveDnsServers(ctx, subUrl)
            val killSwitch = NexRayStore.getBool(ctx, "kill_switch", false)
            val builder = Builder()
                .setSession("NexRay")
                .addAddress("10.0.0.2", 24)
                .addRoute("0.0.0.0", 0)
                .setMtu(mtu)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { builder.setBlocking(killSwitch) }
            }

            if (ipMode == "ipv6" || ipMode == "auto") {
                runCatching {
                    builder.addAddress("fd00::2", 64)
                    builder.addRoute("::", 0)
                }
            }

            dnsList.forEach { d -> runCatching { builder.addDnsServer(d) } }

            if (appMode == "include") {
                appsToAllow.forEach { pkg -> builder.addAllowedApplication(pkg) }
            } else {
                runCatching { builder.addDisallowedApplication(packageName) }
                if (appMode == "exclude") {
                    selectedApps.forEach { pkg ->
                        runCatching { builder.addDisallowedApplication(pkg) }
                    }
                }
            }

            val pfd = builder.establish() ?: run {
                stopVpn()
                return
            }
            vpnInterface = pfd

            val authBlock = if (socksAuth) {
                "\n  username: '$socksUser'\n  password: '$socksPass'"
            } else ""
            val udpMode = if (blockUdp) "tcp" else "udp"

            val tproxyConf = File(filesDir, "tproxy.conf")
            tproxyConf.writeText(
                """
                misc:
                  task-stack-size: 81920
                tunnel:
                  mtu: $mtu
                socks5:
                  port: $socksPort
                  address: 127.0.0.1
                  udp: '$udpMode'$authBlock
                """.trimIndent()
            )

            TProxyService.TProxyStartService(tproxyConf.absolutePath, pfd.fd)
            setRunning(true)
            startSpeedNotificationLoop()
        } catch (_: Exception) {
            stopVpn("Не удалось запустить VPN-туннель")
        }
    }

    private fun resolveDnsServers(ctx: Context, subUrl: String = ""): List<String> {
        if (subUrl.isNotEmpty()) {
            val customSubDns = NexRayStore.getStr(ctx, "sub_${subUrl.hashCode()}_tunnel_dns", "").trim()
            if (customSubDns.isNotEmpty()) {
                val parsed = customSubDns.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return when (NexRayStore.getStr(ctx, "dns_mode", "cf_google")) {
            "system" -> {
                val connectivity = getSystemService(ConnectivityManager::class.java)
                val systemDns = connectivity?.let { manager ->
                    manager.getLinkProperties(manager.activeNetwork)?.dnsServers
                        ?.mapNotNull { it.hostAddress }
                        ?.filter { it.isNotBlank() }
                }
                systemDns?.ifEmpty { listOf("1.1.1.1", "8.8.8.8") } ?: listOf("1.1.1.1", "8.8.8.8")
            }
            "cloudflare" -> listOf("1.1.1.1", "1.0.0.1")
            "google" -> listOf("8.8.8.8", "8.8.4.4")
            "quad9" -> listOf("9.9.9.9", "149.112.112.112")
            "adguard" -> listOf("94.140.14.14", "94.140.15.15")
            "custom" -> {
                val raw = NexRayStore.getStr(ctx, "custom_dns", "1.1.1.1")
                raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("1.1.1.1") }
            }
            else -> listOf("1.1.1.1", "8.8.8.8")
        }
    }

    private fun stopVpn(error: String? = null) {
        stopTunnelResources(error)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun stopTunnelResources(error: String? = null) {
        speedMonitorRunning = false
        setRunning(false, error)
        runCatching { TProxyService.TProxyStopService() }
        runCatching { coreController?.stopLoop() }
        coreController = null
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun buildLocalInbounds(
        socksPort: Int,
        socksAuth: Boolean,
        httpAuth: Boolean,
        socksUser: String,
        socksPass: String,
        blockUdp: Boolean,
        routeOnly: Boolean
    ): JSONArray {
        val socksSettings = JSONObject().put("udp", !blockUdp)
        val ctx = applicationContext
        val sniffingEnabled = NexRayStore.getBool(ctx, "sniffing_enabled", true)
        if (socksAuth) {
            socksSettings.put("auth", "password").put("accounts", JSONArray().put(
                JSONObject().put("user", socksUser).put("pass", socksPass)
            ))
        }

        val httpSettings = JSONObject()
        if (httpAuth) {
            httpSettings.put("accounts", JSONArray().put(
                JSONObject().put("user", socksUser).put("pass", socksPass)
            ))
        }

        val sniffing = JSONObject()
            .put("enabled", sniffingEnabled)
            .put("destOverride", JSONArray().put("http").put("tls").put("quic"))
            .put("routeOnly", routeOnly)

        return JSONArray()
            .put(JSONObject().put("tag", "socks").put("port", socksPort).put("listen", "127.0.0.1")
                .put("protocol", "socks").put("settings", socksSettings).put("sniffing", sniffing))
            .put(JSONObject().put("tag", "http").put("port", socksPort + 1).put("listen", "127.0.0.1")
                .put("protocol", "http").put("settings", httpSettings).put("sniffing", sniffing))
    }

    private fun buildRoutingRules(ctx: Context, bypassRu: Boolean, bypassLan: Boolean): JSONArray {
        val rules = JSONArray()
        val ipRegex = Regex("""^\d{1,3}(\.\d{1,3}){3}(/\d{1,2})?$""")

        NexRayStore.getCustomRules(ctx).forEach { (pattern, action) ->
            val targetTag = when (action) {
                "block" -> "block"
                "proxy" -> "proxy"
                else -> "direct"
            }
            val rule = JSONObject().put("type", "field").put("outboundTag", targetTag)
            if (ipRegex.matches(pattern)) {
                rule.put("ip", JSONArray().put(pattern))
            } else {
                val cleanDomain = pattern.removePrefix("http://").removePrefix("https://").substringBefore("/")
                rule.put("domain", JSONArray().put("domain:$cleanDomain"))
            }
            rules.put(rule)
        }

        if (bypassLan) {
            rules.put(
                JSONObject().put("type", "field")
                    .put("ip", JSONArray().put("10.0.0.0/8").put("172.16.0.0/12").put("192.168.0.0/16"))
                    .put("outboundTag", "direct")
            )
        }
        if (bypassRu) {
            rules.put(
                JSONObject().put("type", "field")
                    .put("domain", JSONArray().put("regexp:.*\\.ru$").put("regexp:.*\\.xn--p1ai$"))
                    .put("outboundTag", "direct")
            )
        }
        return rules
    }

    private fun buildXrayConfig(urlStr: String): String? {
        return try {
            val ctx = applicationContext
            val bypassRu = NexRayStore.getBool(ctx, "bypass_ru", true)
            val bypassLan = NexRayStore.getBool(ctx, "bypass_lan", true)
            val useFragment = NexRayStore.getBool(ctx, "use_fragment", false)
            val useMux = NexRayStore.getBool(ctx, "use_mux", false)
            val blockUdp = NexRayStore.getBool(ctx, "block_udp", false)
            val routeOnly = NexRayStore.getBool(ctx, "route_only", false)
            val socksPort = NexRayStore.getInt(ctx, "socks_port", 10808)
            val socksAuth = NexRayStore.getBool(ctx, "socks_auth", false)
            val httpAuth = NexRayStore.getBool(ctx, "http_auth", false)
            val socksUser = NexRayStore.getSocksUser(ctx)
            val socksPass = NexRayStore.getSocksPass(ctx)

            val inbounds = buildLocalInbounds(socksPort, socksAuth, httpAuth, socksUser, socksPass, blockUdp, routeOnly)
            val customRules = buildRoutingRules(ctx, bypassRu, bypassLan)

            val logLevel = NexRayStore.getStr(ctx, "xray_log_level", "none")
            val logObj = JSONObject().put("loglevel", logLevel)
            if (logLevel != "none") {
                val errPath = NexRayStore.getXrayErrorLogFile(ctx).apply { if (!exists()) createNewFile() }.absolutePath
                logObj.put("error", errPath)
                if (logLevel == "info" || logLevel == "debug") {
                    val accPath = NexRayStore.getXrayAccessLogFile(ctx).apply { if (!exists()) createNewFile() }.absolutePath
                    logObj.put("access", accPath)
                }
            }

            val trimmed = urlStr.trim()
            if (trimmed.startsWith("{")) {
                val root = JSONObject(trimmed)
                root.remove("remarks")
                root.put("inbounds", inbounds)
                root.put("log", logObj)

                val outboundsArr = root.optJSONArray("outbounds") ?: JSONArray()
                var hasDirect = false
                var hasBlock = false
                for (i in 0 until outboundsArr.length()) {
                    val t = outboundsArr.optJSONObject(i)?.optString("tag", "")
                    if (t == "direct") hasDirect = true
                    if (t == "block") hasBlock = true
                }
                if (!hasDirect) outboundsArr.put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
                if (!hasBlock) outboundsArr.put(JSONObject().put("tag", "block").put("protocol", "blackhole"))
                root.put("outbounds", outboundsArr)

                val routing = root.optJSONObject("routing") ?: JSONObject().put("domainStrategy", "AsIs")
                val existingRules = routing.optJSONArray("rules") ?: JSONArray()
                val mergedRules = JSONArray()
                for (i in 0 until customRules.length()) mergedRules.put(customRules.get(i))
                for (i in 0 until existingRules.length()) mergedRules.put(existingRules.get(i))
                routing.put("rules", mergedRules)
                root.put("routing", routing)
                return root.toString()
            }

            val uri = URI(trimmed)
            val uuid = uri.userInfo ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port != -1) uri.port else 443

            val query = mutableMapOf<String, String>()
            uri.rawQuery?.split("&")?.forEach { pair ->
                val parts = pair.split("=", limit = 2)
                if (parts.size == 2) query[parts.first()] = URLDecoder.decode(parts.last(), "UTF-8")
            }

            val network = query["type"] ?: "tcp"
            val security = query["security"] ?: "none"
            val sni = query["sni"] ?: host
            val fp = query["fp"] ?: "chrome"
            val pbk = query["pbk"] ?: ""
            val sid = query["sid"] ?: ""
            val flow = query["flow"] ?: ""

            val stream = JSONObject().put("network", network).put("security", security)
            if (security == "reality") {
                stream.put("realitySettings", JSONObject()
                    .put("show", false).put("fingerprint", fp).put("serverName", sni)
                    .put("publicKey", pbk).put("shortId", sid))
            } else if (security == "tls") {
                stream.put("tlsSettings", JSONObject().put("serverName", sni).put("fingerprint", fp))
            }

            if (network == "ws") {
                stream.put("wsSettings", JSONObject()
                    .put("path", query["path"] ?: "/")
                    .put("headers", JSONObject().put("Host", query["host"] ?: sni)))
            } else if (network == "grpc") {
                stream.put("grpcSettings", JSONObject().put("serviceName", query["serviceName"] ?: ""))
            }
            if (useFragment) {
                stream.put("sockopt", JSONObject().put("dialerProxy", "fragment"))
            }

            val user = JSONObject().put("id", uuid).put("encryption", "none")
            if (flow.isNotEmpty() && !useMux) user.put("flow", flow)

            val proxyOutbound = JSONObject()
                .put("tag", "proxy")
                .put("protocol", "vless")
                .put("settings", JSONObject().put("vnext", JSONArray().put(
                    JSONObject().put("address", host).put("port", port).put("users", JSONArray().put(user))
                )))
                .put("streamSettings", stream)

            if (useMux) {
                val conc = NexRayStore.getInt(ctx, "mux_conc", 8)
                val xudpConc = NexRayStore.getInt(ctx, "mux_xudp_conc", 16)
                val xudp443 = NexRayStore.getStr(ctx, "mux_udp443", "reject")
                proxyOutbound.put("mux", JSONObject()
                    .put("enabled", true)
                    .put("concurrency", conc)
                    .put("xudpConcurrency", xudpConc)
                    .put("xudpProxyUDP443", xudp443))
            }

            val outbounds = JSONArray()
                .put(proxyOutbound)
                .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
                .put(JSONObject().put("tag", "block").put("protocol", "blackhole"))

            if (useFragment) {
                val fragPackets = NexRayStore.getStr(ctx, "frag_packets", "tlshello")
                val fragLen = NexRayStore.getStr(ctx, "frag_len", "100-200")
                val fragInt = NexRayStore.getStr(ctx, "frag_int", "10-20")
                val useNoises = NexRayStore.getBool(ctx, "use_noises", false)

                val fragSettings = JSONObject().put("fragment", JSONObject()
                    .put("packets", fragPackets)
                    .put("length", fragLen)
                    .put("interval", fragInt))

                if (useNoises) {
                    fragSettings.put("noises", JSONArray().put(
                        JSONObject()
                            .put("type", "rand")
                            .put("packet", "10-20")
                            .put("delay", "10-16")
                    ))
                }

                outbounds.put(
                    JSONObject().put("tag", "fragment").put("protocol", "freedom")
                        .put("settings", fragSettings)
                )
            }

            JSONObject()
                .put("log", logObj)
                .put("inbounds", inbounds)
                .put("outbounds", outbounds)
                .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", customRules))
                .toString()
        } catch (_: Exception) {
            null
        }
    }
}