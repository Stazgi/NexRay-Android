package com.nexray.connect

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun TunnelLogsScreen(
    accent: Color,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val palette = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val logLevels = listOf(
        "none" to "Выключены",
        "error" to "Ошибки",
        "warning" to "Предупреждения",
        "info" to "Информация",
        "debug" to "Отладка"
    )

    var selectedLogLevel by remember { mutableStateOf(NexRayStore.getStr(ctx, "xray_log_level", "none")) }
    var levelMenuExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("all") }
    var allLogs by remember { mutableStateOf<List<String>>(emptyList()) }

    fun reloadLogs() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                NexRayStore.readAllTunnelLogs(ctx)
            }
            allLogs = loaded
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            reloadLogs()
            delay(1500)
        }
    }

    val filteredLogs = remember(allLogs, searchQuery, selectedFilter) {
        allLogs.filter { line ->
            val matchesType = when (selectedFilter) {
                "error" -> line.contains("[Error]", ignoreCase = true) || line.contains("Ошибка", ignoreCase = true)
                "warning" -> line.contains("[Warning]", ignoreCase = true)
                "info" -> line.contains("[Info]", ignoreCase = true) || line.contains("Туннель", ignoreCase = true)
                else -> true
            }
            val matchesQuery = searchQuery.isBlank() || line.contains(searchQuery.trim(), ignoreCase = true)
            matchesType && matchesQuery
        }
    }

    val currentLevelTitle = logLevels.firstOrNull { it.first == selectedLogLevel }?.second ?: "Выключены"

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.bg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = 100.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = palette.textPrimary)
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                                      Text(
                        "Логи туннеля",
                        color = palette.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        currentLevelTitle,
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                }

                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { levelMenuExpanded = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            currentLevelTitle,
                            color = accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = levelMenuExpanded,
                        onDismissRequest = { levelMenuExpanded = false },
                        modifier = Modifier.background(palette.surface)
                    ) {
                        logLevels.forEach { (key, label) ->
                            val isSelected = selectedLogLevel == key
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        label,
                                        color = if (isSelected) accent else palette.textPrimary,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 15.sp
                                    )
                                },
                                onClick = {
                                    selectedLogLevel = key
                                    NexRayStore.setStr(ctx, "xray_log_level", key)
                                    levelMenuExpanded = false
                                    if (NexRayVpnService.isRunning) {
                                        Toast.makeText(
                                            ctx,
                                            "Переподключите туннель для уровня «$label»",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Текст, IP или домен", color = palette.textSecondary, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.textSecondary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Очистить поиск", tint = palette.textSecondary)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    "all" to "Все",
                    "error" to "Ошибки",
                    "warning" to "Предупр.",
                    "info" to "Инфо"
                ).forEach { (key, title) ->
                    val active = selectedFilter == key
                    Text(
                        text = title,
                        color = if (active) accent else palette.textSecondary,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedFilter = key }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
                        Text(
                "Последние записи выбранного файла",
                color = palette.textSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                if (filteredLogs.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Description,
                            contentDescription = null,
                            tint = accent.copy(alpha = 0.7f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (allLogs.isEmpty()) "Подключитесь к серверу для начала записи"
                            else "Ничего не найдено по фильтру",
                            color = palette.textSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredLogs) { line ->
                            val lineColor = when {
                                line.contains("[Error]", true) || line.contains("Ошибка", true) -> Color(0xFFF87171)
                                line.contains("[Warning]", true) -> Color(0xFFFBBF24)
                                line.contains("[Debug]", true) -> Color(0xFFA78BFA)
                                else -> palette.textPrimary
                            }
                            Text(
                                text = line,
                                color = lineColor,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 15.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.surface.copy(alpha = 0.65f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.stroke)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LogBottomAction(Icons.Default.Refresh, "Обновить", accent) {
                    reloadLogs()
                    Toast.makeText(ctx, "Логи обновлены", Toast.LENGTH_SHORT).show()
                }
                LogBottomAction(Icons.Default.ContentCopy, "Копировать", accent) {
                    if (filteredLogs.isNotEmpty()) {
                        clipboard.setText(AnnotatedString(filteredLogs.joinToString("\n")))
                        Toast.makeText(ctx, "Скопировано строк: ${filteredLogs.size}", Toast.LENGTH_SHORT).show()
                    }
                }
                LogBottomAction(Icons.Default.Share, "Экспорт всех", accent) {
                    scope.launch {
                        runCatching {
                            val exportFile = withContext(Dispatchers.IO) {
                                File(ctx.cacheDir, "nexray_tunnel_logs.txt").apply {
                                    writeText(allLogs.joinToString("\n").ifEmpty { "Логи пусты" })
                                }
                            }
                            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", exportFile)
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(Intent.createChooser(shareIntent, "Экспорт логов NexRay"))
                        }.onFailure {
                            Toast.makeText(ctx, "Ошибка экспорта файла", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                LogBottomAction(Icons.Default.DeleteOutline, "Удалить", Color(0xFFF87171)) {
                    NexRayStore.clearTunnelLogs(ctx)
                    allLogs = emptyList()
                    Toast.makeText(ctx, "Логи очищены", Toast.LENGTH_SHORT).show()
                }
            }

            Text(
                text = "${filteredLogs.size} / ${allLogs.size}",
                color = palette.textSecondary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun LogBottomAction(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = tint, fontSize = 11.sp)
    }
}
