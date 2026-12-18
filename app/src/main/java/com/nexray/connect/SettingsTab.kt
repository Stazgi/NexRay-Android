package com.nexray.connect

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
    val scope = rememberCoroutineScope()
    val palette = LocalAppColors.current
    val hwid = remember { NexRayStore.getHwid(ctx) }

    var openSection by remember { mutableStateOf("main") }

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
    var ipResult by remember { mutableStateOf("") }
    var checkingIp by remember { mutableStateOf(false) }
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
                                Text(
                                    label,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    icon,
                                    contentDescription = null,
                                    tint = if (isSelected) accent else palette.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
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
            title = "Соединение и маршруты",
            subtitle = "Обход сайтов РФ, LAN, автозапуск, шторка",
            expanded = openSection == "main",
            onToggle = { openSection = if (openSection == "main") "" else "main" }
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
            SimpleSwitchRow("Обход сайтов РФ (.ru / .рф)", "Банки и Госуслуги работают напрямую", bypassRu, accent, onBypassRuChange)
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Разрешить LAN подключения", "Исключить локальную сеть из туннеля", bypassLan, accent, onBypassLanChange)
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Автоподключение", "Подключаться при запуске приложения", autoConnect, accent, onAutoConnectChange)
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Автозапуск при загрузке", "Подключаться после включения устройства", autoBoot, accent) {
                autoBoot = it; NexRayStore.setBool(ctx, "auto_boot", it)
            }
            HorizontalDivider(color = palette.stroke)
            SimpleSwitchRow("Автообновление подписки", "Обновлять серверы при открытии NexRay", autoUpdateSub, accent, onAutoUpdateChange)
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
            title = "Диагностика и устройство",
            subtitle = "Проверка IP, HWID, Telegram-сообщество",
            expanded = openSection == "diag",
            onToggle = { openSection = if (openSection == "diag") "" else "diag" }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Проверить текущий IP", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        text = if (ipResult.isNotEmpty()) ipResult else "Нажмите для проверки через HTTPS",
                        color = if (ipResult.isNotEmpty()) Color(0xFF10B981) else palette.textSecondary,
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = palette.bg
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(if (checkingIp) "..." else "Узнать", fontWeight = FontWeight.Medium) }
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
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
            HorizontalDivider(color = palette.stroke)
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me"))) }
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Сообщество NexRay", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Новости, обновления и обсуждение в Telegram", color = palette.textSecondary, fontSize = 12.sp)
                }
                Icon(Icons.Default.OpenInNew, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
        }

        TextButton(onClick = onClearAll, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color(0xFFEF5350), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Сбросить все серверы и подписки", color = Color(0xFFEF5350), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Text("NexRay v1.0.0  •  Ядро Xray-core", color = palette.textSecondary, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(92.dp))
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
