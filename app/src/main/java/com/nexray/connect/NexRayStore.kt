package com.nexray.connect

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.util.UUID

data class ServerItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val rawUrl: String,
    val pingMs: Int? = null,
    val isFromSub: Boolean = false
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

    fun saveSub(ctx: Context, url: String, title: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("sub_url", url).putString("sub_title", title).apply()
    }

    fun getSubUrl(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("sub_url", "") ?: ""

    fun getSubTitle(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("sub_title", "") ?: ""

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

    fun getDnsMode(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("dns_mode", "cloudflare") ?: "cloudflare"

    fun setDnsMode(ctx: Context, mode: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("dns_mode", mode).apply()
    }

    fun fetchSubscription(urlStr: String): Pair<String, List<ServerItem>> {
        val url = URL(urlStr)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", "NexRay/1.0")
            connectTimeout = 8000
            readTimeout = 8000
        }
        var title = url.host ?: "Подписка"
        val rawTitle = conn.getHeaderField("profile-title")
        if (!rawTitle.isNullOrEmpty()) {
            title = if (rawTitle.startsWith("base64:")) {
                decodeB64(rawTitle.removePrefix("base64:")) ?: rawTitle
            } else rawTitle
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val decoded = decodeB64(body) ?: body
        return Pair(title, parseLines(decoded, isSub = true))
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
        return try {
            val conn = (URL("http://ip-api.com").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
            }
            val text = conn.inputStream.bufferedReader().use { it.readText().trim() }
            val obj = JSONObject(text)
            val ip = obj.optString("query", "")
            val country = obj.optString("country", "")
            if (ip.isNotEmpty()) "$ip ($country)" else "Не удалось определить"
        } catch (_: Exception) {
            "Не удалось определить"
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
