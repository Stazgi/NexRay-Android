package com.nexray.connect

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CosmicHomeScreen(
    isConnected: Boolean,
    servers: List<ServerItem>,
    selected: ServerItem?,
    activeSub: SubInfo?,
    elapsedSec: Long = 0L,
    onToggleConnection: () -> Unit,
    onSelectServer: (ServerItem) -> Unit,
    onPingAll: () -> Unit,
    onRefreshSub: ((SubInfo) -> Unit)? = null,
    onImportClick: () -> Unit,
    onOpenServersList: () -> Unit
) {
    val palette = LocalAppColors.current
    val accent = palette.accent
    val selectedPing = selected?.pingMs ?: 0
    val scope = rememberCoroutineScope()

    var showServerSheet by remember { mutableStateOf(false) }
    var externalIp by remember { mutableStateOf<String?>(null) }
    var checkingIp by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 122.dp), // Увеличенный отступ, чтобы карточка не касалась навигации
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Верхняя панель NexRay + кнопка проверки внешнего IP
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onImportClick,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(0.8.dp, palette.stroke, CircleShape)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Добавить", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
            }

            Spacer(Modifier.weight(1f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(0.8.dp, palette.stroke, CircleShape)
                    .clickable {
                        if (!checkingIp) {
                            checkingIp = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { NexRayStore.checkExternalIp() }
                                externalIp = res
                                checkingIp = false
                            }
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isConnected) Color(0xFF34D399) else accent)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        checkingIp -> "Проверка IP..."
                        externalIp != null -> externalIp!!
                        else -> "NexRay"
                    },
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.weight(1f))

            IconButton(
                onClick = onPingAll,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(0.8.dp, palette.stroke, CircleShape)
            ) {
                Icon(Icons.Default.Speed, contentDescription = "Пинг", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.weight(0.55f))

        // 2. Центральная кнопка подключения с волнами и таймером сессии
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(214.dp)
        ) {
            if (isConnected) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseRadius = 82.dp.toPx()
                    val maxExpand = 26.dp.toPx()
                    val r1 = baseRadius + maxExpand * pulseProgress
                    val alpha1 = (1f - pulseProgress) * 0.35f
                    drawCircle(
                        color = accent.copy(alpha = alpha1),
                        radius = r1,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(164.dp)
                    .shadow(
                        elevation = if (isConnected) 20.dp else 8.dp,
                        shape = CircleShape,
                        spotColor = if (isConnected) accent else Color.Black.copy(alpha = 0.4f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = if (palette.isDark) {
                                listOf(Color(0xFF262629), Color(0xFF161618))
                            } else {
                                listOf(Color(0xFFFFFFFF), Color(0xFFF2F2F7))
                            }
                        )
                    )
                    .border(
                        width = if (isConnected) 2.dp else 1.dp,
                        color = if (isConnected) accent else palette.stroke,
                        shape = CircleShape
                    )
                    .clickable { onToggleConnection() }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = null,
                        tint = if (isConnected) accent else palette.textPrimary,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (isConnected) "АКТИВЕН" else "ПОДКЛЮЧИТЬ",
                        color = if (isConnected) accent else palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    if (isConnected) {
                        val h = elapsedSec / 3600
                        val m = (elapsedSec % 3600) / 60
                        val s = elapsedSec % 60
                        val timerStr = if (h > 0) {
                            String.format("%02d:%02d:%02d", h, m, s)
                        } else {
                            String.format("%02d:%02d", m, s)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = timerStr,
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        Spacer(Modifier.weight(0.65f))
                // 3. Виджет-панель телеметрии (Пинг + Трафик/Провайдер)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val pingColor = when {
                selectedPing <= 0 -> palette.textSecondary
                selectedPing < 150 -> Color(0xFF34D399)
                else -> Color(0xFFFBBF24)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(0.8.dp, palette.stroke, RoundedCornerShape(16.dp))
                    .clickable { onPingAll() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Bolt, contentDescription = null, tint = pingColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Задержка", color = palette.textSecondary, fontSize = 11.sp)
                    Text(
                        text = if (selectedPing > 0) "$selectedPing мс" else "Проверить",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(0.8.dp, palette.stroke, RoundedCornerShape(16.dp))
                    .clickable {
                        if (activeSub != null && onRefreshSub != null) {
                            onRefreshSub(activeSub)
                        } else {
                            onOpenServersList()
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.DataUsage, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeSub?.title?.ifBlank { "Подписка" } ?: "Локальные",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val trafficText = if (activeSub != null && activeSub.totalBytes > 0) {
                        "${NexRayStore.formatBytes(activeSub.usedBytes)} / ${NexRayStore.formatBytes(activeSub.totalBytes)}"
                    } else {
                        "${servers.size} серв."
                    }
                    Text(
                        text = trafficText,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 4. Горизонтальная лента быстрого переключения локаций
        if (servers.size > 1) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(servers.take(8)) { srv ->
                    val isSel = srv.id == selected?.id
                    val p = srv.pingMs ?: 0
                    val dotColor = when {
                        p <= 0 -> palette.textSecondary.copy(alpha = 0.5f)
                        p < 150 -> Color(0xFF34D399)
                        else -> Color(0xFFFBBF24)
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSel) accent.copy(alpha = 0.16f) else palette.surface)
                            .border(
                                width = if (isSel) 1.2.dp else 0.8.dp,
                                color = if (isSel) accent else palette.stroke,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelectServer(srv) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ServerFlagIcon(srv.name)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = serverDisplayName(srv.name),
                            color = palette.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 96.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }
            }
        }
                // 5. Главная карточка выбранного сервера (открывает выезжающую шторку)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surface)
                .border(0.8.dp, palette.stroke, RoundedCornerShape(18.dp))
                .clickable { showServerSheet = true }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected != null) {
                ServerFlagIcon(selected.name)
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selected?.let { serverDisplayName(it.name) } ?: "Выберите сервер",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selected != null) {
                    ServerProtocolMetadata(selected.rawUrl)
                }
            }
            Icon(
                imageVector = Icons.Default.ExpandLess,
                contentDescription = "Список серверов",
                tint = palette.textSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
    }

    // Выезжающая шторка выбора локации и обновления подписки
    if (showServerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showServerSheet = false },
            containerColor = if (palette.isDark) Color(0xFF161618) else Color(0xFFFFFFFF),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeSub?.title?.ifBlank { "Серверы" } ?: "Локации (${servers.size})",
                        color = palette.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeSub != null && onRefreshSub != null) {
                        IconButton(
                            onClick = { onRefreshSub(activeSub) },
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(palette.surface)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = accent, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    IconButton(
                        onClick = { onPingAll() },
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.surface)
                    ) {
                        Icon(Icons.Default.Speed, contentDescription = "Пинг", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 380.dp)
                ) {
                    items(servers) { srv ->
                        val isSel = srv.id == selected?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSel) accent.copy(alpha = 0.15f) else palette.surface)
                                .border(
                                    width = if (isSel) 1.2.dp else 0.8.dp,
                                    color = if (isSel) accent else palette.stroke,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    onSelectServer(srv)
                                    showServerSheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ServerFlagIcon(srv.name)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = serverDisplayName(srv.name),
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                ServerProtocolMetadata(srv.rawUrl)
                            }
                            PingBadge(ms = srv.pingMs, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
    }
}
