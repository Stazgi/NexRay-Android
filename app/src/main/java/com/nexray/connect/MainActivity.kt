package com.nexray.connect

import android.app.Activity
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.TrafficStats
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.ui.draw.shadow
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

data class AppPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val nav: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val stroke: Color,
    val accent: Color,
    val ringOuter: Color
)

val LocalAppColors = staticCompositionLocalOf {
    AppPalette(
        isDark = true,
        bg = Color(0xFF181A20),
        surface = Color(0xFF22252E),
        nav = Color(0xFF282C37),
        textPrimary = Color(0xFFF1F3F9),
        textSecondary = Color(0xFF9AA0B2),
        stroke = Color.White.copy(alpha = 0.08f),
        accent = Color(0xE6FFFFFF),
        ringOuter = Color(0xFF2A2E39)
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NexRayMainApp(
                onThemeUpdated = { isDark ->
                    val style = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
            )
        }
    }
}

@Composable
fun NexRayMainApp(onThemeUpdated: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableIntStateOf(0) }
    var themeMode by remember { mutableStateOf(NexRayStore.getThemeMode(ctx)) }
    val isDark = themeMode != "light"

    LaunchedEffect(isDark) {
        onThemeUpdated(isDark)
    }

    val palette = remember(isDark) {
        if (isDark) {
            AppPalette(
                isDark = true,
                bg = Color(0xFF181A20),
                surface = Color(0xFF22252E),
                nav = Color(0xFF282C37),
                textPrimary = Color(0xFFF1F3F9),
                textSecondary = Color(0xFF9AA0B2),
                stroke = Color.White.copy(alpha = 0.08f),
                accent = Color(0xE6FFFFFF),
                ringOuter = Color(0xFF2A2E39)
            )
        } else {
            AppPalette(
                isDark = false,
                bg = Color(0xFFEFF2F6),
                surface = Color(0xFFFFFFFF),
                nav = Color(0xFFFFFFFF),
                textPrimary = Color(0xFF1E2430),
                textSecondary = Color(0xFF7B8494),
                stroke = Color(0xFFE2E7F0),
                accent = Color(0xFF4B5563),
                ringOuter = Color(0xFFE3E7EE)
            )
        }
    }
    val accent = palette.accent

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

        CompositionLocalProvider(LocalAppColors provides palette) {
        MaterialTheme(
            colorScheme = if (isDark) {
                darkColorScheme(background = palette.bg, surface = palette.surface)
            } else {
                lightColorScheme(background = palette.bg, surface = palette.surface)
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.bg)
                    .statusBarsPadding()
            ) {
                when (currentTab) {
                    0 -> {
                        val activeSubTitle = subs.find { it.url == selected?.subUrl }?.title
                            ?: subs.firstOrNull()?.title
                            ?: ""
                        HomeTabScreen(
                            accent = accent,
                            isConnected = isConnected,
                            isLoading = isLoading,
                            servers = servers,
                            selected = selected,
                            subTitle = activeSubTitle,
                            elapsedSec = elapsedSec,
                            rxBytes = rxBytes,
                            txBytes = txBytes,
                            onSelectServer = { srv ->
                                selected = srv
                                NexRayStore.setSelectedId(ctx, srv.id)
                                if (isConnected) launchVpnService()
                            },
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
                        themeMode = themeMode,
                        onThemeModeChange = { themeMode = it; NexRayStore.setThemeMode(ctx, it) },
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
                    color = palette.nav,
                    shape = RoundedCornerShape(26.dp),
                    shadowElevation = if (isDark) 8.dp else 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                        .border(1.dp, palette.stroke, RoundedCornerShape(26.dp))
                        .fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (active) accent.copy(alpha = if (isDark) 0.18f else 0.10f) else Color.Transparent)
                                    .clickable { currentTab = idx }
                                    .padding(vertical = 10.dp)
                            ) {
                                Icon(icon, contentDescription = label, tint = if (active) accent else palette.textSecondary, modifier = Modifier.size(19.dp))
                                if (active) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(label, color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                if (showAddDialog) {
                    AlertDialog(
                        containerColor = palette.surface,
                        onDismissRequest = { showAddDialog = false },
                        title = { Text("Добавить конфигурацию", color = palette.textPrimary, fontWeight = FontWeight.SemiBold) },
                        text = {
                            OutlinedTextField(
                                value = dialogInput,
                                onValueChange = { dialogInput = it },
                                placeholder = { Text("https://... или vless://...", color = palette.textSecondary) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { importText(dialogInput); dialogInput = ""; showAddDialog = false }) {
                                Text("Добавить", color = accent, fontWeight = FontWeight.SemiBold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAddDialog = false }) { Text("Отмена", color = palette.textSecondary) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun HomeTabScreen(
    accent: Color,
    isConnected: Boolean,
    isLoading: Boolean,
    servers: List<ServerItem>,
    selected: ServerItem?,
    subTitle: String,
    elapsedSec: Long,
    rxBytes: Long,
    txBytes: Long,
    onSelectServer: (ServerItem) -> Unit,
    onTogglePower: () -> Unit,
    onOpenServers: () -> Unit,
    onShowAdd: () -> Unit,
    onPaste: () -> Unit
) {
    val palette = LocalAppColors.current
    val activeColor = if (isConnected) Color(0xFF10B981) else accent
    var serverPickerExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.12f))
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text("NexRay", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, letterSpacing = 0.3.sp)
            Spacer(Modifier.width(8.dp))
            Text("v1.0.0", fontSize = 12.sp, color = palette.textSecondary, fontWeight = FontWeight.Normal)
            Spacer(Modifier.weight(1f))
            if (isLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
        }

        Spacer(Modifier.weight(1f))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(176.dp)
                .clip(CircleShape)
                .background(
                    if (isConnected) Color(0xFF10B981).copy(alpha = 0.14f)
                    else palette.ringOuter
                )
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(144.dp)
                    .shadow(if (palette.isDark) 0.dp else 6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(
                        width = if (isConnected) 2.5.dp else 1.dp,
                        color = if (isConnected) activeColor else palette.stroke,
                        shape = CircleShape
                    )
                    .clickable { onTogglePower() }
            ) {
                Icon(
                    Icons.Default.PowerSettingsNew,
                    contentDescription = "Power",
                    tint = activeColor,
                    modifier = Modifier.size(46.dp)
                )
            }
        }
                Spacer(Modifier.height(16.dp))
        Text(
            text = if (isConnected) "Подключено" else "Нажмите для подключения",
            color = if (isConnected) Color(0xFF10B981) else palette.textSecondary,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp
        )

        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isConnected) {
                val timeStr = String.format(Locale.US, "%02d:%02d:%02d", elapsedSec / 3600, (elapsedSec % 3600) / 60, elapsedSec % 60)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = palette.surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
                        ) {
                            Text("Время Сесии", fontSize = 10.sp, color = palette.textSecondary, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(3.dp))
                            Text(timeStr, fontSize = 14.sp, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Surface(
                        color = palette.surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
                        ) {
                            Text("Трафик↓ / ↑", fontSize = 10.sp, color = palette.textSecondary, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "${NexRayStore.formatBytes(rxBytes)} / ${NexRayStore.formatBytes(txBytes)}",
                                fontSize = 13.sp,
                                color = activeColor,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))
                Card(
            colors = CardDefaults.cardColors(containerColor = palette.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (servers.isEmpty()) onOpenServers()
                            else serverPickerExpanded = !serverPickerExpanded
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.10f))
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selected?.name ?: "Сервер не выбран",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = subTitle.ifEmpty { "Нажмите, чтобы выбрать сервер" },
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    selected?.pingMs?.let { ms ->
                        if (ms > 0) {
                            Surface(
                                color = Color(0xFF10B981).copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Text(
                                    text = "$ms ms",
                                    color = Color(0xFF10B981),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Icon(
                        imageVector = if (serverPickerExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                if (serverPickerExpanded && servers.isNotEmpty()) {
                    HorizontalDivider(color = palette.stroke)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        servers.take(6).forEach { srv ->
                            val isSel = srv.id == selected?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) accent.copy(alpha = if (palette.isDark) 0.16f else 0.08f) else Color.Transparent)
                                    .clickable {
                                        onSelectServer(srv)
                                        serverPickerExpanded = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = srv.name,
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                srv.pingMs?.let { ms ->
                                    if (ms > 0) {
                                        Text(
                                            text = "$ms ms",
                                            color = if (ms < 150) Color(0xFF10B981) else Color(0xFFF59E0B),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        )
                                    }
                                }
                                if (isSel) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        if (servers.size > 6) {
                            TextButton(
                                onClick = {
                                    serverPickerExpanded = false
                                    onOpenServers()
                                },
                                modifier = Modifier.fillMaxWidth().height(34.dp)
                            ) {
                                Text("Все серверы (${servers.size}) →", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
         }
                 Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onShowAdd,
                colors = ButtonDefaults.buttonColors(containerColor = palette.surface),
                shape = RoundedCornerShape(16.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Добавить", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Button(
                onClick = onPaste,
                colors = ButtonDefaults.buttonColors(containerColor = palette.surface),
                shape = RoundedCornerShape(16.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
            ) {
                Icon(Icons.Default.ContentPaste, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Вставить", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }

        Spacer(Modifier.height(126.dp))
    }
}
