package com.nexray.connect

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.core.app.NotificationCompat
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
        var isRunning = false
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var coreController: CoreController? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }

        val vlessUrl = intent?.getStringExtra("vless_url") ?: return START_NOT_STICKY
        startForegroundNotification()
        Thread { startVpn(vlessUrl) }.start()
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "nexray_vpn"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "NexRay Tunnel", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notif = NotificationCompat.Builder(this, channelId)
            .setContentTitle("NexRay")
            .setContentText("Туннель активен")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notif)
        }
    }

    private fun startVpn(vlessUrl: String) {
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
                stopVpn()
                return
            }

            Seq.setContext(ctx)
            Libv2ray.initCoreEnv(filesDir.absolutePath, "")

            coreController = Libv2ray.newCoreController(object : CoreCallbackHandler {
                override fun onEmitStatus(p0: Long, p1: String?): Long = 0
                override fun shutdown(): Long = 0
                override fun startup(): Long = 0
            })

            Thread {
                runCatching { coreController?.startLoop(configJson, 0) }
            }.start()

            Thread.sleep(250)

            if (proxyOnly) {
                isRunning = true
                return
            }

            val dnsList = resolveDnsServers(ctx)
            val builder = Builder()
                .setSession("NexRay")
                .addAddress("10.0.0.2", 24)
                .addRoute("0.0.0.0", 0)
                .setMtu(mtu)

            if (ipMode == "ipv6" || ipMode == "auto") {
                runCatching {
                    builder.addAddress("fd00::2", 64)
                    builder.addRoute("::", 0)
                }
            }

            dnsList.forEach { d -> runCatching { builder.addDnsServer(d) } }
            runCatching { builder.addDisallowedApplication(packageName) }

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

            isRunning = true
            TProxyService.TProxyStartService(tproxyConf.absolutePath, pfd.fd)
        } catch (_: Exception) {
            stopVpn()
        }
    }

    private fun resolveDnsServers(ctx: Context): List<String> {
        return when (NexRayStore.getStr(ctx, "dns_mode", "cf_google")) {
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
        private fun stopVpn() {
        isRunning = false
        runCatching { TProxyService.TProxyStopService() }
        runCatching { coreController?.stopLoop() }
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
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

            val uri = URI(urlStr)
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
                proxyOutbound.put("mux", JSONObject().put("enabled", true).put("concurrency", 8))
            }

            val outbounds = JSONArray()
                .put(proxyOutbound)
                .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))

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

            val socksSettings = JSONObject().put("udp", !blockUdp)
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
                .put("enabled", true)
                .put("destOverride", JSONArray().put("http").put("tls").put("quic"))
                .put("routeOnly", routeOnly)

            val inbounds = JSONArray()
                .put(JSONObject().put("tag", "socks").put("port", socksPort).put("listen", "127.0.0.1")
                    .put("protocol", "socks").put("settings", socksSettings).put("sniffing", sniffing))
                .put(JSONObject().put("tag", "http").put("port", socksPort + 1).put("listen", "127.0.0.1")
                    .put("protocol", "http").put("settings", httpSettings).put("sniffing", sniffing))

            val rules = JSONArray()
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

            JSONObject()
                .put("log", JSONObject().put("loglevel", "warning"))
                .put("inbounds", inbounds)
                .put("outbounds", outbounds)
                .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", rules))
                .toString()
        } catch (_: Exception) {
            null
        }
    }
}
