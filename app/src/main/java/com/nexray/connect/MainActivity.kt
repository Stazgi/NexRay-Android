package com.nexray.connect

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0A0D14)) {
                    NexRayScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexRayScreen() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var inputUrl by remember { mutableStateOf("") }
    var servers by remember { mutableStateOf(NexRayStore.loadServers(ctx)) }
    var selected by remember { mutableStateOf(servers.firstOrNull()) }
    var subUrl by remember { mutableStateOf(NexRayStore.getSubUrl(ctx)) }
    var subTitle by remember { mutableStateOf(NexRayStore.getSubTitle(ctx)) }
    var isConnected by remember { mutableStateOf(NexRayVpnService.isRunning) }
    var isLoading by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var bypassRu by remember { mutableStateOf(NexRayStore.getBypassRu(ctx)) }
    var adGuard by remember { mutableStateOf(NexRayStore.getAdGuard(ctx)) }

    fun pingAll() {
        servers.forEach { srv ->
            scope.launch(Dispatchers.IO) {
                val ms = NexRayStore.measurePing(srv.rawUrl)
                withContext(Dispatchers.Main) {
                    servers = servers.map { if (it.id == srv.id) it.copy(pingMs = ms) else it }
                }
            }
        }
    }

    LaunchedEffect(Unit) { if (servers.isNotEmpty()) pingAll() }

    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK && selected != null) {
            val intent = Intent(ctx, NexRayVpnService::class.java).apply {
                action = NexRayVpnService.ACTION_START
                putExtra("vless_url", selected!!.rawUrl)
                putExtra("bypass_ru", bypassRu)
                putExtra("adguard", adGuard)
            }
            ctx.startForegroundService(intent)
            isConnected = true
        }
    }

    fun startOrStop() {
        if (isConnected) {
            val intent = Intent(ctx, NexRayVpnService::class.java).apply { action = NexRayVpnService.ACTION_STOP }
            ctx.startService(intent)
            isConnected = false
            return
        }
        if (selected == null) return
        val prep = VpnService.prepare(ctx)
        if (prep != null) vpnLauncher.launch(prep)
        else {
            val intent = Intent(ctx, NexRayVpnService::class.java).apply {
                action = NexRayVpnService.ACTION_START
                putExtra("vless_url", selected!!.rawUrl)
                putExtra("bypass_ru", bypassRu)
                putExtra("adguard", adGuard)
            }
            ctx.startForegroundService(intent)
            isConnected = true
        }
    }

    fun importText(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            isLoading = true
            scope.launch(Dispatchers.IO) {
                runCatching { NexRayStore.fetchSubscription(trimmed) }.onSuccess { (title, items) ->
                    withContext(Dispatchers.Main) {
                        isLoading = false
                        subUrl = trimmed
                        subTitle = title
                        NexRayStore.saveSub(ctx, trimmed, title)
                        servers = servers.filter { !it.isFromSub } + items
                        if (selected == null) selected = servers.firstOrNull()
                        NexRayStore.saveServers(ctx, servers)
                        pingAll()
                    }
                }.onFailure { withContext(Dispatchers.Main) { isLoading = false } }
            }
        } else {
            val added = NexRayStore.parseLines(trimmed, isSub = false)
            servers = servers + added
            if (selected == null) selected = servers.firstOrNull()
            NexRayStore.saveServers(ctx, servers)
            pingAll()
        }
    }
      Scaffold(
        containerColor = Color(0xFF0A0D14),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0A0D14)),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFF2196F3), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("NexRay", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                actions = {
                    TextButton(onClick = {
                        clipboard.getText()?.text?.let { importText(it) }
                    }) { Text("Вставить", color = Color(0xFF2196F3)) }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = Color.Gray)
                    }
                }
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier.padding(pad).fillMaxSize().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(12.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(124.dp)
                    .clip(CircleShape)
                    .background(if (isConnected) Color(0xFF4CAF50).copy(alpha = 0.15f) else Color(0xFF2196F3).copy(alpha = 0.15f))
                    .border(3.dp, if (isConnected) Color(0xFF4CAF50) else Color(0xFF2196F3), CircleShape)
                    .clickable(enabled = selected != null || isConnected) { startOrStop() }
            ) {
                Icon(
                    Icons.Default.PowerSettingsNew,
                    contentDescription = "Power",
                    tint = if (isConnected) Color(0xFF4CAF50) else Color(0xFF2196F3),
                    modifier = Modifier.size(48.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (isConnected) "Подключено" else "Не подключено",
                color = if (isConnected) Color(0xFF4CAF50) else Color.Gray,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
            selected?.let {
                Text(it.name, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
            }

            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = inputUrl,
                    onValueChange = { inputUrl = it },
                    placeholder = { Text("Вставьте подписку или vless://", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = { importText(inputUrl); inputUrl = "" },
                    enabled = inputUrl.isNotBlank() && !isLoading
                ) {
                    if (isLoading) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.AddCircle, contentDescription = "Добавить", tint = Color(0xFF2196F3), modifier = Modifier.size(32.dp))
                }
            }

            Spacer(Modifier.height(14.dp))
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (subUrl.isNotEmpty()) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(subTitle.ifEmpty { "Подписка" }, color = Color(0xFF2196F3), fontWeight = FontWeight.Bold)
                                    Text(subUrl, color = Color.Gray, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { importText(subUrl) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = Color(0xFF2196F3))
                                }
                                IconButton(onClick = {
                                    subUrl = ""; subTitle = ""
                                    NexRayStore.saveSub(ctx, "", "")
                                    servers = servers.filter { !it.isFromSub }
                                    if (servers.none { it.id == selected?.id }) selected = servers.firstOrNull()
                                    NexRayStore.saveServers(ctx, servers)
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = Color(0xFFE53935))
                                }
                            }
                        }
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("СЕРВЕРЫ (${servers.size})", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        if (servers.isNotEmpty()) {
                            TextButton(onClick = { pingAll() }) {
                                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Пинг", fontSize = 12.sp)
                            }
                        }
                    }
                }

                items(servers, key = { it.id }) { srv ->
                    val isSel = srv.id == selected?.id
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable { selected = srv }
                    ) {
                        Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(srv.name, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(srv.rawUrl.take(28) + "...", color = Color.Gray, fontSize = 11.sp)
                            }
                            srv.pingMs?.let { ms ->
                                Text(
                                    text = if (ms > 0) "$ms ms" else "Таймаут",
                                    color = when {
                                        ms <= 0 -> Color(0xFFE53935)
                                        ms < 150 -> Color(0xFF4CAF50)
                                        ms < 350 -> Color(0xFFFF9800)
                                        else -> Color(0xFFE53935)
                                    },
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                            if (isSel) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2196F3))
                            IconButton(onClick = {
                                servers = servers.filterNot { it.id == srv.id }
                                if (isSel) selected = servers.firstOrNull()
                                NexRayStore.saveServers(ctx, servers)
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Удалить", tint = Color.Gray, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Настройки NexRay") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Обход сайтов РФ (.ru / .рф)", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = bypassRu, onCheckedChange = { bypassRu = it; NexRayStore.setBypassRu(ctx, it) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Блокировка рекламы (AdGuard)", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = adGuard, onCheckedChange = { adGuard = it; NexRayStore.setAdGuard(ctx, it) })
                    }
                    Text("Версия: 1.0.0 (Xray Core)", color = Color.Gray, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) { Text("Готово") }
            }
        )
    }
}
