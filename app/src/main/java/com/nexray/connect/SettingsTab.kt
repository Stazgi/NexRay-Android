package com.nexray.connect

import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTabScreen(
    accent: Color,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    amoledBlack: Boolean = false,
    onAmoledBlackChange: (Boolean) -> Unit = {},
    accentKey: String = "blue",
    onAccentKeyChange: (String) -> Unit = {},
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
    val palette = LocalAppColors.current
    val hwid = remember { NexRayStore.getHwid(ctx) }
    val coroutineScope = rememberCoroutineScope()

    var subScreen by remember { mutableStateOf<String?>(null) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showLogsScreen by remember { mutableStateOf(false) }
    var showUrlSchemesSheet by remember { mutableStateOf(false) }
        androidx.activity.compose.BackHandler(enabled = (subScreen != null || showUrlSchemesSheet) && !showLogsScreen) {
        if (showUrlSchemesSheet) {
            showUrlSchemesSheet = false
        } else {
            subScreen = null
        }
    }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showCustomDnsDialog by remember { mutableStateOf(false) }
    var showCustomMtuDialog by remember { mutableStateOf(false) }
    var newRuleDomain by remember { mutableStateOf("") }
    var newRuleAction by remember { mutableStateOf("direct") }
    var tempInput by remember { mutableStateOf("") }

    var appRouteMode by remember { mutableStateOf(NexRayStore.getStr(ctx, "app_route_mode", "all")) }
    var selectedApps by remember { mutableStateOf(NexRayStore.getSelectedApps(ctx)) }
    var appSearch by remember { mutableStateOf("") }
    var showSystemApps by remember { mutableStateOf(false) }
    var appsLoading by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<Triple<String, String, ImageBitmap?>>>(emptyList()) }

    /*var amoledBlack by remember { mutableStateOf(NexRayStore.getBool(ctx, "amoled_black", false)) }
    var materialYou by remember { mutableStateOf(NexRayStore.getBool(ctx, "material_you", false)) }*/
    var vibrationEnabled by remember { mutableStateOf(NexRayStore.getBool(ctx, "vibration_enabled", true)) }

    var autoBoot by remember { mutableStateOf(NexRayStore.getBool(ctx, "auto_boot", false)) }
    var killSwitch by remember { mutableStateOf(NexRayStore.getBool(ctx, "kill_switch", false)) }

    var tunnelMode by remember { mutableStateOf(NexRayStore.getStr(ctx, "tunnel_mode", "tun_proxy")) }
    var proxyOnly by remember { mutableStateOf(NexRayStore.getBool(ctx, "proxy_only", false)) }
    var customRules by remember { mutableStateOf(NexRayStore.getCustomRules(ctx)) }
    var ipMode by remember { mutableStateOf(NexRayStore.getStr(ctx, "ip_mode", "ipv4")) }
    var customDns by remember { mutableStateOf(NexRayStore.getStr(ctx, "custom_dns", "1.1.1.1")) }
    var mtuVal by remember { mutableIntStateOf(NexRayStore.getInt(ctx, "mtu_val", 1500)) }
    var blockUdp by remember { mutableStateOf(NexRayStore.getBool(ctx, "block_udp", false)) }
    var socksAuth by remember { mutableStateOf(NexRayStore.getBool(ctx, "socks_auth", false)) }
    var httpAuth by remember { mutableStateOf(NexRayStore.getBool(ctx, "http_auth", false)) }
    var socksPort by remember { mutableStateOf(NexRayStore.getInt(ctx, "socks_port", 10808).toString()) }
    var socksUser by remember { mutableStateOf(NexRayStore.getSocksUser(ctx)) }
    var socksPass by remember { mutableStateOf(NexRayStore.getSocksPass(ctx)) }

    var sendHwid by remember { mutableStateOf(NexRayStore.getBool(ctx, "send_hwid", true)) }
    var serverSort by remember { mutableStateOf(NexRayStore.getStr(ctx, "server_sort", "default")) }

    var pingProtocol by remember { mutableStateOf(NexRayStore.getStr(ctx, "ping_protocol", "xray_http")) }
    var pingDisplay by remember { mutableStateOf(NexRayStore.getStr(ctx, "ping_display", "ms")) }
    var pingUrl by remember { mutableStateOf(NexRayStore.getStr(ctx, "ping_url", "https://gstatic.com")) }
    var pingTimeout by remember { mutableIntStateOf(NexRayStore.getInt(ctx, "ping_timeout", 3)) }

    var wakeLock by remember { mutableStateOf(NexRayStore.getBool(ctx, "wake_lock", false)) }
    var useFragment by remember { mutableStateOf(NexRayStore.getBool(ctx, "use_fragment", false)) }
    var fragPackets by remember { mutableStateOf(NexRayStore.getStr(ctx, "frag_packets", "tlshello")) }
    var fragLen by remember { mutableStateOf(NexRayStore.getStr(ctx, "frag_len", "100-200")) }
    var fragInt by remember { mutableStateOf(NexRayStore.getStr(ctx, "frag_int", "10-20")) }
    var useNoises by remember { mutableStateOf(NexRayStore.getBool(ctx, "use_noises", false)) }
    var useMux by remember { mutableStateOf(NexRayStore.getBool(ctx, "use_mux", false)) }
    var muxConc by remember { mutableStateOf(NexRayStore.getInt(ctx, "mux_conc", 8).toString()) }
    var muxXudpConc by remember { mutableStateOf(NexRayStore.getInt(ctx, "mux_xudp_conc", 16).toString()) }
    var muxUdp443 by remember { mutableStateOf(NexRayStore.getStr(ctx, "mux_udp443", "reject")) }
    var routeOnly by remember { mutableStateOf(NexRayStore.getBool(ctx, "route_only", false)) }
    var sniffingEnabled by remember { mutableStateOf(NexRayStore.getBool(ctx, "sniffing_enabled", true)) }
    var disconnectOnLock by remember { mutableStateOf(NexRayStore.getBool(ctx, "disconnect_on_lock", false)) }
    var memoryMonitoring by remember { mutableStateOf(NexRayStore.getBool(ctx, "memory_monitoring", false)) }

    val backupExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val json = createSettingsBackup(ctx)
                        ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                            ?: error("Не удалось открыть файл")
                    }
                }.onSuccess {
                    android.widget.Toast.makeText(ctx, "Резервная копия сохранена", android.widget.Toast.LENGTH_SHORT).show()
                }.onFailure {
                    android.widget.Toast.makeText(ctx, "Ошибка экспорта", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val backupImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val json = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: error("Не удалось открыть файл")
                        restoreSettingsBackup(ctx, json)
                    }
                }.onSuccess {
                    android.widget.Toast.makeText(ctx, "Резервная копия импортирована", android.widget.Toast.LENGTH_SHORT).show()
                    (ctx as? Activity)?.recreate()
                }.onFailure {
                    android.widget.Toast.makeText(ctx, "Ошибка импорта", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (subScreen != null) {
        val title = when (subScreen) {
            "apps" -> "Прокси по приложениям"
            "appearance" -> "Оформление"
            "connection" -> "Соединение"
            "tunnel" -> "Туннель и сеть"
            "providers" -> "Настройки провайдеров"
            "ping" -> "Настройки пинга"
            "xray" -> "Ядро Xray"
            "backup" -> "Резервное копирование"
            "about" -> "О приложении"
            else -> "Настройки"
        }
        Column(modifier = Modifier.fillMaxSize().background(palette.bg).statusBarsPadding()) {
            SettingsSubHeader(title, accent) { subScreen = null }
            if (subScreen == "apps") {
                LaunchedEffect(showSystemApps) {
                    appsLoading = true
                    val result = withContext(Dispatchers.IO) {
                        val pm = ctx.packageManager
                        pm.getInstalledApplications(0)
                            .asSequence()
                            .filter { it.packageName != ctx.packageName }
                            .filter { showSystemApps || (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
                            .map { info ->
                                val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
                                val icon = runCatching { pm.getApplicationIcon(info).toBitmap(72, 72).asImageBitmap() }.getOrNull()
                                Triple(label, info.packageName, icon)
                            }
                            .sortedWith(compareByDescending<Triple<String, String, ImageBitmap?>> { it.second in selectedApps }.thenBy { it.first.lowercase() })
                            .toList()
                    }
                    installedApps = result
                    appsLoading = false
                }
                val filteredApps = installedApps.filter {
                    appSearch.isBlank() || it.first.contains(appSearch, true) || it.second.contains(appSearch, true)
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = 110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        SettingsOptionCard(
                            listOf(
                                "all" to "Выкл — весь трафик с VPN",
                                "include" to "Только выбранные — работают с VPN",
                                "exclude" to "Исключить выбранные — работают без VPN"
                            ),
                            appRouteMode
                        ) { mode ->
                            appRouteMode = mode
                            NexRayStore.setStr(ctx, "app_route_mode", mode)
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    val json = JSONObject().put("mode", appRouteMode).put("packages", JSONArray(selectedApps.toList())).toString()
                                    clipboard.setText(AnnotatedString(json))
                                    android.widget.Toast.makeText(ctx, "Выбор приложений скопирован", android.widget.Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Экспорт") }
                            OutlinedButton(
                                onClick = {
                                    val text = clipboard.getText()?.text?.trim().orEmpty()
                                    coroutineScope.launch {
                                        runCatching {
                                            withContext(Dispatchers.IO) {
                                                val packages = if (text.startsWith("{")) {
                                                    val root = JSONObject(text)
                                                    appRouteMode = root.optString("mode", appRouteMode)
                                                    NexRayStore.setStr(ctx, "app_route_mode", appRouteMode)
                                                    val arr = root.optJSONArray("packages") ?: JSONArray()
                                                    buildSet {
                                                        for (i in 0 until arr.length()) add(arr.optString(i))
                                                    }
                                                } else text.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                                                val installed = ctx.packageManager.getInstalledApplications(0).map { it.packageName }.toSet()
                                                val filtered = packages.intersect(installed)
                                                selectedApps = filtered
                                                NexRayStore.setSelectedApps(ctx, filtered)
                                                if (appRouteMode == "all" && filtered.isNotEmpty()) {
                                                    appRouteMode = "include"
                                                    NexRayStore.setStr(ctx, "app_route_mode", "include")
                                                }
                                            }
                                        }.onSuccess {
                                            android.widget.Toast.makeText(ctx, "Выбор приложений импортирован", android.widget.Toast.LENGTH_SHORT).show()
                                        }.onFailure {
                                            android.widget.Toast.makeText(ctx, "Некорректные данные импорта", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Импорт") }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = appSearch,
                            onValueChange = { appSearch = it },
                            placeholder = { Text("Поиск приложений") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(showSystemApps, { showSystemApps = it })
                            Text("Системные приложения", color = palette.textPrimary)
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = {
                                val updated = selectedApps + filteredApps.map { it.second }.toSet()
                                selectedApps = updated
                                NexRayStore.setSelectedApps(ctx, updated)
                            }, modifier = Modifier.weight(1f)) { Text("Выбрать все") }
                            TextButton(onClick = {
                                val updated = selectedApps - filteredApps.map { it.second }.toSet()
                                selectedApps = updated
                                NexRayStore.setSelectedApps(ctx, updated)
                            }, modifier = Modifier.weight(1f)) { Text("Снять все") }
                        }
                    }
                    if (appsLoading) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                    items(filteredApps, key = { it.second }) { (label, pkg, icon) ->
                        val checked = pkg in selectedApps
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.surface)
                                .then(if (checked) Modifier.background(accent.copy(alpha = 0.14f), RoundedCornerShape(14.dp)) else Modifier)
                                .clickable {
                                    val updated = if (checked) selectedApps - pkg else selectedApps + pkg
                                    selectedApps = updated
                                    if (appRouteMode == "all" && updated.isNotEmpty()) {
                                        appRouteMode = "include"
                                        NexRayStore.setStr(ctx, "app_route_mode", "include")
                                    }
                                    NexRayStore.setSelectedApps(ctx, updated)
                                }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (icon != null) Image(icon, null, Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)))
                            else Icon(Icons.Default.Android, null, tint = accent, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(label, color = palette.textPrimary, fontSize = 14.sp, maxLines = 1)
                                Text(pkg, color = palette.textSecondary, fontSize = 11.sp, maxLines = 1)
                            }
                            Checkbox(checked, null)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Spacer(Modifier.height(6.dp))
                    when (subScreen) {
                    "appearance" -> {
                        SettingsLabel("ТЕМА ПРИЛОЖЕНИЯ")
                        SettingsOptionCard(
                            listOf("system" to "Системная", "dark" to "Тёмная", "light" to "Светлая"),
                            themeMode,
                            onSelected = onThemeModeChange
                        )
                            SettingsSwitch("AMOLED чёрный", "Чистый чёрный фон в тёмной теме", amoledBlack, accent) {
                                onAmoledBlackChange(it)
                            }
                            SettingsLabel("АКЦЕНТНЫЙ ЦВЕТ")
                            Card(
                                colors = CardDefaults.cardColors(containerColor = palette.surface),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    AppThemeConfig.accentPresets.forEach { preset ->
                                        val isSelected = accentKey == preset.key
                                        val dotColor = if (palette.isDark) preset.darkColor else preset.lightColor
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (isSelected) accent.copy(alpha = 0.14f) else Color.Transparent)
                                                .clickable { onAccentKeyChange(preset.key) }
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                text = preset.title,
                                                color = if (isSelected) accent else palette.textPrimary,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                fontSize = 15.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isSelected) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            
                        SettingsSwitch("Вибрация", "Виброотклик при нажатиях", vibrationEnabled, accent) {
                            vibrationEnabled = it
                            NexRayStore.setBool(ctx, "vibration_enabled", it)
                            if (it) {
                                if (Build.VERSION.SDK_INT >= 31) {
                                    ctx.getSystemService(VibratorManager::class.java)
                                        ?.defaultVibrator
                                        ?.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
                                } else if (Build.VERSION.SDK_INT >= 26) {
                                    ctx.getSystemService(Vibrator::class.java)
                                        ?.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
                                }
                            }
                        }
                    }

                    "connection" -> {
                        SettingsSummaryCard(Icons.Default.AddToHomeScreen, Color(0xFF10B981), "Добавить NexRay в шторку", "Добавить") {
                            if (Build.VERSION.SDK_INT >= 33) {
                                ctx.getSystemService(StatusBarManager::class.java)?.requestAddTileService(
                                    ComponentName(ctx, NexRayTileService::class.java),
                                    "NexRay",
                                    Icon.createWithResource(ctx, android.R.drawable.ic_lock_lock),
                                    ctx.mainExecutor
                                ) {}
                            }
                        }
                        SettingsSwitch("Автоподключение", "При запуске приложения", autoConnect, accent, onAutoConnectChange)
                        SettingsSwitch("Автозапуск при загрузке", "После включения устройства", autoBoot, accent) {
                            autoBoot = it
                            NexRayStore.setBool(ctx, "auto_boot", it)
                        }
                        SettingsSwitch("Kill Switch", "Блокировать интернет без туннеля", killSwitch, accent) {
                            killSwitch = it
                            NexRayStore.setBool(ctx, "kill_switch", it)
                        }
                        SettingsSwitch("Разрешить LAN подключения", "Исключить локальную сеть из туннеля", bypassLan, accent, onBypassLanChange)
                    }

                    "tunnel" -> {
                        SettingsLabel("Режим работы")
                        SettingsOptionCard(
                            listOf("tun_proxy" to "TUN + Proxy", "proxy" to "Proxy Only"),
                            tunnelMode
                        ) { mode ->
                            tunnelMode = mode
                            proxyOnly = mode == "proxy"
                            NexRayStore.setStr(ctx, "tunnel_mode", mode)
                            NexRayStore.setBool(ctx, "proxy_only", proxyOnly)
                        }
                        SettingsSwitch("Обход сайтов  (.ru / .рф)", "Банки и Госуслуги работают напрямую", bypassRu, accent, onBypassRuChange)

                        SettingsLabel("Свои правила доменов и IP")
                        SettingsSummaryCard(Icons.Default.Add, accent, "Добавить правило", "Прямо / VPN / Блок") { showAddRuleDialog = true }
                        customRules.forEachIndexed { idx, (domain, action) ->
                            val title = when (action) { "block" -> "Блок"; "proxy" -> "VPN"; else -> "Напрямую" }
                            SettingsSummaryCard(
                                Icons.Default.Rule,
                                when (action) { "block" -> Color(0xFFEF5350); "proxy" -> accent; else -> Color(0xFF10B981) },
                                domain,
                                title
                            ) {
                                customRules = customRules.toMutableList().apply { removeAt(idx) }
                                NexRayStore.saveCustomRules(ctx, customRules)
                            }
                        }

                        SettingsLabel("DNS и DoH")
                        SettingsOptionCard(
                            listOf("system" to "Системный DNS", "cf_google" to "Cloudflare + Google", "cloudflare" to "Cloudflare", "google" to "Google", "quad9" to "Quad9", "adguard" to "AdGuard", "custom" to "Свой DNS"),
                            dnsMode,
                            descriptions = mapOf(
                                "system" to "Автоматически из сети",
                                "cf_google" to "1.1.1.1, 8.8.8.8",
                                "cloudflare" to "1.1.1.1, 1.0.0.1",
                                "google" to "8.8.8.8, 8.8.4.4",
                                "quad9" to "9.9.9.9, 149.112.112.112",
                                "adguard" to "94.140.14.14, 94.140.15.15",
                                "custom" to customDns
                            )
                        ) { mode ->
                            if (mode == "custom") {
                                tempInput = customDns
                                showCustomDnsDialog = true
                            }
                            else onDnsModeChange(mode)
                        }
                        if (dnsMode == "custom") OutlinedTextField(
                            value = customDns,
                            onValueChange = { customDns = it; NexRayStore.setStr(ctx, "custom_dns", it) },
                            label = { Text("Адрес DNS") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        SettingsLabel("Тип IP")
                        SettingsOptionCard(listOf("ipv4" to "IPv4", "ipv6" to "IPv6", "auto" to "Авто"), ipMode) {
                            ipMode = it
                            NexRayStore.setStr(ctx, "ip_mode", it)
                        }
                        SettingsLabel("MTU туннеля")
                        SettingsOptionCard(listOf("1500" to "1500", "1420" to "1420", "1380" to "1380", "1280" to "1280"), mtuVal.toString()) {
                            mtuVal = it.toIntOrNull() ?: 1500
                            NexRayStore.setInt(ctx, "mtu_val", mtuVal)
                        }
                        OutlinedButton(onClick = { tempInput = mtuVal.toString(); showCustomMtuDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Свой MTU") }

                        SettingsLabel("Локальные прокси")
                        SettingsSwitch("Блокировать UDP", "Отключить UDP-трафик", blockUdp, accent) {
                            blockUdp = it
                            NexRayStore.setBool(ctx, "block_udp", it)
                        }
                        SettingsAuthCard("SOCKS5 авторизация", socksAuth, socksUser, socksPass, socksPort, accent, clipboard) {
                            socksAuth = it
                            NexRayStore.setBool(ctx, "socks_auth", it)
                        }
                        SettingsAuthCard("HTTP-прокси авторизация", httpAuth, socksUser, socksPass, socksPort, accent, clipboard) {
                            httpAuth = it
                            NexRayStore.setBool(ctx, "http_auth", it)
                        }
                        OutlinedTextField(
                            value = socksPort,
                            onValueChange = { value ->
                                socksPort = value.filter { it.isDigit() }.take(5)
                                socksPort.toIntOrNull()?.let { if (it in 1024..65530) NexRayStore.setInt(ctx, "socks_port", it) }
                            },
                            label = { Text("Порт SOCKS5") },
                            supportingText = { Text("HTTP-прокси использует порт SOCKS5 + 1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(onClick = {
                            NexRayStore.resetSocksAuth(ctx)
                            socksUser = NexRayStore.getSocksUser(ctx)
                            socksPass = NexRayStore.getSocksPass(ctx)
                        }) { Text("Сбросить логин/пароль", color = accent) }
                    }

                    "providers" -> {
                        SettingsSwitch("Автообновление подписок", "Обновлять подписки автоматически", autoUpdateSub, accent, onAutoUpdateChange)
                        SettingsSwitch("Отправлять HWID", "Передавать идентификатор устройства провайдерам", sendHwid, accent) {
                            sendHwid = it
                            NexRayStore.setBool(ctx, "send_hwid", it)
                        }
                        SettingsLabel("HWID")
                        SettingsSummaryCard(Icons.Default.Badge, accent, hwid, "Копировать") {
                            clipboard.setText(AnnotatedString(hwid))
                        }
                        SettingsLabel("Сортировка серверов")
                        SettingsOptionCard(listOf("default" to "По умолчанию", "ping" to "По пингу", "name" to "По имени"), serverSort) {
                            serverSort = it
                            NexRayStore.setStr(ctx, "server_sort", it)
                        }
                    }

                    "ping" -> {
                        SettingsLabel("Протокол пинга")
                        SettingsOptionCard(listOf("xray_http" to "Xray HTTP GET", "tcp" to "TCP Connect", "icmp" to "ICMP Ping"), pingProtocol) {
                            pingProtocol = it
                            NexRayStore.setStr(ctx, "ping_protocol", it)
                        }
                        SettingsLabel("Отображение пинга")
                        SettingsOptionCard(listOf("ms" to "Цифры", "bars" to "Шкала", "both" to "Оба", "dot" to "Точка"), pingDisplay) {
                            pingDisplay = it
                            NexRayStore.setStr(ctx, "ping_display", it)
                        }
                        SettingsLabel("URL для теста")
                        OutlinedTextField(value = pingUrl, onValueChange = { pingUrl = it; NexRayStore.setStr(ctx, "ping_url", it) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("Google" to "https://gstatic.com", "Cloudflare" to "https://cloudflare.com", "Apple" to "https://apple.com").forEach { (name, url) ->
                                FilterChip(selected = pingUrl == url, onClick = { pingUrl = url; NexRayStore.setStr(ctx, "ping_url", url) }, label = { Text(name) }, modifier = Modifier.weight(1f))
                            }
                        }
                        SettingsLabel("Таймаут")
                        SettingsCounter(pingTimeout, 1, 15, accent) { pingTimeout = it; NexRayStore.setInt(ctx, "ping_timeout", it) }
                    }

                    "xray" -> {
                        SettingsSwitch("Держать устройство активным", "Удерживать wakelock", wakeLock, accent) {
                            wakeLock = it
                            NexRayStore.setBool(ctx, "wake_lock", it)
                        }
                        SettingsSwitch("Фрагментация пакетов", "Обход DPI через фрагментацию TLS", useFragment, accent) {
                            useFragment = it
                            NexRayStore.setBool(ctx, "use_fragment", it)
                        }
                        if (useFragment) {
                            SettingsLabel("Packets")
                            SettingsOptionCard(listOf("tlshello" to "tlshello", "1-3" to "1-3", "1-2" to "1-2"), fragPackets) {
                                fragPackets = it
                                NexRayStore.setStr(ctx, "frag_packets", it)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(value = fragLen, onValueChange = { fragLen = it; NexRayStore.setStr(ctx, "frag_len", it) }, label = { Text("Length") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = fragInt, onValueChange = { fragInt = it; NexRayStore.setStr(ctx, "frag_int", it) }, label = { Text("Interval") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            SettingsSwitch("Noises", "Ложные пакеты перед данными", useNoises, accent) {
                                useNoises = it
                                NexRayStore.setBool(ctx, "use_noises", it)
                            }
                        }
                        SettingsSwitch("Мультиплексирование (Mux)", "Объединение соединений", useMux, accent) {
                            useMux = it
                            NexRayStore.setBool(ctx, "use_mux", it)
                        }
                        if (useMux) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(value = muxConc, onValueChange = { muxConc = it.filter { c -> c.isDigit() }; muxConc.toIntOrNull()?.let { v -> NexRayStore.setInt(ctx, "mux_conc", v) } }, label = { Text("Concurrency") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = muxXudpConc, onValueChange = { muxXudpConc = it.filter { c -> c.isDigit() }; muxXudpConc.toIntOrNull()?.let { v -> NexRayStore.setInt(ctx, "mux_xudp_conc", v) } }, label = { Text("XUDP Concurrency") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            SettingsLabel("XUDP Proxy UDP443")
                            SettingsOptionCard(listOf("reject" to "Reject", "allow" to "Allow", "skip" to "Skip"), muxUdp443) {
                                muxUdp443 = it
                                NexRayStore.setStr(ctx, "mux_udp443", it)
                            }
                        }
                        SettingsSwitch("Маршрутизация по домену (routeOnly)", "Использовать SNI/Host", routeOnly, accent) {
                            routeOnly = it
                            NexRayStore.setBool(ctx, "route_only", it)
                        }
                        SettingsSwitch("Анализ трафика (Sniffing)", "Определять протоколы трафика", sniffingEnabled, accent) {
                            sniffingEnabled = it
                            NexRayStore.setBool(ctx, "sniffing_enabled", it)
                        }
                    }

                    "backup" -> {
                        SettingsLabel("Создать резервную копию")
                        SettingsSummaryCard(Icons.Default.FileUpload, Color(0xFF10B981), "Экспортировать", "Файл") {
                            backupExportLauncher.launch("nexray-backup.json")
                        }
                        SettingsSummaryCard(Icons.Default.ContentCopy, accent, "Копировать ссылку", "Буфер обмена") {
                            coroutineScope.launch {
                                val backupText = withContext(Dispatchers.IO) { createSettingsBackup(ctx) }
                                clipboard.setText(AnnotatedString(backupText))
                                android.widget.Toast.makeText(ctx, "Резервная копия скопирована", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        SettingsLabel("Восстановить")
                        SettingsSummaryCard(Icons.Default.FileDownload, Color(0xFF38BDF8), "Выбрать файл", "JSON") {
                            backupImportLauncher.launch("application/json")
                        }
                    }

                    "about" -> {
                        SettingsLabel("Информация")
                        SettingsInfoCard(listOf("NexRay" to "1.0.0", "Xray-core" to "NexRay Core"))
                        SettingsLabel("Ссылки")
                        SettingsSummaryCard(Icons.Default.Send, Color(0xFF38BDF8), "Telegram", "@NexRayCore") {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/NexRayCore"))) }
                        }
                        SettingsSummaryCard(Icons.Default.Policy, palette.textSecondary, "Политика конфиденциальности", "Открыть") {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com"))) }
                        }
                        SettingsLabel("Устройство")
                        SettingsInfoCard(listOf("Версия ОС" to Build.VERSION.RELEASE, "Модель" to "${Build.MANUFACTURER} ${Build.MODEL}", "HWID" to hwid))
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(hwid)) }, modifier = Modifier.fillMaxWidth()) { Text("Копировать HWID") }
                    }
                }
                Spacer(Modifier.height(110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()))
            }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Text("Настройки", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)

            SettingsLabel("ПРОКСИ ПО ПРИЛОЖЕНИЯМ")
            SettingsSummaryCard(Icons.Default.Apps, Color(0xFF4F8EF7), "Прокси по приложениям", appRouteModeValue(appRouteMode, selectedApps.size)) { subScreen = "apps" }

            SettingsLabel("ОСНОВНЫЕ")
            SettingsSummaryCard(Icons.Default.Palette, Color(0xFFEAB308), "Оформление", when (themeMode) { "light" -> "Светлая"; "system" -> "Системная"; else -> "Тёмная" }) { subScreen = "appearance" }
            SettingsSummaryCard(Icons.Default.SyncAlt, Color(0xFF10B981), "Соединение", "Настроить") { subScreen = "connection" }
            SettingsSummaryCard(Icons.Default.AltRoute, Color(0xFF2DD4BF), "Туннель и сеть", "Настроить") { subScreen = "tunnel" }

            SettingsLabel("ПРОВАЙДЕРЫ И ПИНГ")
            SettingsSummaryCard(Icons.Default.Refresh, Color(0xFF38BDF8), "Настройки провайдеров", if (autoUpdateSub) "Авто" else "Вручную") { subScreen = "providers" }
            val pingName = when (pingProtocol) { "tcp" -> "TCP"; "icmp" -> "ICMP"; else -> "Xray HTTP" }
            SettingsSummaryCard(Icons.Default.Speed, Color(0xFF38BDF8), "Настройки пинга", pingName) { subScreen = "ping" }

            SettingsLabel("ПРОИЗВОДИТЕЛЬНОСТЬ")
            SettingsSummaryCard(Icons.Default.Tune, Color(0xFFA78BFA), "Ядро Xray", "Fragment, Mux, Sniffing") { subScreen = "xray" }
            Card(
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsSwitch("Отключать при блокировке", "Разрывать соединение при блокировке экрана", disconnectOnLock, accent) {
                        disconnectOnLock = it
                        NexRayStore.setBool(ctx, "disconnect_on_lock", it)
                    }
                    HorizontalDivider(color = palette.stroke)
                    SettingsSwitch("Мониторинг памяти", "Показывать на главном экране", memoryMonitoring, accent) {
                        memoryMonitoring = it
                        NexRayStore.setBool(ctx, "memory_monitoring", it)
                    }
                }
            }

            SettingsLabel("ПРИЛОЖЕНИЕ И ОТЛАДКА")
            SettingsSummaryCard(Icons.Default.Info, Color(0xFFA78BFA), "О приложении", "NexRay v1.0.0") { subScreen = "about" }
            SettingsSummaryCard(Icons.Default.Link, Color(0xFF4F8EF7), "Схемы URL-адресов", "nexray://") { showUrlSchemesSheet = true }
            SettingsSummaryCard(Icons.Default.Storage, Color(0xFF10B981), "Резервное копирование", "Экспорт / Импорт") { subScreen = "backup" }
            SettingsSummaryCard(Icons.Default.Send, Color(0xFF38BDF8), "Сообщество Telegram", "t.me/NexRayCore") {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/NexRayCore"))) }
            }
            SettingsSummaryCard(Icons.Default.BugReport, Color(0xFF38BDF8), "Логи туннеля", "Просмотр") { showLogsScreen = true }
                
            Button(
                onClick = { showResetDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A1519)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Сбросить настройки", color = Color(0xFFF87171), fontWeight = FontWeight.SemiBold) }

            Spacer(Modifier.height(110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()))
        }
    }

    if (showResetDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showResetDialog = false },
            title = { Text("Сбросить настройки?", color = palette.textPrimary) },
            text = { Text("Будут удалены серверы, подписки и настройки.", color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    onClearAll()
                    ctx.getSharedPreferences("nexray_prefs", android.content.Context.MODE_PRIVATE).edit().clear().apply()
                    (ctx as? Activity)?.recreate()
                }) { Text("Сбросить всё", color = Color(0xFFF87171)) }
            },
            dismissButton = { TextButton(onClick = { showResetDialog = false }) { Text("Отмена", color = palette.textSecondary) } }
        )
    }

    if (showCustomDnsDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showCustomDnsDialog = false },
            title = { Text("Свой DNS", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = tempInput.ifEmpty { customDns },
                    onValueChange = { tempInput = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    customDns = tempInput.trim().ifEmpty { customDns }
                    NexRayStore.setStr(ctx, "custom_dns", customDns)
                    onDnsModeChange("custom")
                    tempInput = ""
                    showCustomDnsDialog = false
                }) { Text("Сохранить", color = accent) }
            }
        )
    }

    if (showCustomMtuDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showCustomMtuDialog = false },
            title = { Text("Свой MTU", color = palette.textPrimary) },
            text = { OutlinedTextField(value = tempInput, onValueChange = { tempInput = it.filter { c -> c.isDigit() } }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    mtuVal = (tempInput.toIntOrNull() ?: 1500).coerceIn(1280, 1500)
                    NexRayStore.setInt(ctx, "mtu_val", mtuVal)
                    tempInput = ""
                    showCustomMtuDialog = false
                }) { Text("Сохранить", color = accent) }
            }
        )
    }

    if (showAddRuleDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Новое правило", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newRuleDomain, onValueChange = { newRuleDomain = it }, placeholder = { Text("youtube.com") }, singleLine = true)
                    SettingsOptionCard(listOf("direct" to "Напрямую", "proxy" to "VPN", "block" to "Блок"), newRuleAction) { newRuleAction = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newRuleDomain.trim().isNotEmpty()) {
                        customRules = customRules + (newRuleDomain.trim() to newRuleAction)
                        NexRayStore.saveCustomRules(ctx, customRules)
                    }
                    newRuleDomain = ""
                    showAddRuleDialog = false
                }) { Text("Добавить", color = accent) }
            }
        )
    }

    if (showLogsScreen) {
        androidx.activity.compose.BackHandler { showLogsScreen = false }
        TunnelLogsScreen(accent = accent, onClose = { showLogsScreen = false })
        }  

    if (showUrlSchemesSheet) {
        ModalBottomSheet(onDismissRequest = { showUrlSchemesSheet = false }, containerColor = palette.surface) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Схемы URL-адресов", color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                listOf(
                    "nexray://connect" to "Включить VPN",
                    "nexray://disconnect" to "Отключить VPN",
                    "nexray://toggle" to "Переключить VPN",
                    "nexray://add/{url}" to "Добавить подписку/сервер",
                    "nexray://import/{base64}" to "Импорт из Base64"
                ).forEach { (scheme, description) ->
                    SettingsSummaryCard(Icons.Default.Link, accent, scheme, "Копировать", subtitle = description) {
                        clipboard.setText(AnnotatedString(scheme))
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun appRouteModeValue(mode: String, count: Int): String = when (mode) {
    "include" -> "С VPN ($count)"
    "exclude" -> "Без VPN ($count)"
    else -> "Выкл (все с VPN)"
}

@Composable
private fun SettingsSubHeader(title: String, accent: Color, onBack: () -> Unit) {
    val palette = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Назад", tint = palette.textPrimary)
        }
        Text(
            title,
            color = palette.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        TextButton(onClick = onBack) { Text("Готово", color = accent, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun SettingsLabel(label: String) {
    val palette = LocalAppColors.current
    Text(
        label.uppercase(),
        color = palette.textSecondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
    )
}

@Composable
private fun SettingsOptionCard(
    options: List<Pair<String, String>>,
    selected: String,
    descriptions: Map<String, String> = emptyMap(),
    onSelected: (String) -> Unit
) {
    val palette = LocalAppColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { (key, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected == key) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onSelected(key) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, color = if (selected == key) palette.accent else palette.textPrimary, fontSize = 14.sp, fontWeight = if (selected == key) FontWeight.SemiBold else FontWeight.Medium)
                        descriptions[key]?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = palette.textSecondary, fontSize = 12.sp)
                        }
                    }
                    if (selected == key) Icon(Icons.Default.Check, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsSummaryCard(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    value: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(iconColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, tint = iconColor, modifier = Modifier.size(19.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                subtitle?.let { Text(it, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Text(value, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Default.ChevronRight, null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SettingsSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalAppColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = palette.textSecondary, fontSize = 12.sp)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = accent,
                    checkedThumbColor = palette.bg,
                    uncheckedTrackColor = palette.bg,
                    uncheckedThumbColor = palette.textSecondary
                )
            )
        }
    }
}

@Composable
private fun SettingsAuthCard(
    title: String,
    enabled: Boolean,
    login: String,
    password: String,
    port: String,
    accent: Color,
    clipboard: ClipboardManager,
    onEnabledChange: (Boolean) -> Unit
) {
    val palette = LocalAppColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsSwitch(title, "Защита локального прокси", enabled, accent, onEnabledChange)
            if (enabled) {
                OutlinedTextField(login, {}, label = { Text("Логин") }, enabled = false, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, {}, label = { Text("Пароль") }, enabled = false, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField("127.0.0.1", {}, label = { Text("Адрес") }, enabled = false, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(port, {}, label = { Text("Порт") }, enabled = false, modifier = Modifier.width(110.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(login)) }) { Text("Копировать логин", color = accent) }
                    TextButton(onClick = { clipboard.setText(AnnotatedString(password)) }) { Text("Копировать пароль", color = accent) }
                }
            }
        }
    }
}

@Composable
private fun SettingsCounter(value: Int, min: Int, max: Int, accent: Color, onChange: (Int) -> Unit) {
    val palette = LocalAppColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (value > min) onChange(value - 1) }) { Icon(Icons.Default.Remove, null) }
            Text("$value сек", color = accent, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            IconButton(onClick = { if (value < max) onChange(value + 1) }) { Icon(Icons.Default.Add, null) }
        }
    }
}

@Composable
private fun SettingsInfoCard(items: List<Pair<String, String>>) {
    val palette = LocalAppColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items.forEachIndexed { index, (label, value) ->
                if (index > 0) HorizontalDivider(color = palette.stroke)
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(label, color = palette.textSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(value, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

private fun createSettingsBackup(ctx: android.content.Context): String {
    val values = JSONObject()
    ctx.getSharedPreferences("nexray_prefs", android.content.Context.MODE_PRIVATE).all.forEach { (key, value) ->
        val entry = JSONObject()
        when (value) {
            is String -> entry.put("type", "string").put("value", value)
            is Boolean -> entry.put("type", "boolean").put("value", value)
            is Int -> entry.put("type", "int").put("value", value)
            is Long -> entry.put("type", "long").put("value", value)
            is Float -> entry.put("type", "float").put("value", value)
            is Set<*> -> entry.put("type", "string_set").put("value", JSONArray(value.filterIsInstance<String>()))
            else -> error("Неподдерживаемый тип: $key")
        }
        values.put(key, entry)
    }
    return JSONObject().put("formatVersion", 1).put("preferences", values).toString(2)
}

private fun restoreSettingsBackup(ctx: android.content.Context, rawJson: String) {
    val root = JSONObject(rawJson)
    require(root.optInt("formatVersion") == 1) { "Неизвестный формат резервной копии" }
    val values = root.optJSONObject("preferences") ?: error("В файле отсутствуют настройки")
    val editor = ctx.getSharedPreferences("nexray_prefs", android.content.Context.MODE_PRIVATE).edit().clear()
    val keys = values.keys()
    while (keys.hasNext()) {
        val key = keys.next()
        val entry = values.getJSONObject(key)
        val value = entry.get("value")
        when (entry.getString("type")) {
            "string" -> editor.putString(key, value as String)
            "boolean" -> editor.putBoolean(key, value as Boolean)
            "int" -> editor.putInt(key, (value as Number).toInt())
            "long" -> editor.putLong(key, (value as Number).toLong())
            "float" -> editor.putFloat(key, (value as Number).toFloat())
            "string_set" -> {
                val arr = value as JSONArray
                val set = buildSet {
                    for (i in 0 until arr.length()) add(arr.getString(i))
                }
                editor.putStringSet(key, set)
            }
        }
    }
    check(editor.commit()) { "Не удалось применить резервную копию" }
}
