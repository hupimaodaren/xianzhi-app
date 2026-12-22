package org.xadfz.xianzhi.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.ui.screens.BooksTab
import org.xadfz.xianzhi.ui.screens.FavoritesScreen
import org.xadfz.xianzhi.ui.screens.HistoryScreen
import org.xadfz.xianzhi.ui.screens.ReaderScreen
import org.xadfz.xianzhi.ui.screens.SearchScreen
import org.xadfz.xianzhi.ui.screens.SettingsScreen

/**
 * 双端共享的 App 根组件。
 *
 * 导航结构：
 * - 四个一级功能（书目 / 检索 / 收藏 / 设置）以底栏（窄屏）或 88dp 左侧栏（宽屏）全局常驻；
 * - 返回只在「上级页面层级」间发生，阅读内翻篇不改变返回路径（见 [AppNavigator]）。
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
            // 系统返回：仅当存在上级层级时拦截；一级页交给系统（Android 退出 App）
            PlatformBackHandler(enabled = navigator.stack.size > 1) { navigator.back() }

            BoxWithConstraints(Modifier.fillMaxSize()) {
                if (maxWidth >= RailBreakpoint) {
                    Row(Modifier.fillMaxSize()) {
                        MainNavRail(
                            selectedIndex = navigator.tab,
                            onSelect = { navigator.goTab(it) },
                            modifier = Modifier.fillMaxHeight(),
                        )
                        CurrentScreen(
                            container = container,
                            navigator = navigator,
                            pendingSearchQuery = pendingSearchQuery,
                            onConsumePendingSearch = { pendingSearchQuery = "" },
                            onQuickSearch = jumpToSearch,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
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
