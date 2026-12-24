package org.xadfz.xianzhi.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.db.DbSchema
import org.xadfz.xianzhi.history.HistoryEntry
import org.xadfz.xianzhi.model.Article
import org.xadfz.xianzhi.model.ArticleDetail
import org.xadfz.xianzhi.model.Book
import org.xadfz.xianzhi.model.Category
import org.xadfz.xianzhi.model.Collection
import org.xadfz.xianzhi.model.Neighbor
import org.xadfz.xianzhi.model.SearchHit
import org.xadfz.xianzhi.model.TocGroup
import org.xadfz.xianzhi.model.TocLeaf
import org.xadfz.xianzhi.model.TocNode
import org.xadfz.xianzhi.model.buildToc
import org.xadfz.xianzhi.model.flattenToc
import org.xadfz.xianzhi.notes.ArticleNote
import org.xadfz.xianzhi.render.ArticleGlyphReport
import org.xadfz.xianzhi.render.inspectArticleGlyphs
import org.xadfz.xianzhi.render.plainText
import org.xadfz.xianzhi.render.splitParagraphs
import org.xadfz.xianzhi.search.SearchGrouping
import org.xadfz.xianzhi.settings.SettingsKeys
import org.xadfz.xianzhi.ui.AddToCollectionDialog
import org.xadfz.xianzhi.ui.LocalIcons
import org.xadfz.xianzhi.ui.LocalSettings
import org.xadfz.xianzhi.ui.LocalXianzhiColors
import org.xadfz.xianzhi.ui.ParagraphBlock
import org.xadfz.xianzhi.ui.SettingsState
import org.xadfz.xianzhi.ui.ThemeMode
import org.xadfz.xianzhi.ui.buildHighlightedText
import org.xadfz.xianzhi.ui.formatCount
import org.xadfz.xianzhi.ui.fullCjkFontFamily
import org.xadfz.xianzhi.ui.rememberMissingGlyph
import org.xadfz.xianzhi.util.fileExists
import org.xadfz.xianzhi.util.formatHistoryTime
import org.xadfz.xianzhi.util.ioDispatcher

private val wbWhitespace = Regex("""\s+""")

private data class WorkbenchArticleBundle(
    val detail: ArticleDetail,
    val prev: Neighbor?,
    val next: Neighbor?,
    val articleIndex: Int, // 1-based index within book
    val bookTotal: Int,
    val bookCat: String,
    val glyphReport: ArticleGlyphReport,
)

/**
 * 学者多栏研究工作台（方案二 · 查·阅·记同屏）：
 * - 左栏 (304dp, 可折叠)：志书目录树 + 跨志互见 / 全文检索结果
 * - 中栏 (flex)：沉浸正文研读区（面包屑、页码、生僻字与缺字图、键盘翻篇、进度条）
 * - 右栏 (296dp, 可折叠)：排版与全字库开关、生僻字考检卡、收藏摘录与批注、历史入口
 */
@Composable
fun WorkbenchScreen(
    container: AppContainer,
    categories: List<Category>,
    activeArticleId: Long?,
    activeHighlight: String?,
    leftPaneOpen: Boolean,
    rightPaneOpen: Boolean,
    leftTab: Int, // 0 = 志书目录树, 1 = 检索结果
    searching: Boolean,
    pendingSearchCount: Int = 0,
    searchProgressHits: Int,
    searchProgressTarget: Int,
    searchHistoryVersion: Int,
    onLeftTabChange: (Int) -> Unit,
    onSelectArticle: (Long, String?) -> Unit,
    onRunSearch: (String) -> Unit,
    onOpenLibraryHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = LocalSettings.current!!
    val scope = rememberCoroutineScope()

    // 若未指定文章，自动加载最近阅读篇目或首部志书的第一篇正文
    LaunchedEffect(activeArticleId, categories) {
        if (activeArticleId == null && categories.isNotEmpty()) {
            val resolvedId = withContext(ioDispatcher) {
                container.history.list().firstOrNull()?.articleId ?: run {
                    val frontMatter = setOf("封面", "扉页", "版权页", "目录")
                    categories.firstOrNull()?.books?.firstOrNull()?.let { firstBook ->
                        val arts = container.queries.articlesOfBook(firstBook.id)
                        arts.firstOrNull { it.title.trim() !in frontMatter }?.id
                            ?: arts.firstOrNull()?.id
                    }
                }
            }
            if (resolvedId != null) {
                onSelectArticle(resolvedId, null)
            }
        }
    }

    // 读取当前篇目完整信息（含上下篇、本卷序号、生僻字/缺字图考检）
    val bundle by produceState<WorkbenchArticleBundle?>(null, activeArticleId) {
        val id = activeArticleId ?: run {
            value = null
            return@produceState
        }
        value = withContext(ioDispatcher) {
            val d = container.queries.articleDetail(id) ?: return@withContext null
            val arts = container.queries.articlesOfBook(d.bookId)
            val idx = arts.indexOfFirst { it.id == id }
            val cat = categories.firstOrNull { c -> c.books.any { it.id == d.bookId } }?.name.orEmpty()
            val report = inspectArticleGlyphs(
                title = d.title,
                body = d.body,
                existingMissingFilter = { fileExists(container.missingImagePath(it)) },
            )
            WorkbenchArticleBundle(
                detail = d,
                prev = container.queries.neighbor(d.bookId, id, next = false),
                next = container.queries.neighbor(d.bookId, id, next = true),
                articleIndex = if (idx >= 0) idx + 1 else 1,
                bookTotal = arts.size.coerceAtLeast(1),
                bookCat = cat,
                glyphReport = report,
            )
        }
    }

    // 记录阅历
    LaunchedEffect(bundle?.detail?.id) {
        val d = bundle?.detail ?: return@LaunchedEffect
        withContext(ioDispatcher) {
            container.history.record(d.id, d.title, d.bookId, d.bookTitle)
        }
    }

    // 收藏状态与合集列表
    var favorited by remember(activeArticleId) { mutableStateOf(false) }
    var currentCollId by remember(activeArticleId) { mutableStateOf<Long?>(null) }
    LaunchedEffect(activeArticleId, container.favorites.version) {
        val id = activeArticleId ?: run {
            favorited = false
            currentCollId = null
            return@LaunchedEffect
        }
        val fav = withContext(ioDispatcher) { container.favorites.getFavoriteByArticleId(id) }
        favorited = fav != null
        currentCollId = fav?.collectionId
    }
    val collections by produceState<List<Collection>>(emptyList(), container.favorites.version) {
        value = withContext(ioDispatcher) { container.favorites.listCollections() }
    }
    var showCollDialog by remember(activeArticleId) { mutableStateOf(false) }

    // 本篇摘录批注
    val articleNotes by produceState<List<ArticleNote>>(emptyList(), activeArticleId, container.notes.version) {
        val id = activeArticleId ?: run {
            value = emptyList()
            return@produceState
        }
        value = withContext(ioDispatcher) { container.notes.listForArticle(id) }
    }

    // 最近阅读（供左栏互见兜底与右栏底部阅历栏）
    val historyEntries by produceState<List<HistoryEntry>>(emptyList(), container.history.version) {
        value = withContext(ioDispatcher) { container.history.list().take(12) }
    }

    // 志书目录树展开与缓存（由 Workbench 持有，切 tab 不丢状态）
    var expandedBooks by remember { mutableStateOf<Set<String>>(emptySet()) }
    val expandedTocKeys = remember { mutableStateMapOf<String, Set<String>>() }
    val bookArticlesCache = remember { mutableStateMapOf<String, List<Article>>() }
    val bookTocCache = remember { mutableStateMapOf<String, List<TocNode>>() }
    val loadingBooks = remember { mutableStateMapOf<String, Boolean>() }

    // 打开任意篇目时自动展开所属志书并加载其目录树
    LaunchedEffect(bundle?.detail?.bookId) {
        val bookId = bundle?.detail?.bookId ?: return@LaunchedEffect
        if (bookId !in expandedBooks) {
            expandedBooks = setOf(bookId) + expandedBooks.take(2)
        }
        if (bookId !in bookArticlesCache && loadingBooks[bookId] != true) {
            loadingBooks[bookId] = true
            val arts = withContext(ioDispatcher) { container.queries.articlesOfBook(bookId) }
            bookArticlesCache[bookId] = arts
            val toc = buildToc(arts)
            bookTocCache[bookId] = toc
            // 自动展开包含当前篇目的卷分组
            if (expandedTocKeys[bookId] == null && toc.size <= 16) {
                val activePath = arts.firstOrNull { it.id == bundle?.detail?.id }?.path.orEmpty()
                if (activePath.isNotBlank()) {
                    val parts = activePath.split("/").filter { it.isNotBlank() }
                    val autoKeys = buildSet {
                        var prefix = ""
                        for (p in parts) {
                            prefix = if (prefix.isEmpty()) p else "$prefix/$p"
                            add(prefix)
                        }
                    }
                    expandedTocKeys[bookId] = autoKeys
                }
            }
            loadingBooks[bookId] = false
        }
    }

    val toggleBookExpand: (String) -> Unit = { bookId ->
        if (bookId in expandedBooks) {
            expandedBooks = expandedBooks - bookId
        } else {
            expandedBooks = expandedBooks + bookId
            if (bookId !in bookArticlesCache && loadingBooks[bookId] != true) {
                loadingBooks[bookId] = true
                scope.launch {
                    val arts = withContext(ioDispatcher) { container.queries.articlesOfBook(bookId) }
                    bookArticlesCache[bookId] = arts
                    bookTocCache[bookId] = buildToc(arts)
                    loadingBooks[bookId] = false
                }
            }
        }
    }

    val toggleTocGroup: (String, String) -> Unit = { bookId, groupKey ->
        val cur = expandedTocKeys[bookId].orEmpty()
        expandedTocKeys[bookId] = if (groupKey in cur) cur - groupKey else cur + groupKey
    }

    Row(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // 左栏：志书目录树 / 检索结果
        AnimatedVisibility(
            visible = leftPaneOpen,
            enter = expandHorizontally(expandFrom = Alignment.Start),
            exit = shrinkHorizontally(shrinkTowards = Alignment.Start),
        ) {
            WorkbenchLeftPane(
                container = container,
                categories = categories,
                leftTab = leftTab,
                onLeftTabChange = onLeftTabChange,
                activeArticleId = activeArticleId,
                activeBookId = bundle?.detail?.bookId,
                expandedBooks = expandedBooks,
                expandedTocKeys = expandedTocKeys,
                bookArticlesCache = bookArticlesCache,
                bookTocCache = bookTocCache,
                loadingBooks = loadingBooks,
                searching = searching,
                pendingSearchCount = pendingSearchCount,
                searchProgressHits = searchProgressHits,
                searchProgressTarget = searchProgressTarget,
                searchHistoryVersion = searchHistoryVersion,
                historyEntries = historyEntries,
                onToggleBook = toggleBookExpand,
                onToggleTocGroup = toggleTocGroup,
                onOpenArticle = onSelectArticle,
                onRunSearch = onRunSearch,
            )
        }

        // 中栏：沉浸正文阅读纸面
        WorkbenchCenterReader(
            container = container,
            bundle = bundle,
            highlight = activeHighlight,
            settings = settings,
            onOpenArticle = { id -> onSelectArticle(id, activeHighlight) },
            onRevealBook = { bookId ->
                onLeftTabChange(0)
                if (bookId !in expandedBooks) toggleBookExpand(bookId)
            },
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )

        // 右栏：排版与字库、生僻字考检、收藏摘录与批注
        AnimatedVisibility(
            visible = rightPaneOpen,
            enter = expandHorizontally(expandFrom = Alignment.End),
            exit = shrinkHorizontally(shrinkTowards = Alignment.End),
        ) {
            WorkbenchRightInspector(
                container = container,
                bundle = bundle,
                settings = settings,
                favorited = favorited,
                notes = articleNotes,
                historyEntries = historyEntries,
                onToggleBookmark = { showCollDialog = true },
                onAddNote = { text ->
                    val d = bundle?.detail ?: return@WorkbenchRightInspector
                    scope.launch(ioDispatcher) {
                        container.notes.add(d.id, d.title, d.bookId, d.bookTitle, text)
                    }
                },
                onRemoveNote = { noteId ->
                    scope.launch(ioDispatcher) { container.notes.remove(noteId) }
                },
                onSearchRareChar = { glyph -> onRunSearch(glyph) },
                onOpenHistoryItem = { id -> onSelectArticle(id, null) },
                onOpenAllHistory = onOpenLibraryHistory,
            )
        }
    }

    val detailForDialog = bundle?.detail
    if (showCollDialog && detailForDialog != null) {
        AddToCollectionDialog(
            articleTitle = detailForDialog.title,
            collections = collections,
            currentCollectionId = currentCollId,
            favorited = favorited,
            onDismiss = { showCollDialog = false },
            onSelect = { collId ->
                val wasFav = favorited
                favorited = true
                currentCollId = collId
                showCollDialog = false
                scope.launch(ioDispatcher) {
                    if (wasFav) {
                        container.favorites.moveToCollection(detailForDialog.id, collId)
                    } else {
                        container.favorites.addFavorite(
                            articleId = detailForDialog.id,
                            title = detailForDialog.title,
                            bookId = detailForDialog.bookId,
                            bookTitle = detailForDialog.bookTitle,
                            cat = bundle?.bookCat.orEmpty(),
                            collectionId = collId,
                        )
                    }
                }
            },
            onCreateCollection = { name ->
                val wasFav = favorited
                showCollDialog = false
                scope.launch(ioDispatcher) {
                    val newCollId = container.favorites.createCollection(name)
                    if (newCollId != null) {
                        if (wasFav) {
                            container.favorites.moveToCollection(detailForDialog.id, newCollId)
                        } else {
                            container.favorites.addFavorite(
                                articleId = detailForDialog.id,
                                title = detailForDialog.title,
                                bookId = detailForDialog.bookId,
                                bookTitle = detailForDialog.bookTitle,
                                cat = bundle?.bookCat.orEmpty(),
                                collectionId = newCollId,
                            )
                        }
                    }
                }
            },
            onRemove = {
                favorited = false
                currentCollId = null
                showCollDialog = false
                scope.launch(ioDispatcher) {
                    container.favorites.removeFavorite(detailForDialog.id)
                }
            },
        )
    }
}

// =========================================================================
// 左栏：志书目录树 & 检索结果
// =========================================================================

@Composable
private fun WorkbenchLeftPane(
    container: AppContainer,
    categories: List<Category>,
    leftTab: Int,
    onLeftTabChange: (Int) -> Unit,
    activeArticleId: Long?,
    activeBookId: String?,
    expandedBooks: Set<String>,
    expandedTocKeys: Map<String, Set<String>>,
    bookArticlesCache: Map<String, List<Article>>,
    bookTocCache: Map<String, List<TocNode>>,
    loadingBooks: Map<String, Boolean>,
    searching: Boolean,
    pendingSearchCount: Int,
    searchProgressHits: Int,
    searchProgressTarget: Int,
    searchHistoryVersion: Int,
    historyEntries: List<HistoryEntry>,
    onToggleBook: (String) -> Unit,
    onToggleTocGroup: (String, String) -> Unit,
    onOpenArticle: (Long, String?) -> Unit,
    onRunSearch: (String) -> Unit,
) {
    val ext = LocalXianzhiColors.current
    val hairline = MaterialTheme.colorScheme.outlineVariant
    val session = container.searchSession

    Column(
        modifier = Modifier
            .width(304.dp)
            .fillMaxHeight()
            .background(ext.paneBackground)
            .drawBehind {
                drawRect(
                    color = hairline,
                    topLeft = Offset(size.width - 1f, 0f),
                    size = Size(1f, size.height),
                )
            }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 顶部双栏切换器
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.fillMaxWidth().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                LeftPaneTab(
                    label = "志书目录树",
                    selected = leftTab == 0,
                    onClick = { onLeftTabChange(0) },
                    modifier = Modifier.weight(1f),
                )
                val hitLabel = if (session.totalHits > 0) "检索结果 (${formatCount(session.totalHits)})"
                else "检索结果"
                LeftPaneTab(
                    label = hitLabel,
                    selected = leftTab == 1,
                    onClick = { onLeftTabChange(1) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (leftTab == 0) {
            DirectoryTreeBody(
                categories = categories,
                activeArticleId = activeArticleId,
                activeBookId = activeBookId,
                expandedBooks = expandedBooks,
                expandedTocKeys = expandedTocKeys,
                bookArticlesCache = bookArticlesCache,
                bookTocCache = bookTocCache,
                loadingBooks = loadingBooks,
                onToggleBook = onToggleBook,
                onToggleTocGroup = onToggleTocGroup,
                onOpenArticle = { id -> onOpenArticle(id, null) },
                modifier = Modifier.weight(1f),
            )
        } else {
            SearchHitsBody(
                container = container,
                activeArticleId = activeArticleId,
                searching = searching,
                pendingConfirm = pendingSearchCount > 0,
                pendingCount = pendingSearchCount,
                progressHits = searchProgressHits,
                progressTarget = searchProgressTarget,
                historyVersion = searchHistoryVersion,
                onOpenHit = { id, kw -> onOpenArticle(id, kw) },
                onRunSearch = onRunSearch,
                modifier = Modifier.weight(1f),
            )
        }

        // 底部固定区：同词条互见（跨志书）或跨志近期阅历
        CrossBookReferencesBox(
            activeBookId = activeBookId,
            activeKeyword = session.activeKeyword,
            searchHits = session.results,
            historyEntries = historyEntries,
            onOpenHit = onOpenArticle,
        )
    }
}

@Composable
private fun LeftPaneTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Box(Modifier.padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DirectoryTreeBody(
    categories: List<Category>,
    activeArticleId: Long?,
    activeBookId: String?,
    expandedBooks: Set<String>,
    expandedTocKeys: Map<String, Set<String>>,
    bookArticlesCache: Map<String, List<Article>>,
    bookTocCache: Map<String, List<TocNode>>,
    loadingBooks: Map<String, Boolean>,
    onToggleBook: (String) -> Unit,
    onToggleTocGroup: (String, String) -> Unit,
    onOpenArticle: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalXianzhiColors.current
    val hairline = MaterialTheme.colorScheme.outlineVariant
    var filterText by remember { mutableStateOf("") }
    var selectedRegion by remember { mutableStateOf<String?>(null) }

    val grouped = remember(categories) {
        val byName = categories.associateBy { it.name }
        val known = DbSchema.CATEGORY_GROUPS.mapNotNull { (groupTitle, names) ->
            val items = names.mapNotNull { byName[it] }
            if (items.isEmpty()) null else groupTitle to items
        }
        val knownSet = DbSchema.CATEGORY_ORDER.toHashSet()
        val extras = categories.filter { it.name !in knownSet }
        if (extras.isEmpty()) known else known + ("其他" to extras)
    }

    val flatBooks = remember(grouped, selectedRegion, filterText, activeBookId) {
        val q = filterText.trim()
        val sourceCats = if (selectedRegion == null) {
            grouped.flatMap { it.second }
        } else {
            grouped.firstOrNull { it.first == selectedRegion }?.second.orEmpty()
        }
        val books = sourceCats.flatMap { cat ->
            cat.books.filter { b ->
                q.isEmpty() || b.title.contains(q, ignoreCase = true) || cat.name.contains(q, ignoreCase = true)
            }
        }
        // 将当前阅读的志书置顶显示，方便考据定位与展开目录
        if (q.isEmpty() && activeBookId != null) {
            val active = books.filter { it.id == activeBookId }
            if (active.isNotEmpty()) active + books.filter { it.id != activeBookId } else books
        } else {
            books
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // 轻量筛选输入
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, hairline),
            modifier = Modifier.fillMaxWidth().height(30.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(13.dp),
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (filterText.isEmpty()) {
                        Text(
                            "筛选志书或类目…",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    BasicTextField(
                        value = filterText,
                        onValueChange = { filterText = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (filterText.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Clear,
                        contentDescription = "清除筛选",
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(13.dp).clickable { filterText = "" },
                    )
                }
            }
        }

        // 地域小胶囊筛选
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            RegionTinyChip("全部", selectedRegion == null) { selectedRegion = null }
            grouped.forEach { (title, _) ->
                val shortLabel = when (title) {
                    "西安市" -> "西安"
                    "陕西省" -> "陕西"
                    else -> title
                }
                RegionTinyChip(
                    label = shortLabel,
                    selected = selectedRegion == title,
                ) { selectedRegion = title }
            }
        }

        // 志书 + 展开目录树（扁平化 LazyColumn，大书流畅）
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            flatBooks.forEach { book ->
                val isOpen = book.id in expandedBooks
                val isActiveBook = book.id == activeBookId

                item(key = "book-${book.id}") {
                    Surface(
                        onClick = { onToggleBook(book.id) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (isOpen || isActiveBook) MaterialTheme.colorScheme.surface
                        else Color.Transparent,
                        border = if (isOpen || isActiveBook) BorderStroke(1.dp, hairline) else null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (isOpen) LocalIcons.ExpandMore
                                else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = if (isOpen || isActiveBook) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(15.dp),
                            )
                            Icon(
                                imageVector = LocalIcons.MenuBook,
                                contentDescription = null,
                                tint = if (isOpen || isActiveBook) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "《${book.title}》",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isOpen || isActiveBook) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                color = if (isOpen || isActiveBook) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${book.n}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                ),
                                color = if (isActiveBook) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }

                if (isOpen) {
                    val loading = loadingBooks[book.id] == true
                    val toc = bookTocCache[book.id]
                    val arts = bookArticlesCache[book.id]
                    if (loading || toc == null) {
                        item(key = "loading-${book.id}") {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 26.dp, top = 4.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.5.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "正在展开目录…",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.outline,
                                )
                            }
                        }
                    } else {
                        val openKeys = expandedTocKeys[book.id].orEmpty()
                        val flatNodes = flattenToc(toc, openKeys)
                        // 超过 300 篇的大书默认渲染前 300 个可见节点，引导用筛选/检索定位
                        val visibleNodes = if (flatNodes.size > 300) flatNodes.take(300) else flatNodes
                        items(
                            items = visibleNodes,
                            key = { "toc-${book.id}-${it.key}" },
                        ) { node ->
                            val indent = ((node.level - 1).coerceAtMost(4) * 12).dp
                            when (node) {
                                is TocGroup -> {
                                    val grpOpen = node.key in openKeys
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp + indent, end = 2.dp)
                                            .drawBehind {
                                                drawRect(
                                                    color = hairline,
                                                    topLeft = Offset(-6f, 0f),
                                                    size = Size(1f, size.height),
                                                )
                                            }
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable { onToggleTocGroup(book.id, node.key) }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (grpOpen) LocalIcons.ExpandMore
                                            else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = node.title,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "${node.leafCount}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                            ),
                                            color = MaterialTheme.colorScheme.outline,
                                        )
                                    }
                                }
                                is TocLeaf -> {
                                    val isActive = node.article.id == activeArticleId
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp + indent, end = 2.dp)
                                            .drawBehind {
                                                drawRect(
                                                    color = hairline,
                                                    topLeft = Offset(-6f, 0f),
                                                    size = Size(1f, size.height),
                                                )
                                            }
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                if (isActive) MaterialTheme.colorScheme.primaryContainer
                                                else Color.Transparent,
                                            )
                                            .clickable { onOpenArticle(node.article.id) }
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = node.article.title,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                            ),
                                            color = if (isActive) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (isActive) {
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(ext.accentCinnabar),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (flatNodes.size > 300 && arts != null) {
                            item(key = "trunc-${book.id}") {
                                Text(
                                    text = "已显示前 300 项（共 ${formatCount(arts.size)} 篇，请使用顶部检索直达）",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RegionTinyChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun SearchHitsBody(
    container: AppContainer,
    activeArticleId: Long?,
    searching: Boolean,
    pendingConfirm: Boolean,
    pendingCount: Int,
    progressHits: Int,
    progressTarget: Int,
    historyVersion: Int,
    onOpenHit: (Long, String) -> Unit,
    onRunSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = container.searchSession
    val ext = LocalXianzhiColors.current
    val hairline = MaterialTheme.colorScheme.outlineVariant
    val recentSearches = remember(historyVersion) { container.searchHistory.list().take(8) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            searching -> {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (progressTarget > 0) {
                        Text(
                            "已检索 ${formatCount(progressHits)} / ${formatCount(progressTarget)} 篇…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LinearProgressIndicator(
                            progress = { (progressHits.toFloat() / progressTarget).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "正在多核并发检索…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            session.results.isNotEmpty() -> {
                val groups = remember(session.results) { SearchGrouping.groupByCategory(session.results) }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = buildString {
                            append("命中 ${formatCount(session.totalHits)} 篇")
                            if (session.cappedAt > 0) append("（前 ${formatCount(session.cappedAt)}）")
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val anyOpen = session.expandedCats.isNotEmpty()
                    Text(
                        text = if (anyOpen) "全部收起" else "全部展开",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            session.expandedCats = if (anyOpen) emptySet()
                            else groups.mapTo(HashSet()) { it.category }
                        },
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    groups.forEach { group ->
                        val open = group.category in session.expandedCats
                        item(key = "sh-cat-${group.category}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(MaterialTheme.colorScheme.background)
                                    .border(1.dp, hairline, RoundedCornerShape(5.dp))
                                    .clickable { session.toggleCategory(group.category) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (open) LocalIcons.ExpandMore
                                    else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = if (open) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = group.category.substringAfter(" · ", group.category),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${group.hits.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (open) {
                            items(group.hits, key = { "sh-${it.id}" }) { hit ->
                                val isActive = hit.id == activeArticleId
                                Surface(
                                    onClick = { onOpenHit(hit.id, session.activeKeyword) },
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isActive) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        else hairline,
                                    ),
                                    modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = buildHighlightedText(
                                                    hit.title,
                                                    session.activeKeyword,
                                                    ext.highlightBackground,
                                                    ext.onHighlight,
                                                ),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 11.5.sp,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (isActive) {
                                                Spacer(Modifier.width(4.dp))
                                                Box(
                                                    Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(ext.accentCinnabar),
                                                )
                                            }
                                        }
                                        Text(
                                            text = "《${hit.bookTitle}》",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        hit.snippet?.let { snip ->
                                            val line = snip.lines.getOrNull(snip.hitLine)
                                                ?: snip.lines.firstOrNull().orEmpty()
                                            if (line.isNotBlank()) {
                                                Text(
                                                    text = buildHighlightedText(
                                                        line,
                                                        session.activeKeyword,
                                                        ext.highlightBackground,
                                                        ext.onHighlight,
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 11.sp,
                                                        lineHeight = 16.sp,
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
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

            else -> {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = when {
                            pendingConfirm -> "已命中 ${formatCount(pendingCount)} 篇，请在弹窗中选择加载范围…"
                            session.searched -> "未检索到「${session.query}」相关篇目"
                            else -> "在顶部输入关键词即可全库并发检索"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "推荐考据词条",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.outline,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("𰛴河", "大雁塔", "关中书院", "终南山", "城墙").forEach { kw ->
                            Surface(
                                onClick = { onRunSearch(kw) },
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, hairline),
                            ) {
                                Text(
                                    text = kw,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                    if (recentSearches.isNotEmpty()) {
                        HorizontalDivider(color = hairline)
                        Text(
                            text = "近期检索",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.outline,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            recentSearches.forEach { kw ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { onRunSearch(kw) }
                                        .padding(horizontal = 6.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = kw,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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

@Composable
private fun CrossBookReferencesBox(
    activeBookId: String?,
    activeKeyword: String,
    searchHits: List<SearchHit>,
    historyEntries: List<HistoryEntry>,
    onOpenHit: (Long, String?) -> Unit,
) {
    val ext = LocalXianzhiColors.current
    val hairline = MaterialTheme.colorScheme.outlineVariant

    val crossHits = remember(searchHits, activeBookId) {
        if (activeKeyword.isBlank()) emptyList()
        else searchHits.filter { it.book != activeBookId }.take(2)
    }
    val crossHistory = remember(historyEntries, activeBookId) {
        historyEntries.filter { it.bookId != activeBookId }.take(2)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(hairline, Offset(0f, 0f), Size(size.width, 1f))
            }
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (crossHits.isNotEmpty()) {
            val totalCross = searchHits.count { it.book != activeBookId }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "同词条互见（跨志书）",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "$totalCross 条",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            crossHits.forEach { hit ->
                Surface(
                    onClick = { onOpenHit(hit.id, activeKeyword) },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "《${hit.bookTitle}》· ${hit.title}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val snip = hit.snippet?.let { s ->
                            s.lines.getOrNull(s.hitLine) ?: s.lines.firstOrNull()
                        }.orEmpty()
                        if (snip.isNotBlank()) {
                            Text(
                                text = buildHighlightedText(
                                    snip,
                                    activeKeyword,
                                    ext.highlightBackground,
                                    ext.onHighlight,
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        } else if (crossHistory.isNotEmpty()) {
            Text(
                "近期跨志阅历",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            crossHistory.forEach { entry ->
                Surface(
                    onClick = { onOpenHit(entry.articleId, null) },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "《${entry.bookTitle}》· ${entry.title}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        } else {
            Text(
                "提示：在顶部检索后，此处自动呈现跨志书同词条互见摘录。",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

// =========================================================================
// 中栏：沉浸正文研读纸面
// =========================================================================

@Composable
private fun WorkbenchCenterReader(
    container: AppContainer,
    bundle: WorkbenchArticleBundle?,
    highlight: String?,
    settings: SettingsState,
    onOpenArticle: (Long) -> Unit,
    onRevealBook: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalXianzhiColors.current

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
    ) {
        if (bundle == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            return@Surface
        }

        val detail = bundle.detail
        val paragraphs = remember(detail.body) { splitParagraphs(detail.body) }
        val hitParagraph = remember(detail.id, highlight) {
            val kw = highlight
            if (kw.isNullOrBlank()) -1
            else {
                val idx = paragraphs.indexOfFirst { plainText(it).contains(kw) }
                if (idx >= 0) idx
                else {
                    val kwFlat = kw.replace(wbWhitespace, "")
                    if (kwFlat.isEmpty()) -1
                    else paragraphs.indexOfFirst {
                        plainText(it).replace(wbWhitespace, "").contains(kwFlat)
                    }
                }
            }
        }

        val listState: LazyListState = remember(detail.id) { LazyListState(0, 0) }
        LaunchedEffect(detail.id, highlight) {
            if (hitParagraph >= 0) {
                val itemIndex = hitParagraph + 1
                listState.scrollToItem(itemIndex)
                withFrameNanos { }
                val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
                if (info != null) {
                    val vh = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
                    val delta = info.offset + info.size / 2f -
                        (listState.layoutInfo.viewportStartOffset + vh / 2f)
                    listState.scroll { scrollBy(delta) }
                }
            } else {
                val idx = container.settings.getInt(SettingsKeys.readerIndex(detail.id), 0)
                val off = container.settings.getInt(SettingsKeys.readerOffset(detail.id), 0)
                if (idx > 0 || off > 0) listState.scrollToItem(idx, off)
            }
        }
        DisposableEffect(detail.id) {
            onDispose {
                container.settings.putInt(
                    SettingsKeys.readerIndex(detail.id), listState.firstVisibleItemIndex,
                )
                container.settings.putInt(
                    SettingsKeys.readerOffset(detail.id), listState.firstVisibleItemScrollOffset,
                )
            }
        }

        val progressPct by remember(detail.id, paragraphs.size) {
            derivedStateOf {
                val total = (paragraphs.size + 1).coerceAtLeast(1)
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                (((lastVisible + 1).toFloat() / total) * 100f).toInt().coerceIn(0, 100)
            }
        }

        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(detail.id) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
        }

        Column(Modifier.fillMaxSize()) {
            // 面包屑与页码条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawRect(ext.subtleDivider, Offset(0f, size.height - 1f), Size(size.width, 1f))
                    }
                    .padding(horizontal = 36.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "《${detail.bookTitle}》",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { onRevealBook(detail.bookId) },
                    )
                    if (detail.vol.isNotBlank()) {
                        Text("/", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        Text(
                            text = detail.vol,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("/", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "第 ${bundle.articleIndex} / ${formatCount(bundle.bookTotal)} 篇 · #${detail.id}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            // 正文滚动纸面（外层 Box 承载 weight(1f)，内层 SelectionContainer 确保底栏始终固定可见）
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                SelectionContainer(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxSize()
                                .focusRequester(focusRequester)
                                .focusable()
                                .onKeyEvent { e ->
                                    if (e.type == KeyEventType.KeyUp) {
                                        when (e.key) {
                                            Key.DirectionLeft -> {
                                                bundle.prev?.let { onOpenArticle(it.id) }; true
                                            }
                                            Key.DirectionRight -> {
                                                bundle.next?.let { onOpenArticle(it.id) }; true
                                            }
                                            else -> false
                                        }
                                    } else {
                                        false
                                    }
                                },
                            contentPadding = PaddingValues(horizontal = 36.dp, vertical = 24.dp),
                        ) {
                            item(key = "wb-header-${detail.id}") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = detail.title,
                                        style = MaterialTheme.typography.displaySmall.copy(
                                            fontSize = 26.sp,
                                            lineHeight = 35.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        val metaParts = buildList {
                                            if (bundle.bookCat.isNotBlank()) add(bundle.bookCat.substringAfter(" · ", bundle.bookCat))
                                            if (detail.date.isNotBlank()) add(detail.date)
                                            add("约 ${formatCount(bundle.glyphReport.plainCharCount)} 字")
                                        }
                                        Text(
                                            text = metaParts.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                            color = MaterialTheme.colorScheme.outline,
                                        )
                                        if (bundle.glyphReport.rareChars.isNotEmpty()) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = ext.accentCinnabarContainer,
                                            ) {
                                                Text(
                                                    text = "含 ${bundle.glyphReport.rareChars.size} 个扩展生僻字",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                                    color = ext.accentCinnabar,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        if (bundle.glyphReport.missingImageFiles.isNotEmpty()) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                            ) {
                                                Text(
                                                    text = "含 ${bundle.glyphReport.missingImageFiles.size} 个缺字图",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    Box(
                                        Modifier
                                            .padding(top = 4.dp, bottom = 10.dp)
                                            .size(width = 36.dp, height = 2.dp)
                                            .background(MaterialTheme.colorScheme.primary),
                                    )
                                }
                            }

                            items(
                                count = paragraphs.size,
                                key = { i -> "wb-p-${detail.id}-$i" },
                            ) { i ->
                                ParagraphBlock(
                                    paragraph = paragraphs[i],
                                    container = container,
                                    fontSize = settings.fontSize,
                                    lineSpacing = settings.lineSpacing,
                                    keyword = highlight,
                                )
                            }
                        }
                    }
                }
            }

            // 底部翻篇与进度栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawRect(ext.subtleDivider, Offset(0f, 0f), Size(size.width, 1f))
                    }
                    .padding(horizontal = 36.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BottomNavPill(
                        label = bundle.prev?.let { "← 上一篇：${it.title}" } ?: "← 已是首篇",
                        enabled = bundle.prev != null,
                        onClick = { bundle.prev?.let { onOpenArticle(it.id) } },
                    )
                    BottomNavPill(
                        label = bundle.next?.let { "下一篇：${it.title} →" } ?: "已是末篇 →",
                        enabled = bundle.next != null,
                        onClick = { bundle.next?.let { onOpenArticle(it.id) } },
                    )
                }
                Text(
                    text = "阅读进度 $progressPct% · 已自动保存阅历",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BottomNavPill(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(5.dp),
        color = if (enabled) MaterialTheme.colorScheme.surface
        else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            1.dp,
            if (enabled) MaterialTheme.colorScheme.outlineVariant
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.outline,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 180.dp)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

// =========================================================================
// 右栏：排版与字库、生僻字考检、收藏摘录与批注
// =========================================================================

@Composable
private fun WorkbenchRightInspector(
    container: AppContainer,
    bundle: WorkbenchArticleBundle?,
    settings: SettingsState,
    favorited: Boolean,
    notes: List<ArticleNote>,
    historyEntries: List<HistoryEntry>,
    onToggleBookmark: () -> Unit,
    onAddNote: (String) -> Unit,
    onRemoveNote: (Long) -> Unit,
    onSearchRareChar: (String) -> Unit,
    onOpenHistoryItem: (Long) -> Unit,
    onOpenAllHistory: () -> Unit,
) {
    val ext = LocalXianzhiColors.current
    val hairline = MaterialTheme.colorScheme.outlineVariant
    val clipboard = LocalClipboardManager.current
    var copiedCitation by remember { mutableStateOf(false) }
    var draftNote by remember(bundle?.detail?.id) { mutableStateOf("") }

    LaunchedEffect(copiedCitation) {
        if (copiedCitation) {
            delay(1800)
            copiedCitation = false
        }
    }

    val now = remember(historyEntries, notes) { System.currentTimeMillis() }

    Column(
        modifier = Modifier
            .width(296.dp)
            .fillMaxHeight()
            .background(ext.paneBackground)
            .drawBehind {
                drawRect(hairline, Offset(0f, 0f), Size(1f, size.height))
            }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Card 1：沉浸排版与字库
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                LocalIcons.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                "沉浸排版与字库",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            "实时生效",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    // 主题切换
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            ThemeMode.LIGHT to "浅色",
                            ThemeMode.DARK to "夜读",
                            ThemeMode.SYSTEM to "系统",
                        ).forEach { (mode, label) ->
                            val active = settings.themeMode == mode
                            Surface(
                                onClick = { settings.themeMode = mode },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(5.dp),
                                color = if (active) MaterialTheme.colorScheme.primary
                                else ext.paneBackground,
                                border = if (active) null else BorderStroke(1.dp, hairline),
                            ) {
                                Box(Modifier.padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                        color = if (active) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    // 字号步进
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "正文字号",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SmallStepButton("A−", settings.fontSize > 14) { settings.fontSize -= 1 }
                            Text(
                                "${settings.fontSize}sp",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            SmallStepButton("A+", settings.fontSize < 28) { settings.fontSize += 1 }
                        }
                    }

                    // 行距预设
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "段落行距",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(1.4f to "紧", 1.6f to "适", 1.8f to "舒").forEach { (sp, label) ->
                                val selected = kotlin.math.abs(settings.lineSpacing - sp) < 0.08f
                                Surface(
                                    onClick = { settings.lineSpacing = sp },
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else ext.paneBackground,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                        else hairline,
                                    ),
                                ) {
                                    Text(
                                        text = "$label ${sp}x",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                        ),
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = ext.subtleDivider)

                    // 全字库生僻字开关
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { settings.useFullCjkFont = !settings.useFullCjkFont },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "全字库生僻字开关",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                if (settings.useFullCjkFont) "Ext-A~G 扩充字形直显" else "当前使用系统默认字体",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        // 紧凑拨动开关
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 20.dp)
                                .clip(CircleShape)
                                .background(
                                    if (settings.useFullCjkFont) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                )
                                .padding(2.dp),
                            contentAlignment = if (settings.useFullCjkFont) Alignment.CenterEnd
                            else Alignment.CenterStart,
                        ) {
                            Box(
                                Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                            )
                        }
                    }
                }
            }

            // Card 2：生僻字与缺字考检
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val report = bundle?.glyphReport
                val rareChars = report?.rareChars.orEmpty()
                val missingFiles = report?.missingImageFiles.orEmpty()
                val inkColor = MaterialTheme.colorScheme.onSurface
                val fullCjkFont = remember { fullCjkFontFamily() }

                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "生僻字与缺字考检",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = when {
                                rareChars.isNotEmpty() -> "${rareChars.size} 个扩展字"
                                missingFiles.isNotEmpty() -> "${missingFiles.size} 张缺字图"
                                else -> "标准字符"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                            ),
                            color = if (rareChars.isNotEmpty()) ext.accentCinnabar
                            else MaterialTheme.colorScheme.outline,
                        )
                    }

                    if (rareChars.isNotEmpty()) {
                        rareChars.take(4).forEach { rc ->
                            Surface(
                                onClick = { onSearchRareChar(rc.glyph) },
                                shape = RoundedCornerShape(6.dp),
                                color = ext.paneBackground,
                                border = BorderStroke(1.dp, hairline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(MaterialTheme.colorScheme.surface)
                                            .border(1.dp, hairline, RoundedCornerShape(5.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = rc.glyph,
                                            fontFamily = fullCjkFont,
                                            fontSize = 21.sp,
                                            color = ext.accentCinnabar,
                                        )
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = rc.unicodeLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 11.sp,
                                                ),
                                                color = ext.accentCinnabar,
                                            )
                                            Text(
                                                text = "×${rc.count}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.5.sp,
                                                ),
                                                color = MaterialTheme.colorScheme.outline,
                                            )
                                        }
                                        Text(
                                            text = "${rc.blockName} · 点击全库检索",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (missingFiles.isNotEmpty()) {
                        Text(
                            text = "缺字扫描图（已转透明墨迹）",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            missingFiles.take(8).forEach { file ->
                                val asset = rememberMissingGlyph(container.missingImagePath(file))
                                val tileW = ((asset?.aspectRatio ?: 1f) * 28f).coerceIn(28f, 88f).dp
                                Box(
                                    modifier = Modifier
                                        .size(width = tileW, height = 28.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(ext.paneBackground)
                                        .border(1.dp, hairline, RoundedCornerShape(5.dp))
                                        .padding(horizontal = 4.dp, vertical = 3.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (asset != null) {
                                        Image(
                                            painter = asset.painter,
                                            contentDescription = "缺字扫描图",
                                            contentScale = ContentScale.Fit,
                                            colorFilter = ColorFilter.tint(inkColor),
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (rareChars.isEmpty() && missingFiles.isEmpty()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(ext.paneBackground)
                                    .border(1.dp, hairline, RoundedCornerShape(5.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "𰛴",
                                    fontFamily = fullCjkFont,
                                    fontSize = 22.sp,
                                    color = ext.accentCinnabar,
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    "本篇无扩展生僻字",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.5.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    "检索「𰛴河」查看 Ext-G 效果 →",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { onSearchRareChar("𰛴河") },
                                )
                            }
                        }
                    }
                }
            }

            // Card 3：收藏摘录与批注
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "收藏摘录与批注",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (favorited) "已收藏 · 管理" else "+ 收藏本篇",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                            ),
                            color = if (favorited) ext.accentCinnabar else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(enabled = bundle != null) { onToggleBookmark() },
                        )
                    }

                    // 规范引用一键复制
                    if (bundle != null) {
                        Surface(
                            onClick = {
                                val cite = buildString {
                                    append("《${bundle.detail.bookTitle}》")
                                    if (bundle.detail.vol.isNotBlank()) append("·${bundle.detail.vol}")
                                    append("〈${bundle.detail.title}〉")
                                }
                                clipboard.setText(AnnotatedString(cite))
                                copiedCitation = true
                            },
                            shape = RoundedCornerShape(5.dp),
                            color = ext.paneBackground,
                            border = BorderStroke(1.dp, hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    LocalIcons.ContentCopy,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = if (copiedCitation) "已复制规范引用" else "复制本篇规范引用",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = if (copiedCitation) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // 已有批注列表
                    if (notes.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            notes.take(4).forEach { note ->
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = ext.paneBackground,
                                    border = BorderStroke(1.dp, ext.subtleDivider),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(8.dp)) {
                                        Text(
                                            text = note.content,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = formatHistoryTime(now, note.createdAt),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.outline,
                                            )
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = "删除批注",
                                                tint = MaterialTheme.colorScheme.outline,
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .clickable { onRemoveNote(note.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 快速新增摘录/批注输入框
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = ext.paneBackground,
                            border = BorderStroke(1.dp, hairline),
                            modifier = Modifier.weight(1f).heightIn(min = 32.dp, max = 64.dp),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (draftNote.isEmpty()) {
                                    Text(
                                        "写下摘录或考据批注…",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                                BasicTextField(
                                    value = draftNote,
                                    onValueChange = { draftNote = it },
                                    maxLines = 3,
                                    textStyle = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        val canSave = draftNote.isNotBlank() && bundle != null
                        Surface(
                            onClick = {
                                if (canSave) {
                                    onAddNote(draftNote)
                                    draftNote = ""
                                }
                            },
                            enabled = canSave,
                            shape = RoundedCornerShape(5.dp),
                            color = if (canSave) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                        ) {
                            Text(
                                "保存",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = if (canSave) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
        }

        // 底部阅历快捷条
        val lastOther = remember(historyEntries, bundle?.detail?.id) {
            historyEntries.firstOrNull { it.articleId != bundle?.detail?.id }
                ?: historyEntries.firstOrNull()
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(hairline, Offset(0f, 0f), Size(size.width, 1f))
                }
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = lastOther?.let {
                    "阅历：《${it.bookTitle}》· ${formatHistoryTime(now, it.lastReadAt)}"
                } ?: "暂无更多阅读记录",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = lastOther != null) {
                        lastOther?.let { onOpenHistoryItem(it.articleId) }
                    },
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "全部历史 →",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onOpenAllHistory),
            )
        }
    }
}

@Composable
private fun SmallStepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(4.dp),
        color = LocalXianzhiColors.current.paneBackground,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(width = 26.dp, height = 22.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                ),
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.outline,
            )
        }
    }
}
