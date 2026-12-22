package org.xadfz.xianzhi.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.history.HistoryEntry
import org.xadfz.xianzhi.ui.AppNavigator
import org.xadfz.xianzhi.ui.EmptyState
import org.xadfz.xianzhi.ui.SealBadge
import org.xadfz.xianzhi.ui.SubtleActionButton
import org.xadfz.xianzhi.ui.comfortableSidePadding
import org.xadfz.xianzhi.ui.formatCount
import org.xadfz.xianzhi.ui.sealGlyph
import org.xadfz.xianzhi.util.formatHistoryTime
import org.xadfz.xianzhi.util.ioDispatcher

/**
 * 最近阅读：按时间倒序的阅读历史（设置页进入）。
 * 点击条目直达正文并自动恢复上次阅读位置；所有写库操作在 IO 线程执行。
 */
@Composable
fun HistoryScreen(
    container: AppContainer,
    navigator: AppNavigator,
    modifier: Modifier = Modifier,
) {
    val repo = container.history
    val scope = rememberCoroutineScope()
    val entries by produceState<List<HistoryEntry>>(emptyList(), repo.version) {
        value = withContext(ioDispatcher) { repo.list() }
    }
    var showClearConfirm by remember { mutableStateOf(false) }
    val now = remember(entries) { System.currentTimeMillis() }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = comfortableSidePadding(maxContent = 920.dp, min = if (maxWidth < 600.dp) 16.dp else 32.dp)
            Column(Modifier.fillMaxSize()) {
                ContextHeaderBar(
                    title = "最近阅读",
                    badge = if (entries.isNotEmpty()) "${formatCount(entries.size)} 条" else null,
                    sidePadding = side,
                    onBack = { navigator.back() },
                    actions = {
                        if (entries.isNotEmpty()) {
                            SubtleActionButton(onClick = { showClearConfirm = true }) {
                                Text(
                                    "清空",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    },
                )
                if (entries.isEmpty()) {
                    EmptyState(
                        glyph = "阅",
                        title = "还没有阅读记录",
                        hint = "读过的篇目会按时间倒序列在这里，点击即可续读",
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    LazyColumn(
                        state = navigator.listState("history"),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = side, end = side, top = 16.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(entries, key = { it.articleId }) { entry ->
                            HistoryItemCard(
                                entry = entry,
                                timeText = formatHistoryTime(now, entry.lastReadAt),
                                onClick = { navigator.openChapter(entry.articleId) },
                                onRemove = {
                                    scope.launch(ioDispatcher) { repo.remove(entry.articleId) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空阅读记录") },
            text = {
                Text("将删除全部 ${formatCount(entries.size)} 条最近阅读记录，不影响收藏与各篇的阅读位置记忆。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        scope.launch(ioDispatcher) { repo.clear() }
                    },
                ) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun HistoryItemCard(
    entry: HistoryEntry,
    timeText: String,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 13.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SealBadge(text = sealGlyph(entry.title).ifBlank { "阅" }, size = 38.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${entry.bookTitle} · $timeText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "删除该记录",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
