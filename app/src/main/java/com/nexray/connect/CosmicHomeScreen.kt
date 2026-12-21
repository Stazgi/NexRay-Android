package com.nexray.connect

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun CosmicHomeScreen(
    isConnected: Boolean,
    servers: List<ServerItem>,
    selected: ServerItem?,
    activeSub: SubInfo?,
    onToggleConnection: () -> Unit,
    onSelectServer: (ServerItem) -> Unit,
    onPingAll: () -> Unit,
    onImportClick: () -> Unit,
    onOpenServersList: () -> Unit
) {
    val accentPurple = Color(0xFFA855F7)
    val cardGlass = Color(0xFF1E1C2A).copy(alpha = 0.74f)
    val cardBorder = Color.White.copy(alpha = 0.11f)
    val selectedPing = selected?.pingMs ?: 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF13111C), Color(0xFF0A090F))
                )
            )
    ) {
        DottedGlobeBackground(
            accentColor = accentPurple,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onImportClick) {
                    Icon(Icons.Default.Download, contentDescription = "Импорт", tint = Color.White.copy(alpha = 0.85f))
                }
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.Shield, contentDescription = null, tint = accentPurple, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "NexRay",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1.3f))
            }

            Spacer(Modifier.weight(0.55f))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(164.dp)
                    .shadow(24.dp, CircleShape, spotColor = if (isConnected) accentPurple else Color.Black)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF282538), Color(0xFF161420))
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                if (isConnected) accentPurple else Color.White.copy(alpha = 0.18f),
                                Color.White.copy(alpha = 0.03f)
                            )
                        ),
                        shape = CircleShape
                    )
                    .clickable { onToggleConnection() }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = null,
                        tint = if (isConnected) accentPurple else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (isConnected) "ПОДКЛЮЧЕНО" else "ОТКЛЮЧЕНО",
                        color = if (isConnected) accentPurple else Color.White.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    )
                }
            }
                        Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Timeline, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (selectedPing > 0) "Пинг $selectedPing мс" else "Пинг — мс",
                    color = Color(0xFFFBBF24),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Обновить пинг",
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier
                        .size(17.dp)
                        .clickable { onPingAll() }
                )
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenServersList() }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Все серверы (${servers.size})",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 13.sp
                    )
                }
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(servers.take(8)) { srv ->
                    val isSel = srv.id == selected?.id
                    val p = srv.pingMs ?: 0
                    val pingDot = when {
                        p <= 0 -> Color(0xFFF87171)
                        p < 150 -> Color(0xFF34D399)
                        else -> Color(0xFFFBBF24)
                    }
                    Column(
                        modifier = Modifier
                            .width(114.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardGlass)
                            .border(
                                width = if (isSel) 1.2.dp else 1.dp,
                                color = if (isSel) accentPurple.copy(alpha = 0.75f) else cardBorder,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { onSelectServer(srv) }
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ServerFlagIcon(srv.name)
                            if (isSel) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accentPurple)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = serverDisplayName(srv.name),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(pingDot)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (p > 0) "$p мс" else "—",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardGlass)
                    .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                    .clickable { onOpenServersList() }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selected != null) {
                    ServerFlagIcon(selected.name)
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = selected?.let { serverDisplayName(it.name) } ?: "Выберите сервер",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (activeSub != null && activeSub.title.isNotBlank()) {
                    Text(
                        text = activeSub.title,
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
private fun DottedGlobeBackground(accentColor: Color, modifier: Modifier = Modifier) {
    val stars = remember {
        val rnd = Random(42)
        List(45) { Triple(rnd.nextFloat(), rnd.nextFloat() * 0.65f, rnd.nextFloat() * 1.5f + 0.5f) }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        stars.forEach { (nx, ny, r) ->
            drawCircle(
                color = Color.White.copy(alpha = 0.25f),
                radius = r.dp.toPx(),
                center = Offset(nx * w, ny * h)
            )
        }

        val globeCenter = Offset(w / 2f, h * 0.64f)
        val globeRadius = w * 0.56f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = 0.25f), Color.Transparent),
                center = globeCenter,
                radius = globeRadius * 1.25f
            ),
            radius = globeRadius * 1.25f,
            center = globeCenter
        )

        val latSteps = 22
        val lonSteps = 44
        for (i in 0..latSteps) {
            val lat = (i.toFloat() / latSteps) * (Math.PI / 2.1)
            val yOffset = -sin(lat).toFloat() * globeRadius
            val ringRadius = cos(lat).toFloat() * globeRadius

            for (j in 0 until lonSteps) {
                val lon = (j.toFloat() / lonSteps) * (2.0 * Math.PI)
                val z = sin(lon).toFloat()
                if (z > -0.1f) {
                    val xOffset = cos(lon).toFloat() * ringRadius
                    val alpha = ((z + 0.1f) / 1.1f).coerceIn(0.08f, 0.85f)
                    val dotColor = if ((i + j) % 3 == 0) Color(0xFF38BDF8) else accentColor
                    drawCircle(
                        color = dotColor.copy(alpha = alpha),
                        radius = (1.6f * alpha + 0.6f).dp.toPx(),
                        center = Offset(globeCenter.x + xOffset, globeCenter.y + yOffset)
                    )
                }
            }
        }
    }
}
