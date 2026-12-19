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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTabScreen(
    accent: Color,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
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

    var openSection by remember { mutableStateOf("") }
    var subScreen by remember { mutableStateOf<String?>(null) }

    var appRouteMode by remember { mutableStateOf(NexRayStore.getStr(ctx, "app_route_mode", "all")) }
    var selectedApps by remember { mutableStateOf(NexRayStore.getSelectedApps(ctx)) }
    var showAppsDialog by remember { mutableStateOf(false) }
    var showUrlSchemesSheet by remember { mutableStateOf(false) }

    var customRules by remember { mutableStateOf(NexRayStore.getCustomRules(ctx)) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var newRuleDomain by remember { mutableStateOf("") }
    var newRuleAction by remember { mutableStateOf("direct") }

    var pingProtocol by remember { mutableStateOf(NexRayStore.getStr(ctx, "ping_protocol", "xray_http")) }
    var pingDisplay by remember { mutableStateOf(NexRayStore.getStr(ctx, "ping_display", "ms")) }
    var pingUrl by remember { mutableStateOf(NexRayStore.getStr(ctx, "ping_url", "https://gstatic.com")) }
    var pingTimeout by remember { mutableIntStateOf(NexRayStore.getInt(ctx, "ping_timeout", 3)) }

    var autoBoot by remember { mutableStateOf(NexRayStore.getBool(ctx, "auto_boot", false)) }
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

    var ipMode by remember { mutableStateOf(NexRayStore.getStr(ctx, "ip_mode", "ipv4")) }
    var customDns by remember { mutableStateOf(NexRayStore.getStr(ctx, "custom_dns", "1.1.1.1")) }
    var mtuVal by remember { mutableIntStateOf(NexRayStore.getInt(ctx, "mtu_val", 1500)) }
    var proxyOnly by remember { mutableStateOf(NexRayStore.getBool(ctx, "proxy_only", false)) }
    var socksAuth by remember { mutableStateOf(NexRayStore.getBool(ctx, "socks_auth", false)) }
    var httpAuth by remember { mutableStateOf(NexRayStore.getBool(ctx, "http_auth", false)) }
    var blockUdp by remember { mutableStateOf(NexRayStore.getBool(ctx, "block_udp", false)) }
    var routeOnly by remember { mutableStateOf(NexRayStore.getBool(ctx, "route_only", false)) }
    var socksPort by remember { mutableStateOf(NexRayStore.getInt(ctx, "socks_port", 10808).toString()) }
    var socksUser by remember { mutableStateOf(NexRayStore.getSocksUser(ctx)) }
    var socksPass by remember { mutableStateOf(NexRayStore.getSocksPass(ctx)) }

    var showCustomDnsDialog by remember { mutableStateOf(false) }
    var showCustomMtuDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showLogsDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var disconnectOnLock by remember { mutableStateOf(NexRayStore.getBool(ctx, "disconnect_on_lock", false)) }
    var memoryMonitoring by remember { mutableStateOf(NexRayStore.getBool(ctx, "memory_monitoring", false)) }
    var sendHwid by remember { mutableStateOf(NexRayStore.getBool(ctx, "send_hwid", true)) }
    var amoledBlack by remember { mutableStateOf(NexRayStore.getBool(ctx, "amoled_black", false)) }
    var materialYou by remember { mutableStateOf(NexRayStore.getBool(ctx, "material_you", false)) }
    var connectionStyle by remember { mutableStateOf(NexRayStore.getStr(ctx, "connection_style", "classic")) }
    var pinPowerButton by remember { mutableStateOf(NexRayStore.getBool(ctx, "pin_power_button", false)) }
    var vibrationEnabled by remember { mutableStateOf(NexRayStore.getBool(ctx, "vibration_enabled", true)) }
    var tileServerStatus by remember { mutableStateOf(NexRayStore.getBool(ctx, "tile_server_status", true)) }
    var killSwitch by remember { mutableStateOf(NexRayStore.getBool(ctx, "kill_switch", false)) }
    var tunnelMode by remember { mutableStateOf(NexRayStore.getStr(ctx, "tunnel_mode", "tun_proxy")) }
    var routingMode by remember { mutableStateOf(NexRayStore.getStr(ctx, "routing_mode", "bypass_lan")) }
    var notificationSpeed by remember { mutableStateOf(NexRayStore.getBool(ctx, "notification_speed", false)) }
    var providerInterval by remember { mutableIntStateOf(NexRayStore.getInt(ctx, "provider_interval", 6)) }
    var updateAtStart by remember { mutableStateOf(NexRayStore.getBool(ctx, "update_at_start", false)) }
    var pingAtStart by remember { mutableStateOf(NexRayStore.getBool(ctx, "ping_at_start", false)) }
    var pingAtUpdate by remember { mutableStateOf(NexRayStore.getBool(ctx, "ping_at_update", false)) }
    var userAgent by remember { mutableStateOf(NexRayStore.getStr(ctx, "user_agent", "NexRay/1.0.0/android")) }
    var serverSort by remember { mutableStateOf(NexRayStore.getStr(ctx, "server_sort", "default")) }
    var sniffingEnabled by remember { mutableStateOf(NexRayStore.getBool(ctx, "sniffing_enabled", true)) }
    var excludedRoutes by remember { mutableStateOf(NexRayStore.getStr(ctx, "excluded_routes", "")) }
    var logRetention by remember { mutableStateOf(NexRayStore.getStr(ctx, "log_retention", "24h")) }
    var tempInput by remember { mutableStateOf("") }
    var tileMsg by remember { mutableStateOf("") }
    val backupExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                val json = createSettingsBackup(ctx)
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    ?: error("Не удалось открыть файл для записи")
            }.onSuccess {
                android.widget.Toast.makeText(ctx, "Резервная копия сохранена", android.widget.Toast.LENGTH_SHORT).show()
            }.onFailure {
                android.widget.Toast.makeText(ctx, "Ошибка экспорта: ${it.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    val backupImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                val json = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Не удалось открыть файл")
                restoreSettingsBackup(ctx, json)
            }.onSuccess {
                android.widget.Toast.makeText(ctx, "Резервная копия импортирована", android.widget.Toast.LENGTH_SHORT).show()
                (ctx as? Activity)?.recreate()
            }.onFailure {
                android.widget.Toast.makeText(ctx, "Ошибка импорта: ${it.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    if (subScreen != null) {
        val title = when (subScreen) {
            "appearance" -> "Оформление"
            "connection" -> "Соединение"
            "tunnel" -> "Туннель"
            "providers" -> "Настройки провайдеров"
            "backup" -> "Резервное копирование"
            "advanced" -> "Расширенные настройки"
            "about" -> "О приложении"
            else -> "Настройки"
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bg)
                .statusBarsPadding()
        ) {
            SettingsSubScreenHeader(title = title, accent = accent, onBack = { subScreen = null }) { subScreen = null }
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
                        SettingsSectionLabel("ТЕМА ПРИЛОЖЕНИЯ")
                        SettingsOptionCard(
                            options = listOf("system" to "Системная", "dark" to "Тёмная", "light" to "Светлая"),
                            selected = themeMode,
                            onSelected = onThemeModeChange
                        )
                        SettingsSwitchRow("AMOLED чёрный", "Чистый чёрный фон в тёмной теме", amoledBlack, accent) {
                            amoledBlack = it; NexRayStore.setBool(ctx, "amoled_black", it)
                            if (it) (ctx as? Activity)?.recreate()
                        }
                        if (Build.VERSION.SDK_INT >= 31) {
                            SettingsSwitchRow("Material You", "Использовать цвета обоев системы", materialYou, accent) {
                                materialYou = it; NexRayStore.setBool(ctx, "material_you", it)
                                (ctx as? Activity)?.recreate()
                            }
                        }
                        SettingsSectionLabel("СТИЛЬ ПОДКЛЮЧЕНИЯ")
                        SettingsOptionCard(
                            options = listOf("classic" to "Классический", "compact" to "Компактный"),
                            selected = connectionStyle,
                            onSelected = { connectionStyle = it; NexRayStore.setStr(ctx, "connection_style", it) }
                        )
                        SettingsSwitchRow("Закрепить кнопку подключения", "Показывать кнопку поверх списка", pinPowerButton, accent) {
                            pinPowerButton = it; NexRayStore.setBool(ctx, "pin_power_button", it)
                        }
                        SettingsSwitchRow("Вибрация", "Виброотклик при нажатиях", vibrationEnabled, accent) {
                            vibrationEnabled = it; NexRayStore.setBool(ctx, "vibration_enabled", it)
                            if (it) {
                                val vibrator = if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(VibratorManager::class.java))?.defaultVibrator else ctx.getSystemService(Vibrator::class.java)
                                if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
                            }
                        }
                    }
                    "connection" -> {
                        SettingsSectionLabel("ПЛИТКА В ШТОРКЕ")
                        SettingsSummaryCard(
                            icon = Icons.Default.AddToHomeScreen,
                            iconColor = Color(0xFF10B981),
                            title = "Добавить NexRay в шторку",
                            value = "Добавить",
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    ctx.getSystemService(StatusBarManager::class.java)?.requestAddTileService(
                                        ComponentName(ctx, NexRayTileService::class.java),
                                        "NexRay",
                                        Icon.createWithResource(ctx, android.R.drawable.ic_lock_lock),
                                        ctx.mainExecutor
                                    ) { res -> tileMsg = if (res == 1 || res == 2) "Плитка добавлена" else "Откройте шторку" }
                                }
                            }
                        )
                        SettingsSwitchRow("Сервер и статус", "Показывать сервер и состояние в плитке", tileServerStatus, accent) {
                            tileServerStatus = it; NexRayStore.setBool(ctx, "tile_server_status", it)
                        }
                        SettingsSectionLabel("ПОДКЛЮЧЕНИЕ")
                        SettingsSwitchRow("Автоподключение", "При запуске приложения", autoConnect, accent, onAutoConnectChange)
                        SettingsSwitchRow("Автоподключение при загрузке", "После включения устройства", autoBoot, accent) {
                            autoBoot = it; NexRayStore.setBool(ctx, "auto_boot", it)
                        }
                        SettingsSwitchRow("Kill Switch", "Блокировать интернет без туннеля", killSwitch, accent) {
                            killSwitch = it; NexRayStore.setBool(ctx, "kill_switch", it)
                        }
                        SettingsSwitchRow("Разрешить LAN подключения", "Исключить локальную сеть из туннеля", bypassLan, accent, onBypassLanChange)
                    }
                    "tunnel" -> {
                        SettingsSectionLabel("ОСНОВНЫЕ ПАРАМЕТРЫ")
                        SettingsOptionCard(
                            options = listOf("tun_proxy" to "TUN + Proxy", "tun" to "TUN Only", "proxy" to "Proxy Only"),
                            selected = tunnelMode,
                            onSelected = { tunnelMode = it; NexRayStore.setStr(ctx, "tunnel_mode", it); proxyOnly = it == "proxy"; NexRayStore.setBool(ctx, "proxy_only", proxyOnly) }
                        )
                        SettingsSectionLabel("МАРШРУТИЗАЦИЯ")
                        SettingsOptionCard(
                            options = listOf("global" to "Глобальный", "bypass_lan" to "Обход LAN", "bypass_ru" to "Обход РФ", "custom" to "Свои правила"),
                            selected = routingMode,
                            onSelected = { routingMode = it; NexRayStore.setStr(ctx, "routing_mode", it) }
                        )
                        SettingsSwitchRow("Скорость в уведомлении", "Показывать текущую скорость", notificationSpeed, accent) {
                            notificationSpeed = it; NexRayStore.setBool(ctx, "notification_speed", it)
                        }
                        SettingsSwitchRow("Держать устройство активным", "Удерживать wakelock", wakeLock, accent) {
                            wakeLock = it; NexRayStore.setBool(ctx, "wake_lock", it)
                        }
                        SettingsSwitchRow("Фрагментирование", "Обход DPI через фрагментацию TLS", useFragment, accent) {
                            useFragment = it; NexRayStore.setBool(ctx, "use_fragment", it)
                        }
                        if (useFragment) {
                            SettingsOptionCard(listOf("tlshello" to "tlshello", "1-3" to "1-3", "1-2" to "1-2"), fragPackets) {
                                fragPackets = it; NexRayStore.setStr(ctx, "frag_packets", it)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(value = fragLen, onValueChange = { fragLen = it; NexRayStore.setStr(ctx, "frag_len", it) }, label = { Text("Length") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = fragInt, onValueChange = { fragInt = it; NexRayStore.setStr(ctx, "frag_int", it) }, label = { Text("Interval") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                        }
                        SettingsSwitchRow("Мультиплексирование (Mux)", "Объединение соединений", useMux, accent) {
                            useMux = it; NexRayStore.setBool(ctx, "use_mux", it)
                        }
                        SettingsSectionLabel("ТИП IP")
                        SettingsOptionCard(listOf("auto" to "Авто", "ipv4" to "IPv4", "ipv6" to "IPv6"), ipMode) {
                            ipMode = it; NexRayStore.setStr(ctx, "ip_mode", it)
                        }
                        SettingsSectionLabel("DNS")
                        SettingsOptionCard(listOf("cf_google" to "Cloudflare + Google", "system" to "Системный", "custom" to "Свой"), dnsMode) { onDnsModeChange(it) }
                        SettingsSectionLabel("MTU ТУННЕЛЯ")
                        SettingsOptionCard(listOf("1500" to "1500", "1420" to "1420", "1380" to "1380", "1280" to "1280"), mtuVal.toString()) {
                            val v = it.toIntOrNull() ?: 1500; mtuVal = v; NexRayStore.setInt(ctx, "mtu_val", v)
                        }
                        SettingsSectionLabel("ПРОКСИ И ПОРТЫ")
                        SettingsSwitchRow("Скрыть значок (proxy-only)", "Локальный SOCKS5/HTTP без VPN", proxyOnly, accent) {
                            proxyOnly = it; NexRayStore.setBool(ctx, "proxy_only", it)
                        }
                        SettingsSwitchRow("Блокировать UDP", "Отключить UDP-трафик", blockUdp, accent) {
                            blockUdp = it; NexRayStore.setBool(ctx, "block_udp", it)
                        }
                        SettingsSwitchRow("Маршрутизация по домену (routeOnly)", "Использовать SNI/Host", routeOnly, accent) {
                            routeOnly = it; NexRayStore.setBool(ctx, "route_only", it)
                        }
                        SettingsCredentialCard("SOCKS5 авторизация", socksAuth, socksUser, socksPass, socksPort, accent, clipboard) {
                            socksAuth = it; NexRayStore.setBool(ctx, "socks_auth", it)
                        }
                        SettingsCredentialCard("HTTP-прокси авторизация", httpAuth, socksUser, socksPass, socksPort, accent, clipboard) {
                            httpAuth = it; NexRayStore.setBool(ctx, "http_auth", it)
                        }
                        TextButton(onClick = {
                            NexRayStore.resetSocksAuth(ctx)
                            socksUser = NexRayStore.getSocksUser(ctx); socksPass = NexRayStore.getSocksPass(ctx)
                        }) { Text("Сбросить логин/пароль", color = accent) }
                    }
                    "providers" -> {
                        SettingsSwitchRow("Автообновление", "Автоматически обновлять подписки", autoUpdateSub, accent, onAutoUpdateChange)
                        SettingsOptionCard(listOf("2" to "2ч", "6" to "6ч", "12" to "12ч", "24" to "24ч"), providerInterval.toString()) {
                            providerInterval = it.toIntOrNull() ?: 6
                            NexRayStore.setInt(ctx, "provider_interval", providerInterval)
                        }
                        SettingsSwitchRow("Обновлять при запуске", "Проверять подписки при запуске", updateAtStart, accent) {
                            updateAtStart = it; NexRayStore.setBool(ctx, "update_at_start", it)
                        }
                        SettingsSwitchRow("Пинг при запуске", "Проверять все серверы после запуска", pingAtStart, accent) {
                            pingAtStart = it; NexRayStore.setBool(ctx, "ping_at_start", it)
                        }
                        SettingsSwitchRow("Пинг при обновлении", "Проверять после обновления подписки", pingAtUpdate, accent) {
                            pingAtUpdate = it; NexRayStore.setBool(ctx, "ping_at_update", it)
                        }
                        SettingsSwitchRow("Отправлять HWID", "Передавать идентификатор устройства", sendHwid, accent) {
                            sendHwid = it; NexRayStore.setBool(ctx, "send_hwid", it)
                        }
                        SettingsSectionLabel("USER-AGENT")
                        OutlinedTextField(
                            value = userAgent,
                            onValueChange = { userAgent = it; NexRayStore.setStr(ctx, "user_agent", it) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        SettingsSectionLabel("СОРТИРОВКА СПИСКА СЕРВЕРОВ")
                        SettingsOptionCard(
                            listOf("default" to "По умолчанию", "ping" to "По пингу", "name" to "По имени"),
                            serverSort
                        ) { serverSort = it; NexRayStore.setStr(ctx, "server_sort", it) }
                    }
                    "backup" -> {
                        SettingsSectionLabel("СОЗДАТЬ РЕЗЕРВНУЮ КОПИЮ")
                        SettingsSummaryCard(Icons.Default.FileUpload, Color(0xFF10B981), "Экспортировать", "Файл") {
                            backupExportLauncher.launch("nexray-backup.json")
                        }
                        SettingsSummaryCard(Icons.Default.Link, accent, "Копировать ссылку", "Ссылка") {
                            runCatching {
                                val json = createSettingsBackup(ctx)
                                clipboard.setText(AnnotatedString(json))
                            }.onSuccess {
                                android.widget.Toast.makeText(ctx, "Резервная копия скопирована", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        SettingsSectionLabel("ВОССТАНОВИТЬ")
                        SettingsSummaryCard(Icons.Default.FileDownload, Color(0xFF38BDF8), "Выбрать файл", "JSON") {
                            backupImportLauncher.launch("application/json")
                        }
                    }
                    "advanced" -> {
                        SettingsSwitchRow("Анализ трафика", "Sniffing для определения протоколов", sniffingEnabled, accent) {
                            sniffingEnabled = it; NexRayStore.setBool(ctx, "sniffing_enabled", it)
                        }
                        SettingsSectionLabel("ИСКЛЮЧЁННЫЕ МАРШРУТЫ")
                        OutlinedTextField(
                            value = excludedRoutes,
                            onValueChange = { excludedRoutes = it; NexRayStore.setStr(ctx, "excluded_routes", it) },
                            placeholder = { Text("10.0.0.0/8, 192.168.0.0/16") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        SettingsSectionLabel("ХРАНЕНИЕ ЛОГОВ")
                        SettingsOptionCard(
                            listOf("1h" to "1 час", "6h" to "6 часов", "24h" to "24 часа", "7d" to "7 дней"),
                            logRetention
                        ) { logRetention = it; NexRayStore.setStr(ctx, "log_retention", it) }
                    }
                    "about" -> {
                        SettingsSectionLabel("ИНФОРМАЦИЯ")
                        SettingsInfoCard(
                            listOf(
                                "Версия приложения" to "1.0.0",
                                "Версия Xray-core" to "NexRay Core"
                            )
                        )
                        SettingsSectionLabel("ССЫЛКИ")
                        SettingsSummaryCard(Icons.Default.Policy, palette.textSecondary, "Политика конфиденциальности", "Открыть") {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com"))) }
                        }
                        SettingsSummaryCard(Icons.Default.Send, Color(0xFF38BDF8), "Telegram", "@NexRayCore") {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/NexRayCore"))) }
                        }
                        SettingsSectionLabel("УСТРОЙСТВО")
                        SettingsInfoCard(
                            listOf(
                                "Версия ОС" to Build.VERSION.RELEASE,
                                "Модель" to "${Build.MANUFACTURER} ${Build.MODEL}",
                                "HWID" to hwid
                            )
                        )
                        Button(onClick = { clipboard.setText(AnnotatedString(hwid)) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Копировать HWID")
                        }
                    }
                }
                Spacer(Modifier.height(110.dp))
            }
        }
    } else {
        Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("Настройки", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)

        SettingsSectionLabel("ПРОКСИ ПО ПРИЛОЖЕНИЯМ")
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                SettingsSummaryRow(
                    icon = Icons.Default.Apps,
                    iconColor = Color(0xFF4F8EF7),
                    title = "Прокси по приложениям",
                    value = when (appRouteMode) { "include" -> "Прокси"; "exclude" -> "Обход"; else -> "Выкл" },
                    onClick = { showAppsDialog = true }
                )
                HorizontalDivider(color = palette.stroke)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    listOf("all" to "Выкл", "include" to "Прокси", "exclude" to "Обход").forEach { (key, label) ->
                        FilterChip(
                            selected = appRouteMode == key,
                            onClick = { appRouteMode = key; NexRayStore.setStr(ctx, "app_route_mode", key) },
                            label = { Text(label, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        SettingsSectionLabel("ОФОРМЛЕНИЕ")
        SettingsSummaryCard(
            icon = if (themeMode == "light") Icons.Default.LightMode else Icons.Default.DarkMode,
            iconColor = Color(0xFFEAB308),
            title = "Оформление",
            value = when (themeMode) { "light" -> "Светлая"; "system" -> "Системная"; else -> "Тёмная" },
            onClick = { subScreen = "appearance" }
        )

        ExpandableSettingsGroup(
            category = "СОЕДИНЕНИЕ",
            icon = Icons.Default.SyncAlt,
            accent = Color(0xFF10B981),
            title = "Соединение",
            subtitle = "Настроить",
            expanded = openSection == "connect",
            onToggle = { subScreen = "connection" }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val sbm = ctx.getSystemService(StatusBarManager::class.java)
                        sbm?.requestAddTileService(
                            ComponentName(ctx, NexRayTileService::class.java),
                            "NexRay",
                            Icon.createWithResource(ctx, android.R.drawable.ic_lock_lock),
                            ctx.mainExecutor
                        ) { res -> tileMsg = if (res == 1 || res == 2) "Плитка добавлена" else "Откройте шторку и добавьте NexRay" }
                    } else {
                        tileMsg = "Опустите верхнюю шторку телефона и добавьте плитку NexRay"
                    }
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Добавить NexRay в шторку", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(tileMsg.ifEmpty { "Быстрое включение без открытия приложения" }, color = if (tileMsg.isNotEmpty()) accent else palette.textSecondary, fontSize = 12.sp)
                }
                Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Автоподключение", "Подключаться при запуске приложения", autoConnect, accent, onAutoConnectChange)
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Автозапуск при загрузке", "Подключаться после включения устройства", autoBoot, accent) {
                autoBoot = it; NexRayStore.setBool(ctx, "auto_boot", it)
            }
        }
        ExpandableSettingsGroup(
            category = "ТУННЕЛЬ",
            icon = Icons.Default.AltRoute,
            accent = Color(0xFF2DD4BF),
            title = "Туннель",
            subtitle = "Настроить",
            expanded = openSection == "routing",
            onToggle = { subScreen = "tunnel" }
        ) {
            SimpleSwitchRow("Обход сайтов РФ (.ru / .рф)", "Банки и Госуслуги работают напрямую", bypassRu, accent, onBypassRuChange)
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Разрешить LAN подключения", "Исключить локальную сеть из туннеля", bypassLan, accent, onBypassLanChange)
            HorizontalDivider(color = palette.stroke)

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Свои правила доменов и IP", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Напрямую, через VPN или блокировка", color = palette.textSecondary, fontSize = 12.sp)
                }
                IconButton(onClick = { newRuleDomain = ""; newRuleAction = "direct"; showAddRuleDialog = true }) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = "Добавить правило", tint = accent)
                }
            }

            if (customRules.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    customRules.forEachIndexed { idx, (domain, action) ->
                        val actionTitle = when (action) {
                            "block" -> "Блок"
                            "proxy" -> "VPN"
                            else -> "Напрямую"
                        }
                        val actionColor = when (action) {
                            "block" -> Color(0xFFEF5350)
                            "proxy" -> Color(0xFF3B82F6)
                            else -> Color(0xFF10B981)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.bg)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(domain, color = palette.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Surface(color = actionColor.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                                Text(actionTitle, color = actionColor, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                            }
                            IconButton(
                                onClick = {
                                    val updated = customRules.toMutableList().apply { removeAt(idx) }
                                    customRules = updated
                                    NexRayStore.saveCustomRules(ctx, updated)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
                ExpandableSettingsGroup(
                    category = "ПРОВАЙДЕРЫ",
                    icon = Icons.Default.Refresh,
                    accent = Color(0xFF38BDF8),
                    title = "Настройки провайдеров",
                    subtitle = if (autoUpdateSub) "Авто" else "Вручную",
                    expanded = openSection == "providers",
                    onToggle = { subScreen = "providers" }
                ) {
                    SimpleSwitchRow("Автообновление подписок", "Обновлять серверы при открытии NexRay", autoUpdateSub, accent, onAutoUpdateChange)
                    HorizontalDivider(color = palette.stroke)
                    SimpleSwitchRow(
                        "Отправлять HWID",
                        "Идентификатор устройства для подписок",
                        sendHwid,
                        accent
                    ) {
                        sendHwid = it
                        NexRayStore.setBool(ctx, "send_hwid", it)
                    }
                    HorizontalDivider(color = palette.stroke)
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { clipboard.setText(AnnotatedString(hwid)) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("HWID устройства", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(hwid, color = palette.textSecondary, fontSize = 12.sp)
                        }
                        Icon(Icons.Default.ContentCopy, contentDescription = "Копировать HWID", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
        ExpandableSettingsGroup(
            category = "",
            icon = Icons.Default.Speed,
            accent = Color(0xFF38BDF8),
            title = "Настройки пинга",
            subtitle = pingUrl,
            expanded = openSection == "ping",
            onToggle = { openSection = if (openSection == "ping") "" else "ping" }
        ) {
            Text("Протокол пинга", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            listOf(
                Triple("xray_http", "Xray HTTP GET", "Реальная задержка через туннель (рекомендуется)"),
                Triple("tcp", "TCP Connect", "Быстрая проверка TCP-порта сервера"),
                Triple("icmp", "ICMP Ping", "Классический сетевой пинг хоста")
            ).forEach { (key, title, sub) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { pingProtocol = key; NexRayStore.setStr(ctx, "ping_protocol", key) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = pingProtocol == key,
                        onClick = { pingProtocol = key; NexRayStore.setStr(ctx, "ping_protocol", key) },
                        colors = RadioButtonDefaults.colors(selectedColor = accent)
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(sub, color = palette.textSecondary, fontSize = 12.sp)
                    }
                }
            }

            HorizontalDivider(color = palette.stroke)
            Text("Отображение пинга", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("ms" to "Цифры", "bars" to "Шкала", "both" to "Оба", "dot" to "Точка").forEach { (k, lbl) ->
                    FilterChip(
                        selected = pingDisplay == k,
                        onClick = { pingDisplay = k; NexRayStore.setStr(ctx, "ping_display", k) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.18f),
                            selectedLabelColor = palette.textPrimary
                        ),
                        label = { Text(lbl, fontSize = 11.sp, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = palette.stroke)
            Text("URL для теста", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            OutlinedTextField(
                value = pingUrl,
                onValueChange = { pingUrl = it; NexRayStore.setStr(ctx, "ping_url", it) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(
                    "Google" to "https://gstatic.com",
                    "Cloudflare" to "https://cloudflare.com",
                    "Apple" to "https://apple.com"
                ).forEach { (name, url) ->
                    FilterChip(
                        selected = pingUrl == url,
                        onClick = { pingUrl = url; NexRayStore.setStr(ctx, "ping_url", url) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.18f),
                            selectedLabelColor = palette.textPrimary
                        ),
                        label = { Text(name, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = palette.stroke)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Таймаут проверки", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                IconButton(
                    onClick = {
                        if (pingTimeout > 1) {
                            pingTimeout -= 1
                            NexRayStore.setInt(ctx, "ping_timeout", pingTimeout)
                        }
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.Remove, contentDescription = null, tint = accent)
                }
                Text("$pingTimeout сек", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp))
                IconButton(
                    onClick = {
                        if (pingTimeout < 15) {
                            pingTimeout += 1
                            NexRayStore.setInt(ctx, "ping_timeout", pingTimeout)
                        }
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = accent)
                }
            }
        }
                ExpandableSettingsGroup(
                    category = "ПРОИЗВОДИТЕЛЬНОСТЬ",
            icon = Icons.Default.Tune,
                    accent = Color(0xFFA78BFA),
                    title = "Расширенные настройки",
                    subtitle = "Xray Core",
            expanded = openSection == "xray",
                    onToggle = { subScreen = "advanced" }
        ) {
            SimpleSwitchRow("Держать устройство активным", "Удерживать WakeLock (Xiaomi / HyperOS)", wakeLock, accent) {
                wakeLock = it; NexRayStore.setBool(ctx, "wake_lock", it)
            }
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Фрагментация пакетов", "Обход DPI через фрагментацию TLS", useFragment, accent) {
                useFragment = it; NexRayStore.setBool(ctx, "use_fragment", it)
            }
            if (useFragment) {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.bg).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Packets", color = palette.textSecondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("tlshello", "1-3", "1-2").forEach { pkt ->
                            FilterChip(
                                selected = fragPackets == pkt,
                                onClick = { fragPackets = pkt; NexRayStore.setStr(ctx, "frag_packets", pkt) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.18f),
                                    selectedLabelColor = palette.textPrimary
                                ),
                                label = { Text(pkt, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = fragLen,
                            onValueChange = { fragLen = it; NexRayStore.setStr(ctx, "frag_len", it) },
                            label = { Text("Length", fontSize = 11.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = fragInt,
                            onValueChange = { fragInt = it; NexRayStore.setStr(ctx, "frag_int", it) },
                            label = { Text("Interval", fontSize = 11.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    SimpleSwitchRow("Noises", "Ложные пакеты перед данными", useNoises, accent) {
                        useNoises = it; NexRayStore.setBool(ctx, "use_noises", it)
                    }
                }
            }

            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Мультиплексирование (Mux)", "Объединение соединений в один канал", useMux, accent) {
                useMux = it; NexRayStore.setBool(ctx, "use_mux", it)
            }
            if (useMux) {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.bg).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = muxConc,
                            onValueChange = { v ->
                                muxConc = v.filter { it.isDigit() }.take(3)
                                muxConc.toIntOrNull()?.let { if (it > 0) NexRayStore.setInt(ctx, "mux_conc", it) }
                            },
                            label = { Text("Concurrency", fontSize = 11.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = muxXudpConc,
                            onValueChange = { v ->
                                muxXudpConc = v.filter { it.isDigit() }.take(3)
                                muxXudpConc.toIntOrNull()?.let { if (it > 0) NexRayStore.setInt(ctx, "mux_xudp_conc", it) }
                            },
                            label = { Text("XUDP Concurrency", fontSize = 11.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("XUDP Proxy UDP443", color = palette.textSecondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("reject", "allow", "skip").forEach { mode ->
                            FilterChip(
                                selected = muxUdp443 == mode,
                                onClick = { muxUdp443 = mode; NexRayStore.setStr(ctx, "mux_udp443", mode) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.18f),
                                    selectedLabelColor = palette.textPrimary
                                ),
                                label = { Text(mode, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Маршрутизация по домену (routeOnly)", "Использовать SNI/Host для выбора маршрута", routeOnly, accent) {
                routeOnly = it; NexRayStore.setBool(ctx, "route_only", it)
            }
            HorizontalDivider(color = palette.stroke)
            Text("Тип IP", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("ipv4" to "IPv4", "ipv6" to "IPv6", "auto" to "Авто").forEach { (k, label) ->
                    FilterChip(
                        selected = ipMode == k,
                        onClick = { ipMode = k; NexRayStore.setStr(ctx, "ip_mode", k) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.18f),
                            selectedLabelColor = palette.textPrimary
                        ),
                        label = { Text(label, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            HorizontalDivider(color = palette.stroke)
            Text("MTU туннеля: $mtuVal", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(1500 to "Авто", 1420 to "1420", 1380 to "1380", 1280 to "1280").forEach { (v, lbl) ->
                    FilterChip(
                        selected = mtuVal == v,
                        onClick = { mtuVal = v; NexRayStore.setInt(ctx, "mtu_val", v) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.18f),
                            selectedLabelColor = palette.textPrimary
                        ),
                        label = { Text(lbl, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
                IconButton(onClick = { tempInput = mtuVal.toString(); showCustomMtuDialog = true }) {
                    Icon(Icons.Default.Edit, contentDescription = "Свой MTU", tint = accent, modifier = Modifier.size(18.dp))
                }
            }
        }
                val dnsSubtitle = when (dnsMode) {
            "cf_google" -> "Cloudflare + Google"
            "google" -> "Google DNS"
            "quad9" -> "Quad9"
            "adguard" -> "AdGuard DNS"
            "custom" -> "Свой: $customDns"
                    "system" -> "Системный DNS"
            else -> "Cloudflare DNS"
        }
        ExpandableSettingsGroup(
            category = "",
            icon = Icons.Default.Dns,
            accent = accent,
            title = "DNS и DoH",
            subtitle = dnsSubtitle,
            expanded = openSection == "dns",
            onToggle = { openSection = if (openSection == "dns") "" else "dns" }
        ) {
            listOf(
                Triple("system", "Системный DNS", "DNS-серверы активной сети"),
                Triple("cf_google", "Cloudflare + Google", "1.1.1.1, 8.8.8.8"),
                Triple("cloudflare", "Cloudflare DNS", "1.1.1.1, 1.0.0.1"),
                Triple("google", "Google DNS", "8.8.8.8, 8.8.4.4"),
                Triple("quad9", "Quad9", "9.9.9.9, 149.112.112.112"),
                Triple("adguard", "AdGuard DNS", "94.140.14.14 (блокировка рекламы)"),
                Triple("custom", "Свой DNS", customDns)
            ).forEach { (key, title, sub) ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (key == "custom") { tempInput = customDns; showCustomDnsDialog = true }
                        else onDnsModeChange(key)
                    }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = dnsMode == key, onClick = {
                        if (key == "custom") { tempInput = customDns; showCustomDnsDialog = true }
                        else onDnsModeChange(key)
                    }, colors = RadioButtonDefaults.colors(selectedColor = accent))
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(sub, color = palette.textSecondary, fontSize = 12.sp)
                    }
                    if (key == "custom") Icon(Icons.Default.Edit, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
            }
        }

        ExpandableSettingsGroup(
            category = "",
            icon = Icons.Default.Security,
            accent = accent,
            title = "Локальные прокси",
            subtitle = "Порт $socksPort, proxy-only, UDP, авторизация",
            expanded = openSection == "proxy",
            onToggle = { openSection = if (openSection == "proxy") "" else "proxy" }
        ) {
            SimpleSwitchRow("Скрыть значок (proxy-only)", "Локальный SOCKS5/HTTP без системного VPN", proxyOnly, accent) {
                proxyOnly = it; NexRayStore.setBool(ctx, "proxy_only", it)
            }
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Блокировать UDP", "Отключить UDP-трафик и QUIC", blockUdp, accent) {
                blockUdp = it; NexRayStore.setBool(ctx, "block_udp", it)
            }
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("SOCKS5 авторизация", "Защита локального прокси 127.0.0.1", socksAuth, accent) {
                socksAuth = it; NexRayStore.setBool(ctx, "socks_auth", it)
            }
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("HTTP-прокси авторизация", "Защитить HTTP-прокси тем же паролем", httpAuth, accent) {
                httpAuth = it; NexRayStore.setBool(ctx, "http_auth", it)
            }

            if (socksAuth || httpAuth || proxyOnly) {
                HorizontalDivider(color = palette.stroke)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Логин: $socksUser", color = palette.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { clipboard.setText(AnnotatedString(socksUser)) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Пароль: $socksPass", color = palette.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { clipboard.setText(AnnotatedString(socksPass)) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Адрес: 127.0.0.1  •  Порт:", color = palette.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = socksPort,
                        onValueChange = { v ->
                            socksPort = v.filter { it.isDigit() }.take(5)
                            socksPort.toIntOrNull()?.let { if (it in 1024..65530) NexRayStore.setInt(ctx, "socks_port", it) }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.width(92.dp)
                    )
                }
                TextButton(onClick = {
                    NexRayStore.resetSocksAuth(ctx)
                    socksUser = NexRayStore.getSocksUser(ctx)
                    socksPass = NexRayStore.getSocksPass(ctx)
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Сбросить логин/пароль", color = accent, fontSize = 12.sp)
                }
            }
        }
        SettingsSectionLabel("ПРИЛОЖЕНИЕ")
        SettingsSummaryCard(
            icon = Icons.Default.Info,
            iconColor = Color(0xFFA78BFA),
            title = "О приложении",
            value = "NexRay v1.0.0",
            onClick = { subScreen = "about" }
        )
        SettingsSummaryCard(
            icon = Icons.Default.Link,
            iconColor = Color(0xFF4F8EF7),
            title = "Схемы URL-адресов",
            value = "nexray://",
            onClick = { showUrlSchemesSheet = true }
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                SettingsSummaryRow(
                    Icons.Default.FileUpload,
                    Color(0xFF10B981),
                    "Резервное копирование",
                    "Экспорт",
                    { subScreen = "backup" }
                )
                HorizontalDivider(color = palette.stroke)
                SettingsSummaryRow(
                    Icons.Default.FileDownload,
                    Color(0xFF38BDF8),
                    "Импорт конфигурации",
                    "JSON",
                    { backupImportLauncher.launch("application/json") }
                )
            }
        }
        SettingsSummaryCard(
            icon = Icons.Default.Send,
            iconColor = Color(0xFF38BDF8),
            title = "Сообщество Telegram",
            value = "t.me/NexRayCore",
            onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/NexRayCore"))) }
                    .onFailure { android.widget.Toast.makeText(ctx, "Не удалось открыть Telegram", android.widget.Toast.LENGTH_SHORT).show() }
            }
        )
        SettingsSummaryCard(
            icon = Icons.Default.Security,
            iconColor = palette.textSecondary,
            title = "Политика конфиденциальности",
            value = "Открыть",
            onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com"))) }
                    .onFailure { android.widget.Toast.makeText(ctx, "Не удалось открыть ссылку", android.widget.Toast.LENGTH_SHORT).show() }
            }
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = palette.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SimpleSwitchRow("Отключать при блокировке", "Разрывать при блокировке экрана", disconnectOnLock, accent) {
                    disconnectOnLock = it
                    NexRayStore.setBool(ctx, "disconnect_on_lock", it)
                }
                HorizontalDivider(color = palette.stroke)
                SimpleSwitchRow("Мониторинг памяти", "Показывать на главном экране", memoryMonitoring, accent) {
                    memoryMonitoring = it
                    NexRayStore.setBool(ctx, "memory_monitoring", it)
                }
            }
        }

        SettingsSectionLabel("ОТЛАДКА")
        SettingsSummaryCard(
            icon = Icons.Default.BugReport,
            iconColor = Color(0xFF38BDF8),
            title = "Логи туннеля",
            value = "Просмотр",
            onClick = { showLogsDialog = true }
        )

        Button(
            onClick = { showResetDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A1519)),
            shape = RoundedCornerShape(18.dp),
            elevation = ButtonDefaults.buttonElevation(0.dp),
            modifier = Modifier.fillMaxWidth().height(54.dp)
        ) {
            Text("Сбросить настройки", color = Color(0xFFF87171), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "NexRay • Версия 1.0.0",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Ядро Xray-core",
                color = palette.textSecondary.copy(alpha = 0.75f),
                fontSize = 11.sp
            )
        }
        Spacer(
            Modifier.height(
                110.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            )
        )
    }
    }

    if (showThemeDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Оформление", color = palette.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    listOf("dark" to "Тёмная", "light" to "Светлая", "system" to "Системная").forEach { (mode, label) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                onThemeModeChange(mode)
                                showThemeDialog = false
                            }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themeMode == mode,
                                onClick = {
                                    onThemeModeChange(mode)
                                    showThemeDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = accent)
                            )
                            Text(label, color = palette.textPrimary, fontSize = 14.sp)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showAboutDialog = false },
            title = { Text("NexRay v1.0.0", color = palette.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = { Text("Клиент VPN на базе Xray Core.", color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("Закрыть", color = accent)
                }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showResetDialog = false },
            title = { Text("Сбросить настройки?", color = palette.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = { Text("Будут удалены все серверы, подписки и сохранённые настройки. Это действие нельзя отменить.", color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    onClearAll()
                    ctx.getSharedPreferences("nexray_prefs", android.content.Context.MODE_PRIVATE)
                        .edit().clear().apply()
                    (ctx as? Activity)?.recreate()
                }) {
                    Text("Сбросить всё", color = Color(0xFFF87171), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Отмена", color = palette.textSecondary)
                }
            }
        )
    }

    if (showLogsDialog) {
        val logs = remember { NexRayStore.getTunnelLogs(ctx) }
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showLogsDialog = false },
            title = { Text("Логи туннеля", color = palette.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                if (logs.isEmpty()) {
                    Text("Записей пока нет. Ошибки подключения отображаются системным уведомлением.", color = palette.textSecondary)
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        logs.forEach { line ->
                            Text(line, color = palette.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { NexRayStore.clearTunnelLogs(ctx); showLogsDialog = false }) {
                    Text("Очистить", color = accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogsDialog = false }) {
                    Text("Закрыть", color = palette.textSecondary)
                }
            }
        )
    }

    if (showCustomDnsDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showCustomDnsDialog = false },
            title = { Text("Свой DNS (через запятую)", color = palette.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = { OutlinedTextField(value = tempInput, onValueChange = { tempInput = it }, singleLine = true, shape = RoundedCornerShape(12.dp)) },
            confirmButton = {
                TextButton(onClick = {
                    customDns = tempInput.trim().ifEmpty { "1.1.1.1" }
                    NexRayStore.setStr(ctx, "custom_dns", customDns)
                    onDnsModeChange("custom")
                    showCustomDnsDialog = false
                }) { Text("Сохранить", color = accent, fontWeight = FontWeight.SemiBold) }
            }
        )
    }

    if (showCustomMtuDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showCustomMtuDialog = false },
            title = { Text("Свой MTU (1280–1500)", color = palette.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = { OutlinedTextField(value = tempInput, onValueChange = { tempInput = it.filter { c -> c.isDigit() } }, singleLine = true, shape = RoundedCornerShape(12.dp)) },
            confirmButton = {
                TextButton(onClick = {
                    val v = (tempInput.toIntOrNull() ?: 1500).coerceIn(1280, 1500)
                    mtuVal = v; NexRayStore.setInt(ctx, "mtu_val", v)
                    showCustomMtuDialog = false
                }) { Text("Сохранить", color = accent, fontWeight = FontWeight.SemiBold) }
            }
        )
    }

    if (showAddRuleDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Новое правило сайта / IP", color = palette.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newRuleDomain,
                        onValueChange = { newRuleDomain = it },
                        placeholder = { Text("youtube.com или 192.168.1.0/24", fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("direct" to "Напрямую", "proxy" to "VPN", "block" to "Блок").forEach { (act, lbl) ->
                            FilterChip(
                                selected = newRuleAction == act,
                                onClick = { newRuleAction = act },
                                label = { Text(lbl, fontSize = 11.sp, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newRuleDomain.trim()
                    if (clean.isNotEmpty()) {
                        val updated = customRules + (clean to newRuleAction)
                        customRules = updated
                        NexRayStore.saveCustomRules(ctx, updated)
                    }
                    showAddRuleDialog = false
                }) { Text("Добавить", color = accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) { Text("Отмена", color = palette.textSecondary) }
            }
        )
    }
        if (showAppsDialog) {
        var appSearch by remember { mutableStateOf("") }
        var showSystem by remember { mutableStateOf(false) }
        val installedApps = remember(showSystem) {
            val pm = ctx.packageManager
            pm.getInstalledApplications(0)
                .filter { info ->
                    info.packageName != ctx.packageName &&
                        (showSystem || (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0)
                }
                .map { info ->
                    val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
                    val iconBmp = runCatching { pm.getApplicationIcon(info).toBitmap(72, 72).asImageBitmap() }.getOrNull()
                    Triple(label, info.packageName, iconBmp)
                }
                .sortedWith(
                    compareByDescending<Triple<String, String, ImageBitmap?>> { it.second in selectedApps }
                        .thenBy { it.first.lowercase() }
                )
        }
        val filteredApps = remember(installedApps, appSearch) {
            if (appSearch.isBlank()) installedApps
            else installedApps.filter {
                it.first.contains(appSearch, ignoreCase = true) || it.second.contains(appSearch, ignoreCase = true)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showAppsDialog = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.85f)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Приложения (${selectedApps.size})",
                        color = palette.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedApps.isNotEmpty()) {
                        TextButton(onClick = {
                            selectedApps = emptySet()
                            NexRayStore.setSelectedApps(ctx, emptySet())
                        }) {
                            Text("Сбросить", color = Color(0xFFEF5350), fontSize = 13.sp)
                        }
                    }
                    TextButton(onClick = { showAppsDialog = false }) {
                        Text("Готово", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                OutlinedTextField(
                    value = appSearch,
                    onValueChange = { appSearch = it },
                    placeholder = { Text("Поиск по названию или пакету...", color = palette.textSecondary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(19.dp)) },
                    trailingIcon = {
                        if (appSearch.isNotEmpty()) {
                            IconButton(onClick = { appSearch = "" }) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { showSystem = !showSystem }) {
                    Checkbox(checked = showSystem, onCheckedChange = { showSystem = it })
                    Text("Показывать системные приложения", color = palette.textSecondary, fontSize = 13.sp)
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filteredApps, key = { it.second }) { (label, pkg, iconBmp) ->
                        val checked = pkg in selectedApps
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (checked) accent.copy(alpha = if (palette.isDark) 0.16f else 0.08f) else palette.bg)
                                .border(
                                    width = if (checked) 1.5.dp else 1.dp,
                                    color = if (checked) accent.copy(alpha = 0.5f) else palette.stroke,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    val updated = if (checked) selectedApps - pkg else selectedApps + pkg
                                    selectedApps = updated
                                    NexRayStore.setSelectedApps(ctx, updated)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (iconBmp != null) {
                                Image(
                                    bitmap = iconBmp,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(9.dp))
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).background(accent.copy(alpha = 0.12f))
                                ) {
                                    Icon(Icons.Default.Android, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(pkg, color = palette.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Checkbox(checked = checked, onCheckedChange = null)
                        }
                    }
                }
            }
        }
    }
        if (showUrlSchemesSheet) {
        var copiedScheme by remember { mutableStateOf("") }
        val schemes = listOf(
            Triple("nexray://connect", "Открыть приложение и подключить VPN", "Используется для автоматического подключения из Tasker или ярлыков"),
            Triple("nexray://disconnect", "Отключить текущее VPN-соединение", "Завершает активную сессию туннеля"),
            Triple("nexray://toggle", "Переключить состояние VPN", "Включает туннель, если отключён, и отключает, если активен"),
            Triple("nexray://add/{url}", "Добавить подписку или конфигурацию", "Например: nexray://add/https://example.com"),
            Triple("nexray://import/{base64}", "Импортировать конфигурацию в Base64", "Декодирует строку Base64 и добавляет серверы в список"),
            Triple("nexray://routing/add/{base64}", "Добавить правила маршрутизации", "Импорт правил в формате domain|direct в Base64")
        )

        ModalBottomSheet(
            onDismissRequest = { showUrlSchemesSheet = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Схемы URL-адресов",
                    color = palette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Нажмите на команду, чтобы скопировать её для автоматизации",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp)
                ) {
                    items(schemes) { (uriText, title, desc) ->
                        val isCopied = copiedScheme == uriText
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.bg)
                                .border(1.dp, palette.stroke, RoundedCornerShape(16.dp))
                                .clickable {
                                    clipboard.setText(AnnotatedString(uriText))
                                    copiedScheme = uriText
                                }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = uriText,
                                    color = accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = "Копировать",
                                    tint = if (isCopied) Color(0xFF10B981) else palette.textSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Text(title, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(desc, color = palette.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSubScreenHeader(
    title: String,
    accent: Color,
    onBack: () -> Unit,
    onDone: () -> Unit
) {
    val palette = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Назад", tint = palette.textPrimary)
        }
        Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        TextButton(onClick = onDone) {
            Text("Готово", color = accent, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SettingsOptionCard(
    options: List<Pair<String, String>>,
    selected: String,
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
                    Text(
                        label,
                        color = if (selected == key) palette.accent else palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = if (selected == key) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected == key) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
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
        Column(modifier = Modifier.padding(14.dp)) {
            SimpleSwitchRow(title, subtitle, checked, accent, onCheckedChange)
        }
    }
}

@Composable
private fun SettingsCredentialCard(
    title: String,
    enabled: Boolean,
    login: String,
    password: String,
    port: String,
    accent: Color,
    clipboard: androidx.compose.ui.platform.ClipboardManager,
    onEnabledChange: (Boolean) -> Unit
) {
    val palette = LocalAppColors.current
    var authEnabled by remember(enabled) { mutableStateOf(enabled) }
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SimpleSwitchRow(title, "Защита локального порта", authEnabled, accent) {
                authEnabled = it
                onEnabledChange(it)
            }
            if (authEnabled) {
                OutlinedTextField(value = login, onValueChange = {}, label = { Text("Логин") }, enabled = false, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = password, onValueChange = {}, label = { Text("Пароль") }, enabled = false, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = "127.0.0.1", onValueChange = {}, label = { Text("Адрес") }, enabled = false, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(value = port, onValueChange = {}, label = { Text("Порт") }, enabled = false, modifier = Modifier.width(110.dp))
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

@Composable
private fun ExpandableSettingsGroup(
    category: String,
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAppColors.current
    if (category.isNotBlank()) SettingsSectionLabel(category)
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
                    .clickable { onToggle() }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconBadge(icon, accent)
                Spacer(Modifier.width(12.dp))
                Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun IconBadge(icon: ImageVector, accent: Color) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.14f))
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun SettingsSectionLabel(label: String) {
    val palette = LocalAppColors.current
    Text(
        text = label,
        color = palette.textSecondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 1.dp)
    )
}

@Composable
private fun SettingsSummaryCard(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    value: String,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, palette.stroke, RoundedCornerShape(20.dp))
    ) {
        SettingsSummaryRow(icon, iconColor, title, value, onClick)
    }
}

@Composable
private fun SettingsSummaryRow(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    value: String,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, iconColor)
        Spacer(Modifier.width(12.dp))
        Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SimpleSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalAppColors.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = palette.textSecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.bg,
                checkedTrackColor = accent,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.bg,
                uncheckedBorderColor = palette.stroke
            )
        )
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
            is Float -> entry.put("type", "float").put("value", value.toDouble())
            is Set<*> -> entry.put("type", "string_set").put("value", JSONArray(value.filterIsInstance<String>()))
            else -> error("Неподдерживаемый тип настройки: $key")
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
        val entry = values.optJSONObject(key) ?: error("Некорректная настройка: $key")
        val value = entry.opt("value")
        when (entry.optString("type")) {
            "string" -> editor.putString(key, value as? String ?: error("Некорректное значение: $key"))
            "boolean" -> editor.putBoolean(key, value as? Boolean ?: error("Некорректное значение: $key"))
            "int" -> editor.putInt(key, value as? Int ?: error("Некорректное значение: $key"))
            "long" -> editor.putLong(key, value as? Long ?: (value as? Int)?.toLong() ?: error("Некорректное значение: $key"))
            "float" -> editor.putFloat(key, (value as? Number)?.toFloat() ?: error("Некорректное значение: $key"))
            "string_set" -> {
                val array = value as? JSONArray ?: error("Некорректное значение: $key")
                val items = linkedSetOf<String>()
                for (index in 0 until array.length()) {
                    items.add(array.getString(index))
                }
                editor.putStringSet(key, items)
            }
            else -> error("Неизвестный тип настройки: $key")
        }
    }
    check(editor.commit()) { "Не удалось сохранить настройки из резервной копии" }
}
