package com.nexray.connect

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import org.json.JSONObject
import java.net.URI

private fun detectProtocolName(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.startsWith("{")) {
        return runCatching {
            val root = JSONObject(trimmed)
            val outbounds = root.optJSONArray("outbounds")
            if (outbounds != null) {
                for (i in 0 until outbounds.length()) {
                    val out = outbounds.optJSONObject(i) ?: continue
                    when (out.optString("protocol", "").lowercase()) {
                        "hysteria2", "hysteria" -> return@runCatching "Hysteria2"
                        "vless" -> return@runCatching "VLESS"
                        "vmess" -> return@runCatching "VMess"
                        "trojan" -> return@runCatching "Trojan"
                        "shadowsocks" -> return@runCatching "Shadowsocks"
                    }
                }
            }
            "JSON"
        }.getOrDefault("JSON")
    }
    return when {
        trimmed.startsWith("vless://", ignoreCase = true) -> "VLESS"
        trimmed.startsWith("hysteria2://", ignoreCase = true) || trimmed.startsWith("hy2://", ignoreCase = true) -> "Hysteria2"
        trimmed.startsWith("vmess://", ignoreCase = true) -> "VMess"
        trimmed.startsWith("trojan://", ignoreCase = true) -> "Trojan"
        trimmed.startsWith("ss://", ignoreCase = true) -> "Shadowsocks"
        else -> "VLESS"
    }
}

internal fun formatServerSubtitle(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.startsWith("{")) {
        return runCatching {
            val root = JSONObject(trimmed)
            val routing = root.optJSONObject("routing")
            val balancers = routing?.optJSONArray("balancers")
            if (balancers != null && balancers.length() > 0) {
                return@runCatching "VLESS • TCP • REALITY • JSON"
            }
            val outbounds = root.optJSONArray("outbounds")
            if (outbounds != null) {
                for (i in 0 until outbounds.length()) {
                    val out = outbounds.optJSONObject(i) ?: continue
                    val protoRaw = out.optString("protocol", "").lowercase()
                    if (protoRaw in listOf("vless", "vmess", "trojan", "hysteria2", "hysteria")) {
                        val protoTitle = when (protoRaw) {
                            "hysteria2", "hysteria" -> "Hysteria2"
                            "vmess" -> "VMess"
                            "trojan" -> "Trojan"
                            else -> "VLESS"
                        }
                        val stream = out.optJSONObject("streamSettings")
                        val net = (stream?.optString("network", if (protoRaw.startsWith("hysteria")) "hysteria" else "tcp") ?: "tcp").uppercase()
                        val sec = (stream?.optString("security", "tls") ?: "tls").uppercase()
                        return@runCatching "$protoTitle • $net • $sec • JSON"
                    }
                }
            }
            "Xray • JSON"
        }.getOrDefault("Xray • JSON")
    }

    return runCatching {
        val uri = URI(trimmed)
        val params = uri.rawQuery?.split("&")?.associate {
            val p = it.split("=", limit = 2)
            p.first() to (p.getOrNull(1) ?: "")
        } ?: emptyMap()
        val proto = detectProtocolName(trimmed)
        val net = (params["type"] ?: "tcp").uppercase()
        val sec = (params["security"] ?: "none").uppercase()
        "$proto • $net • $sec"
    }.getOrDefault("VLESS")
}

internal fun serverCountryFlag(name: String): String? {
    val codePoints = name.codePoints().toArray()
    for (index in 0 until codePoints.lastIndex) {
        if (codePoints[index] in 0x1F1E6..0x1F1FF && codePoints[index + 1] in 0x1F1E6..0x1F1FF) {
            return String(Character.toChars(codePoints[index])) + String(Character.toChars(codePoints[index + 1]))
        }
    }
    return null
}

internal fun serverDisplayName(name: String): String {
    return name.codePoints().toArray()
        .filterNot { it in 0x1F1E6..0x1F1FF }
        .joinToString("") { String(Character.toChars(it)) }
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
}

@Composable
internal fun ServerFlagIcon(name: String) {
    val palette = LocalAppColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(palette.bg)
            .border(1.dp, palette.stroke, CircleShape)
    ) {
        val flag = serverCountryFlag(name)
        if (flag != null) {
            Text(flag, fontSize = 18.sp)
        } else {
            Icon(Icons.Default.Public, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun ServerProtocolMetadata(rawUrl: String) {
    val palette = LocalAppColors.current
    val parts = remember(rawUrl) { formatServerSubtitle(rawUrl).split(" • ") }
    val metadata = buildAnnotatedString {
        parts.forEachIndexed { index, part ->
            if (index > 0) append(" • ")
            val color = when {
                part.equals("JSON", ignoreCase = true) -> Color(0xFFEAB308)
                part.equals("REALITY", ignoreCase = true) || part.equals("TLS", ignoreCase = true) -> Color(0xFF2DD4BF)
                index == 0 -> Color(0xFF4F8EF7)
                else -> palette.textSecondary
            }
            withStyle(SpanStyle(color = color)) { append(part) }
        }
    }
    Text(metadata, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun ServersTabScreen(
    accent: Color,
    subs: List<SubInfo>,
    servers: List<ServerItem>,
    selectedId: String?,
    onSelect: (ServerItem) -> Unit,
    onDeleteServer: (ServerItem) -> Unit,
    onRefreshSub: (SubInfo) -> Unit,
    onDeleteSub: (SubInfo) -> Unit,
    onPingAll: () -> Unit,
    onSortByPing: () -> Unit,
    onShowAddDialog: () -> Unit,
    onPasteClipboard: () -> Unit,
    onScanQr: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val palette = LocalAppColors.current
    var search by remember { mutableStateOf("") }
    var selectedProto by remember { mutableStateOf("Все") }
    var copiedUrl by remember { mutableStateOf("") }

    val availableProtos = remember(servers) {
        val protos = servers.map { detectProtocolName(it.rawUrl) }.distinct()
        listOf("Все") + protos
    }

    val filtered = remember(servers, search, selectedProto) {
        val matches = servers.filter { srv ->
            val matchSearch = search.isBlank() || srv.name.contains(search, ignoreCase = true)
            val matchProto = selectedProto == "Все" || detectProtocolName(srv.rawUrl).equals(selectedProto, ignoreCase = true)
            matchSearch && matchProto
        }
        when (NexRayStore.getStr(ctx, "server_sort", "default")) {
            "ping" -> matches.sortedBy { it.pingMs?.takeIf { ms -> ms > 0 } ?: Int.MAX_VALUE }
            "name" -> matches.sortedBy { it.name.lowercase() }
            else -> matches
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Серверы", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                Text(
                    "${servers.size} ${if (servers.size == 1) "сервер" else if (servers.size in 2..4) "сервера" else "серверов"} • ${subs.size} провайдер",
                    fontSize = 13.sp,
                    color = palette.textSecondary
                )
            }
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.border(1.dp, palette.stroke, RoundedCornerShape(14.dp))
            ) {
                Row {
                    IconButton(onClick = onSortByPing, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Сортировать", tint = accent, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onPingAll, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.Speed, contentDescription = "Пинг всех", tint = accent, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onShowAddDialog, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.Add, contentDescription = "Добавить", tint = accent, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Поиск серверов...", fontSize = 14.sp, color = palette.textSecondary) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                if (search.isNotEmpty()) {
                    IconButton(onClick = { search = "" }) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = palette.surface,
                unfocusedContainerColor = palette.surface,
                focusedBorderColor = accent,
                unfocusedBorderColor = palette.stroke,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
            ),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        )

        if (availableProtos.size > 1) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableProtos.forEach { proto ->
                    val active = selectedProto == proto
                    Surface(
                        onClick = { selectedProto = proto },
                        color = if (active) accent else palette.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = if (active) accent else palette.stroke,
                            shape = RoundedCornerShape(12.dp)
                        )
                    ) {
                        Text(
                            text = proto,
                            color = if (active) palette.bg else palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
                val standaloneServers = remember(filtered, subs) {
            val subUrls = subs.map { it.url.trimEnd('/') }.toSet()
            filtered.filterNot { it.isFromSub && it.subUrl.trimEnd('/') in subUrls }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(
                bottom = 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            )
        ) {
            subs.forEach { subInfo ->
                val subServers = filtered.filter { it.isFromSub && it.subUrl.trimEnd('/') == subInfo.url.trimEnd('/') }
                item(key = subInfo.url) {
                    var expanded by remember { mutableStateOf(true) }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expanded = !expanded },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (expanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = subInfo.title.ifEmpty { "Активная подписка" },
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onRefreshSub(subInfo) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = accent, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(subInfo.url))
                                        copiedUrl = subInfo.url
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        if (copiedUrl == subInfo.url) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = "Копировать",
                                        tint = accent,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                IconButton(onClick = { onDeleteSub(subInfo) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить", tint = Color(0xFFEF5350), modifier = Modifier.size(18.dp))
                                }
                            }
                                                        if (expanded) {
                                if (subInfo.totalBytes > 0L) {
                                    val progress = (subInfo.usedBytes.toFloat() / subInfo.totalBytes.toFloat()).coerceIn(0f, 1f)
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        val daysLeft = if (subInfo.expireSec > 0L) {
                                            val diff = (subInfo.expireSec - System.currentTimeMillis() / 1000L) / 86400L
                                            if (diff > 0) "Осталось $diff дн." else "Срок истёк"
                                        } else "Безлимит"
                                        Text(daysLeft, color = palette.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                        Text(
                                            "${NexRayStore.formatBytes(subInfo.usedBytes)} / ${NexRayStore.formatBytes(subInfo.totalBytes)}",
                                            color = palette.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = accent,
                                        trackColor = palette.stroke,
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp))
                                    )
                                }

                                if (subInfo.announce.isNotEmpty()) {
                                    Text(subInfo.announce, color = palette.textSecondary, fontSize = 12.sp)
                                }

                                if (subInfo.supportUrl.isNotEmpty()) {
                                    FilledTonalButton(
                                        onClick = {
                                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(subInfo.supportUrl))) }
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = palette.bg),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Поддержка", color = palette.textPrimary, fontSize = 12.sp)
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    subServers.forEach { srv ->
                                        val isSel = srv.id == selectedId
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    if (isSel) accent.copy(alpha = if (palette.isDark) 0.16f else 0.08f)
                                                    else palette.bg.copy(alpha = 0.6f)
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (isSel) accent.copy(alpha = 0.6f) else palette.stroke,
                                                    shape = RoundedCornerShape(14.dp)
                                                )
                                                .clickable { onSelect(srv) }
                                                .padding(horizontal = 12.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            ServerFlagIcon(srv.name)
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = serverDisplayName(srv.name),
                                                    color = palette.textPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                ServerProtocolMetadata(srv.rawUrl)
                                            }
                                            srv.pingMs?.let { ms ->
                                                if (ms > 0) {
                                                    Text(
                                                        text = "$ms ms",
                                                        color = if (ms < 150) Color(0xFF10B981) else Color(0xFFF59E0B),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        modifier = Modifier.padding(start = 8.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
                        if (standaloneServers.isNotEmpty()) {
                item(key = "standalone_group") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Мои серверы",
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                            standaloneServers.forEach { srv ->
                                val isSel = srv.id == selectedId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (isSel) accent.copy(alpha = if (palette.isDark) 0.16f else 0.08f)
                                            else palette.bg.copy(alpha = 0.6f)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isSel) accent.copy(alpha = 0.6f) else palette.stroke,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable { onSelect(srv) }
                                        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ServerFlagIcon(srv.name)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = serverDisplayName(srv.name),
                                            color = palette.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        ServerProtocolMetadata(srv.rawUrl)
                                    }
                                    srv.pingMs?.let { ms ->
                                        if (ms > 0) {
                                            Text(
                                                text = "$ms ms",
                                                color = if (ms < 150) Color(0xFF10B981) else Color(0xFFF59E0B),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 6.dp)
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onDeleteServer(srv) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "Удалить", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
                        if (filtered.isEmpty()) {
                item(key = "empty_state") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Серверы не найдены", color = palette.textSecondary, fontSize = 14.sp)
                    }
                }
            }

            item(key = "bottom_actions") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                ) {
                    Button(
                        onClick = onShowAddDialog,
                        colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f)),
                        shape = RoundedCornerShape(16.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Добавить", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onPasteClipboard,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.surface),
                        shape = RoundedCornerShape(16.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Вставить", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    Surface(
                        onClick = onScanQr,
                        color = palette.surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .size(48.dp)
                            .border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "QR-код", tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}
