package com.nexray.connect

import android.content.Context
import android.provider.Settings
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class ServerItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val rawUrl: String,
    val pingMs: Int? = null,
    val isFromSub: Boolean = false
)

data class SubInfo(
    val url: String = "",
    val title: String = "",
    val usedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expireSec: Long = 0L,
    val supportUrl: String = "",
    val announce: String = ""
)

object NexRayStore {
    private const val PREFS = "nexray_prefs"

    fun saveServers(ctx: Context, list: List<ServerItem>) {
        val arr = JSONArray()
        list.forEach {
            val obj = JSONObject()
            obj.put("id", it.id)
            obj.put("name", it.name)
            obj.put("rawUrl", it.rawUrl)
            obj.put("isFromSub", it.isFromSub)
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
                    isFromSub = obj.optBoolean("isFromSub", false)
                )
            )
        }
        return res
    }

    fun saveSubInfo(ctx: Context, info: SubInfo) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("sub_url", info.url)
            .putString("sub_title", info.title)
            .putLong("sub_used", info.usedBytes)
            .putLong("sub_total", info.totalBytes)
            .putLong("sub_expire", info.expireSec)
            .putString("sub_support", info.supportUrl)
            .putString("sub_announce", info.announce)
            .apply()
    }

    fun loadSubInfo(ctx: Context): SubInfo {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return SubInfo(
            url = p.getString("sub_url", "") ?: "",
            title = p.getString("sub_title", "") ?: "",
            usedBytes = p.getLong("sub_used", 0L),
            totalBytes = p.getLong("sub_total", 0L),
            expireSec = p.getLong("sub_expire", 0L),
            supportUrl = p.getString("sub_support", "") ?: "",
            announce = p.getString("sub_announce", "") ?: ""
        )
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
        val supportUrl = parseHeaderText(conn.getHeaderField("support-url"))
            .ifEmpty { parseHeaderText(conn.getHeaderField("profile-web-page-url")) }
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
        val decoded = decodeB64(body) ?: body
        val info = SubInfo(
            url = urlStr,
            title = title,
            usedBytes = used,
            totalBytes = total,
            expireSec = expire,
            supportUrl = supportUrl,
            announce = announce
        )
        return Pair(info, parseLines(decoded, isSub = true))
        }
        
    fun parseLines(text: String, isSub: Boolean): List<ServerItem> {
        return text.lines().map { it.trim() }
            .filter { it.startsWith("vless://") }
            .map { link ->
                val hash = link.lastIndexOf('#')
                val name = if (hash != -1 && hash + 1 < link.length) {
                    runCatching { URLDecoder.decode(link.substring(hash + 1), "UTF-8") }.getOrDefault("NexRay Server")
                } else "NexRay Server"
                ServerItem(name = name, rawUrl = link, isFromSub = isSub)
            }
    }

    fun measurePing(rawUrl: String): Int {
        return try {
            val uri = URI(rawUrl)
            val host = uri.host ?: return -1
            val port = if (uri.port != -1) uri.port else 443
            val start = System.currentTimeMillis()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 3000)
            }
            maxOf(1, (System.currentTimeMillis() - start).toInt())
        } catch (_: Exception) {
            -1
        }
    }
    
        fun checkExternalIp(): String {
        val ipv4Regex = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")

        // 1. Основной источник: ://myip.com
        runCatching {
            val conn = (URL("https://://myip.com").openConnection() as HttpURLConnection).apply {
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

        // 2. Резерв 1: ipinfo.io/json
        runCatching {
            val conn = (URL("https://ipinfo.io").openConnection() as HttpURLConnection).apply {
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

        // 3. Резерв 2: ifconfig.me/ip
        runCatching {
            val conn = (URL("https://ifconfig.me").openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "curl/8.0")
                connectTimeout = 4000
                readTimeout = 4000
            }
            val text = conn.inputStream.bufferedReader().use { it.readText().trim() }
            if (ipv4Regex.matches(text)) return text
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
