package org.xadfz.xianzhi.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.db.Queries
import org.xadfz.xianzhi.model.SearchHit
import org.xadfz.xianzhi.search.SearchGrouping
import org.xadfz.xianzhi.search.SearchSnippet
import org.xadfz.xianzhi.ui.AppNavigator
import org.xadfz.xianzhi.ui.EmptyState
import org.xadfz.xianzhi.ui.LocalIcons
import org.xadfz.xianzhi.ui.LocalSettings
import org.xadfz.xianzhi.ui.LocalXianzhiColors
import org.xadfz.xianzhi.ui.SubtleActionButton
import org.xadfz.xianzhi.ui.buildHighlightedText
import org.xadfz.xianzhi.ui.comfortableSidePadding
import org.xadfz.xianzhi.ui.formatCount
import org.xadfz.xianzhi.util.ioDispatcher

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    container: AppContainer,
    navigator: AppNavigator,
    modifier: Modifier = Modifier,
    initialQuery: String = "",
    onQueryConsumed: () -> Unit = {},
) {
    val session = container.searchSession
    val settings = LocalSettings.current!!
    var searching by remember { mutableStateOf(false) }
    var historyVersion by remember { mutableIntStateOf(0) }
    val history = remember(historyVersion) { container.searchHistory.list() }
    val scope = rememberCoroutineScope()
    var activeJob by remember { mutableStateOf<Job?>(null) }

    var pendingKw by remember { mutableStateOf("") }
    var pendingTotal by remember { mutableIntStateOf(0) }
    var progressHits by remember { mutableIntStateOf(0) }
    var progressTarget by remember { mutableIntStateOf(0) }
    var forceStopped by remember { mutableStateOf(false) }

    val listState = rememberLazyListState(session.scrollIndex, session.scrollOffset)
    val totalArticles by produceState<Int?>(null) {
        value = withContext(ioDispatcher) { container.queries.totalArticles() }
    }

    fun finishSearch(hits: List<SearchHit>, total: Int, kw: String, cap: Int) {
        session.totalHits = total
        session.results = hits
        session.activeKeyword = kw
        session.resetForNewSearch()
        // 默认展开首个分类，立即可见命中片段；其余分类折叠保持整洁
        val firstCat = SearchGrouping.groupByCategory(hits).firstOrNull()?.category
        if (firstCat != null) session.expandedCats = setOf(firstCat)
        session.cappedAt = cap
        searching = false
    }

    fun doSearch(kwRaw: String) {
        val kw = kwRaw.trim()
        if (kw.isBlank()) return
        activeJob?.cancel()
        session.query = kw
        session.searched = true
        container.searchHistory.add(kw)
        historyVersion++
        val soft = settings.searchSoftLimit
        activeJob = scope.launch {
            searching = true
            progressTarget = 0
            progressHits = 0
            val total = withContext(ioDispatcher) { container.queries.countHits(kw) }
            if (total > soft) {
                searching = false
                pendingKw = kw
                pendingTotal = total
            } else {
                val hits = withContext(ioDispatcher) { container.queries.search(kw, soft) }
                finishSearch(hits, total, kw, 0)
            }
        }
    }

    fun continueSearch(kw: String, total: Int) {
        pendingTotal = 0
        activeJob?.cancel()
        val target = minOf(total, settings.searchHardLimit)
        activeJob = scope.launch {
            searching = true
            progressTarget = target
            progressHits = 0
            val acc = mutableListOf<SearchHit>()
            while (acc.size < target) {
                val batch = withContext(ioDispatcher) {
                    container.queries.searchPage(
                        kw, acc.size, minOf(Queries.SEARCH_FETCH_BATCH, target - acc.size),
                    )
                }
                if (batch.isEmpty()) break
                acc.addAll(batch)
                progressHits = acc.size
            }
            val capped = total > target
            finishSearch(acc, total, kw, if (capped) target else 0)
            if (capped) forceStopped = true
        }
    }

    fun cancelSearch(kw: String, total: Int) {
        pendingTotal = 0
        activeJob?.cancel()
        val soft = settings.searchSoftLimit
        activeJob = scope.launch {
            searching = true
            val hits = withContext(ioDispatcher) { container.queries.search(kw, soft) }
            finishSearch(hits, total, kw, soft)
        }
    }

    LaunchedEffect(session.activeKeyword, session.results) {
        if (session.requestScrollTop) {
            listState.scrollToItem(0)
            session.requestScrollTop = false
        }
    }
    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank() && session.results.isEmpty()) {
            doSearch(initialQuery)
            onQueryConsumed()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            session.scrollIndex = listState.firstVisibleItemIndex
            session.scrollOffset = listState.firstVisibleItemScrollOffset
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isCompact = maxWidth < 600.dp
            val side = comfortableSidePadding(maxContent = 960.dp, min = if (isCompact) 16.dp else 32.dp)

            Column(Modifier.fillMaxSize()) {
                // 标题与一体化胶囊检索条（对齐 Stitch FullTextSearch）
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = side, end = side, top = if (isCompact) 18.dp else 28.dp, bottom = 10.dp),
                ) {
                    Text(
                        "全文检索",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(14.dp))
                    SearchInputPill(
                        query = session.query,
                        placeholder = totalArticles?.let { "全库检索 ${formatCount(it)} 篇志书文献" }
                            ?: "全库检索志书文献",
                        searching = searching,
                        onQueryChange = { session.query = it },
                        onClear = {
                            activeJob?.cancel()
                            searching = false
                            session.clear()
                        },
                        onSearch = { doSearch(session.query) },
                    )
                }

                when {
                    searching -> if (progressTarget > 0) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = side, vertical = 20.dp)) {
                            Text(
                                "已检索 ${formatCount(progressHits)} / ${formatCount(progressTarget)} 篇…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            LinearProgressIndicator(
                                progress = {
                                    if (progressTarget > 0) progressHits.toFloat() / progressTarget else 0f
                                },
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().padding(32.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "正在全库并发检索…",
                                Modifier.padding(start = 12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    session.results.isNotEmpty() -> {
                        val groups = remember(session.results) {
                            SearchGrouping.groupByCategory(session.results)
                        }
                        val expanded = session.expandedCats
                        val anyExpanded = expanded.isNotEmpty()

                        // 摘要条 + 全部展开/收起按钮
                        Column(Modifier.fillMaxWidth().padding(horizontal = side)) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    buildString {
                                        append("命中 ${formatCount(session.totalHits)} 篇 · ${groups.size} 个书目分类")
                                        if (session.cappedAt > 0) {
                                            append("（已展示前 ${formatCount(session.cappedAt)} 篇）")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                SubtleActionButton(
                                    onClick = {
                                        session.expandedCats = if (anyExpanded) {
                                            emptySet()
                                        } else {
                                            groups.mapTo(HashSet()) { it.category }
                                        }
                                    },
                                ) {
                                    Text(
                                        if (anyExpanded) "全部收起" else "全部展开",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = side, end = side, top = 12.dp, bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            groups.forEach { group ->
                                val isOpen = group.category in expanded
                                stickyHeader(key = "cat-${group.category}") {
                                    CategoryGroupHeader(
                                        category = group.category,
                                        count = group.hits.size,
                                        expanded = isOpen,
                                        onClick = { session.toggleCategory(group.category) },
                                    )
                                }
                                if (isOpen) {
                                    items(group.hits, key = { it.id }) { hit ->
                                        SearchResultCard(
                                            hit = hit,
                                            keyword = session.activeKeyword,
                                            isCompact = isCompact,
                                            modifier = Modifier.padding(start = 6.dp),
                                            onClick = {
                                                navigator.openChapter(hit.id, session.activeKeyword)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    history.isNotEmpty() && !session.searched -> {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = side, end = side, top = 8.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "最近搜索",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = {
                                container.searchHistory.clear()
                                historyVersion++
                            }) { Text("清空") }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = side, end = side, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(history, key = { it }) { kw ->
                                Surface(
                                    onClick = { doSearch(kw) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Filled.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            kw,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> EmptyState(
                        glyph = "检",
                        title = if (session.searched) "未检索到相关篇目" else "输入关键词，全库检索志书文献",
                        hint = if (session.searched) "请尝试更换或精简关键词"
                        else "支持空格多词组合检索：西安 城墙 · 关中书院 · 大雁塔",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    if (pendingTotal > 0) {
        AlertDialog(
            onDismissRequest = { cancelSearch(pendingKw, pendingTotal) },
            title = { Text("检索结果较多") },
            text = {
                Text(
                    "本次检索共命中 ${formatCount(pendingTotal)} 篇，超过当前设定的 ${formatCount(settings.searchSoftLimit)} 条提醒阈值。" +
                        "继续加载将展示更多条目（上限 ${formatCount(settings.searchHardLimit)} 条）。",
                )
            },
            confirmButton = {
                TextButton(onClick = { continueSearch(pendingKw, pendingTotal) }) { Text("继续加载") }
            },
            dismissButton = {
                TextButton(onClick = { cancelSearch(pendingKw, pendingTotal) }) {
                    Text("仅看前 ${formatCount(settings.searchSoftLimit)} 篇")
                }
            },
        )
    }

    if (forceStopped) {
        AlertDialog(
            onDismissRequest = { forceStopped = false },
            title = { Text("已达单次展示上限") },
            text = {
                Text(
                    "检索结果已达到当前设定的 ${formatCount(settings.searchHardLimit)} 条上限，" +
                        "可在设置页调整检索阈值。",
                )
            },
            confirmButton = {
                TextButton(onClick = { forceStopped = false }) { Text("知道了") }
            },
        )
    }
}

@Composable
private fun SearchInputPill(
    query: String,
    placeholder: String,
    searching: Boolean,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSearch: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.weight(1f).fillMaxSize(),
            shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.Clear,
                            contentDescription = "清除",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        val enabled = query.isNotBlank() && !searching
        Surface(
            onClick = onSearch,
            enabled = enabled,
            modifier = Modifier.height(44.dp),
            shape = RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
            color = if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "检索",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

@Composable
private fun CategoryGroupHeader(
    category: String,
    count: Int,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = if (expanded) MaterialTheme.colorScheme.surfaceContainerLow
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (expanded) LocalIcons.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = if (expanded) "收起" else "展开",
                tint = if (expanded) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                category,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${formatCount(count)} 篇",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SearchResultCard(
    hit: SearchHit,
    keyword: String,
    isCompact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val ext = LocalXianzhiColors.current
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            if (isCompact) {
                Text(
                    buildHighlightedText(hit.title, keyword, ext.highlightBackground, ext.onHighlight),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    hit.bookTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        buildHighlightedText(hit.title, keyword, ext.highlightBackground, ext.onHighlight),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(
                        hit.bookTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val snip = hit.snippet
            if (snip != null) {
                Spacer(Modifier.height(6.dp))
                SnippetView(snip, keyword)
            }
        }
    }
}

@Composable
private fun SnippetView(snippet: SearchSnippet, keyword: String) {
    val ext = LocalXianzhiColors.current
    val onVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        snippet.lines.forEachIndexed { i, line ->
            val isHit = i == snippet.hitLine
            Text(
                buildHighlightedText(line, keyword, ext.highlightBackground, ext.onHighlight),
                style = if (isHit) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                color = if (isHit) onSurface else onVariant,
                maxLines = if (isHit) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!snippet.bodyHit) {
            Text(
                "（标题命中）",
                style = MaterialTheme.typography.labelSmall,
                color = onVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
