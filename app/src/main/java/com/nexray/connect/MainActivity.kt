package com.nexray.connect

import android.Manifest
import android.content.pm.PackageManager
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.net.TrafficStats
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var incomingUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incomingUri = intent?.data
        setContent {
            NexRayMainApp(
                deepLinkUri = incomingUri,
                onDeepLinkHandled = { incomingUri = null },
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingUri = intent.data
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexRayMainApp(
    deepLinkUri: Uri? = null,
    onDeepLinkHandled: () -> Unit = {},
    onThemeUpdated: (Boolean) -> Unit = {}
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val hapticFeedback = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val performHapticFeedback = {
        if (NexRayStore.getBool(ctx, "vibration_enabled", true)) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    var currentTab by remember { mutableIntStateOf(0) }
    var themeMode by remember { mutableStateOf(NexRayStore.getThemeMode(ctx)) }
    val isSystemDark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val isDark = when (themeMode) {
        "light" -> false
        "system" -> isSystemDark
        else -> true
    }

    LaunchedEffect(isDark) {
        onThemeUpdated(isDark)
    }

    var amoledBlack by remember { mutableStateOf(NexRayStore.getBool(ctx, "amoled_black", false)) }
    var homeStyle by remember { mutableStateOf(NexRayStore.getStr(ctx, "home_style", "classic")) }
    val palette = remember(isDark, amoledBlack) {
        if (isDark) AppThemeConfig.darkPalette(amoledBlack) else AppThemeConfig.lightPalette()
    }
    val accent = palette.accent

    var settingsVersion by remember { mutableIntStateOf(0) }
    var servers by remember { mutableStateOf(NexRayStore.loadServers(ctx)) }
    var selected by remember {
        val savedId = NexRayStore.getSelectedId(ctx)
        mutableStateOf(servers.find { it.id == savedId } ?: servers.firstOrNull())
    }
    var subs by remember { mutableStateOf(NexRayStore.loadSubs(ctx)) }
    var isConnected by remember { mutableStateOf(NexRayVpnService.isRunning) }
    var isLoading by remember { mutableStateOf(false) }
    var pendingSubscriptionImports by remember { mutableStateOf(emptyList<String>()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var settingsSubTarget by remember { mutableStateOf<SubInfo?>(null) }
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
                val ms = NexRayStore.measurePing(ctx, srv.rawUrl, srv.subUrl)
                withContext(Dispatchers.Main) {
                    servers = servers.map { if (it.id == srv.id) it.copy(pingMs = ms) else it }
                }
            }
        }
    }

    fun launchVpnService(server: ServerItem? = selected) {
        val srv = server ?: return
        val intent = Intent(ctx, NexRayVpnService::class.java).apply {
            action = NexRayVpnService.ACTION_START
            putExtra("vless_url", srv.rawUrl)
            putExtra("server_name", srv.name)
            putExtra("sub_url", srv.subUrl)
            putExtra("bypass_ru", bypassRu)
            putExtra("bypass_lan", bypassLan)
            putExtra("dns_mode", dnsMode)
        }
        ctx.startForegroundService(intent)
    }

    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) launchVpnService()
    }

    fun proceedWithVpn() {
        val prep = VpnService.prepare(ctx)
        if (prep != null) vpnLauncher.launch(prep) else launchVpnService()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        proceedWithVpn()
    }

    fun startOrStop() {
        if (NexRayStore.getBool(ctx, "vibration_enabled", true)) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (isConnected) {
            ctx.startService(Intent(ctx, NexRayVpnService::class.java).apply { action = NexRayVpnService.ACTION_STOP })
            isConnected = false
            return
        }
        if (selected == null) { currentTab = 1; return }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            proceedWithVpn()
        }
    }

    fun importText(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            if (isLoading) {
                if (trimmed !in pendingSubscriptionImports) {
                    pendingSubscriptionImports = pendingSubscriptionImports + trimmed
                }
                return
            }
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
                withContext(Dispatchers.Main) {
                    val nextUrl = pendingSubscriptionImports.firstOrNull()
                    if (nextUrl != null) {
                        pendingSubscriptionImports = pendingSubscriptionImports.drop(1)
                        importText(nextUrl)
                    }
                }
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

    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { content ->
                if (content.isNotBlank()) {
                    importText(content)
                    showAddDialog = false
                }
            }
        }
    }

    fun startQrScan(fillDialogOnly: Boolean = false) {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        val scanner = GmsBarcodeScanning.getClient(ctx, options)
        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val value = barcode.rawValue?.trim().orEmpty()
                if (value.isNotEmpty()) {
                    if (fillDialogOnly) {
                        dialogInput = value
                    } else {
                        importText(value)
                        showAddDialog = false
                    }
                }
            }
    }

    LaunchedEffect(Unit) {
        if (servers.isNotEmpty()) pingAll()
        if (subs.isNotEmpty()) {
            val now = System.currentTimeMillis()
            subs.forEach { sub ->
                val prefix = "sub_${sub.url.hashCode()}_"
                val useCustomInterval = NexRayStore.getBool(ctx, "${prefix}custom_interval_enabled", false)
                if (useCustomInterval) {
                    val intervalMin = NexRayStore.getStr(ctx, "${prefix}custom_interval_min", "60").toLongOrNull() ?: 60L
                    val elapsedMin = (now - sub.updatedAtMillis) / 60_000L
                    if (sub.updatedAtMillis <= 0L || elapsedMin >= intervalMin) {
                        importText(sub.url)
                    }
                } else if (autoUpdateSub) {
                    importText(sub.url)
                }
            }
        }
        if (autoConnect && !isConnected && selected != null && VpnService.prepare(ctx) == null) launchVpnService()
    }

    DisposableEffect(ctx) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != NexRayVpnService.ACTION_STATE_CHANGED) return
                val newConnectionState = intent.getBooleanExtra(NexRayVpnService.EXTRA_IS_RUNNING, false)
                isConnected = newConnectionState
                intent.getStringExtra(NexRayVpnService.EXTRA_ERROR)?.let { error ->
                    if (error.isNotBlank()) {
                        android.widget.Toast.makeText(ctx, error, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            ctx,
            receiver,
            IntentFilter(NexRayVpnService.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isConnected = NexRayVpnService.isRunning
        onDispose { ctx.unregisterReceiver(receiver) }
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
        LaunchedEffect(deepLinkUri) {
            val uri = deepLinkUri ?: return@LaunchedEffect
            val full = uri.toString().trim()
            when {
                uri.scheme.equals("vless", ignoreCase = true) ||
                uri.scheme.equals("hysteria2", ignoreCase = true) ||
                uri.scheme.equals("trojan", ignoreCase = true) ||
                uri.scheme.equals("vmess", ignoreCase = true) -> {
                    importText(full)
                    currentTab = 0
                }
                uri.scheme.equals("nexray", ignoreCase = true) -> {
                    val host = uri.host?.lowercase().orEmpty()

                    when (host) {
                        "connect", "open" -> {
                            currentTab = 0
                            if (!isConnected) startOrStop()
                        }
                        "disconnect", "close" -> {
                            if (isConnected) startOrStop()
                        }
                        "toggle" -> {
                            startOrStop()
                        }
                        "add" -> {
                            val targetUrl = full.substringAfter("nexray://add/", "")
                            if (targetUrl.isNotEmpty()) importText(targetUrl)
                        }
                        "import" -> {
                            val b64 = uri.encodedPath.orEmpty().removePrefix("/").ifEmpty {
                                full.substringAfter("nexray://import/", "")
                            }
                            val decoded = runCatching {
                                String(android.util.Base64.decode(b64, android.util.Base64.URL_SAFE or android.util.Base64.DEFAULT), Charsets.UTF_8)
                            }.getOrDefault(b64)
                            if (decoded.isNotBlank()) importText(decoded)
                        }
                        "routing" -> {
                            val routingPath = uri.encodedPath.orEmpty().removePrefix("/")
                            val subAction = routingPath.substringBefore("/")
                            val b64 = routingPath.substringAfter("/", "")
                            if (subAction in listOf("add", "onadd") && b64.isNotEmpty()) {
                                val decoded = runCatching {
                                    String(android.util.Base64.decode(b64, android.util.Base64.URL_SAFE or android.util.Base64.DEFAULT), Charsets.UTF_8)
                                }.getOrDefault("")
                                val newRules = decoded.lines().mapNotNull { line ->
                                    val parts = line.split("|", limit = 2)
                                    if (parts.size == 2 && parts[0].isNotBlank()) parts[0].trim() to parts[1].trim()
                                    else if (line.isNotBlank()) line.trim() to "direct"
                                    else null
                                }
                                if (newRules.isNotEmpty()) {
                                    val merged = NexRayStore.getCustomRules(ctx) + newRules
                                    NexRayStore.saveCustomRules(ctx, merged)
                                }
                            }
                        }
                    }
                }
            }
            onDeepLinkHandled()
        }

        MaterialTheme(
            colorScheme = when {
                Build.VERSION.SDK_INT >= 31 && NexRayStore.getBool(ctx, "material_you", false) && isDark ->
                    dynamicDarkColorScheme(ctx)
                Build.VERSION.SDK_INT >= 31 && NexRayStore.getBool(ctx, "material_you", false) ->
                    dynamicLightColorScheme(ctx)
                isDark -> darkColorScheme(background = palette.bg, surface = palette.surface)
                else -> lightColorScheme(background = palette.bg, surface = palette.surface)
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.bg)
                    .background(AppThemeConfig.screenBackgroundBrush(palette))
                    .statusBarsPadding()
            ) {
                when (currentTab) {
                    0 -> if (homeStyle == "cosmic") {
                        val activeSubCosmic = subs.firstOrNull { it.url == selected?.subUrl } ?: subs.firstOrNull()
                        val cosmicServers = if (activeSubCosmic != null) servers.filter { it.subUrl == activeSubCosmic.url } else servers
                        CosmicHomeScreen(
                            isConnected = isConnected,
                            servers = cosmicServers.ifEmpty { servers },
                            selected = selected,
                            activeSub = activeSubCosmic,
                            elapsedSec = elapsedSec,
                            onToggleConnection = {
                                performHapticFeedback()
                                startOrStop()
                            },
                            onSelectServer = { srv ->
                                selected = srv
                                NexRayStore.setSelectedId(ctx, srv.id)
                                if (isConnected) launchVpnService(srv)
                            },
                            onPingAll = { pingAll() },
                            onImportClick = { showAddDialog = true },
                            onOpenServersList = { currentTab = 1 }
                        )
                    } else {
                        HomeTabScreen(
                            accent = accent,
                            settingsVersion = settingsVersion,
                            isConnected = isConnected,
                            isLoading = isLoading,
                            subs = subs,
                            servers = servers,
                            selected = selected,
                            elapsedSec = elapsedSec,
                            rxBytes = rxBytes,
                            txBytes = txBytes,
                            onSelectServer = { srv ->
                                selected = srv
                                NexRayStore.setSelectedId(ctx, srv.id)
                                if (isConnected) launchVpnService(srv)
                            },
                            onRefreshSub = { sub -> importText(sub.url) },
                            onDeleteSub = { sub ->
                                subs = subs.filterNot { it.url == sub.url }
                                NexRayStore.saveSubs(ctx, subs)
                                servers = servers.filterNot { it.subUrl == sub.url }
                                if (servers.none { it.id == selected?.id }) selected = servers.firstOrNull()
                                NexRayStore.saveServers(ctx, servers)
                            },
                            onOpenSettings = {
                                val target = subs.find { it.url == selected?.subUrl } ?: subs.firstOrNull()
                                if (target != null) settingsSubTarget = target else currentTab = 2
                            },
                            onPingAll = { pingAll() },
                            onTogglePower = {
                                performHapticFeedback()
                                startOrStop()
                            },
                            onShowAdd = { showAddDialog = true },
                            onPaste = { clipboard.getText()?.text?.let { importText(it) } },
                            onScanQr = { startQrScan(fillDialogOnly = false) }
                        )
                    }
                    1 -> ServersTabScreen(
                        accent = accent,
                        subs = subs,
                        servers = servers,
                        selectedId = selected?.id,
                        onSelect = {
                            selected = it
                            NexRayStore.setSelectedId(ctx, it.id)
                            if (isConnected) launchVpnService(it)
                        },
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
                        onOpenSubSettings = { sub -> settingsSubTarget = sub },
                        onPingAll = { pingAll() },
                        onSortByPing = { servers = servers.sortedBy { if ((it.pingMs ?: -1) <= 0) 99999 else it.pingMs } },
                        onShowAddDialog = { showAddDialog = true },
                        onPasteClipboard = { clipboard.getText()?.text?.let { importText(it) } },
                        onScanQr = { startQrScan(fillDialogOnly = false) }
                    )
                    2 -> SettingsTabScreen(
                        accent = accent,
                        themeMode = themeMode,
                        onThemeModeChange = { themeMode = it; NexRayStore.setThemeMode(ctx, it) },
                        amoledBlack = amoledBlack,
                        onAmoledBlackChange = { amoledBlack = it; NexRayStore.setBool(ctx, "amoled_black", it) },
                        homeStyle = homeStyle,
                        onHomeStyleChange = { homeStyle = it; NexRayStore.setStr(ctx, "home_style", it) },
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
                            if (isConnected) {
                                ctx.startService(Intent(ctx, NexRayVpnService::class.java).apply {
                                    action = NexRayVpnService.ACTION_STOP
                                })
                            }
                            subs = emptyList(); NexRayStore.saveSubs(ctx, emptyList())
                            servers = emptyList(); selected = null; NexRayStore.saveServers(ctx, emptyList())
                        }
                    )
                }

                Surface(
                    color = palette.nav,
                    shape = RoundedCornerShape(AppThemeConfig.NavBarRadius),
                    shadowElevation = if (isDark) 8.dp else 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                        .border(AppThemeConfig.BorderWidth, palette.stroke, RoundedCornerShape(AppThemeConfig.NavBarRadius))
                        .fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (active) accent.copy(alpha = 0.16f) else Color.Transparent)
                                    .clickable {
                                        if (NexRayStore.getBool(ctx, "vibration_enabled", true)) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        currentTab = idx
                                    }
                                    .padding(vertical = 6.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Icon(icon, contentDescription = label, tint = if (active) accent else palette.textSecondary, modifier = Modifier.size(18.dp))
                                    Text(
                                        label,
                                        color = if (active) accent else palette.textSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showAddDialog) {
                val sheetBg = if (palette.isDark) Color(0xFF141416) else Color(0xFFFFFFFF)
                val tileBg = if (palette.isDark) Color(0xFF1E1E22) else Color(0xFFF3F4F6)
                ModalBottomSheet(
                    onDismissRequest = { showAddDialog = false },
                    containerColor = sheetBg,
                    scrimColor = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Добавить конфигурацию",
                                color = palette.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { showAddDialog = false },
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(tileBg)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }

                        OutlinedTextField(
                            value = dialogInput,
                            onValueChange = { dialogInput = it },
                            placeholder = { Text("Ссылка подписки или vless://...", color = palette.textSecondary, fontSize = 14.sp) },
                            singleLine = true,
                            trailingIcon = {
                                if (dialogInput.isNotEmpty()) {
                                    IconButton(onClick = { dialogInput = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Очистить", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = tileBg,
                                unfocusedContainerColor = tileBg,
                                focusedBorderColor = accent,
                                unfocusedBorderColor = palette.stroke,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                onClick = { clipboard.getText()?.text?.let { dialogInput = it } },
                                color = tileBg,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                    Text("Вставить", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }

                            Surface(
                                onClick = { filePickerLauncher.launch("*/*") },
                                color = tileBg,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                    Text("Из файла", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }

                            Surface(
                                onClick = { startQrScan(fillDialogOnly = false) },
                                color = tileBg,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                    Text("QR-код", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (dialogInput.isNotBlank()) {
                                    importText(dialogInput)
                                    dialogInput = ""
                                    showAddDialog = false
                                }
                            },
                            enabled = dialogInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = Color.White,
                                disabledContainerColor = tileBg,
                                disabledContentColor = palette.textSecondary
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text("Добавить", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            settingsSubTarget?.let { targetSub ->
                SubscriptionSettingsSheet(
                    sub = targetSub,
                    accent = accent,
                    onDismiss = { settingsSubTarget = null },
                    onSave = { updatedSub ->
                        subs = subs.map { if (it.url == updatedSub.url) updatedSub else it }
                        NexRayStore.saveSubs(ctx, subs)
                        settingsVersion++
                        settingsSubTarget = null
                    }
                )
            }
        }
    }
}

@Composable
fun HomeTabScreen(
    accent: Color,
    settingsVersion: Int,
    isConnected: Boolean,
    isLoading: Boolean,
    subs: List<SubInfo>,
    servers: List<ServerItem>,
    selected: ServerItem?,
    elapsedSec: Long,
    rxBytes: Long,
    txBytes: Long,
    onSelectServer: (ServerItem) -> Unit,
    onRefreshSub: (SubInfo) -> Unit,
    onDeleteSub: (SubInfo) -> Unit,
    onOpenSettings: () -> Unit,
    onPingAll: () -> Unit,
    onTogglePower: () -> Unit,
    onShowAdd: () -> Unit,
    onPaste: () -> Unit,
    onScanQr: () -> Unit
) {
    val ctx = LocalContext.current
    val palette = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val showMemory = remember { NexRayStore.getBool(ctx, "memory_monitoring", false) }
    var appMemoryBytes by remember { mutableStateOf(0L) }
    var providerExpanded by remember { mutableStateOf(true) }
    var showProviderMenu by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(NexRayStore.getBool(ctx, "home_servers_grid", true)) }

    var transitionLabel by remember { mutableStateOf<String?>(null) }
    var transitionJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun triggerTransition(label: String, durationMs: Long) {
        transitionJob?.cancel()
        transitionLabel = label
        transitionJob = scope.launch {
            delay(durationMs)
            if (transitionLabel == label) {
                transitionLabel = null
            }
        }
    }

    val visibleSubs = remember(subs, settingsVersion) {
        subs.filter { NexRayStore.getBool(ctx, "sub_${it.url.hashCode()}_show_on_home", true) }
    }

    val activeSub = remember(visibleSubs, selected) {
        visibleSubs.find { it.url == selected?.subUrl } ?: visibleSubs.firstOrNull()
    }

    val alwaysExpanded = remember(activeSub, settingsVersion) {
        if (activeSub != null) {
            NexRayStore.getBool(ctx, "sub_${activeSub.url.hashCode()}_always_expanded", false)
        } else {
            false
        }
    }

    LaunchedEffect(alwaysExpanded) {
        if (alwaysExpanded) {
            providerExpanded = true
        }
    }

    val connectionStyle = remember(activeSub, settingsVersion) {
        if (activeSub != null) {
            NexRayStore.getStr(ctx, "sub_${activeSub.url.hashCode()}_connection_style", "Классический")
        } else {
            "Классический"
        }
    }

    val displayedServers = remember(servers, activeSub, settingsVersion) {
        val baseList = if (activeSub != null) {
            val subServers = servers.filter { it.isFromSub && it.subUrl == activeSub.url }
            subServers.ifEmpty { servers.filterNot { it.isFromSub } }
        } else {
            servers.filterNot { it.isFromSub }
        }
        val sortMode = if (activeSub != null) {
            NexRayStore.getStr(ctx, "sub_${activeSub.url.hashCode()}_server_sort", "По умолчанию")
        } else {
            "По умолчанию"
        }
        when (sortMode) {
            "По пингу" -> baseList.sortedBy { it.pingMs?.takeIf { ms -> ms > 0 } ?: Int.MAX_VALUE }
            "По имени" -> baseList.sortedBy { serverDisplayName(it.name).lowercase() }
            else -> baseList
        }
    }

    val showActiveVisuals = isConnected || transitionLabel == "Подключение..."
    val showArc = transitionLabel != null || isLoading

    val outerRingColor by animateColorAsState(
        targetValue = if (showActiveVisuals) {
            Color(0xFF3B82F6).copy(alpha = 0.14f)
        } else {
            palette.ringOuter.copy(alpha = 0.6f)
        },
        animationSpec = tween(durationMillis = 250),
        label = "outerRingColor"
    )

    val outerBorderColor by animateColorAsState(
        targetValue = if (showActiveVisuals) {
            Color(0xFF3B82F6).copy(alpha = 0.45f)
        } else {
            palette.stroke.copy(alpha = 0.6f)
        },
        animationSpec = tween(durationMillis = 250),
        label = "outerBorderColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "vpnArcTransition")
    val arcRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "arcRotation"
    )

    LaunchedEffect(showMemory) {
        while (showMemory) {
            val runtime = Runtime.getRuntime()
            appMemoryBytes = runtime.totalMemory() - runtime.freeMemory()
            delay(10_000)
        }
    }

    val isCompact = connectionStyle == "Компактный"

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 15.dp),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = if (isCompact) {
                    240.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                } else {
                    140.dp
                }
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("NexRay", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text("v1.0.0", fontSize = 12.sp, color = palette.textSecondary)
                    Spacer(Modifier.weight(1f))
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                    }
                }
            }

            if (showMemory) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Память приложения • ${NexRayStore.formatBytes(appMemoryBytes)}",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            if (!isCompact) {
                item {
                    AnimatedVisibility(
                        visible = showActiveVisuals,
                        enter = expandVertically(animationSpec = tween(250)) + fadeIn(animationSpec = tween(250)),
                        exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(200))
                    ) {
                        val timeStr = if (elapsedSec >= 3600L) {
                            String.format(Locale.US, "%02d:%02d:%02d", elapsedSec / 3600, (elapsedSec % 3600) / 60, elapsedSec % 60)
                        } else {
                            String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(22.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = null, tint = Color(0xFF3B82F6), modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(NexRayStore.formatBytes(txBytes), color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(timeStr, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = Color(0xFF3B82F6), modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(NexRayStore.formatBytes(rxBytes), color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(148.dp)
                                .clip(CircleShape)
                                .background(outerRingColor)
                                .border(
                                    width = 1.dp,
                                    color = outerBorderColor,
                                    shape = CircleShape
                                )
                                .clickable {
                                    if (isConnected) {
                                        triggerTransition("Отключение...", 400L)
                                    } else if (selected != null) {
                                        triggerTransition("Подключение...", 550L)
                                    }
                                    onTogglePower()
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(114.dp)
                                    .clip(CircleShape)
                                    .background(palette.surface)
                                    .then(
                                        if (!showArc && isConnected) {
                                            Modifier.border(
                                                width = 1.5.dp,
                                                color = Color(0xFF3B82F6).copy(alpha = 0.55f),
                                                shape = CircleShape
                                            )
                                        } else if (!showArc) {
                                            Modifier.border(
                                                width = 1.dp,
                                                color = palette.stroke,
                                                shape = CircleShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                if (showArc) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val strokeWidth = 3.dp.toPx()
                                        drawArc(
                                            color = Color(0xFF3B82F6),
                                            startAngle = arcRotation,
                                            sweepAngle = 110f,
                                            useCenter = false,
                                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                        )
                                    }
                                }

                                AnimatedContent(
                                    targetState = showActiveVisuals,
                                    transitionSpec = {
                                        (scaleIn(
                                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 400f),
                                            initialScale = 0.75f
                                        ) + fadeIn()) togetherWith (scaleOut(targetScale = 0.75f) + fadeOut())
                                    },
                                    label = "powerIconTransition"
                                ) { active ->
                                    Icon(
                                        imageVector = if (active) Icons.Outlined.Shield else Icons.Default.PowerSettingsNew,
                                        contentDescription = if (active) "Подключено" else "Power",
                                        tint = if (active) Color(0xFF3B82F6) else palette.textSecondary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        val statusKey = when {
                            transitionLabel != null -> "transition"
                            isConnected -> "connected"
                            else -> "disconnected"
                        }

                        AnimatedContent(
                            targetState = statusKey,
                            transitionSpec = {
                                (slideInVertically { it / 2 } + fadeIn(tween(200))) togetherWith
                                    (slideOutVertically { -it / 2 } + fadeOut(tween(150)))
                            },
                            label = "statusLabelTransition"
                        ) { state ->
                            when (state) {
                                "transition" -> {
                                    Text(
                                        text = transitionLabel.orEmpty(),
                                        color = palette.textSecondary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                "connected" -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        if (selected != null) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                ServerFlagIcon(selected.name)
                                                Spacer(Modifier.width(7.dp))
                                                Text(
                                                    text = serverDisplayName(selected.name),
                                                    color = palette.textPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 15.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    Text(
                                        text = "Нажмите для подключения",
                                        color = palette.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                if (displayedServers.isEmpty() && activeSub == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = palette.textSecondary.copy(alpha = 0.5f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text("Нет серверов", color = palette.textSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("Вставьте ссылку на подписку или конфигурацию сервера", color = palette.textSecondary, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onShowAdd,
                                colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f)),
                                shape = RoundedCornerShape(16.dp),
                                elevation = ButtonDefaults.buttonElevation(0.dp),
                                modifier = Modifier.weight(1.3f).height(48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Добавить", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = onPaste,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.surface),
                                shape = RoundedCornerShape(16.dp),
                                elevation = ButtonDefaults.buttonElevation(0.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(48.dp).border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Вставить", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                            }
                            Surface(
                                onClick = onScanQr,
                                color = palette.surface,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.size(48.dp).border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = "QR-код", tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "ТЕКУЩИЙ ПРОВАЙДЕР",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        )

                        Card(
                            colors = CardDefaults.cardColors(containerColor = palette.surface),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !alwaysExpanded) { providerExpanded = !providerExpanded },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (!alwaysExpanded) {
                                        Icon(
                                            imageVector = if (providerExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = activeSub?.title?.ifEmpty { "Подписка" } ?: "Мои серверы",
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box {
                                        val pillBg = if (palette.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(pillBg)
                                                .border(0.8.dp, palette.stroke, CircleShape)
                                                .padding(horizontal = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (activeSub != null) {
                                                IconButton(onClick = { onRefreshSub(activeSub) }, modifier = Modifier.size(30.dp)) {
                                                    Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = palette.textSecondary, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    isGridView = !isGridView
                                                    NexRayStore.setBool(ctx, "home_servers_grid", isGridView)
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isGridView) Icons.Default.ViewAgenda else Icons.Default.GridView,
                                                    contentDescription = "Вид списка",
                                                    tint = palette.textSecondary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                            IconButton(onClick = onPingAll, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Default.Speed, contentDescription = "Пинг", tint = palette.textSecondary, modifier = Modifier.size(15.dp))
                                            }
                                            IconButton(onClick = { showProviderMenu = true }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Default.MoreHoriz, contentDescription = "Меню", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = showProviderMenu,
                                            onDismissRequest = { showProviderMenu = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Настройки", color = palette.textPrimary, fontSize = 14.sp) },
                                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showProviderMenu = false
                                                    onOpenSettings()
                                                }
                                            )
                                            if (activeSub != null) {
                                                DropdownMenuItem(
                                                    text = { Text("Поделиться", color = palette.textPrimary, fontSize = 14.sp) },
                                                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                                                    onClick = {
                                                        showProviderMenu = false
                                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(Intent.EXTRA_TEXT, activeSub.url)
                                                        }
                                                        ctx.startActivity(Intent.createChooser(sendIntent, "Поделиться подпиской"))
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Удалить", color = Color(0xFFEF5350), fontSize = 14.sp) },
                                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color(0xFFEF5350), modifier = Modifier.size(18.dp)) },
                                                    onClick = {
                                                        showProviderMenu = false
                                                        onDeleteSub(activeSub)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                if (providerExpanded || alwaysExpanded) {
                                    if (activeSub != null && activeSub.totalBytes > 0L) {
                                        val progress = (activeSub.usedBytes.toFloat() / activeSub.totalBytes.toFloat()).coerceIn(0f, 1f)
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            val daysLeft = if (activeSub.expireSec > 0L) {
                                                val diff = (activeSub.expireSec - System.currentTimeMillis() / 1000L) / 86400L
                                                if (diff > 0) "Осталось $diff дн." else "Срок истёк"
                                            } else "Безлимит"
                                            Text(daysLeft, color = palette.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                            Text(
                                                "${NexRayStore.formatBytes(activeSub.usedBytes)} / ${NexRayStore.formatBytes(activeSub.totalBytes)}",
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

                                    if (activeSub != null && activeSub.announce.isNotEmpty()) {
                                        Text(activeSub.announce, color = palette.textSecondary, fontSize = 12.sp)
                                    }

                                    if (activeSub != null && (activeSub.webPageUrl.isNotEmpty() || activeSub.supportUrl.isNotEmpty())) {
                                        val rowGlass = if (palette.isDark) Color.White.copy(alpha = 0.045f) else Color.Black.copy(alpha = 0.035f)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (activeSub.webPageUrl.isNotEmpty()) {
                                                Surface(
                                                    onClick = {
                                                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeSub.webPageUrl))) }
                                                    },
                                                    color = rowGlass,
                                                    shape = CircleShape,
                                                    border = BorderStroke(0.8.dp, palette.stroke)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Канал / Бот", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                                    }
                                                }
                                            }
                                            if (activeSub.supportUrl.isNotEmpty()) {
                                                Surface(
                                                    onClick = {
                                                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeSub.supportUrl))) }
                                                    },
                                                    color = rowGlass,
                                                    shape = CircleShape,
                                                    border = BorderStroke(0.8.dp, palette.stroke)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Поддержка", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val updatedAt = activeSub?.updatedAtMillis ?: 0L
                                        Text(
                                            text = if (updatedAt > 0L) {
                                                SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(updatedAt))
                                            } else "—",
                                            color = palette.textSecondary,
                                            fontSize = 11.sp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = displayedServers.size.toString(),
                                            color = palette.textSecondary,
                                            fontSize = 11.sp
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(Icons.Default.Dns, contentDescription = "Количество серверов", tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                                    }

                                    if (isGridView) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            displayedServers.chunked(2).forEach { rowServers ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    rowServers.forEach { srv ->
                                                        val isSel = srv.id == selected?.id
                                                        Column(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clip(RoundedCornerShape(13.dp))
                                                                .background(
                                                                    if (isSel) accent.copy(alpha = if (palette.isDark) 0.16f else 0.08f)
                                                                    else palette.bg.copy(alpha = 0.6f)
                                                                )
                                                                .border(
                                                                    width = 1.dp,
                                                                    color = if (isSel) accent.copy(alpha = 0.6f) else palette.stroke,
                                                                    shape = RoundedCornerShape(13.dp)
                                                                )
                                                                .clickable {
                                                                    if (isConnected && srv.id != selected?.id) {
                                                                        triggerTransition("Подключение...", 550L)
                                                                    }
                                                                    onSelectServer(srv)
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                ServerFlagIcon(srv.name)
                                                                Spacer(Modifier.width(6.dp))
                                                                Text(
                                                                    text = serverDisplayName(srv.name),
                                                                    color = palette.textPrimary,
                                                                    fontSize = 13.sp,
                                                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.weight(1f)
                                                                )
                                                            }
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.SpaceBetween
                                                            ) {
                                                                Box(modifier = Modifier.weight(1f)) {
                                                                    ServerProtocolMetadata(srv.rawUrl)
                                                                }
                                                                PingBadge(ms = srv.pingMs, modifier = Modifier.padding(start = 4.dp))
                                                            }
                                                        }
                                                    }
                                                    if (rowServers.size == 1) {
                                                        Spacer(Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            displayedServers.forEach { srv ->
                                                val isSel = srv.id == selected?.id
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(
                                                            if (isSel) accent.copy(alpha = if (palette.isDark) 0.14f else 0.08f)
                                                            else Color.Transparent
                                                        )
                                                        .border(
                                                            width = if (isSel) 1.dp else 0.dp,
                                                            color = if (isSel) accent.copy(alpha = 0.65f) else Color.Transparent,
                                                            shape = RoundedCornerShape(12.dp)
                                                        )
                                                        .clickable {
                                                            if (isConnected && srv.id != selected?.id) {
                                                                triggerTransition("Подключение...", 550L)
                                                            }
                                                            onSelectServer(srv)
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    ServerFlagIcon(srv.name)
                                                    Spacer(Modifier.width(8.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = serverDisplayName(srv.name),
                                                            color = palette.textPrimary,
                                                            fontSize = 13.5.sp,
                                                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        ServerProtocolMetadata(srv.rawUrl)
                                                    }
                                                    PingBadge(ms = srv.pingMs, modifier = Modifier.padding(start = 6.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 18.dp)
                        ) {
                            Button(
                                onClick = onShowAdd,
                                colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = if (palette.isDark) 0.20f else 0.12f)),
                                shape = RoundedCornerShape(15.dp),
                                elevation = ButtonDefaults.buttonElevation(0.dp),
                                modifier = Modifier.weight(1.3f).height(48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Добавить", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = onPaste,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.surface),
                                shape = RoundedCornerShape(15.dp),
                                elevation = ButtonDefaults.buttonElevation(0.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(48.dp).border(1.dp, palette.stroke, RoundedCornerShape(15.dp))
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Вставить", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                            }
                            Surface(
                                onClick = onScanQr,
                                color = palette.surface,
                                shape = RoundedCornerShape(15.dp),
                                modifier = Modifier.size(48.dp).border(1.dp, palette.stroke, RoundedCornerShape(15.dp))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = "QR-код", tint = accent, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isCompact) {
            val timeStr = if (elapsedSec >= 3600L) {
                String.format(Locale.US, "%02d:%02d:%02d", elapsedSec / 3600, (elapsedSec % 3600) / 60, elapsedSec % 60)
            } else {
                String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)
            }
            Surface(
                color = if (palette.isDark) Color(0xFF181A20) else Color.White,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 15.dp)
                    .padding(bottom = 74.dp)
                    .shadow(8.dp, RoundedCornerShape(18.dp))
                    .fillMaxWidth()
                    .border(1.dp, outerBorderColor, RoundedCornerShape(18.dp))
                    .clickable {
                        if (isConnected) {
                            triggerTransition("Отключение...", 400L)
                        } else if (selected != null) {
                            triggerTransition("Подключение...", 550L)
                        }
                        onTogglePower()
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(outerRingColor)
                            .then(
                                if (!showArc) {
                                    Modifier.border(
                                        width = if (isConnected) 1.5.dp else 1.dp,
                                        color = if (isConnected) Color(0xFF3B82F6).copy(alpha = 0.55f) else palette.stroke,
                                        shape = CircleShape
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        if (showArc) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokeWidth = 2.5.dp.toPx()
                                drawArc(
                                    color = Color(0xFF3B82F6),
                                    startAngle = arcRotation,
                                    sweepAngle = 110f,
                                    useCenter = false,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                            }
                        }
                        AnimatedContent(
                            targetState = showActiveVisuals,
                            transitionSpec = {
                                (scaleIn(
                                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 400f),
                                    initialScale = 0.75f
                                ) + fadeIn()) togetherWith (scaleOut(targetScale = 0.75f) + fadeOut())
                            },
                            label = "compactPowerIconTransition"
                        ) { active ->
                            Icon(
                                imageVector = if (active) Icons.Outlined.Shield else Icons.Default.PowerSettingsNew,
                                contentDescription = if (active) "Подключено" else "Power",
                                tint = if (active) Color(0xFF3B82F6) else palette.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selected?.let { serverDisplayName(it.name) } ?: "Нет сервера",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = when {
                                transitionLabel != null -> transitionLabel.orEmpty()
                                isConnected -> "Подключено • $timeStr"
                                else -> "Нажмите для подключения"
                            },
                            color = if (isConnected && transitionLabel == null) Color(0xFF3B82F6) else palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }

                    if (isConnected) {
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = Color(0xFF3B82F6), modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(NexRayStore.formatBytes(rxBytes), color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = null, tint = Color(0xFF3B82F6), modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(NexRayStore.formatBytes(txBytes), color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PingBadge(ms: Int?, modifier: Modifier = Modifier) {
    if (ms == null) return
    val ctx = LocalContext.current
    val palette = LocalAppColors.current
    val displayMode = NexRayStore.getStr(ctx, "ping_display", "ms")

    val pingColor = when {
        ms <= 0 -> Color(0xFFEF5350)
        ms < 150 -> Color(0xFF10B981)
        ms < 350 -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }
    val level = when {
        ms <= 0 -> 0
        ms < 120 -> 4
        ms < 220 -> 3
        ms < 380 -> 2
        else -> 1
    }

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (displayMode == "dot") {
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(pingColor))
        }
        if (displayMode == "bars" || displayMode == "both") {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in 1..4) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height((4 + i * 3).dp)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(if (i <= level) pingColor else palette.stroke)
                    )
                }
            }
        }
        if (displayMode == "ms" || displayMode == "both") {
            Text(
                text = if (ms > 0) "$ms ms" else "Таймаут",
                color = pingColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionSettingsSheet(
    sub: SubInfo,
    accent: Color,
    onDismiss: () -> Unit,
    onSave: (updatedSub: SubInfo) -> Unit
) {
    val ctx = LocalContext.current
    val palette = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val subKeyPrefix = remember(sub.url) { "sub_${sub.url.hashCode()}_" }

    var title by remember(sub) { mutableStateOf(sub.title) }
    var showOnHome by remember(sub) {
        mutableStateOf(NexRayStore.getBool(ctx, "${subKeyPrefix}show_on_home", true))
    }
    var alwaysExpanded by remember(sub) {
        mutableStateOf(NexRayStore.getBool(ctx, "${subKeyPrefix}always_expanded", false))
    }
    var useCustomInterval by remember(sub) {
        mutableStateOf(NexRayStore.getBool(ctx, "${subKeyPrefix}custom_interval_enabled", false))
    }
    var customIntervalMinutes by remember(sub) {
        mutableStateOf(NexRayStore.getStr(ctx, "${subKeyPrefix}custom_interval_min", "60"))
    }
    var pingDisplayMode by remember(sub) {
        mutableStateOf(NexRayStore.getStr(ctx, "ping_display", "ms"))
    }
    var pingProtocol by remember(sub) {
        mutableStateOf(NexRayStore.getStr(ctx, "${subKeyPrefix}ping_protocol", "TCP Connect"))
    }
    var pingUrl by remember(sub) {
        mutableStateOf(
            NexRayStore.getStr(
                ctx,
                "${subKeyPrefix}ping_url",
                "https://www.gstatic.com/generate_204"
            )
        )
    }
    var serverSortMode by remember(sub) {
        mutableStateOf(NexRayStore.getStr(ctx, "${subKeyPrefix}server_sort", "По умолчанию"))
    }
    var connectionStyle by remember(sub) {
        mutableStateOf(NexRayStore.getStr(ctx, "${subKeyPrefix}connection_style", "Классический"))
    }
    var tunnelDns by remember(sub) {
        mutableStateOf(NexRayStore.getStr(ctx, "${subKeyPrefix}tunnel_dns", ""))
    }

    val intervalOptions = listOf(
        "30" to "30 мин",
        "60" to "1 час",
        "120" to "2 часа",
        "360" to "6 часов",
        "720" to "12 часов",
        "1440" to "24 часа"
    )
    val pingDisplayOptions = listOf(
        "ms" to "Время (мс)",
        "bars" to "Индикатор",
        "both" to "Оба",
        "dot" to "Точки"
    )
    val pingProtocolOptions = listOf("NexRay Ping", "TCP Connect", "HTTP GET", "HTTP HEAD")
    val serverSortOptions = listOf("По умолчанию", "По пингу", "По имени")
    val connectionStyleOptions = listOf("Классический", "Компактный")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.bg,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Настройки",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = title.ifBlank { "Подписка" },
                        color = palette.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.stroke, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Закрыть",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(color = palette.stroke, thickness = 1.dp)

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    SubSettingsSectionHeader(
                        icon = Icons.Default.Edit,
                        title = "Название",
                        palette = palette
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        singleLine = true,
                        placeholder = { Text("Название подписки", color = palette.textSecondary) },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.surface,
                            unfocusedContainerColor = palette.surface,
                            focusedBorderColor = accent,
                            unfocusedBorderColor = palette.stroke,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    SubSettingsSectionHeader(
                        icon = Icons.Default.Visibility,
                        title = "Видимость",
                        palette = palette
                    )
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = palette.surface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.stroke, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showOnHome = !showOnHome }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "Показывать на главной",
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Когда выключено, подписка остаётся в списке серверов, но скрывается с главного экрана",
                                        color = palette.textSecondary,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                                Switch(
                                    checked = showOnHome,
                                    onCheckedChange = { showOnHome = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFF3B82F6),
                                        uncheckedThumbColor = palette.textSecondary,
                                        uncheckedTrackColor = palette.bg,
                                        uncheckedBorderColor = palette.stroke
                                    )
                                )
                            }

                            HorizontalDivider(color = palette.stroke, thickness = 0.8.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { alwaysExpanded = !alwaysExpanded }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "Не сворачивать",
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Список серверов остаётся раскрытым на главной и во вкладке «Серверы»",
                                        color = palette.textSecondary,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                                Switch(
                                    checked = alwaysExpanded,
                                    onCheckedChange = { alwaysExpanded = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFF3B82F6),
                                        uncheckedThumbColor = palette.textSecondary,
                                        uncheckedTrackColor = palette.bg,
                                        uncheckedBorderColor = palette.stroke
                                    )
                                )
                            }
                        }
                    }
                }

                if (sub.webPageUrl.isNotBlank() || sub.supportUrl.isNotBlank()) {
                    item {
                        SubSettingsSectionHeader(
                            icon = Icons.Default.Link,
                            title = "Ссылки",
                            palette = palette
                        )
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (sub.webPageUrl.isNotBlank()) {
                                Surface(
                                    onClick = {
                                        runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sub.webPageUrl)))
                                        }
                                    },
                                    color = palette.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = null,
                                            tint = Color(0xFF3B82F6),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = "Канал / Бот",
                                            color = palette.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Default.OpenInNew,
                                            contentDescription = "Открыть ссылку",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (sub.supportUrl.isNotBlank()) {
                                Surface(
                                    onClick = {
                                        runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sub.supportUrl)))
                                        }
                                    },
                                    color = palette.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                            contentDescription = null,
                                            tint = Color(0xFF3B82F6),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = "Поддержка",
                                            color = palette.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Default.OpenInNew,
                                            contentDescription = "Открыть ссылку",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SubSettingsSectionHeader(
                        icon = Icons.Default.Schedule,
                        title = "Интервал обновления",
                        palette = palette
                    )
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = palette.surface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.stroke, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { useCustomInterval = !useCustomInterval },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "Свой интервал",
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Иначе используется общий",
                                        color = palette.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                                Switch(
                                    checked = useCustomInterval,
                                    onCheckedChange = { useCustomInterval = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFF3B82F6),
                                        uncheckedThumbColor = palette.textSecondary,
                                        uncheckedTrackColor = palette.bg,
                                        uncheckedBorderColor = palette.stroke
                                    )
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                intervalOptions.chunked(3).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEach { (value, label) ->
                                            val isSelected = customIntervalMinutes == value
                                            val chipBg = if (isSelected && useCustomInterval) {
                                                Color(0xFF3B82F6)
                                            } else {
                                                palette.bg
                                            }
                                            val chipText = if (isSelected && useCustomInterval) {
                                                Color.White
                                            } else {
                                                palette.textPrimary.copy(alpha = if (useCustomInterval) 1f else 0.55f)
                                            }
                                            val chipBorder = if (isSelected && useCustomInterval) {
                                                Color(0xFF3B82F6)
                                            } else {
                                                palette.stroke
                                            }

                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(38.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(chipBg)
                                                    .border(1.dp, chipBorder, RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        useCustomInterval = true
                                                        customIntervalMinutes = value
                                                    }
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = chipText,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = if (isSelected && useCustomInterval) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    val selectedDisplayLabel = pingDisplayOptions.find { it.first == pingDisplayMode }?.second ?: "Время (мс)"
                    SubSettingsDropdownCard(
                        title = "Способ отображения",
                        selectedLabel = selectedDisplayLabel,
                        options = pingDisplayOptions.map { it.second },
                        onSelect = { label ->
                            pingDisplayMode = pingDisplayOptions.find { it.second == label }?.first ?: "ms"
                        },
                        palette = palette
                    )
                }

                item {
                    Surface(
                        color = palette.surface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.stroke, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SubSettingsDropdownRow(
                                title = "Протокол пинга",
                                selectedLabel = pingProtocol,
                                options = pingProtocolOptions,
                                onSelect = { pingProtocol = it },
                                palette = palette
                            )
                            HorizontalDivider(color = palette.stroke, thickness = 0.8.dp)
                            Text(
                                text = "Протокол пинга URL",
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            OutlinedTextField(
                                value = pingUrl,
                                onValueChange = { pingUrl = it },
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        "https://www.gstatic.com/generate_204",
                                        color = palette.textSecondary,
                                        fontSize = 13.sp
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = palette.bg,
                                    unfocusedContainerColor = palette.bg,
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = palette.stroke,
                                    focusedTextColor = palette.textPrimary,
                                    unfocusedTextColor = palette.textPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item {
                    SubSettingsDropdownCard(
                        title = "Список серверов",
                        selectedLabel = serverSortMode,
                        options = serverSortOptions,
                        onSelect = { serverSortMode = it },
                        palette = palette
                    )
                }

                item {
                    SubSettingsDropdownCard(
                        title = "Стиль подключения",
                        selectedLabel = connectionStyle,
                        options = connectionStyleOptions,
                        onSelect = { connectionStyle = it },
                        palette = palette
                    )
                }

                item {
                    SubSettingsSectionHeader(
                        icon = Icons.Default.Dns,
                        title = "DNS туннеля",
                        palette = palette
                    )
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = palette.surface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.stroke, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = tunnelDns,
                                onValueChange = { tunnelDns = it },
                                singleLine = true,
                                placeholder = { Text("1.1.1.1 или https://dns.google/dns-query", color = palette.textSecondary, fontSize = 13.sp) },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = palette.bg,
                                    unfocusedContainerColor = palette.bg,
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = palette.stroke,
                                    focusedTextColor = palette.textPrimary,
                                    unfocusedTextColor = palette.textPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Оставьте пустым, чтобы использовать глобальную настройку. Адреса или DoH-URL",
                                color = palette.textSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bg)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = {
                        NexRayStore.setBool(ctx, "${subKeyPrefix}show_on_home", showOnHome)
                        NexRayStore.setBool(ctx, "${subKeyPrefix}always_expanded", alwaysExpanded)
                        NexRayStore.setBool(ctx, "${subKeyPrefix}custom_interval_enabled", useCustomInterval)
                        NexRayStore.setStr(ctx, "${subKeyPrefix}custom_interval_min", customIntervalMinutes)
                        NexRayStore.setStr(ctx, "ping_display", pingDisplayMode)
                        NexRayStore.setStr(ctx, "${subKeyPrefix}ping_protocol", pingProtocol)
                        NexRayStore.setStr(
                            ctx,
                            "${subKeyPrefix}ping_url",
                            pingUrl.ifBlank { "https://www.gstatic.com/generate_204" }
                        )
                        NexRayStore.setStr(ctx, "${subKeyPrefix}server_sort", serverSortMode)
                        NexRayStore.setStr(ctx, "${subKeyPrefix}connection_style", connectionStyle)
                        NexRayStore.setStr(ctx, "${subKeyPrefix}tunnel_dns", tunnelDns.trim())

                        val updated = sub.copy(title = title.trim().ifEmpty { sub.title })
                        onSave(updated)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF3B82F6),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Сохранить",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SubSettingsSectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    palette: AppPalette
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(horizontal = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = title,
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SubSettingsDropdownCard(
    title: String,
    selectedLabel: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    palette: AppPalette
) {
    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, palette.stroke, RoundedCornerShape(18.dp))
    ) {
        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            SubSettingsDropdownRow(
                title = title,
                selectedLabel = selectedLabel,
                options = options,
                onSelect = onSelect,
                palette = palette
            )
        }
    }
}

@Composable
private fun SubSettingsDropdownRow(
    title: String,
    selectedLabel: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    palette: AppPalette
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = true }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bg)
                    .border(1.dp, palette.stroke, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = selectedLabel,
                    color = palette.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option,
                                color = if (option == selectedLabel) Color(0xFF3B82F6) else palette.textPrimary,
                                fontWeight = if (option == selectedLabel) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 14.sp
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        }
                    )
                }
            }
        }
    }
}