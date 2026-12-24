package org.xadfz.xianzhi.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.notes.ArticleNote
import org.xadfz.xianzhi.ui.AppNavigator
import org.xadfz.xianzhi.ui.EmptyState
import org.xadfz.xianzhi.ui.LocalIcons
import org.xadfz.xianzhi.ui.comfortableSidePadding
import org.xadfz.xianzhi.ui.formatCount
import org.xadfz.xianzhi.util.formatHistoryTime
import org.xadfz.xianzhi.util.ioDispatcher

/**
 * 桌面端统一「收藏与历史」工作区：
 * 将我的收藏、全部摘录批注与最近阅读整合在顶部选项卡下，点击任意条目直达三栏工作台正文。
 */
@Composable
fun ScholarLibraryScreen(
    container: AppContainer,
    navigator: AppNavigator,
    selectedSubTab: Int, // 0=我的收藏, 1=摘录批注, 2=最近阅读
    onSelectSubTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val side = comfortableSidePadding(maxContent = 960.dp, min = 32.dp)
                Column(Modifier.fillMaxWidth().padding(start = side, end = side, top = 20.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "收藏、批注与阅读历史",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                listOf("我的收藏", "摘录批注", "最近阅读").forEachIndexed { idx, label ->
                                    val active = selectedSubTab == idx
                                    Surface(
                                        onClick = { onSelectSubTab(idx) },
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                                        border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        else null,
                                    ) {
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (active) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            when (selectedSubTab) {
                0 -> FavoritesScreen(container, navigator, Modifier.weight(1f), showHeaderTitle = false)
                1 -> AllNotesList(container, navigator, Modifier.weight(1f))
                else -> HistoryScreen(container, navigator, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AllNotesList(
    container: AppContainer,
    navigator: AppNavigator,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val notes by produceState<List<ArticleNote>>(emptyList(), container.notes.version) {
        value = withContext(ioDispatcher) { container.notes.listAll() }
    }
    val now = remember(notes) { System.currentTimeMillis() }

    if (notes.isEmpty()) {
        EmptyState(
            glyph = "注",
            title = "还没有摘录或批注",
            hint = "在「查·阅·记同屏」右侧面板输入批注并保存，所有跨志笔记都会汇总在此处",
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val side = comfortableSidePadding(maxContent = 960.dp, min = 32.dp)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = side, end = side, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "notes-count") {
                Text(
                    "共 ${formatCount(notes.size)} 条考据批注",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(notes, key = { it.id }) { note ->
                Surface(
                    onClick = { navigator.openChapter(note.articleId) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier.padding(top = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                LocalIcons.EditNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = note.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "《${note.bookTitle}》· ${note.articleTitle} · ${formatHistoryTime(now, note.createdAt)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { scope.launch(ioDispatcher) { container.notes.remove(note.id) } },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "删除批注",
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
