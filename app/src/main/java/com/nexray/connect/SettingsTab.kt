package com.nexray.connect

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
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

    var openSection by remember { mutableStateOf("connect") }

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
    var tempInput by remember { mutableStateOf("") }
    var tileMsg by remember { mutableStateOf("") }
        Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("Настройки", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)

        Card(
            colors = CardDefaults.cardColors(containerColor = palette.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.border(1.dp, palette.stroke, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(if (themeMode == "light") Icons.Default.LightMode else Icons.Default.DarkMode, accent)
                    Spacer(Modifier.width(12.dp))
                    Text("Тема оформления", color = palette.textPrimary, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        Triple("light", "Светлая", Icons.Default.LightMode),
                        Triple("dark", "Тёмная", Icons.Default.DarkMode)
                    ).forEach { (mode, label, icon) ->
                        val isSelected = themeMode == mode
                        FilterChip(
                            selected = isSelected,
                            onClick = { onThemeModeChange(mode) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = if (palette.isDark) 0.20f else 0.12f),
                                selectedLabelColor = palette.textPrimary,
                                containerColor = palette.bg,
                                labelColor = palette.textSecondary
                            ),
                            label = {
                                Text(label, fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal)
                            },
                            leadingIcon = {
                                Icon(icon, contentDescription = null, tint = if (isSelected) accent else palette.textSecondary, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        ExpandableSettingsGroup(
            icon = Icons.Default.SyncAlt,
            accent = accent,
            title = "Подключение",
            subtitle = "Автоподключение, автозапуск, плитка в шторке",
            expanded = openSection == "connect",
            onToggle = { openSection = if (openSection == "connect") "" else "connect" }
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
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Автообновление подписки", "Обновлять серверы при открытии NexRay", autoUpdateSub, accent, onAutoUpdateChange)
        }
                val appModeLabel = when (appRouteMode) {
            "include" -> "Только выбранные (${selectedApps.size})"
            "exclude" -> "Кроме выбранных (${selectedApps.size})"
            else -> "Все приложения"
        }
        ExpandableSettingsGroup(
            icon = Icons.Default.AltRoute,
            accent = accent,
            title = "Маршрутизация",
            subtitle = "$appModeLabel • Своих правил: ${customRules.size}",
            expanded = openSection == "routing",
            onToggle = { openSection = if (openSection == "routing") "" else "routing" }
        ) {
            Text("Приложения через VPN", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("all" to "Все", "include" to "Только выбр.", "exclude" to "Кроме выбр.").forEach { (k, lbl) ->
                    FilterChip(
                        selected = appRouteMode == k,
                        onClick = { appRouteMode = k; NexRayStore.setStr(ctx, "app_route_mode", k) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.18f),
                            selectedLabelColor = palette.textPrimary
                        ),
                        label = { Text(lbl, fontSize = 11.sp, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (appRouteMode != "all") {
                FilledTonalButton(
                    onClick = { showAppsDialog = true },
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = palette.bg),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Apps, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Выбрать приложения (${selectedApps.size})", color = palette.textPrimary, fontSize = 13.sp)
                }
            }

            HorizontalDivider(color = palette.stroke)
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
                val protoSummary = when (pingProtocol) {
            "tcp" -> "TCP Connect"
            "icmp" -> "ICMP Ping"
            else -> "Xray HTTP GET"
        }
        ExpandableSettingsGroup(
            icon = Icons.Default.Speed,
            accent = accent,
            title = "Пинг",
            subtitle = "$protoSummary • Таймаут ${pingTimeout} сек",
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
            icon = Icons.Default.Tune,
            accent = accent,
            title = "Туннель и ядро Xray",
            subtitle = "Фрагментация, Mux, IPv4/IPv6, MTU $mtuVal",
            expanded = openSection == "xray",
            onToggle = { openSection = if (openSection == "xray") "" else "xray" }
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
            else -> "Cloudflare DNS"
        }
        ExpandableSettingsGroup(
            icon = Icons.Default.Dns,
            accent = accent,
            title = "DNS серверы",
            subtitle = dnsSubtitle,
            expanded = openSection == "dns",
            onToggle = { openSection = if (openSection == "dns") "" else "dns" }
        ) {
            listOf(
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
            icon = Icons.Default.Security,
            accent = accent,
            title = "Прокси и безопасность портов",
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
                ExpandableSettingsGroup(
            icon = Icons.Default.Info,
            accent = accent,
            title = "Устройство и сообщество",
            subtitle = "HWID, Схемы URL, Telegram, Политика",
            expanded = openSection == "diag",
            onToggle = { openSection = if (openSection == "diag") "" else "diag" }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { clipboard.setText(AnnotatedString(hwid)) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("HWID устройства", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(hwid, color = palette.textSecondary, fontSize = 12.sp)
                }
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
            HorizontalDivider(color = palette.stroke)
            Row(
                modifier = Modifier.fillMaxWidth().clickable { showUrlSchemesSheet = true },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Схемы URL-адресов", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Команды nexray:// для автоматизации и импорта", color = palette.textSecondary, fontSize = 12.sp)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(20.dp))
            }
            HorizontalDivider(color = palette.stroke)
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me"))) }
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Telegram-группа", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Новости, обновления и поддержка пользователей", color = palette.textSecondary, fontSize = 12.sp)
                }
                Icon(Icons.Default.OpenInNew, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
            HorizontalDivider(color = palette.stroke)
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com")))
                    }
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Политика конфиденциальности", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Правила обработки данных (Google Play)", color = palette.textSecondary, fontSize = 12.sp)
                }
                Icon(Icons.Default.OpenInNew, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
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
        Spacer(Modifier.height(136.dp))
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
private fun ExpandableSettingsGroup(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAppColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, palette.stroke, RoundedCornerShape(18.dp))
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(subtitle, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1)
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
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
        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.12f))
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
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
