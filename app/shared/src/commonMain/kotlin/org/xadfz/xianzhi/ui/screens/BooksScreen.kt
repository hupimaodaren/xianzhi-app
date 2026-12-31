package org.xadfz.xianzhi.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.AppInfo
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.db.DbSchema
import org.xadfz.xianzhi.model.Article
import org.xadfz.xianzhi.model.Book
import org.xadfz.xianzhi.model.Category
import org.xadfz.xianzhi.model.TocExpansionMemory
import org.xadfz.xianzhi.model.TocGroup
import org.xadfz.xianzhi.model.TocLeaf
import org.xadfz.xianzhi.model.allGroupKeys
import org.xadfz.xianzhi.model.buildToc
import org.xadfz.xianzhi.model.filterToc
import org.xadfz.xianzhi.model.flattenToc
import org.xadfz.xianzhi.ui.AppNavigator
import org.xadfz.xianzhi.ui.CountBadge
import org.xadfz.xianzhi.ui.LocalIcons
import org.xadfz.xianzhi.ui.LocalXianzhiColors
import org.xadfz.xianzhi.ui.OutlinedBackButton
import org.xadfz.xianzhi.ui.Route
import org.xadfz.xianzhi.ui.SealBadge
import org.xadfz.xianzhi.ui.SubtleActionButton
import org.xadfz.xianzhi.ui.buildHighlightedText
import org.xadfz.xianzhi.ui.comfortableSidePadding
import org.xadfz.xianzhi.ui.formatCount
import org.xadfz.xianzhi.util.ioDispatcher

@Composable
fun BooksTab(
    container: AppContainer,
    navigator: AppNavigator,
    onQuickSearch: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    when (val route = navigator.current) {
        is Route.ArticleList -> ArticleListScreen(
            container = container,
            bookId = route.bookId,
            bookTitle = route.bookTitle,
            listState = navigator.listState("al-${route.bookId}"),
            onBack = { navigator.back() },
            onOpenArticle = { id -> navigator.openChapter(id) },
            modifier = modifier,
        )
        is Route.BookList -> BookListScreen(
            container = container,
            cat = route.cat,
            listState = navigator.listState("bl-${route.cat}"),
            onBack = { navigator.back() },
            onOpenBook = { id, title -> navigator.push(Route.ArticleList(id, title)) },
            modifier = modifier,
        )
        else -> CategoryScreen(
            container = container,
            listState = navigator.listState("cat"),
            onOpenCat = { cat -> navigator.push(Route.BookList(cat)) },
            onQuickSearch = onQuickSearch,
            modifier = modifier,
        )
    }
}

@Composable
private fun CategoryScreen(
    container: AppContainer,
    listState: LazyListState,
    onOpenCat: (String) -> Unit,
    onQuickSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val categories by produceState<List<Category>?>(null) {
        value = withContext(ioDispatcher) { container.queries.categories() }
    }
    var selectedRegion by remember { mutableStateOf<String?>(null) }
    var quickQuery by remember { mutableStateOf("") }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (categories == null) {
            LoadingBox()
            return@Surface
        }
        val allCats = categories!!
        val grouped = remember(allCats) {
            val byName = allCats.associateBy { it.name }
            val known = DbSchema.CATEGORY_GROUPS.mapNotNull { (groupTitle, names) ->
                val items = names.mapNotNull { byName[it] }
                if (items.isEmpty()) null else groupTitle to items
            }
            val knownSet = DbSchema.CATEGORY_ORDER.toHashSet()
            val extras = allCats.filter { it.name !in knownSet }
            if (extras.isEmpty()) known else known + ("其他" to extras)
        }
        val visibleGroups = remember(grouped, selectedRegion) {
            if (selectedRegion == null) grouped else grouped.filter { it.first == selectedRegion }
        }
        val totalBooks = remember(allCats) { allCats.sumOf { it.books.size } }
        val totalArticles = remember(allCats) { allCats.sumOf { it.articleCount } }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isCompact = maxWidth < 600.dp
            val side = comfortableSidePadding(maxContent = 1040.dp, min = if (isCompact) 16.dp else 32.dp)
            val cols = when {
                maxWidth >= 900.dp -> 3
                maxWidth >= 560.dp -> 2
                else -> 1
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = side,
                    end = side,
                    top = if (isCompact) 18.dp else 28.dp,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 顶部品牌与馆藏统计条（对齐 Stitch BooksHome Header）
                item(key = "masthead") {
                    BooksMasthead(
                        catCount = allCats.size,
                        bookCount = totalBooks,
                        articleCount = totalArticles,
                        isCompact = isCompact,
                    )
                }

                // 快捷检索条
                item(key = "quick-search") {
                    QuickSearchBar(
                        value = quickQuery,
                        onValueChange = { quickQuery = it },
                        articleCount = totalArticles,
                        isCompact = isCompact,
                        onSubmit = {
                            val kw = quickQuery.trim()
                            if (kw.isNotEmpty()) {
                                onQuickSearch(kw)
                                quickQuery = ""
                            } else {
                                onQuickSearch("")
                            }
                        },
                    )
                }

                // 地域筛选胶囊栏
                item(key = "region-tabs") {
                    RegionFilterTabs(
                        totalCats = allCats.size,
                        groups = grouped,
                        selectedRegion = selectedRegion,
                        onSelect = { selectedRegion = it },
                    )
                }

                // 分区标题 + 响应式多列卡片网格
                visibleGroups.forEach { (groupTitle, items) ->
                    val groupBooks = items.sumOf { it.books.size }
                    item(key = "header-$groupTitle") {
                        RegionSectionHeader(
                            title = groupTitle,
                            subtitle = "${items.size} 类 · ${formatCount(groupBooks)} 部",
                        )
                    }
                    val rows = items.chunked(cols)
                    itemsIndexed(rows, key = { rowIdx, _ -> "grid-$groupTitle-$rowIdx" }) { _, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            rowItems.forEach { cat ->
                                CategoryGridCard(
                                    title = cat.name.substringAfter(" · ", cat.name),
                                    bookCount = cat.books.size,
                                    articleCount = cat.articleCount,
                                    onClick = { onOpenCat(cat.name) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(cols - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BooksMasthead(
    catCount: Int,
    bookCount: Int,
    articleCount: Int,
    isCompact: Boolean,
) {
    Column(Modifier.fillMaxWidth()) {
        if (isCompact) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SealBadge(text = "志", size = 34.dp, solid = true)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        AppInfo.APP_NAME,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        "地方志全文离线阅读",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            CorpusStatsPill(catCount, bookCount, articleCount, Modifier.fillMaxWidth())
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        AppInfo.APP_NAME,
                        style = MaterialTheme.typography.displaySmall,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "地方志全文离线阅读",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
                CorpusStatsPill(catCount, bookCount, articleCount)
            }
        }
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun CorpusStatsPill(
    catCount: Int,
    bookCount: Int,
    articleCount: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        StatUnit(formatCount(catCount), "类目", highlight = false)
        StatDivider()
        StatUnit(formatCount(bookCount), "部书", highlight = false)
        StatDivider()
        StatUnit(formatCount(articleCount), "篇目", highlight = true)
    }
}

@Composable
private fun StatUnit(value: String, label: String, highlight: Boolean) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.Bold,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatDivider() {
    Box(
        Modifier
            .padding(horizontal = 14.dp)
            .size(width = 1.dp, height = 14.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun QuickSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    articleCount: Int,
    isCompact: Boolean,
    onSubmit: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.weight(1f).fillMaxSize(),
            shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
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
                    if (value.isEmpty()) {
                        Text(
                            if (isCompact) "检索 ${formatCount(articleCount)} 篇志书文献"
                            else "全库检索 ${formatCount(articleCount)} 篇志书文献（如：关中书院、大雁塔）",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Surface(
            onClick = onSubmit,
            modifier = Modifier.height(42.dp),
            shape = RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
            color = MaterialTheme.colorScheme.primary,
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "检索",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun RegionFilterTabs(
    totalCats: Int,
    groups: List<Pair<String, List<Category>>>,
    selectedRegion: String?,
    onSelect: (String?) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RegionUnderlineTab(
                label = "全部 ($totalCats)",
                selected = selectedRegion == null,
                onClick = { onSelect(null) },
            )
            groups.forEach { (title, items) ->
                val books = items.sumOf { it.books.size }
                RegionUnderlineTab(
                    label = "$title (${books}部)",
                    selected = selectedRegion == title,
                    onClick = { onSelect(title) },
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun RegionUnderlineTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val activeColor = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .drawBehind {
                if (selected) {
                    val stroke = 2.dp.toPx()
                    drawRect(
                        color = activeColor,
                        topLeft = Offset(0f, size.height - stroke),
                        size = Size(size.width, stroke),
                    )
                }
            }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RegionSectionHeader(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun CategoryGridCard(
    title: String,
    bookCount: Int,
    articleCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                "${formatCount(bookCount)} 部 · ${formatCount(articleCount)} 篇",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BookListScreen(
    container: AppContainer,
    cat: String,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenBook: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val books by produceState<List<Book>?>(null, cat) {
        value = withContext(ioDispatcher) { container.queries.booksOfCategory(cat) }
    }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (books == null) {
            LoadingBox()
            return@Surface
        }
        val list = books!!
        val totalArticles = remember(list) { list.sumOf { it.n } }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = comfortableSidePadding(maxContent = 920.dp, min = if (maxWidth < 600.dp) 16.dp else 32.dp)
            Column(Modifier.fillMaxSize()) {
                ContextHeaderBar(
                    title = cat,
                    badge = "${list.size} 部 · ${formatCount(totalArticles)} 篇",
                    sidePadding = side,
                    onBack = onBack,
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = side, end = side, top = 16.dp, bottom = 32.dp),
                ) {
                    item(key = "book-panel-top") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                list.forEachIndexed { i, book ->
                                    BookRow(
                                        index = i,
                                        title = book.title,
                                        count = book.n,
                                        onClick = { onOpenBook(book.id, book.title) },
                                    )
                                    if (i < list.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookRow(index: Int, title: String, count: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            (index + 1).toString().padStart(2, '0'),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.outline,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        CountBadge("${formatCount(count)} 篇")
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ArticleListScreen(
    container: AppContainer,
    bookId: String,
    bookTitle: String,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenArticle: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val articles by produceState<List<Article>?>(null, bookId) {
        value = withContext(ioDispatcher) { container.queries.articlesOfBook(bookId) }
    }
    val toc = remember(articles) { articles?.let { buildToc(it) } }
    var tocFilter by remember(bookId) { mutableStateOf("") }
    val filteredToc = remember(toc, tocFilter) {
        toc?.let { if (tocFilter.isBlank()) it else filterToc(it, tocFilter) }
    }
    val allKeys = remember(filteredToc) { filteredToc?.let { allGroupKeys(it) } ?: emptySet() }
    var expanded by remember(bookId, toc) {
        mutableStateOf(toc?.let { TocExpansionMemory.load(bookId, it) } ?: emptySet())
    }
    fun updateExpanded(keys: Set<String>) {
        expanded = keys
        TocExpansionMemory.save(bookId, keys)
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val readyToc = filteredToc
        if (articles == null || readyToc == null) {
            LoadingBox()
            return@Surface
        }
        val activeExpanded = if (tocFilter.isNotBlank()) allKeys else expanded
        val flat = remember(readyToc, activeExpanded) { flattenToc(readyToc, activeExpanded) }
        val hairline = MaterialTheme.colorScheme.outlineVariant
        val extColors = LocalXianzhiColors.current

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isCompact = maxWidth < 600.dp
            val side = comfortableSidePadding(maxContent = 920.dp, min = if (isCompact) 16.dp else 32.dp)
            Column(Modifier.fillMaxSize()) {
                ContextHeaderBar(
                    title = bookTitle.ifBlank { "全书目录" },
                    badge = "${formatCount(articles!!.size)} 篇",
                    sidePadding = side,
                    onBack = onBack,
                    actions = {
                        if (allKeys.isNotEmpty() && tocFilter.isBlank()) {
                            SubtleActionButton(
                                onClick = { updateExpanded(allKeys) },
                                enabled = expanded.size < allKeys.size,
                            ) {
                                Text(
                                    if (isCompact) "展开" else "全部展开",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (expanded.size < allKeys.size) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.outline,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            SubtleActionButton(
                                onClick = { updateExpanded(emptySet()) },
                                enabled = expanded.isNotEmpty(),
                            ) {
                                Text(
                                    if (isCompact) "收起" else "全部收起",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (expanded.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.outline,
                                )
                            }
                        }
                    },
                )
                if (articles!!.size >= 15) {
                    val matchedLeaves = remember(readyToc, tocFilter) {
                        if (tocFilter.isBlank()) articles!!.size
                        else readyToc.sumOf { if (it is TocGroup) it.leafCount else 1 }
                    }
                    TocFilterBar(
                        query = tocFilter,
                        matchedCount = matchedLeaves,
                        sidePadding = side,
                        onQueryChange = { tocFilter = it },
                    )
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = side, end = side, top = 16.dp, bottom = 32.dp),
                ) {
                    if (flat.isEmpty() && tocFilter.isNotBlank()) {
                        item(key = "toc-empty") {
                            Text(
                                "目录中未找到包含「${tocFilter.trim()}」的篇目",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    }
                    itemsIndexed(flat, key = { _, it -> it.key }) { idx, node ->
                        val isFirst = idx == 0
                        val borderMod = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                if (isFirst) {
                                    drawRect(hairline, Offset(0f, 0f), Size(size.width, 1f))
                                }
                                drawRect(hairline, Offset(0f, 0f), Size(1f, size.height))
                                drawRect(hairline, Offset(size.width - 1f, 0f), Size(1f, size.height))
                                drawRect(hairline, Offset(0f, size.height - 1f), Size(size.width, 1f))
                            }
                        when (node) {
                            is TocGroup -> {
                                val open = node.key in activeExpanded
                                val indent = ((node.level - 1) * 18).dp
                                Surface(
                                    modifier = borderMod,
                                    color = if (open) MaterialTheme.colorScheme.surfaceContainerLow
                                    else MaterialTheme.colorScheme.surface,
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (tocFilter.isBlank()) {
                                                    updateExpanded(
                                                        if (open) expanded - node.key else expanded + node.key,
                                                    )
                                                }
                                            }
                                            .padding(
                                                start = 14.dp + indent,
                                                end = 16.dp,
                                                top = 12.dp,
                                                bottom = 12.dp,
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            if (open) LocalIcons.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = if (open) "收起" else "展开",
                                            tint = if (open) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            if (tocFilter.isBlank()) androidx.compose.ui.text.AnnotatedString(node.title)
                                            else buildHighlightedText(
                                                node.title,
                                                tocFilter,
                                                extColors.highlightBackground,
                                                extColors.onHighlight,
                                            ),
                                            style = if (node.level == 1) MaterialTheme.typography.titleMedium
                                            else MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (node.articleId != null) {
                                            IconButton(
                                                onClick = { onOpenArticle(node.articleId) },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                    contentDescription = "读本篇",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        } else {
                                            Text(
                                                "${formatCount(node.leafCount)} 篇",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                            is TocLeaf -> {
                                val a = node.article
                                val indent = ((node.level - 1) * 18).dp
                                Surface(
                                    modifier = borderMod,
                                    color = MaterialTheme.colorScheme.surface,
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenArticle(a.id) }
                                            .padding(
                                                start = 18.dp + indent,
                                                end = 16.dp,
                                                top = 12.dp,
                                                bottom = 12.dp,
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (node.level > 1) {
                                            Box(
                                                Modifier
                                                    .size(width = 1.5.dp, height = 16.dp)
                                                    .background(MaterialTheme.colorScheme.outlineVariant),
                                            )
                                            Spacer(Modifier.width(12.dp))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                if (tocFilter.isBlank()) androidx.compose.ui.text.AnnotatedString(a.title)
                                                else buildHighlightedText(
                                                    a.title,
                                                    tocFilter,
                                                    extColors.highlightBackground,
                                                    extColors.onHighlight,
                                                ),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            if (a.date.isNotBlank()) {
                                                Text(
                                                    a.date,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.outline,
                                                    modifier = Modifier.padding(top = 2.dp),
                                                )
                                            }
                                        }
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.outlineVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TocFilterBar(
    query: String,
    matchedCount: Int,
    sidePadding: Dp,
    onQueryChange: (String) -> Unit,
) {
    val hairline = MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(hairline, Offset(0f, size.height - 1f), Size(size.width, 1f))
            },
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = sidePadding, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().height(34.dp),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                "筛选本书目录篇目…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotBlank()) {
                        Text(
                            "${formatCount(matchedCount)} 篇",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                        IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(26.dp)) {
                            Icon(
                                Icons.Filled.Clear,
                                contentDescription = "清除筛选",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 二级页通用上下文顶栏（对齐 Stitch BookToc / BookList Header） */
@Composable
fun ContextHeaderBar(
    title: String,
    badge: String? = null,
    sidePadding: Dp,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val hairline = MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    color = hairline,
                    topLeft = Offset(0f, size.height - 1f),
                    size = Size(size.width, 1f),
                )
            },
        color = MaterialTheme.colorScheme.background,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = sidePadding, end = sidePadding, top = 16.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedBackButton(onBack)
            Spacer(Modifier.width(12.dp))
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (badge != null) {
                    Spacer(Modifier.width(10.dp))
                    CountBadge(badge, accent = true)
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                actions()
            }
        }
    }
}

@Composable
private fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}
