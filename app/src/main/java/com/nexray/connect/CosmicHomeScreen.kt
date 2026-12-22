package com.nexray.connect

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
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
            .padding(bottom = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Верхняя панель NexRay + кнопка проверки внешнего IP
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onImportClick,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(1.dp, palette.stroke, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Добавить",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.weight(1f))

            Surface(
                onClick = {
                    if (!checkingIp) {
                        checkingIp = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) { NexRayStore.checkExternalIp() }
                            externalIp = res
                            checkingIp = false
                        }
                    }
                },
                shape = CircleShape,
                color = palette.surface,
                border = BorderStroke(1.dp, palette.stroke),
                modifier = Modifier.height(36.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isConnected) Color(0xFF34D399) else accent)
                    )
                    Spacer(Modifier.width(8.dp))
                    AnimatedContent(
                        targetState = when {
                            checkingIp -> "Проверка IP..."
                            externalIp != null -> externalIp!!
                            else -> "NexRay"
                        },
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220)) + slideInVertically { it / 2 } togetherWith
                                    fadeOut(animationSpec = tween(220)) + slideOutVertically { -it / 2 }
                        },
                        label = "IpAnimation"
                    ) { text ->
                        Text(
                            text = text,
                            color = palette.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            IconButton(
                onClick = onPingAll,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(1.dp, palette.stroke, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Speed,
                    contentDescription = "Пинг",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.weight(0.5f))

        // 2. Центральная кнопка подключения с улучшенными волнами и динамическим свечением
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(220.dp)
        ) {
            if (isConnected) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseRadius = 84.dp.toPx()
                    val maxExpand = 32.dp.toPx()
                    
                    // Первая волна
                    val r1 = baseRadius + maxExpand * pulseProgress
                    val alpha1 = (1f - pulseProgress) * 0.4f
                    drawCircle(
                        color = accent.copy(alpha = alpha1),
                        radius = r1,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // Вторая волна (смещенная по фазе)
                    val progress2 = (pulseProgress + 0.5f) % 1f
                    val r2 = baseRadius + maxExpand * progress2
                    val alpha2 = (1f - progress2) * 0.25f
                    drawCircle(
                        color = accent.copy(alpha = alpha2),
                        radius = r2,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(172.dp)
                    .shadow(
                        elevation = if (isConnected) 24.dp else 10.dp,
                        shape = CircleShape,
                        spotColor = if (isConnected) accent else Color.Black.copy(alpha = 0.25f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (palette.isDark) {
                                if (isConnected) listOf(Color(0xFF2E2E33), Color(0xFF18181B))
                                else listOf(Color(0xFF242428), Color(0xFF141416))
                            } else {
                                if (isConnected) listOf(Color(0xFFFFFFFF), Color(0xFFF0FDF4))
                                else listOf(Color(0xFFFFFFFF), Color(0xFFF4F4F6))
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
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = null,
                        tint = if (isConnected) accent else palette.textPrimary,
                        modifier = Modifier.size(42.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isConnected) "АКТИВЕН" else "ПОДКЛЮЧИТЬ",
                        color = if (isConnected) accent else palette.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    
                    AnimatedVisibility(
                        visible = isConnected,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val h = elapsedSec / 3600
                        val m = (elapsedSec % 3600) / 60
                        val s = elapsedSec % 60
                        val timerStr = if (h > 0) {
                            String.format("%02d:%02d:%02d", h, m, s)
                        } else {
                            String.format("%02d:%02d", m, s)
                        }
                        
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = timerStr,
                                color = palette.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.weight(0.6f))

        // 3. Виджет-панель телеметрии (Пинг + Трафик/Подписка)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val pingColor = when {
                selectedPing <= 0 -> palette.textSecondary
                selectedPing < 150 -> Color(0xFF34D399)
                else -> Color(0xFFFBBF24)
            }
            
            // Карточка пинга
            Surface(
                onClick = onPingAll,
                shape = RoundedCornerShape(18.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.stroke),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(pingColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = pingColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Задержка",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                        Text(
                            text = if (selectedPing > 0) "$selectedPing мс" else "Проверить",
                            color = palette.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Карточка трафика / подписки
            Surface(
                onClick = {
                    if (activeSub != null && onRefreshSub != null) {
                        onRefreshSub(activeSub)
                    } else {
                        onOpenServersList()
                    }
                },
                shape = RoundedCornerShape(18.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.stroke),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DataUsage,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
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
                            "${servers.size} серверов"
                        }
                        Text(
                            text = trafficText,
                            color = palette.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 4. Горизонтальная лента быстрого переключения локаций
        if (servers.size > 1) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(servers.take(8)) { srv ->
                    val isSel = srv.id == selected?.id
                    val p = srv.pingMs ?: 0
                    val dotColor = when {
                        p <= 0 -> palette.textSecondary.copy(alpha = 0.4f)
                        p < 150 -> Color(0xFF34D399)
                        else -> Color(0xFFFBBF24)
                    }
                    Surface(
                        onClick = { onSelectServer(srv) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSel) accent.copy(alpha = 0.15f) else palette.surface,
                        border = BorderStroke(
                            width = if (isSel) 1.2.dp else 1.dp,
                            color = if (isSel) accent else palette.stroke
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ServerFlagIcon(srv.name)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = serverDisplayName(srv.name),
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 100.dp)
                            )
                            Spacer(Modifier.width(8.dp))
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
        }

        // 5. Главная карточка выбранного сервера
        Surface(
            onClick = { showServerSheet = true },
            shape = RoundedCornerShape(20.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.stroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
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
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (selected != null) {
                        Spacer(Modifier.height(2.dp))
                        ServerProtocolMetadata(selected.rawUrl)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandLess,
                        contentDescription = "Список серверов",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    // Выезжающая шторка выбора локации и обновления подписки
    if (showServerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showServerSheet = false },
            containerColor = if (palette.isDark) Color(0xFF18181B) else Color(0xFFFFFFFF),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp)
            ) {
                // Заголовок шторки
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeSub?.title?.ifBlank { "Серверы" } ?: "Локации",
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Доступно серверов: ${servers.size}",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    
                    if (activeSub != null && onRefreshSub != null) {
                        IconButton(
                            onClick = { onRefreshSub(activeSub) },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.surface)
                                .border(1.dp, palette.stroke, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Обновить",
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    
                    IconButton(
                        onClick = { onPingAll() },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.surface)
                            .border(1.dp, palette.stroke, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = "Пинг",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Список серверов в шторке
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.heightIn(max = 420.dp)
                ) {
                    items(servers) { srv ->
                        val isSel = srv.id == selected?.id
                        Surface(
                            onClick = {
                                onSelectServer(srv)
                                showServerSheet = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSel) accent.copy(alpha = 0.15f) else palette.surface,
                            border = BorderStroke(
                                width = if (isSel) 1.2.dp else 1.dp,
                                color = if (isSel) accent else palette.stroke
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ServerFlagIcon(srv.name)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = serverDisplayName(srv.name),
                                        color = palette.textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    ServerProtocolMetadata(srv.rawUrl)
                                }
                                PingBadge(
                                    ms = srv.pingMs,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
