package com.nexray.connect

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.net.URI

private fun formatServerSubtitle(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.startsWith("{")) {
        return runCatching {
            val root = JSONObject(trimmed)
            val routing = root.optJSONObject("routing")
            val balancers = routing?.optJSONArray("balancers")
            if (balancers != null && balancers.length() > 0) {
                return@runCatching "Xray JSON • Автобалансировщик ⚡"
            }
            val outbounds = root.optJSONArray("outbounds")
            if (outbounds != null) {
                for (i in 0 until outbounds.length()) {
                    val out = outbounds.optJSONObject(i) ?: continue
                    val proto = out.optString("protocol", "")
                    if (proto == "vless" || proto == "vmess" || proto == "trojan") {
                        val vnext = out.optJSONObject("settings")?.optJSONArray("vnext")
                        val port = if (vnext != null && vnext.length() > 0) vnext.getJSONObject(0).optInt("port", 443) else 443
                        val stream = out.optJSONObject("streamSettings")
                        val net = (stream?.optString("network", "tcp") ?: "tcp").uppercase()
                        val sec = (stream?.optString("security", "none") ?: "none").uppercase()
                        return@runCatching "${proto.uppercase()} • $net • $sec • :$port"
                    }
                }
            }
            "Xray JSON • Умный профиль"
        }.getOrDefault("Xray JSON")
    }

    return runCatching {
        val uri = URI(trimmed)
        val port = if (uri.port != -1) uri.port else 443
        val params = uri.rawQuery?.split("&")?.associate {
            val p = it.split("=", limit = 2)
            p.first() to (p.getOrNull(1) ?: "")
        } ?: emptyMap()
        val net = (params["type"] ?: "tcp").uppercase()
        val sec = (params["security"] ?: "none").uppercase()
        "VLESS • $net • $sec • :$port"
    }.getOrDefault("VLESS")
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
    onPasteClipboard: () -> Unit
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val palette = LocalAppColors.current
    var search by remember { mutableStateOf("") }
    var copiedUrl by remember { mutableStateOf("") }

    val filtered = remember(servers, search) {
        if (search.isBlank()) servers
        else servers.filter { it.name.contains(search, ignoreCase = true) }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Серверы", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                Text("${servers.size} доступно • ${subs.size} подп.", fontSize = 13.sp, color = palette.textSecondary)
            }
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.border(1.dp, palette.stroke, RoundedCornerShape(14.dp))
            ) {
                Row {
                    IconButton(onClick = onSortByPing) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Сортировать", tint = accent)
                    }
                    IconButton(onClick = onPingAll) {
                        Icon(Icons.Default.Speed, contentDescription = "Пинг всех", tint = accent)
                    }
                    IconButton(onClick = onShowAddDialog) {
                        Icon(Icons.Default.AddCircle, contentDescription = "Добавить", tint = accent)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Поиск по стране или названию...", fontSize = 14.sp, color = palette.textSecondary) },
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
        Spacer(Modifier.height(10.dp))
                LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 92.dp)
        ) {
            items(subs, key = { it.url }) { subInfo ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = palette.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.border(1.dp, palette.stroke, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.RssFeed, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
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

                        if (subInfo.totalBytes > 0L) {
                            val progress = (subInfo.usedBytes.toFloat() / subInfo.totalBytes.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                color = accent,
                                trackColor = palette.stroke,
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp))
                            )
                            Row(modifier = Modifier.fillMaxWidth()) {
                                val daysLeft = if (subInfo.expireSec > 0L) {
                                    val diff = (subInfo.expireSec - System.currentTimeMillis() / 1000L) / 86400L
                                    if (diff > 0) "Осталось $diff дн." else "Срок истёк"
                                } else "Безлимит по времени"
                                Text(daysLeft, color = palette.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(
                                    "${NexRayStore.formatBytes(subInfo.usedBytes)} / ${NexRayStore.formatBytes(subInfo.totalBytes)}",
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        if (subInfo.announce.isNotEmpty()) {
                            Text(subInfo.announce, color = palette.textSecondary, fontSize = 13.sp)
                        }

                        if (subInfo.supportUrl.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = {
                                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(subInfo.supportUrl))) }
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = palette.bg),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Поддержка", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
                        if (filtered.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Список серверов пуст", color = palette.textSecondary, fontSize = 14.sp)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onPasteClipboard,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = palette.bg
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Вставить из буфера", fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            items(filtered, key = { it.id }) { srv ->
                val isSel = srv.id == selectedId
                val subtitle = remember(srv.rawUrl) { formatServerSubtitle(srv.rawUrl) }
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSel) accent.copy(alpha = if (palette.isDark) 0.16f else 0.08f) else palette.surface
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isSel) 1.5.dp else 1.dp,
                            color = if (isSel) accent.copy(alpha = 0.5f) else palette.stroke,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onSelect(srv) }
                ) {
                    Row(modifier = Modifier.padding(14.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(srv.name, color = palette.textPrimary, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text(subtitle, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        srv.pingMs?.let { ms ->
                            val pingColor = when {
                                ms <= 0 -> Color(0xFFEF5350)
                                ms < 150 -> Color(0xFF10B981)
                                ms < 350 -> Color(0xFFF59E0B)
                                else -> Color(0xFFEF4444)
                            }
                            Surface(
                                color = pingColor.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                Text(
                                    text = if (ms > 0) "$ms ms" else "Таймаут",
                                    color = pingColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (isSel) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                        IconButton(onClick = { onDeleteServer(srv) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Удалить", tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
    }
}
