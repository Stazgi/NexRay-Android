package com.nexray.connect

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }

        val vlessUrl = intent?.getStringExtra("vless_url") ?: return START_NOT_STICKY
        val bypassRu = intent.getBooleanExtra("bypass_ru", true)
        val adGuard = intent.getBooleanExtra("adguard", false)

        startForegroundNotification()
        Thread { startVpn(vlessUrl, bypassRu, adGuard) }.start()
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

    private fun startVpn(vlessUrl: String, bypassRu: Boolean, adGuard: Boolean) {
        try {
            val configJson = buildXrayConfig(vlessUrl, bypassRu) ?: run {
                stopVpn()
                return
            }
            val dns = if (adGuard) "94.140.14.14" else "1.1.1.1"

            val builder = Builder()
                .setSession("NexRay")
                .addAddress("10.0.0.2", 24)
                .addRoute("0.0.0.0", 0)
                .addDnsServer(dns)
                .setMtu(1500)

            runCatching { builder.addDisallowedApplication(packageName) }
            val pfd = builder.establish() ?: run {
                stopVpn()
                return
            }
            vpnInterface = pfd

            Seq.setContext(applicationContext)
            Libv2ray.initCoreEnv(filesDir.absolutePath, "")

            coreController = Libv2ray.newCoreController(object : CoreCallbackHandler {
                override fun onEmitStatus(p0: Long, p1: String?): Long = 0
                override fun shutdown(): Long = 0
                override fun startup(): Long = 0
            })

            Thread {
                runCatching { coreController?.startLoop(configJson, 0) }
            }.start()

            Thread.sleep(300)

            val tproxyConf = File(filesDir, "tproxy.conf")
            tproxyConf.writeText(
                """
                misc:
                  task-stack-size: 81920
                tunnel:
                  mtu: 1500
                socks5:
                  port: 10808
                  address: 127.0.0.1
                  udp: 'udp'
                """.trimIndent()
            )

            isRunning = true
            TProxyService.TProxyStartService(tproxyConf.absolutePath, pfd.fd)
        } catch (_: Exception) {
            stopVpn()
        }
    }

    private fun stopVpn() {
        isRunning = false
        runCatching { TProxyService.TProxyStopService() }
        runCatching { coreController?.stopLoop() }
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun buildXrayConfig(urlStr: String, bypassRu: Boolean): String? {
        return try {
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

            val user = JSONObject().put("id", uuid).put("encryption", "none")
            if (flow.isNotEmpty()) user.put("flow", flow)

            val rules = JSONArray().put(
                JSONObject().put("type", "field")
                    .put("ip", JSONArray().put("10.0.0.0/8").put("172.16.0.0/12").put("192.168.0.0/16"))
                    .put("outboundTag", "direct")
            )
            if (bypassRu) {
                rules.put(
                    JSONObject().put("type", "field")
                        .put("domain", JSONArray().put("regexp:.*\\.ru$").put("regexp:.*\\.xn--p1ai$"))
                        .put("outboundTag", "direct")
                )
            }

            JSONObject()
                .put("log", JSONObject().put("loglevel", "warning"))
                .put("inbounds", JSONArray().put(
                    JSONObject().put("tag", "socks").put("port", 10808).put("listen", "127.0.0.1")
                        .put("protocol", "socks").put("settings", JSONObject().put("udp", true))
                ))
                .put("outbounds", JSONArray()
                    .put(JSONObject().put("tag", "proxy").put("protocol", "vless")
                        .put("settings", JSONObject().put("vnext", JSONArray().put(
                            JSONObject().put("address", host).put("port", port).put("users", JSONArray().put(user))
                        )))
                        .put("streamSettings", stream))
                    .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
                )
                .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", rules))
                .toString()
        } catch (_: Exception) {
            null
        }
    }
}
