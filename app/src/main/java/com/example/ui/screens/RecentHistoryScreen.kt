package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.db.LibrarySourceEntity
import com.example.data.local.db.MangaItemEntity
import com.example.data.model.AppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalConciseMode
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecentHistoryScreen(
    historyItems: List<MangaItemEntity>,
    sourcesById: Map<String, LibrarySourceEntity>,
    getScrollPosition: (String) -> Pair<Int, Int>,
    onSaveScrollPosition: (String, Int, Int) -> Unit,
    onContinueManga: (MangaItemEntity) -> Unit,
    onOpenFileLocation: (MangaItemEntity) -> Unit,
    onStartFromBeginning: (MangaItemEntity) -> Unit,
    onRemoveHistoryItem: (String) -> Unit,
    onClearAllHistory: () -> Unit,
    onGoToLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inspectManga by remember { mutableStateOf<MangaItemEntity?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    val saved = remember { getScrollPosition("recent_history_list") }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = saved.first,
        initialFirstVisibleItemScrollOffset = saved.second
    )
    LaunchedEffect(listState, historyItems.isNotEmpty()) {
        if (historyItems.isNotEmpty()) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .collect { (idx, off) -> onSaveScrollPosition("recent_history_list", idx, off) }
        }
    }

    val strings = LocalAppStrings.current
    val conciseMode = LocalConciseMode.current

    Column(modifier = modifier.fillMaxSize()) {
        UnifiedTopBar(title = strings.navRecent) {
            if (historyItems.isNotEmpty()) {
                OutlinedButton(
                    onClick = { showClearAllConfirm = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("recent_history_clear_all_button")
                ) {
                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.recentClearBtn, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (historyItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(strings.recentEmptyTitle, style = MaterialTheme.typography.titleMedium)
                        if (!conciseMode) {
                            Text(
                                text = strings.recentEmptyDesc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        Button(
                            onClick = onGoToLibrary,
                            modifier = Modifier.testTag("recent_history_go_library_button")
                        ) {
                            Text(strings.recentGoLibrary)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(if (conciseMode) 8.dp else 10.dp)
            ) {
                if (!conciseMode) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (strings.language == AppLanguage.EN) {
                                    "${historyItems.size} recent titles · Tap to resume, long-press for options"
                                } else {
                                    "共 ${historyItems.size} 部最近阅读漫画 · 点击直接续读，长按可定位目录或从头开始"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                items(historyItems, key = { it.id }) { manga ->
                    val source = sourcesById[manga.sourceId]
                    RecentHistoryItemCard(
                        manga = manga,
                        sourceName = source?.name ?: strings.recentUnmountedSource,
                        protocolBadge = source?.protocol?.shortBadge ?: manga.format.label,
                        onClick = { onContinueManga(manga) },
                        onLongClick = { inspectManga = manga }
                    )
                }
            }
        }
    }

    inspectManga?.let { item ->
        val srcName = sourcesById[item.sourceId]?.name ?: "未知来源"
        val progressLabel = if (item.totalPages > 0) {
            "第 ${item.lastReadPage + 1} / ${item.totalPages} 页"
        } else {
            "第 ${item.lastReadPage + 1} 页"
        }
        AlertDialog(
            onDismissRequest = { inspectManga = null },
            title = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "来源：$srcName · ${item.format.label}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "上次阅读进度：$progressLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FilledTonalButton(
                        onClick = {
                            inspectManga = null
                            onOpenFileLocation(item)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_open_location_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("打开文件所在位置")
                    }
                    FilledTonalButton(
                        onClick = {
                            inspectManga = null
                            onStartFromBeginning(item)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_start_from_beginning_button")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("从头开始（清除进度并跳至第 1 页）")
                    }
                    OutlinedButton(
                        onClick = {
                            inspectManga = null
                            onRemoveHistoryItem(item.id)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_remove_item_button")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("移出最近阅读历史")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        inspectManga = null
                        onContinueManga(item)
                    }
                ) {
                    Text("继续阅读")
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectManga = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text("清空全部最近阅读历史？") },
            text = {
                Text("将清空全部 ${historyItems.size} 部漫画的最近阅读历史与本地阅读进度（不影响源文件、书签与画质偏好），也可以在「设置」里随时管理。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllHistory()
                        showClearAllConfirm = false
                    }
                ) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentHistoryItemCard(
    manga: MangaItemEntity,
    sourceName: String,
    protocolBadge: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val coverPath = manga.coverPath?.takeIf { it.isNotBlank() && File(it).exists() }
    val timeText = remember(manga.lastReadAt) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(manga.lastReadAt))
    }
    val total = manga.totalPages
    val currentDisplay = manga.lastReadPage + 1
    val fraction = if (total > 0) (currentDisplay.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val pct = if (total > 0) (fraction * 100).toInt() else 0

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("recent_history_item_${manga.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MangaCoverImage(
                coverPath = coverPath,
                title = manga.title,
                modifier = Modifier
                    .size(56.dp, 80.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = manga.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = protocolBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = sourceName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (total > 0) "第 $currentDisplay/$total 页 ($pct%)" else "第 $currentDisplay 页",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (total > 0) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }
            FilledTonalButton(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                Text("续读", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
