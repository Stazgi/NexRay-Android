package com.nexray.connect

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsTabScreen(
    accent: Color,
    themeKey: String,
    onThemeChange: (String) -> Unit,
    bypassRu: Boolean,
    onBypassRuChange: (Boolean) -> Unit,
    bypassLan: Boolean,
    onBypassLanChange: (Boolean) -> Unit,
    autoUpdateSub: Boolean,
    onAutoUpdateChange: (Boolean) -> Unit,
    autoConnect: Boolean,
    onAutoConnectChange: (Boolean) -> Unit,
    dnsMode: String,
    onDnsModeChange: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val hwid = remember { NexRayStore.getHwid(ctx) }
    var ipResult by remember { mutableStateOf("") }
    var checkingIp by remember { mutableStateOf(false) }
    var copiedHwid by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("Настройки", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                SectionLabel("ОФОРМЛЕНИЕ")
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Default.Palette, accent)
                    Spacer(Modifier.width(12.dp))
                    Text("Акцентный цвет интерфейса", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        Triple("blue", "Сапфир", Color(0xFF2196F3)),
                        Triple("emerald", "Изумруд", Color(0xFF10B981)),
                        Triple("violet", "Индиго", Color(0xFF7C4DFF))
                    ).forEach { (key, label, col) ->
                        FilterChip(
                            selected = themeKey == key,
                            onClick = { onThemeChange(key) },
                            label = { Text(label, fontSize = 12.sp) },
                            leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(col)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        SectionLabel("МАРШРУТИЗАЦИЯ")
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BadgeSwitchRow(Icons.Default.Public, accent, "Обход сайтов РФ (.ru / .рф)", "Банки и Госуслуги работают напрямую", bypassRu, onBypassRuChange)
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                BadgeSwitchRow(Icons.Default.Router, accent, "Обход локальной сети (LAN)", "Доступ к роутеру и устройствам Wi-Fi", bypassLan, onBypassLanChange)
            }
        }
                SectionLabel("DNS И БЕЗОПАСНОСТЬ")
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Triple("cloudflare", "Cloudflare DNS (1.1.1.1)", "Максимальная скорость отклика"),
                    Triple("adguard", "AdGuard DNS (94.140.14.14)", "Блокировка рекламы и трекеров"),
                    Triple("google", "Google DNS (8.8.8.8)", "Стандартный защищённый DNS")
                ).forEach { (key, title, sub) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onDnsModeChange(key) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = dnsMode == key, onClick = { onDnsModeChange(key) }, colors = RadioButtonDefaults.colors(selectedColor = accent))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(sub, color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        SectionLabel("ПОВЕДЕНИЕ")
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BadgeSwitchRow(Icons.Default.Sync, accent, "Автообновление подписки", "Обновлять серверы при открытии NexRay", autoUpdateSub, onAutoUpdateChange)
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                BadgeSwitchRow(Icons.Default.Bolt, accent, "Автоподключение", "Запускать туннель при открытии приложения", autoConnect, onAutoConnectChange)
            }
        }
                SectionLabel("ДИАГНОСТИКА И УСТРОЙСТВО")
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Default.Language, accent)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Проверить текущий IP", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (ipResult.isNotEmpty()) ipResult else "Нажмите для проверки через HTTPS",
                            color = if (ipResult.isNotEmpty()) Color(0xFF4CAF50) else Color.Gray,
                            fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = {
                            checkingIp = true
                            scope.launch(Dispatchers.IO) {
                                val res = NexRayStore.checkExternalIp()
                                withContext(Dispatchers.Main) { ipResult = res; checkingIp = false }
                            }
                        },
                        enabled = !checkingIp,
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) { Text(if (checkingIp) "..." else "Узнать") }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                Row(
                    modifier = Modifier.fillMaxWidth().clickable { clipboard.setText(AnnotatedString(hwid)); copiedHwid = true },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconBadge(Icons.Default.Fingerprint, accent)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("HWID устройства", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(if (copiedHwid) "$hwid (Скопировано)" else hwid, color = Color.Gray, fontSize = 12.sp)
                    }
                    Icon(Icons.Default.ContentCopy, contentDescription = "Копировать", tint = Color.Gray, modifier = Modifier.size(18.dp))
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                Row(
                    modifier = Modifier.fillMaxWidth().clickable {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me"))) }
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconBadge(Icons.Default.Groups, accent)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Сообщество NexRay", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Новости, обновления и обсуждение в Telegram", color = Color.Gray, fontSize = 12.sp)
                    }
                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(18.dp))
                }
            }
        }
                TextButton(onClick = onClearAll, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color(0xFFE53935))
            Spacer(Modifier.width(8.dp))
            Text("Сбросить все серверы и подписки", color = Color(0xFFE53935))
        }

        Text("NexRay v1.0.0  •  Ядро Xray-core", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = Color.Gray, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
}

@Composable
private fun IconBadge(icon: ImageVector, accent: Color) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.16f))
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun BadgeSwitchRow(icon: ImageVector, accent: Color, title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, accent)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color.Gray, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
