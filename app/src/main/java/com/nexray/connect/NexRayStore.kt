package com.nexray.connect

import android.content.Context
import android.provider.Settings
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ServerItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val rawUrl: String,
    val pingMs: Int? = null,
    val isFromSub: Boolean = false,
    val subUrl: String = ""
)

data class SubInfo(
    val url: String = "",
    val title: String = "",
    val usedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expireSec: Long = 0L,
    val webPageUrl: String = "",
    val supportUrl: String = "",
    val announce: String = "",
    val updatedAtMillis: Long = 0L
)

object NexRayStore {
    private const val PREFS = "nexray_prefs"
    private const val TUNNEL_LOGS = "tunnel_logs"

    fun getXrayErrorLogFile(ctx: Context): java.io.File = java.io.File(ctx.filesDir, "xray_error.log")
    fun getXrayAccessLogFile(ctx: Context): java.io.File = java.io.File(ctx.filesDir, "xray_access.log")

    fun appendTunnelLog(ctx: Context, message: String) {
        val level = getStr(ctx, "xray_log_level", "none")
        if (level == "none" && !message.startsWith("Ошибка")) return

        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val line = "[$timestamp] [Info] $message\n"
        runCatching {
            val file = getXrayErrorLogFile(ctx)
            if (file.exists() && file.length() > 512 * 1024) file.writeText("")
            file.appendText(line)
        }
    }

    fun readAllTunnelLogs(ctx: Context): List<String> {
        val result = mutableListOf<String>()
        runCatching {
            val errFile = getXrayErrorLogFile(ctx)
            if (errFile.exists()) result.addAll(errFile.readLines().filter { it.isNotBlank() })
        }
        runCatching {
            val accFile = getXrayAccessLogFile(ctx)
            if (accFile.exists()) result.addAll(accFile.readLines().filter { it.isNotBlank() })
        }
        return result.takeLast(1500)
    }

    fun clearTunnelLogs(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(TUNNEL_LOGS).apply()
        runCatching { getXrayErrorLogFile(ctx).writeText("") }
        runCatching { getXrayAccessLogFile(ctx).writeText("") }
    }

    fun saveServers(ctx: Context, list: List<ServerItem>) {
        val arr = JSONArray()
        list.forEach {
            val obj = JSONObject()
            obj.put("id", it.id)
            obj.put("name", it.name)
            obj.put("rawUrl", it.rawUrl)
            obj.put("isFromSub", it.isFromSub)
            obj.put("subUrl", it.subUrl)
            arr.put(obj)
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("servers", arr.toString()).apply()
    }

    fun loadServers(ctx: Context): List<ServerItem> {
        val str = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("servers", null) ?: return emptyList()
        val arr = JSONArray(str)
        val res = mutableListOf<ServerItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            res.add(
                ServerItem(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    name = obj.optString("name", "NexRay Server"),
                    rawUrl = obj.optString("rawUrl", ""),
                    isFromSub = obj.optBoolean("isFromSub", false),
                    subUrl = obj.optString("subUrl", "")
                )
            )
        }
        return res
    }

    fun saveSubs(ctx: Context, list: List<SubInfo>) {
        val arr = JSONArray()
        list.forEach {
            val obj = JSONObject()
            obj.put("url", it.url)
            obj.put("title", it.title)
            obj.put("usedBytes", it.usedBytes)
            obj.put("totalBytes", it.totalBytes)
            obj.put("expireSec", it.expireSec)
            obj.put("webPageUrl", it.webPageUrl)
            obj.put("supportUrl", it.supportUrl)
            obj.put("announce", it.announce)
            obj.put("updatedAtMillis", it.updatedAtMillis)
            arr.put(obj)
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("subs_list", arr.toString()).apply()
    }

    fun loadSubs(ctx: Context): List<SubInfo> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val str = p.getString("subs_list", null)
        if (str != null) {
            val arr = JSONArray(str)
            val res = mutableListOf<SubInfo>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val u = obj.optString("url", "")
                if (u.isNotEmpty()) {
                    res.add(
                        SubInfo(
                            url = u,
                            title = obj.optString("title", ""),
                            usedBytes = obj.optLong("usedBytes", 0L),
                            totalBytes = obj.optLong("totalBytes", 0L),
                            expireSec = obj.optLong("expireSec", 0L),
                            webPageUrl = obj.optString("webPageUrl", ""),
                            supportUrl = obj.optString("supportUrl", ""),
                            announce = obj.optString("announce", ""),
                            updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
                        )
                    )
                }
            }
            return res
        }
        val legacyUrl = p.getString("sub_url", "") ?: ""
        return if (legacyUrl.isNotEmpty()) {
            listOf(
                SubInfo(
                    url = legacyUrl,
                    title = p.getString("sub_title", "") ?: "",
                    usedBytes = p.getLong("sub_used", 0L),
                    totalBytes = p.getLong("sub_total", 0L),
                    expireSec = p.getLong("sub_expire", 0L),
                    supportUrl = p.getString("sub_support", "") ?: "",
                    announce = p.getString("sub_announce", "") ?: "",
                    updatedAtMillis = 0L
                )
            )
        } else emptyList()
    }

    fun getSelectedId(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("selected_id", "") ?: ""

    fun setSelectedId(ctx: Context, id: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("selected_id", id).apply()
    }

    fun getBool(ctx: Context, key: String, def: Boolean): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(key, def)

    fun setBool(ctx: Context, key: String, v: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(key, v).apply()
    }

    fun getStr(ctx: Context, key: String, def: String): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, def) ?: def

    fun setStr(ctx: Context, key: String, v: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key, v).apply()
    }

    fun getInt(ctx: Context, key: String, def: Int): Int =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(key, def)

    fun setInt(ctx: Context, key: String, v: Int) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(key, v).apply()
    }

    fun getThemeMode(ctx: Context): String =
        getStr(ctx, "theme_mode", "dark")

    fun setThemeMode(ctx: Context, mode: String) {
        setStr(ctx, "theme_mode", mode)
    }

    fun getSocksUser(ctx: Context): String {
        val saved = getStr(ctx, "socks_user", "")
        if (saved.isNotEmpty()) return saved
        val gen = "nexray_" + UUID.randomUUID().toString().take(8)
        setStr(ctx, "socks_user", gen)
        return gen
    }

    fun getSocksPass(ctx: Context): String {
        val saved = getStr(ctx, "socks_pass", "")
        if (saved.isNotEmpty()) return saved
        val gen = UUID.randomUUID().toString().replace("-", "").take(14)
        setStr(ctx, "socks_pass", gen)
        return gen
    }

    fun resetSocksAuth(ctx: Context) {
        val u = "nexray_" + UUID.randomUUID().toString().take(8)
        val p = UUID.randomUUID().toString().replace("-", "").take(14)
        setStr(ctx, "socks_user", u)
        setStr(ctx, "socks_pass", p)
    }

    fun getHwid(ctx: Context): String {
        val raw = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "nexray-device"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.take(8).joinToString("") { "%02X".format(it) }
    }

    private fun parseHeaderText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return if (raw.startsWith("base64:")) {
            decodeB64(raw.removePrefix("base64:")) ?: raw
        } else raw.trim()
    }

    fun fetchSubscription(ctx: Context, urlStr: String): Pair<SubInfo, List<ServerItem>> {
        val url = URL(urlStr)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", "NexRay/1.0.0")
            if (getBool(ctx, "send_hwid", true)) {
                setRequestProperty("x-hwid", getHwid(ctx))
                setRequestProperty("x-device-os", "Android")
                setRequestProperty("x-ver-os", android.os.Build.VERSION.RELEASE ?: "14")
                setRequestProperty("x-device-model", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
            }
            connectTimeout = 8000
            readTimeout = 8000
        }
        val title = parseHeaderText(conn.getHeaderField("profile-title")).ifEmpty { url.host ?: "Подписка" }
        val webPageUrl = listOf(
            "profile-web-page-url",
            "web-page-url",
            "channel-url",
            "bot-url",
            "homepage"
        ).firstNotNullOfOrNull { h ->
            parseHeaderText(conn.getHeaderField(h)).takeIf { it.isNotEmpty() }
        }.orEmpty()
        val supportUrl = parseHeaderText(conn.getHeaderField("support-url"))
        val announce = parseHeaderText(conn.getHeaderField("announce"))

        var used = 0L
        var total = 0L
        var expire = 0L
        val userInfo = conn.getHeaderField("subscription-userinfo") ?: ""
        userInfo.split(";").forEach { part ->
            val kv = part.trim().split("=", limit = 2)
            if (kv.size == 2) {
                val k = kv.first().trim()
                val v = kv.last().trim().toLongOrNull() ?: 0L
                when (k) {
                    "upload", "download" -> used += v
                    "total" -> total = v
                    "expire" -> expire = v
                }
            }
        }

        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val trimmedBody = body.trim()
        val decoded = if (trimmedBody.startsWith("{") || trimmedBody.startsWith("[")) {
            trimmedBody
        } else {
            decodeB64(trimmedBody) ?: trimmedBody
        }
        val info = SubInfo(
            url = urlStr,
            title = title,
            usedBytes = used,
            totalBytes = total,
            expireSec = expire,
            webPageUrl = webPageUrl,
            supportUrl = supportUrl,
            announce = announce,
            updatedAtMillis = System.currentTimeMillis()
        )
        return Pair(info, parseLines(decoded, isSub = true, subUrl = urlStr))
    }

    fun parseLines(text: String, isSub: Boolean, subUrl: String = ""): List<ServerItem> {
        val trimmed = text.trim()

        if (trimmed.startsWith("{")) {
            runCatching {
                val obj = JSONObject(trimmed)
                val name = obj.optString("remarks", "").ifEmpty { "NexRay JSON" }
                return listOf(ServerItem(name = name, rawUrl = obj.toString(), isFromSub = isSub, subUrl = subUrl))
            }
        }

        if (trimmed.startsWith("[")) {
            runCatching {
                val arr = JSONArray(trimmed)
                val res = mutableListOf<ServerItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("remarks", "").ifEmpty { "NexRay JSON #${i + 1}" }
                    res.add(ServerItem(name = name, rawUrl = obj.toString(), isFromSub = isSub, subUrl = subUrl))
                }
                if (res.isNotEmpty()) return res
            }
        }

        return trimmed.lines().map { it.trim() }
            .filter { it.startsWith("vless://") }
            .map { link ->
                val hash = link.lastIndexOf('#')
                val name = if (hash != -1 && hash + 1 < link.length) {
                    runCatching { URLDecoder.decode(link.substring(hash + 1), "UTF-8") }.getOrDefault("NexRay Server")
                } else "NexRay Server"
                ServerItem(name = name, rawUrl = link, isFromSub = isSub, subUrl = subUrl)
            }
    }

    fun getSelectedApps(ctx: Context): Set<String> =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet("selected_apps", emptySet()) ?: emptySet()

    fun setSelectedApps(ctx: Context, apps: Set<String>) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet("selected_apps", apps).apply()
    }

    fun getCustomRules(ctx: Context): List<Pair<String, String>> {
        val raw = getStr(ctx, "custom_domain_rules", "")
        if (raw.isBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val parts = line.split("|", limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank()) parts[0].trim() to parts[1].trim() else null
        }
    }

    fun saveCustomRules(ctx: Context, rules: List<Pair<String, String>>) {
        val serialized = rules.joinToString("\n") { "${it.first}|${it.second}" }
        setStr(ctx, "custom_domain_rules", serialized)
    }

    fun measurePing(ctx: Context, rawUrl: String, subUrl: String = ""): Int {
        val prefix = if (subUrl.isNotEmpty()) "sub_${subUrl.hashCode()}_" else ""

        val proto = if (prefix.isNotEmpty()) {
            val customProto = getStr(ctx, "${prefix}ping_protocol", "")
            if (customProto.isNotEmpty()) {
                when (customProto) {
                    "NexRay Ping" -> "xray_http"
                    "TCP Connect" -> "tcp"
                    "HTTP GET" -> "http_get"
                    "HTTP HEAD" -> "http_head"
                    else -> customProto
                }
            } else {
                getStr(ctx, "ping_protocol", "xray_http")
            }
        } else {
            getStr(ctx, "ping_protocol", "xray_http")
        }

        val timeoutMs = (getInt(ctx, "ping_timeout", 3).coerceIn(1, 15)) * 1000

        val testUrl = if (prefix.isNotEmpty()) {
            val customUrl = getStr(ctx, "${prefix}ping_url", "")
            if (customUrl.isNotEmpty()) customUrl else getStr(ctx, "ping_url", "https://www.gstatic.com/generate_204")
        } else {
            getStr(ctx, "ping_url", "https://www.gstatic.com/generate_204")
        }

        // 1. NexRay Ping (через ядро Xray — единственный способ замерить реальный пинг VLESS/Reality/Hysteria2)
        if (proto == "xray_http") {
            return measureXrayHttpDelay(ctx, rawUrl, testUrl)
        }

        return try {
            val trimmed = rawUrl.trim()
            val (host, port) = if (trimmed.startsWith("{")) {
                extractHostPortFromJson(trimmed) ?: return -1
            } else {
                extractHostPortFromUrl(trimmed) ?: return -1
            }

            // 2. Прямой HTTP GET / HTTP HEAD до узла
            if (proto == "http_get" || proto == "http_head") {
                val sniHost = extractSniFromRaw(trimmed).ifEmpty { host }
                val scheme = if (port == 80) "http" else "https"
                val targetUrl = URL("$scheme://$host:$port/")
                val start = System.currentTimeMillis()
                val conn = (targetUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = if (proto == "http_head") "HEAD" else "GET"
                    setRequestProperty("Host", sniHost)
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    instanceFollowRedirects = false
                }
                val code = runCatching { conn.responseCode }.getOrDefault(-1)
                conn.disconnect()
                return if (code > 0) maxOf(1, (System.currentTimeMillis() - start).toInt()) else -1
            }

            val addresses = InetAddress.getAllByName(host)
            val targetAddress = addresses.firstOrNull { it is Inet4Address }
                ?: addresses.firstOrNull()
                ?: return -1

            // 3. ICMP Ping
            if (proto == "icmp") {
                val start = System.currentTimeMillis()
                val ok = targetAddress.isReachable(timeoutMs)
                return if (ok) maxOf(1, (System.currentTimeMillis() - start).toInt()) else -1
            }

            // 4. TCP Connect
            val start = System.currentTimeMillis()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(targetAddress, port), timeoutMs)
            }
            maxOf(1, (System.currentTimeMillis() - start).toInt())
        } catch (_: Exception) {
            -1
        }
    }

    private fun extractSniFromRaw(rawUrl: String): String {
        return runCatching {
            if (rawUrl.startsWith("{")) {
                val out = JSONObject(rawUrl).optJSONArray("outbounds")?.optJSONObject(0)
                val stream = out?.optJSONObject("streamSettings")
                stream?.optJSONObject("realitySettings")?.optString("serverName", "")
                    ?.ifEmpty { stream.optJSONObject("tlsSettings")?.optString("serverName", "") }
                    .orEmpty()
            } else {
                val q = rawUrl.substringAfter("?", "").substringBefore("#")
                q.split("&").firstOrNull { it.startsWith("sni=") }?.substringAfter("=")?.let {
                    URLDecoder.decode(it, "UTF-8")
                }.orEmpty()
            }
        }.getOrDefault("")
    }

    private fun measureXrayHttpDelay(ctx: Context, rawUrl: String, testUrl: String): Int {
        return runCatching {
            go.Seq.setContext(ctx.applicationContext)
            libv2ray.Libv2ray.initCoreEnv(ctx.filesDir.absolutePath, "")
            val trimmed = rawUrl.trim()
            val configJson = if (trimmed.startsWith("{")) {
                val root = JSONObject(trimmed)
                val outbounds = root.optJSONArray("outbounds")
                val targetProtocols = setOf("vless", "vmess", "trojan", "shadowsocks", "hysteria", "hysteria2", "wireguard")
                var proxyOut: JSONObject? = null
                if (outbounds != null) {
                    for (i in 0 until outbounds.length()) {
                        val out = outbounds.optJSONObject(i) ?: continue
                        val proto = out.optString("protocol", "").lowercase()
                        if (proto in targetProtocols) {
                            proxyOut = JSONObject(out.toString()).apply {
                                put("tag", "proxy")
                                optJSONObject("streamSettings")?.optJSONObject("sockopt")?.remove("dialerProxy")
                            }
                            break
                        }
                    }
                }
                if (proxyOut == null) return -1
                JSONObject()
                    .put("log", JSONObject().put("loglevel", "none"))
                    .put("outbounds", JSONArray().put(proxyOut))
                    .toString()
            } else {
                NexRayVpnService.buildSingleOutboundJson(trimmed) ?: return -1
            }
            val delay = libv2ray.Libv2ray.measureOutboundDelay(configJson, testUrl).toInt()
            if (delay > 0) delay else -1
        }.getOrDefault(-1)
    }

    private fun extractHostPortFromUrl(url: String): Pair<String, Int>? {
        return try {
            val withoutScheme = url.substringAfter("://")
            val withoutFragment = withoutScheme.substringBefore("#")
            val hostPortPart = withoutFragment.substringAfter("@").substringBefore("?").substringBefore("/")

            if (hostPortPart.startsWith("[")) {
                val host = hostPortPart.substringAfter("[").substringBefore("]")
                val portStr = hostPortPart.substringAfter("]:", "443")
                Pair(host, portStr.toIntOrNull() ?: 443)
            } else {
                val host = hostPortPart.substringBefore(":")
                val portStr = hostPortPart.substringAfter(":", "443")
                if (host.isEmpty()) null else Pair(host, portStr.toIntOrNull() ?: 443)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractHostPortFromJson(jsonStr: String): Pair<String, Int>? {
        return runCatching {
            val root = JSONObject(jsonStr)
            val outbounds = root.optJSONArray("outbounds") ?: return null
            for (i in 0 until outbounds.length()) {
                val out = outbounds.optJSONObject(i) ?: continue
                val tag = out.optString("tag", "")
                val protocol = out.optString("protocol", "")
                if (protocol in listOf("freedom", "blackhole", "dns") || tag in listOf("direct", "block", "dns-out")) {
                    continue
                }

                val settings = out.optJSONObject("settings") ?: continue

                val vnext = settings.optJSONArray("vnext")
                if (vnext != null && vnext.length() > 0) {
                    val server = vnext.getJSONObject(0)
                    val addr = server.optString("address", "")
                    val port = server.optInt("port", 443)
                    if (addr.isNotEmpty()) return Pair(addr, port)
                }

                val servers = settings.optJSONArray("servers")
                if (servers != null && servers.length() > 0) {
                    val server = servers.getJSONObject(0)
                    val addr = server.optString("address", "")
                    val port = server.optInt("port", 443)
                    if (addr.isNotEmpty()) return Pair(addr, port)
                }

                val directAddr = settings.optString("address", "")
                if (directAddr.isNotEmpty()) {
                    val directPort = settings.optInt("port", 443)
                    return Pair(directAddr, directPort)
                }
            }
            null
        }.getOrNull()
    }

    fun checkExternalIp(): String {
        val ipv4Regex = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
        val urls = listOf(
            "https://myip.com",
            "https://ipinfo.io"
        )
        for (u in urls) {
            runCatching {
                val conn = (URL(u).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("Accept", "application/json")
                    connectTimeout = 4000
                    readTimeout = 4000
                }
                val text = conn.inputStream.bufferedReader().use { it.readText().trim() }
                if (!text.startsWith("<")) {
                    val obj = JSONObject(text)
                    val ip = obj.optString("ip", "")
                    val country = obj.optString("country", "")
                    if (ipv4Regex.matches(ip)) return if (country.isNotEmpty()) "$ip • $country" else ip
                }
            }
        }
        return "Не удалось определить"
    }

    fun formatBytes(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f ГБ", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f МБ", mb)
            else -> String.format(Locale.US, "%.0f КБ", kb)
        }
    }

    private fun decodeB64(str: String): String? {
        return try {
            val clean = str.trim()
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            String(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}
