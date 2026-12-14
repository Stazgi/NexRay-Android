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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import libv2ray.Libv2ray
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0A0D14)) {
                    NexRayMainApp()
                }
            }
        }
    }
}

@Composable
fun NexRayMainApp() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableIntStateOf(0) }
    var themeKey by remember { mutableStateOf(NexRayStore.getStr(ctx, "theme_key", "blue")) }
    val accent = when (themeKey) {
        "emerald" -> Color(0xFF10B981)
        "violet" -> Color(0xFF7C4DFF)
        else -> Color(0xFF2196F3)
    }

    var servers by remember { mutableStateOf(NexRayStore.loadServers(ctx)) }
    var selected by remember {
        val savedId = NexRayStore.getSelectedId(ctx)
        mutableStateOf(servers.find { it.id == savedId } ?: servers.firstOrNull())
    }
    var subs by remember { mutableStateOf(NexRayStore.loadSubs(ctx)) }
    var isConnected by remember { mutableStateOf(NexRayVpnService.isRunning) }
    var isLoading by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var dialogInput by remember { mutableStateOf("") }

    var bypassRu by remember { mutableStateOf(NexRayStore.getBool(ctx, "bypass_ru", true)) }
    var bypassLan by remember { mutableStateOf(NexRayStore.getBool(ctx, "bypass_lan", true)) }
    var autoUpdateSub by remember { mutableStateOf(NexRayStore.getBool(ctx, "auto_update_sub", false)) }
    var autoConnect by remember { mutableStateOf(NexRayStore.getBool(ctx, "auto_connect", false)) }
    var dnsMode by remember { mutableStateOf(NexRayStore.getStr(ctx, "dns_mode", "cloudflare")) }

    var elapsedSec by remember { mutableLongStateOf(0L) }
    var rxBytes by remember { mutableLongStateOf(0L) }
    var txBytes by remember { mutableLongStateOf(0L) }
    
    fun pingAll() {
        val currentList = servers
        currentList.forEach { srv ->
            scope.launch(Dispatchers.IO) {
                var ms = NexRayStore.measurePing(srv.rawUrl)
                // Если TCP-пинг не прошел и это JSON-профиль (Hysteria2 по UDP и др.) — меряем через ядро Xray
                if (ms <= 0 && srv.rawUrl.trim().startsWith("{")) {
                    ms = runCatching {
                        go.Seq.setContext(ctx.applicationContext)
                        libv2ray.Libv2ray.initCoreEnv(ctx.filesDir.absolutePath, "")
                        val cleanJson = org.json.JSONObject(srv.rawUrl.trim()).apply {
                            remove("remarks")
                        }.toString()
                        libv2ray.Libv2ray.measureOutboundDelay(cleanJson, "https://cloudflare.com").toInt()
                    }.getOrDefault(-1)
                }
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
        if (selected == null) { currentTab = 1; return }
        val prep = VpnService.prepare(ctx)
        if (prep != null) vpnLauncher.launch(prep) else launchVpnService()
    }

    fun importText(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            if (isLoading) return
            isLoading = true
            scope.launch(Dispatchers.IO) {
                runCatching { NexRayStore.fetchSubscription(ctx, trimmed) }.onSuccess { (info, items) ->
                    withContext(Dispatchers.Main) {
                        isLoading = false
                        val cleanUrl = trimmed.trimEnd('/')
                        subs = subs.filterNot { it.url.trimEnd('/') == cleanUrl } + info
                        NexRayStore.saveSubs(ctx, subs)
                        // Удаляем старые серверы этой подписки и возможные дубли
                        val withoutOldSub = servers.filterNot { it.isFromSub && it.subUrl.trimEnd('/') == cleanUrl }
                        val existingRawUrls = withoutOldSub.map { it.rawUrl.trim() }.toSet()
                        val uniqueNewItems = items.filterNot { it.rawUrl.trim() in existingRawUrls }
                        servers = withoutOldSub + uniqueNewItems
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
            val existingRawUrls = servers.map { it.rawUrl.trim() }.toSet()
            val uniqueAdded = added.filterNot { it.rawUrl.trim() in existingRawUrls }
            servers = servers + uniqueAdded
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
        if (autoUpdateSub && subs.isNotEmpty()) {
            subs.forEach { importText(it.url) }
        }
        if (autoConnect && !isConnected && selected != null && VpnService.prepare(ctx) == null) launchVpnService()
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

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0D14))) {
        when (currentTab) {
            0 -> {
                val activeSubTitle = subs.find { it.url == selected?.subUrl }?.title
                    ?: subs.firstOrNull()?.title
                    ?: ""
                HomeTabScreen(
                    accent = accent,
                    isConnected = isConnected,
                    isLoading = isLoading,
                    selected = selected,
                    subTitle = activeSubTitle,
                    elapsedSec = elapsedSec,
                    rxBytes = rxBytes,
                    txBytes = txBytes,
                    onTogglePower = { startOrStop() },
                    onOpenServers = { currentTab = 1 },
                    onShowAdd = { showAddDialog = true },
                    onPaste = { clipboard.getText()?.text?.let { importText(it) } }
                )
            }
            1 -> ServersTabScreen(
                accent = accent,
                subs = subs,
                servers = servers,
                selectedId = selected?.id,
                onSelect = { selected = it; NexRayStore.setSelectedId(ctx, it.id) },
                onDeleteServer = { srv ->
                    servers = servers.filterNot { it.id == srv.id }
                    if (selected?.id == srv.id) selected = servers.firstOrNull()
                    NexRayStore.saveServers(ctx, servers)
                },
                onRefreshSub = { sub -> importText(sub.url) },
                onDeleteSub = { sub ->
                    subs = subs.filterNot { it.url == sub.url }
                    NexRayStore.saveSubs(ctx, subs)
                    servers = servers.filterNot { it.isFromSub && it.subUrl == sub.url }
                    if (servers.none { it.id == selected?.id }) selected = servers.firstOrNull()
                    NexRayStore.saveServers(ctx, servers)
                },
                onPingAll = { pingAll() },
                onSortByPing = { servers = servers.sortedBy { if ((it.pingMs ?: -1) <= 0) 99999 else it.pingMs } },
                onShowAddDialog = { showAddDialog = true },
                onPasteClipboard = { clipboard.getText()?.text?.let { importText(it) } }
            )
            2 -> SettingsTabScreen(
                accent = accent,
                themeKey = themeKey,
                onThemeChange = { themeKey = it; NexRayStore.setStr(ctx, "theme_key", it) },
                bypassRu = bypassRu,
                onBypassRuChange = { bypassRu = it; NexRayStore.setBool(ctx, "bypass_ru", it) },
                bypassLan = bypassLan,
                onBypassLanChange = { bypassLan = it; NexRayStore.setBool(ctx, "bypass_lan", it) },
                autoUpdateSub = autoUpdateSub,
                onAutoUpdateChange = { autoUpdateSub = it; NexRayStore.setBool(ctx, "auto_update_sub", it) },
                autoConnect = autoConnect,
                onAutoConnectChange = { autoConnect = it; NexRayStore.setBool(ctx, "auto_connect", it) },
                dnsMode = dnsMode,
                onDnsModeChange = { dnsMode = it; NexRayStore.setStr(ctx, "dns_mode", it) },
                onClearAll = {
                    subs = emptyList(); NexRayStore.saveSubs(ctx, emptyList())
                    servers = emptyList(); selected = null; NexRayStore.saveServers(ctx, emptyList())
                }
            )
        }
        Surface(
            color = Color(0xFF141923),
            shape = RoundedCornerShape(28.dp),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val navItems = listOf(
                    Triple(0, "Главная", Icons.Default.Home),
                    Triple(1, "Серверы", Icons.Default.Dns),
                    Triple(2, "Настройки", Icons.Default.Settings)
                )
                navItems.forEach { (idx, label, icon) ->
                    val active = currentTab == idx
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (active) accent.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { currentTab = idx }
                            .padding(vertical = 10.dp)
                    ) {
                        Icon(icon, contentDescription = label, tint = if (active) accent else Color.Gray, modifier = Modifier.size(20.dp))
                        if (active) {
                            Spacer(Modifier.width(6.dp))
                            Text(label, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Добавить конфигурацию") },
            text = {
                OutlinedTextField(
                    value = dialogInput,
                    onValueChange = { dialogInput = it },
                    placeholder = { Text("https://... или vless://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = { importText(dialogInput); dialogInput = ""; showAddDialog = false }) { Text("Добавить") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Отмена") }
            }
        )
    }
}
@Composable
fun HomeTabScreen(
    accent: Color,
    isConnected: Boolean,
    isLoading: Boolean,
    selected: ServerItem?,
    subTitle: String,
    elapsedSec: Long,
    rxBytes: Long,
    txBytes: Long,
    onTogglePower: () -> Unit,
    onOpenServers: () -> Unit,
    onShowAdd: () -> Unit,
    onPaste: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("NexRay", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.width(6.dp))
            Text("v1.0.0", fontSize = 12.sp, color = Color.Gray)
            Spacer(Modifier.weight(1f))
            if (isLoading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = accent)
        }

        Spacer(Modifier.weight(1f))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(148.dp)
                .clip(CircleShape)
                .background(if (isConnected) Color(0xFF10B981).copy(alpha = 0.14f) else accent.copy(alpha = 0.14f))
                .border(4.dp, if (isConnected) Color(0xFF10B981) else accent, CircleShape)
                .clickable { onTogglePower() }
        ) {
            Icon(
                Icons.Default.PowerSettingsNew,
                contentDescription = "Power",
                tint = if (isConnected) Color(0xFF10B981) else accent,
                modifier = Modifier.size(56.dp)
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = if (isConnected) "Подключено" else "Нажмите для подключения",
            color = if (isConnected) Color(0xFF10B981) else Color.Gray,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp
        )

        if (isConnected) {
            Spacer(Modifier.height(6.dp))
            val timeStr = String.format(Locale.US, "%02d:%02d:%02d", elapsedSec / 3600, (elapsedSec % 3600) / 60, elapsedSec % 60)
            Text(
                text = "$timeStr  •  ↓ ${NexRayStore.formatBytes(rxBytes)}  ↑ ${NexRayStore.formatBytes(txBytes)}",
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(Modifier.weight(1f))

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141923)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().clickable { onOpenServers() }
        ) {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.16f))
                ) {
                    Icon(Icons.Default.Public, contentDescription = null, tint = accent)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selected?.name ?: "Сервер не выбран",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subTitle.ifEmpty { "Нажмите, чтобы выбрать сервер" },
                        color = Color.Gray,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray)
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onShowAdd,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF141923)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Добавить", color = Color.White, fontSize = 13.sp)
            }
            Button(
                onClick = onPaste,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF141923)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Default.ContentPaste, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Вставить", color = Color.White, fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(88.dp))
    }
}
