package com.nexray.connect

import android.app.Activity
import android.content.Intent
import android.net.TrafficStats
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0A0D14)) {
                    NexRayApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexRayApp() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var inputUrl by remember { mutableStateOf("") }
    var servers by remember { mutableStateOf(NexRayStore.loadServers(ctx)) }
    var selected by remember {
        val savedId = NexRayStore.getSelectedId(ctx)
        mutableStateOf(servers.find { it.id == savedId } ?: servers.firstOrNull())
    }
    var subUrl by remember { mutableStateOf(NexRayStore.getSubUrl(ctx)) }
    var subTitle by remember { mutableStateOf(NexRayStore.getSubTitle(ctx)) }
    var isConnected by remember { mutableStateOf(NexRayVpnService.isRunning) }
    var isLoading by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    var bypassRu by remember { mutableStateOf(NexRayStore.getBool(ctx, "bypass_ru", true)) }
    var bypassLan by remember { mutableStateOf(NexRayStore.getBool(ctx, "bypass_lan", true)) }
    var autoUpdateSub by remember { mutableStateOf(NexRayStore.getBool(ctx, "auto_update_sub", false)) }
    var autoConnect by remember { mutableStateOf(NexRayStore.getBool(ctx, "auto_connect", false)) }
    var dnsMode by remember { mutableStateOf(NexRayStore.getDnsMode(ctx)) }

    var elapsedSec by remember { mutableLongStateOf(0L) }
    var rxBytes by remember { mutableLongStateOf(0L) }
    var txBytes by remember { mutableLongStateOf(0L) }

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

    fun launchVpnService() {
        val srv = selected ?: return
        val intent = Intent(ctx, NexRayVpnService::class.java).apply {
            action = NexRayVpnService.ACTION_START
            putExtra("vless_url", srv.rawUrl)
            putExtra("bypass_ru", bypassRu)
            putExtra("bypass_lan", bypassLan)
            putExtra("dns_mode", dnsMode)
        }
        ctx.startForegroundService(intent)
        isConnected = true
    }

    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) launchVpnService()
    }

    fun startOrStop() {
        if (isConnected) {
            ctx.startService(Intent(ctx, NexRayVpnService::class.java).apply { action = NexRayVpnService.ACTION_STOP })
            isConnected = false
            return
        }
        if (selected == null) return
        val prep = VpnService.prepare(ctx)
        if (prep != null) vpnLauncher.launch(prep) else launchVpnService()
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
                        if (selected == null || servers.none { it.id == selected?.id }) {
                            selected = servers.firstOrNull()
                            selected?.let { NexRayStore.setSelectedId(ctx, it.id) }
                        }
                        NexRayStore.saveServers(ctx, servers)
                        pingAll()
                    }
                }.onFailure { withContext(Dispatchers.Main) { isLoading = false } }
            }
        } else {
            val added = NexRayStore.parseLines(trimmed, isSub = false)
            servers = servers + added
            if (selected == null) {
                selected = servers.firstOrNull()
                selected?.let { NexRayStore.setSelectedId(ctx, it.id) }
            }
            NexRayStore.saveServers(ctx, servers)
            pingAll()
        }
    }

    LaunchedEffect(Unit) {
        if (servers.isNotEmpty()) pingAll()
        if (autoUpdateSub && subUrl.isNotEmpty()) importText(subUrl)
        if (autoConnect && !isConnected && selected != null && VpnService.prepare(ctx) == null) {
            launchVpnService()
        }
    }

    LaunchedEffect(isConnected) {
        if (isConnected) {
            val startRx = TrafficStats.getTotalRxBytes()
            val startTx = TrafficStats.getTotalTxBytes()
            elapsedSec = 0L
            while (isConnected) {
                delay(1000)
                elapsedSec += 1
                rxBytes = maxOf(0L, TrafficStats.getTotalRxBytes() - startRx)
                txBytes = maxOf(0L, TrafficStats.getTotalTxBytes() - startTx)
            }
        } else {
            elapsedSec = 0L
            rxBytes = 0L
            txBytes = 0L
        }
    }

    if (showSettings) {
        FullSettingsScreen(
            bypassRu = bypassRu,
            onBypassRuChange = { bypassRu = it; NexRayStore.setBool(ctx, "bypass_ru", it) },
            bypassLan = bypassLan,
            onBypassLanChange = { bypassLan = it; NexRayStore.setBool(ctx, "bypass_lan", it) },
            autoUpdateSub = autoUpdateSub,
            onAutoUpdateChange = { autoUpdateSub = it; NexRayStore.setBool(ctx, "auto_update_sub", it) },
            autoConnect = autoConnect,
            onAutoConnectChange = { autoConnect = it; NexRayStore.setBool(ctx, "auto_connect", it) },
            dnsMode = dnsMode,
            onDnsModeChange = { dnsMode = it; NexRayStore.setDnsMode(ctx, it) },
            onClearAll = {
                subUrl = ""; subTitle = ""
                NexRayStore.saveSub(ctx, "", "")
                servers = emptyList(); selected = null
                NexRayStore.saveServers(ctx, emptyList())
                showSettings = false
            },
            onBack = { showSettings = false }
        )
        return
    }
    package com.nexray.connect

import android.app.Activity
import android.content.Intent
import android.net.TrafficStats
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0A0D14)) {
                    NexRayApp()
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexRayApp() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var inputUrl by remember { mutableStateOf("") }
    var servers by remember { mutableStateOf(NexRayStore.loadServers(ctx)) }
    var selected by remember {
        val savedId = NexRayStore.getSelectedId(ctx)
        mutableStateOf(servers.find { it.id == savedId } ?: servers.firstOrNull())
    }
    var subUrl by remember { mutableStateOf(NexRayStore.getSubUrl(ctx)) }
    var subTitle by remember { mutableStateOf(NexRayStore.getSubTitle(ctx)) }
    var isConnected by remember { mutableStateOf(NexRayVpnService.isRunning) }
    var isLoading by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    var bypassRu by remember { mutableStateOf(NexRayStore.getBool(ctx, "bypass_ru", true)) }
    var bypassLan by remember { mutableStateOf(NexRayStore.getBool(ctx, "bypass_lan", true)) }
    var autoUpdateSub by remember { mutableStateOf(NexRayStore.getBool(ctx, "auto_update_sub", false)) }
    var autoConnect by remember { mutableStateOf(NexRayStore.getBool(ctx, "auto_connect", false)) }
    var dnsMode by remember { mutableStateOf(NexRayStore.getDnsMode(ctx)) }

    var elapsedSec by remember { mutableLongStateOf(0L) }
    var rxBytes by remember { mutableLongStateOf(0L) }
    var txBytes by remember { mutableLongStateOf(0L) }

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

    fun launchVpnService() {
        val srv = selected ?: return
        val intent = Intent(ctx, NexRayVpnService::class.java).apply {
            action = NexRayVpnService.ACTION_START
            putExtra("vless_url", srv.rawUrl)
            putExtra("bypass_ru", bypassRu)
            putExtra("bypass_lan", bypassLan)
            putExtra("dns_mode", dnsMode)
        }
        ctx.startForegroundService(intent)
        isConnected = true
    }

    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) launchVpnService()
    }

    fun startOrStop() {
        if (isConnected) {
            ctx.startService(Intent(ctx, NexRayVpnService::class.java).apply { action = NexRayVpnService.ACTION_STOP })
            isConnected = false
            return
        }
        if (selected == null) return
        val prep = VpnService.prepare(ctx)
        if (prep != null) vpnLauncher.launch(prep) else launchVpnService()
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
                        if (selected == null || servers.none { it.id == selected?.id }) {
                            selected = servers.firstOrNull()
                            selected?.let { NexRayStore.setSelectedId(ctx, it.id) }
                        }
                        NexRayStore.saveServers(ctx, servers)
                        pingAll()
                    }
                }.onFailure { withContext(Dispatchers.Main) { isLoading = false } }
            }
        } else {
            val added = NexRayStore.parseLines(trimmed, isSub = false)
            servers = servers + added
            if (selected == null) {
                selected = servers.firstOrNull()
                selected?.let { NexRayStore.setSelectedId(ctx, it.id) }
            }
            NexRayStore.saveServers(ctx, servers)
            pingAll()
        }
    }

    LaunchedEffect(Unit) {
        if (servers.isNotEmpty()) pingAll()
        if (autoUpdateSub && subUrl.isNotEmpty()) importText(subUrl)
        if (autoConnect && !isConnected && selected != null && VpnService.prepare(ctx) == null) {
            launchVpnService()
        }
    }

    LaunchedEffect(isConnected) {
        if (isConnected) {
            val startRx = TrafficStats.getTotalRxBytes()
            val startTx = TrafficStats.getTotalTxBytes()
            elapsedSec = 0L
            while (isConnected) {
                delay(1000)
                elapsedSec += 1
                rxBytes = maxOf(0L, TrafficStats.getTotalRxBytes() - startRx)
                txBytes = maxOf(0L, TrafficStats.getTotalTxBytes() - startTx)
            }
        } else {
            elapsedSec = 0L; rxBytes = 0L; txBytes = 0L
        }
    }

    if (showSettings) {
        FullSettingsScreen(
            bypassRu = bypassRu, onBypassRuChange = { bypassRu = it; NexRayStore.setBool(ctx, "bypass_ru", it) },
            bypassLan = bypassLan, onBypassLanChange = { bypassLan = it; NexRayStore.setBool(ctx, "bypass_lan", it) },
            autoUpdateSub = autoUpdateSub, onAutoUpdateChange = { autoUpdateSub = it; NexRayStore.setBool(ctx, "auto_update_sub", it) },
            autoConnect = autoConnect, onAutoConnectChange = { autoConnect = it; NexRayStore.setBool(ctx, "auto_connect", it) },
            dnsMode = dnsMode, onDnsModeChange = { dnsMode = it; NexRayStore.setDnsMode(ctx, it) },
            onClearAll = {
                subUrl = ""; subTitle = ""; NexRayStore.saveSub(ctx, "", "")
                servers = emptyList(); selected = null; NexRayStore.saveServers(ctx, emptyList())
                showSettings = false
            },
            onBack = { showSettings = false }
        )
        return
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
                    TextButton(onClick = { clipboard.getText()?.text?.let { importText(it) } }) { Text("Вставить", color = Color(0xFF2196F3)) }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = Color.Gray) }
                }
            )
        }
    ) { pad ->
        Column(modifier = Modifier.padding(pad).fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(120.dp).clip(CircleShape)
                    .background(if (isConnected) Color(0xFF4CAF50).copy(alpha = 0.15f) else Color(0xFF2196F3).copy(alpha = 0.15f))
                    .border(3.dp, if (isConnected) Color(0xFF4CAF50) else Color(0xFF2196F3), CircleShape)
                    .clickable(enabled = selected != null || isConnected) { startOrStop() }
            ) {
                Icon(Icons.Default.PowerSettingsNew, contentDescription = "Power", tint = if (isConnected) Color(0xFF4CAF50) else Color(0xFF2196F3), modifier = Modifier.size(46.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(if (isConnected) "Подключено" else "Не подключено", color = if (isConnected) Color(0xFF4CAF50) else Color.Gray, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            selected?.let { Text(it.name, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp) }

            if (isConnected) {
                Spacer(Modifier.height(6.dp))
                val timeStr = String.format(Locale.US, "%02d:%02d:%02d", elapsedSec / 3600, (elapsedSec % 3600) / 60, elapsedSec % 60)
                Text("$timeStr  •  ↓ ${formatBytes(rxBytes)}  ↑ ${formatBytes(txBytes)}", color = Color(0xFF90CAF9), fontSize = 12.sp)
            }

            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = inputUrl, onValueChange = { inputUrl = it },
                    placeholder = { Text("Вставьте подписку или vless://", fontSize = 13.sp) },
                    singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { importText(inputUrl); inputUrl = "" }, enabled = inputUrl.isNotBlank() && !isLoading) {
                    if (isLoading) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.AddCircle, contentDescription = "Добавить", tint = Color(0xFF2196F3), modifier = Modifier.size(32.dp))
                }
            }

            Spacer(Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (subUrl.isNotEmpty()) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)), shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(subTitle.ifEmpty { "Подписка" }, color = Color(0xFF2196F3), fontWeight = FontWeight.Bold)
                                    Text(subUrl, color = Color.Gray, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { importText(subUrl) }) { Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = Color(0xFF2196F3)) }
                                IconButton(onClick = {
                                    subUrl = ""; subTitle = ""; NexRayStore.saveSub(ctx, "", "")
                                    servers = servers.filter { !it.isFromSub }
                                    if (servers.none { it.id == selected?.id }) selected = servers.firstOrNull()
                                    NexRayStore.saveServers(ctx, servers)
                                }) { Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = Color(0xFFE53935)) }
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
                                Spacer(Modifier.width(4.dp)); Text("Пинг", fontSize = 12.sp)
                            }
                        }
                    }
                }
                items(servers, key = { it.id }) { srv ->
                    val isSel = srv.id == selected?.id
                    Card(
                        colors = CardDefaults.cardColors(containerColor = if (isSel) Color(0xFF192233) else Color(0xFF141923)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable { selected = srv; NexRayStore.setSelectedId(ctx, srv.id) }
                    ) {
                        Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(srv.name, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(srv.rawUrl.take(28) + "...", color = Color.Gray, fontSize = 11.sp)
                            }
                            srv.pingMs?.let { ms ->
                                Text(
                                    text = if (ms > 0) "$ms ms" else "Таймаут",
                                    color = if (ms <= 0) Color(0xFFE53935) else if (ms < 150) Color(0xFF4CAF50) else if (ms < 350) Color(0xFFFF9800) else Color(0xFFE53935),
                                    fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                            if (isSel) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2196F3))
                            IconButton(onClick = {
                                servers = servers.filterNot { it.id == srv.id }
                                if (isSel) selected = servers.firstOrNull()
                                NexRayStore.saveServers(ctx, servers)
                            }) { Icon(Icons.Default.Close, contentDescription = "Удалить", tint = Color.Gray, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }
        }
    }
}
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
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White) } },
                title = { Text("Настройки", fontWeight = FontWeight.Bold, color = Color.White) }
            )
        }
    ) { pad ->
        Column(modifier = Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                        Row(modifier = Modifier.fillMaxWidth().clickable { onDnsModeChange(key) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = dnsMode == key, onClick = { onDnsModeChange(key) })
                            Spacer(Modifier.width(8.dp))
                            Column { Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium); Text(sub, color = Color.Gray, fontSize = 12.sp) }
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
                        Spacer(Modifier.width(8.dp)); Text("Удалить все серверы и подписки", color = Color(0xFFE53935))
                    }
                }
            }
            Text("NexRay v1.0.0  •  Ядро Xray-core", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp))
        }
    }
}

@Composable
fun SettingSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) { Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium); Text(subtitle, color = Color.Gray, fontSize = 12.sp) }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

fun formatBytes(bytes: Long): String {
    val kb = bytes / 1024.0; val mb = kb / 1024.0; val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f ГБ", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f МБ", mb)
        else -> String.format(Locale.US, "%.0f КБ", kb)
    }
}
