package com.nexray.connect

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullSettingsScreen(
    bypassRu: Boolean, onBypassRuChange: (Boolean) -> Unit,
    bypassLan: Boolean, onBypassLanChange: (Boolean) -> Unit,
    autoUpdateSub: Boolean, onAutoUpdateChange: (Boolean) -> Unit,
    autoConnect: Boolean, onAutoConnectChange: (Boolean) -> Unit,
    dnsMode: String, onDnsModeChange: (String) -> Unit,
    onClearAll: () -> Unit, onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var ipResult by remember { mutableStateOf("") }
    var checkingIp by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color(0xFF0A0D14),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0A0D14)),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White)
                    }
                },
                title = { Text("Настройки", fontWeight = FontWeight.Bold, color = Color.White) }
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("МАРШРУТИЗАЦИЯ", color = Color(0xFF2196F3), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingSwitchRow("Обход сайтов РФ (.ru / .рф)", "Банки и Госуслуги работают напрямую", bypassRu, onBypassRuChange)
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    SettingSwitchRow("Обход локальной сети (LAN)", "Доступ к роутеру и принтерам Wi-Fi", bypassLan, onBypassLanChange)
                }
            }

            Text("DNS И БЕЗОПАСНОСТЬ", color = Color(0xFF2196F3), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple("cloudflare", "Cloudflare DNS (1.1.1.1)", "Максимальная скорость отклика"),
                        Triple("adguard", "AdGuard DNS (94.140.14.14)", "Блокировка рекламы и трекеров"),
                        Triple("google", "Google DNS (8.8.8.8)", "Стандартный защищённый DNS")
                    ).forEach { (key, title, sub) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onDnsModeChange(key) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = dnsMode == key, onClick = { onDnsModeChange(key) })
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(sub, color = Color.Gray, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            Text("ПОВЕДЕНИЕ ПРИЛОЖЕНИЯ", color = Color(0xFF2196F3), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingSwitchRow("Автообновление подписки", "Обновлять серверы при открытии NexRay", autoUpdateSub, onAutoUpdateChange)
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    SettingSwitchRow("Автоподключение", "Включать туннель при запуске приложения", autoConnect, onAutoConnectChange)
                }
            }

            Text("ДИАГНОСТИКА И ДАННЫЕ", color = Color(0xFF2196F3), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Проверить текущий IP", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            if (ipResult.isNotEmpty()) Text("Ваш IP: $ipResult", color = Color(0xFF4CAF50), fontSize = 12.sp)
                        }
                        Button(onClick = {
                            checkingIp = true
                            scope.launch(Dispatchers.IO) {
                                val ip = NexRayStore.checkExternalIp()
                                withContext(Dispatchers.Main) { ipResult = ip; checkingIp = false }
                            }
                        }, enabled = !checkingIp) { Text(if (checkingIp) "..." else "Узнать") }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    TextButton(onClick = onClearAll, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color(0xFFE53935))
                        Spacer(Modifier.width(8.dp))
                        Text("Удалить все серверы и подписки", color = Color(0xFFE53935))
                    }
                }
            }

            Text(
                text = "NexRay v1.0.0  •  Ядро Xray-core",
                color = Color.Gray,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp)
            )
        }
    }
}

@Composable
fun SettingSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color.Gray, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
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
