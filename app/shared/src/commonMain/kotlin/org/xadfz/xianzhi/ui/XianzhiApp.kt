package org.xadfz.xianzhi.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.db.Queries
import org.xadfz.xianzhi.model.Category
import org.xadfz.xianzhi.model.SearchHit
import org.xadfz.xianzhi.search.SearchGrouping
import org.xadfz.xianzhi.ui.screens.BooksTab
import org.xadfz.xianzhi.ui.screens.DesktopMode
import org.xadfz.xianzhi.ui.screens.FavoritesScreen
import org.xadfz.xianzhi.ui.screens.HistoryScreen
import org.xadfz.xianzhi.ui.screens.ReaderScreen
import org.xadfz.xianzhi.ui.screens.ScholarLibraryScreen
import org.xadfz.xianzhi.ui.screens.SearchScreen
import org.xadfz.xianzhi.ui.screens.SettingsScreen
import org.xadfz.xianzhi.ui.screens.WorkbenchScreen
import org.xadfz.xianzhi.ui.screens.WorkbenchTopBar
import org.xadfz.xianzhi.util.ioDispatcher

/**
 * 双端共享的 App 根组件。
 *
 * 布局自适应：
 * - 宽屏桌面（>= [WorkbenchBreakpoint]）：采用 Stitch 方案二「学者多栏研究工作台」，
 *   顶部 52dp 紧凑工具栏 + 三栏同屏「查·阅·记」工作台（可一键切换书库浏览 / 收藏与历史 / 设置）。
 * - 窄屏移动（< [WorkbenchBreakpoint]）：保留底栏四 Tab（书目 / 检索 / 收藏 / 设置）与层级返回栈。
 */
@Composable
fun XianzhiApp(
    container: AppContainer,
    initialTab: Int = 0,
    initialArticleId: Long? = null,
    // 以下仅用于桌面端调试深链，正式使用均为默认值
    initialCat: String? = null,
    initialBookId: String? = null,
    initialBookTitle: String = "",
    initialHighlight: String? = null,
    initialQuery: String = "",
    initialHistory: Boolean = false,
) {
    val navigator = remember {
        AppNavigator().apply {
            if (initialTab in 1..3) goTab(initialTab)
            if (initialHistory) push(Route.History)
            initialCat?.let { push(Route.BookList(it)) }
            if (initialBookId != null) push(Route.ArticleList(initialBookId, initialBookTitle))
            initialArticleId?.let { openChapter(it, initialHighlight) }
        }
    }
    val settings = remember { SettingsState(container.settings) }
    // 从首页快捷搜索框跳转检索页时携带待执行的关键词
    var pendingSearchQuery by remember { mutableStateOf(initialQuery) }

    val jumpToSearch: (String) -> Unit = { kw ->
        val trimmed = kw.trim()
        if (trimmed.isNotEmpty()) {
            pendingSearchQuery = trimmed
            container.searchSession.query = trimmed
            container.searchSession.results = emptyList()
        }
        navigator.goTab(1)
    }

    CompositionLocalProvider(LocalSettings provides settings) {
        XianzhiTheme(
            themeMode = settings.themeMode,
            useFullCjkFont = settings.useFullCjkFont,
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                if (maxWidth >= WorkbenchBreakpoint) {
                    DesktopWorkbenchHost(
                        container = container,
                        settings = settings,
                        initialTab = initialTab,
                        initialArticleId = initialArticleId,
                        initialCat = initialCat,
                        initialBookId = initialBookId,
                        initialBookTitle = initialBookTitle,
                        initialHighlight = initialHighlight,
                        initialQuery = initialQuery,
                        initialHistory = initialHistory,
                    )
                } else {
                    // 系统返回：仅当存在上级层级时拦截；一级页交给系统（Android 退出 App）
                    PlatformBackHandler(enabled = navigator.stack.size > 1) { navigator.back() }
                    Scaffold(
                        bottomBar = {
                            MainNavBar(
                                selectedIndex = navigator.tab,
                                onSelect = { navigator.goTab(it) },
                            )
                        },
                    ) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding)) {
                            CurrentScreen(
                                container = container,
                                navigator = navigator,
                                pendingSearchQuery = pendingSearchQuery,
                                onConsumePendingSearch = { pendingSearchQuery = "" },
                                onQuickSearch = jumpToSearch,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopWorkbenchHost(
    container: AppContainer,
    settings: SettingsState,
    initialTab: Int,
    initialArticleId: Long?,
    initialCat: String?,
    initialBookId: String?,
    initialBookTitle: String,
    initialHighlight: String?,
    initialQuery: String,
    initialHistory: Boolean,
) {
    val scope = rememberCoroutineScope()
    val session = container.searchSession

    val categories by produceState<List<Category>>(emptyList()) {
        value = withContext(ioDispatcher) { container.queries.categories() }
    }
    val totalBooks = remember(categories) { categories.sumOf { it.books.size } }
    val totalArticles = remember(categories) { categories.sumOf { it.articleCount } }

    // 桌面初始模式映射（兼顾正常启动与深链截图）
    val startMode = remember {
        when {
            initialHistory || initialTab == 2 -> DesktopMode.LIBRARY
            initialTab == 3 -> DesktopMode.SETTINGS
            initialArticleId != null || initialTab == 1 || initialQuery.isNotBlank() -> DesktopMode.WORKBENCH
            initialCat != null || initialBookId != null -> DesktopMode.CATALOG
            else -> DesktopMode.WORKBENCH
        }
    }
    var desktopMode by remember { mutableStateOf(startMode) }
    var librarySubTab by remember { mutableIntStateOf(if (initialHistory) 2 else 0) }
    var leftPaneOpen by remember { mutableStateOf(true) }
    var rightPaneOpen by remember { mutableStateOf(true) }
    var leftTab by remember { mutableIntStateOf(if (initialTab == 1 || initialQuery.isNotBlank()) 1 else 0) }
    var activeArticleId by remember { mutableStateOf(initialArticleId) }
    var activeHighlight by remember { mutableStateOf(initialHighlight) }

    // 书库浏览专用导航器（点击任意篇目时直接跳回三栏工作台打开）
    val catalogNavigator = remember {
        AppNavigator().apply {
            initialCat?.let { push(Route.BookList(it)) }
            if (initialBookId != null) push(Route.ArticleList(initialBookId, initialBookTitle))
        }
    }
    val libraryNavigator = remember { AppNavigator() }

    // 监听书库/收藏/历史内打开文章的请求，切回三栏工作台同屏研读
    val openInWorkbench: (Long, String?) -> Unit = { id, kw ->
        activeArticleId = id
        activeHighlight = kw
        desktopMode = DesktopMode.WORKBENCH
    }
    LaunchedEffect(catalogNavigator.current) {
        val r = catalogNavigator.current
        if (r is Route.Reader) {
            catalogNavigator.back()
            openInWorkbench(r.articleId, r.highlight)
        }
    }
    LaunchedEffect(libraryNavigator.current) {
        val r = libraryNavigator.current
        if (r is Route.Reader) {
            libraryNavigator.back()
            openInWorkbench(r.articleId, r.highlight)
        } else if (r is Route.History) {
            libraryNavigator.back()
            librarySubTab = 2
            desktopMode = DesktopMode.LIBRARY
        }
    }

    // 桌面端统一并发全文检索状态
    var searching by remember { mutableStateOf(false) }
    var searchHistoryVersion by remember { mutableIntStateOf(0) }
    var activeSearchJob by remember { mutableStateOf<Job?>(null) }
    var pendingKw by remember { mutableStateOf("") }
    var pendingTotal by remember { mutableIntStateOf(0) }
    var progressHits by remember { mutableIntStateOf(0) }
    var progressTarget by remember { mutableIntStateOf(0) }
    var forceStopped by remember { mutableStateOf(false) }

    fun finishSearch(hits: List<SearchHit>, total: Int, kw: String, cap: Int) {
        session.totalHits = total
        session.results = hits
        session.activeKeyword = kw
        session.resetForNewSearch()
        val firstCat = SearchGrouping.groupByCategory(hits).firstOrNull()?.category
        if (firstCat != null) session.expandedCats = setOf(firstCat)
        session.cappedAt = cap
        searching = false
    }

    fun runSearch(kwRaw: String) {
        val kw = kwRaw.trim()
        if (kw.isBlank()) return
        activeSearchJob?.cancel()
        session.query = kw
        session.searched = true
        container.searchHistory.add(kw)
        searchHistoryVersion++
        desktopMode = DesktopMode.WORKBENCH
        leftPaneOpen = true
        leftTab = 1
        val soft = settings.searchSoftLimit
        activeSearchJob = scope.launch {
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
        activeSearchJob?.cancel()
        val target = minOf(total, settings.searchHardLimit)
        activeSearchJob = scope.launch {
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

    fun cancelSearchCap(kw: String, total: Int) {
        pendingTotal = 0
        activeSearchJob?.cancel()
        val soft = settings.searchSoftLimit
        activeSearchJob = scope.launch {
            searching = true
            val hits = withContext(ioDispatcher) { container.queries.search(kw, soft) }
            finishSearch(hits, total, kw, soft)
        }
    }

    // 处理深链 initialQuery
    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank() && session.results.isEmpty()) {
            runSearch(initialQuery)
        }
    }

    Column(Modifier.fillMaxSize()) {
        WorkbenchTopBar(
            mode = desktopMode,
            catCount = categories.size,
            bookCount = totalBooks,
            articleCount = totalArticles,
            searchQuery = session.query,
            searching = searching,
            hitCount = session.totalHits,
            hasSearched = session.searched && !searching,
            leftPaneOpen = leftPaneOpen,
            rightPaneOpen = rightPaneOpen,
            onSearchQueryChange = { session.query = it },
            onSubmitSearch = { runSearch(session.query) },
            onClearSearch = {
                activeSearchJob?.cancel()
                searching = false
                session.clear()
                activeHighlight = null
            },
            onSelectMode = { target ->
                desktopMode = target
            },
            onToggleLeftPane = { leftPaneOpen = !leftPaneOpen },
            onToggleRightPane = { rightPaneOpen = !rightPaneOpen },
        )

        Box(Modifier.weight(1f).fillMaxSize()) {
            when (desktopMode) {
                DesktopMode.WORKBENCH -> WorkbenchScreen(
                    container = container,
                    categories = categories,
                    activeArticleId = activeArticleId,
                    activeHighlight = activeHighlight,
                    leftPaneOpen = leftPaneOpen,
                    rightPaneOpen = rightPaneOpen,
                    leftTab = leftTab,
                    searching = searching,
                    pendingSearchCount = pendingTotal,
                    searchProgressHits = progressHits,
                    searchProgressTarget = progressTarget,
                    searchHistoryVersion = searchHistoryVersion,
                    onLeftTabChange = { leftTab = it },
                    onSelectArticle = { id, kw ->
                        activeArticleId = id
                        activeHighlight = kw
                    },
                    onRunSearch = { runSearch(it) },
                    onOpenLibraryHistory = {
                        librarySubTab = 2
                        desktopMode = DesktopMode.LIBRARY
                    },
                )
                DesktopMode.CATALOG -> BooksTab(
                    container = container,
                    navigator = catalogNavigator,
                    onQuickSearch = { kw ->
                        if (kw.isNotBlank()) runSearch(kw)
                        else {
                            desktopMode = DesktopMode.WORKBENCH
                            leftPaneOpen = true
                            leftTab = 1
                        }
                    },
                )
                DesktopMode.LIBRARY -> ScholarLibraryScreen(
                    container = container,
                    navigator = libraryNavigator,
                    selectedSubTab = librarySubTab,
                    onSelectSubTab = { librarySubTab = it },
                )
                DesktopMode.SETTINGS -> SettingsScreen(
                    container = container,
                    navigator = libraryNavigator,
                )
            }
        }
    }

    if (pendingTotal > 0) {
        AlertDialog(
            onDismissRequest = { cancelSearchCap(pendingKw, pendingTotal) },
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
                TextButton(onClick = { cancelSearchCap(pendingKw, pendingTotal) }) {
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
private fun CurrentScreen(
    container: AppContainer,
    navigator: AppNavigator,
    pendingSearchQuery: String,
    onConsumePendingSearch: () -> Unit,
    onQuickSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val route = navigator.current) {
        is Route.Tabs -> when (navigator.tab) {
            0 -> BooksTab(container, navigator, onQuickSearch = onQuickSearch, modifier = modifier)
            1 -> SearchScreen(
                container = container,
                navigator = navigator,
                modifier = modifier,
                initialQuery = pendingSearchQuery,
                onQueryConsumed = onConsumePendingSearch,
            )
            2 -> FavoritesScreen(container, navigator, modifier)
            3 -> SettingsScreen(container, navigator, modifier)
            else -> BooksTab(container, navigator, onQuickSearch = onQuickSearch, modifier = modifier)
        }
        is Route.BookList, is Route.ArticleList ->
            BooksTab(container, navigator, onQuickSearch = onQuickSearch, modifier = modifier)
        is Route.History -> HistoryScreen(container, navigator, modifier)
        is Route.Reader -> {
            ReaderScreen(
                container = container,
                articleId = route.articleId,
                highlight = route.highlight,
                onBack = { navigator.back() },
                onOpenArticle = { id -> navigator.openChapter(id) },
                modifier = modifier,
            )
        }
    }
}
