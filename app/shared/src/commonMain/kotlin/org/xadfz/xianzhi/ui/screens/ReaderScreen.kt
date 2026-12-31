package org.xadfz.xianzhi.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.model.ArticleDetail
import org.xadfz.xianzhi.model.Collection
import org.xadfz.xianzhi.model.Neighbor
import org.xadfz.xianzhi.render.plainText
import org.xadfz.xianzhi.render.splitParagraphs
import org.xadfz.xianzhi.search.splitSearchTerms
import org.xadfz.xianzhi.settings.SettingsKeys
import org.xadfz.xianzhi.ui.CollectionOptionRow
import org.xadfz.xianzhi.ui.LocalIcons
import org.xadfz.xianzhi.ui.LocalSettings
import org.xadfz.xianzhi.ui.OutlinedBackButton
import org.xadfz.xianzhi.ui.ParagraphBlock
import org.xadfz.xianzhi.ui.SettingsState
import org.xadfz.xianzhi.ui.SubtleActionButton
import org.xadfz.xianzhi.ui.ThemeMode
import org.xadfz.xianzhi.ui.comfortableSidePadding
import org.xadfz.xianzhi.util.ioDispatcher

private val whitespace = Regex("""\s+""")

@Composable
fun ReaderScreen(
    container: AppContainer,
    articleId: Long,
    highlight: String?,
    onBack: () -> Unit,
    onOpenArticle: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = LocalSettings.current!!
    val scope = rememberCoroutineScope()

    data class ReaderData(
        val detail: ArticleDetail,
        val prev: Neighbor?,
        val next: Neighbor?,
    )

    val data by produceState<ReaderData?>(null, articleId) {
        value = withContext(ioDispatcher) {
            val d = container.queries.articleDetail(articleId) ?: return@withContext null
            ReaderData(
                detail = d,
                prev = container.queries.neighbor(d.bookId, articleId, next = false),
                next = container.queries.neighbor(d.bookId, articleId, next = true),
            )
        }
    }

    var favorited by remember(articleId) { mutableStateOf(false) }
    var currentCollId by remember(articleId) { mutableStateOf<Long?>(null) }
    LaunchedEffect(articleId, container.favorites.version) {
        val fav = withContext(ioDispatcher) { container.favorites.getFavoriteByArticleId(articleId) }
        favorited = fav != null
        currentCollId = fav?.collectionId
    }

    LaunchedEffect(data?.detail?.id) {
        val dd = data?.detail ?: return@LaunchedEffect
        withContext(ioDispatcher) {
            container.history.record(dd.id, dd.title, dd.bookId, dd.bookTitle)
        }
    }

    val collections by produceState<List<Collection>>(emptyList(), container.favorites.version) {
        value = withContext(ioDispatcher) { container.favorites.listCollections() }
    }
    var showCollDialog by remember(articleId) { mutableStateOf(false) }
    var showTypographyMenu by remember { mutableStateOf(false) }

    // 篇内查找状态：从全文检索跳入时自动带入关键词便于逐处跳转，常态阅读默认收起
    var findOpen by remember(articleId, highlight) { mutableStateOf(!highlight.isNullOrBlank()) }
    var findQuery by remember(articleId, highlight) { mutableStateOf(highlight.orEmpty()) }
    var currentMatchPos by remember(articleId, highlight) { mutableIntStateOf(0) }
    val findFocusRequester = remember { FocusRequester() }
    val activeKeyword = remember(findOpen, findQuery, highlight) {
        if (findOpen) findQuery.trim().ifEmpty { null } else highlight?.trim()?.ifEmpty { null }
    }

    val listState: LazyListState = remember(articleId) { LazyListState(0, 0) }
    val paragraphs = remember(data?.detail?.body) {
        data?.detail?.body?.let { splitParagraphs(it) } ?: emptyList()
    }
    val plainParagraphs = remember(paragraphs) { paragraphs.map { plainText(it) } }
    val matchParagraphs = remember(plainParagraphs, activeKeyword) {
        val terms = splitSearchTerms(activeKeyword.orEmpty())
        if (terms.isEmpty()) emptyList()
        else {
            val allHits = ArrayList<Int>()
            val anyHits = ArrayList<Int>()
            for (i in plainParagraphs.indices) {
                val p = plainParagraphs[i]
                if (terms.all { it in p }) {
                    allHits.add(i)
                    anyHits.add(i)
                } else if (terms.size > 1 && terms.any { it in p }) {
                    anyHits.add(i)
                }
            }
            if (anyHits.isNotEmpty()) {
                // 若有多词同时命中的段落，保持文档自然顺序，同时把首个全中段提前供初始定位
                anyHits
            } else if (terms.size == 1) {
                val kwFlat = terms[0].replace(whitespace, "")
                if (kwFlat.isEmpty()) emptyList()
                else plainParagraphs.indices.filter {
                    plainParagraphs[it].replace(whitespace, "").contains(kwFlat)
                }
            } else {
                emptyList()
            }
        }
    }

    suspend fun scrollParagraphToCenter(paragraphIdx: Int) {
        val itemIndex = paragraphIdx + 1
        listState.scrollToItem(itemIndex)
        withFrameNanos { }
        val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
        if (info != null) {
            val viewportHeight =
                listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
            val delta = info.offset + info.size / 2f -
                (listState.layoutInfo.viewportStartOffset + viewportHeight / 2f)
            listState.scroll { scrollBy(delta) }
        }
    }

    fun stepMatch(delta: Int) {
        if (matchParagraphs.isEmpty()) return
        val next = (currentMatchPos + delta).mod(matchParagraphs.size)
        currentMatchPos = next
        scope.launch { scrollParagraphToCenter(matchParagraphs[next]) }
    }

    LaunchedEffect(matchParagraphs) {
        if (matchParagraphs.isEmpty()) {
            currentMatchPos = 0
        } else if (currentMatchPos >= matchParagraphs.size) {
            currentMatchPos = 0
        }
    }

    val readProgress by remember(listState, paragraphs.size) {
        derivedStateOf {
            val total = (paragraphs.size + 1).coerceAtLeast(1)
            val layout = listState.layoutInfo
            val scrollable = listState.canScrollForward || listState.canScrollBackward
            if (!scrollable) 0f
            else if (!listState.canScrollForward) 1f
            else {
                val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
                (lastVisible.toFloat() / (total - 1).coerceAtLeast(1)).coerceIn(0.02f, 1f)
            }
        }
    }
    val showBackToTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex >= 8 }
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val mod = e.isMetaPressed || e.isCtrlPressed
                when {
                    mod && e.key == Key.F -> {
                        findOpen = true
                        scope.launch {
                            withFrameNanos { }
                            runCatching { findFocusRequester.requestFocus() }
                        }
                        true
                    }
                    mod && (e.key == Key.Equals || e.key == Key.NumPadAdd) -> {
                        if (settings.fontSize < 28) settings.fontSize += 1
                        true
                    }
                    mod && (e.key == Key.Minus || e.key == Key.NumPadSubtract) -> {
                        if (settings.fontSize > 14) settings.fontSize -= 1
                        true
                    }
                    e.key == Key.Escape && findOpen -> {
                        findOpen = false
                        true
                    }
                    else -> false
                }
            },
    ) {
        val isCompact = maxWidth < 600.dp
        val side = comfortableSidePadding(maxContent = 740.dp, min = if (isCompact) 18.dp else 32.dp)

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Column(Modifier.fillMaxWidth()) {
                    ReaderTopBar(
                        bookTitle = data?.detail?.bookTitle ?: "阅读",
                        favorited = favorited,
                        hasArticle = data?.detail != null,
                        findOpen = findOpen,
                        readProgress = readProgress,
                        sidePadding = if (isCompact) 16.dp else 32.dp,
                        typographyMenuOpen = showTypographyMenu,
                        settings = settings,
                        onBack = onBack,
                        onToggleFind = {
                            findOpen = !findOpen
                            if (findOpen) {
                                scope.launch {
                                    withFrameNanos { }
                                    runCatching { findFocusRequester.requestFocus() }
                                }
                            }
                        },
                        onToggleTypography = { showTypographyMenu = !showTypographyMenu },
                        onDismissTypography = { showTypographyMenu = false },
                        onBookmark = { showCollDialog = true },
                    )
                    if (findOpen && data?.detail != null) {
                        ReaderFindBar(
                            query = findQuery,
                            matchCount = matchParagraphs.size,
                            currentIndex = currentMatchPos,
                            sidePadding = if (isCompact) 16.dp else 32.dp,
                            focusRequester = findFocusRequester,
                            onQueryChange = { q ->
                                findQuery = q
                                currentMatchPos = 0
                            },
                            onPrev = { stepMatch(-1) },
                            onNext = { stepMatch(1) },
                            onClose = { findOpen = false },
                        )
                    }
                }
            },
            bottomBar = {
                data?.let { d ->
                    ChapterNavBar(
                        prevTitle = d.prev?.title,
                        nextTitle = d.next?.title,
                        sidePadding = side,
                        onPrev = { d.prev?.let { onOpenArticle(it.id) } },
                        onNext = { d.next?.let { onOpenArticle(it.id) } },
                    )
                }
            },
        ) { padding ->
            val d = data
            if (d == null) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                return@Scaffold
            }

            LaunchedEffect(articleId, highlight, paragraphs.size) {
                if (paragraphs.isEmpty()) return@LaunchedEffect
                if (!highlight.isNullOrBlank()) {
                    val terms = splitSearchTerms(highlight)
                    val firstAllIdx = if (terms.size > 1) {
                        matchParagraphs.indexOfFirst { idx -> terms.all { it in plainParagraphs[idx] } }
                    } else 0
                    val targetPos = if (firstAllIdx >= 0) firstAllIdx else 0
                    if (matchParagraphs.isNotEmpty()) {
                        currentMatchPos = targetPos
                        scrollParagraphToCenter(matchParagraphs[targetPos])
                    }
                } else {
                    val idx = container.settings.getInt(SettingsKeys.readerIndex(articleId), 0)
                    val off = container.settings.getInt(SettingsKeys.readerOffset(articleId), 0)
                    if (idx > 0 || off > 0) listState.scrollToItem(idx, off)
                }
            }
            DisposableEffect(articleId) {
                onDispose {
                    container.settings.putInt(
                        SettingsKeys.readerIndex(articleId), listState.firstVisibleItemIndex,
                    )
                    container.settings.putInt(
                        SettingsKeys.readerOffset(articleId), listState.firstVisibleItemScrollOffset,
                    )
                }
            }

            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                withFrameNanos { }
                if (!findOpen) runCatching { focusRequester.requestFocus() }
            }

            Box(Modifier.fillMaxSize().padding(padding)) {
                SelectionContainer(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRequester(focusRequester)
                            .focusable()
                            .onKeyEvent { e ->
                                if (!findOpen && e.type == KeyEventType.KeyUp) {
                                    when (e.key) {
                                        Key.DirectionLeft -> {
                                            d.prev?.let { onOpenArticle(it.id) }; true
                                        }
                                        Key.DirectionRight -> {
                                            d.next?.let { onOpenArticle(it.id) }; true
                                        }
                                        else -> false
                                    }
                                } else {
                                    false
                                }
                            },
                        contentPadding = PaddingValues(start = side, end = side, top = 26.dp, bottom = 44.dp),
                    ) {
                        item(key = "header-${d.detail.id}") {
                            val meta = listOfNotNull(
                                d.detail.vol.ifBlank { null },
                                d.detail.date.ifBlank { null },
                            ).joinToString("  ·  ")
                            if (meta.isNotBlank()) {
                                Text(
                                    meta,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                            Text(
                                d.detail.title,
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(14.dp))
                            Box(
                                Modifier
                                    .size(width = 48.dp, height = 3.dp)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                            Spacer(Modifier.height(22.dp))
                        }
                        itemsIndexed(paragraphs, key = { i, _ -> "p-${d.detail.id}-$i" }) { _, paragraph ->
                            ParagraphBlock(
                                paragraph = paragraph,
                                container = container,
                                fontSize = settings.fontSize,
                                lineSpacing = settings.lineSpacing,
                                keyword = activeKeyword,
                            )
                        }
                    }
                }
                if (showBackToTop) {
                    Surface(
                        onClick = { scope.launch { listState.animateScrollToItem(0) } },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = if (isCompact) 16.dp else 28.dp, bottom = 16.dp),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowUp,
                                contentDescription = "回到顶部",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                "顶部",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    val detailForDialog = data?.detail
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
                        container.favorites.moveToCollection(articleId, collId)
                    } else {
                        container.favorites.addFavorite(
                            articleId = articleId,
                            title = detailForDialog.title,
                            bookId = detailForDialog.bookId,
                            bookTitle = detailForDialog.bookTitle,
                            cat = "",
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
                            container.favorites.moveToCollection(articleId, newCollId)
                        } else {
                            container.favorites.addFavorite(
                                articleId = articleId,
                                title = detailForDialog.title,
                                bookId = detailForDialog.bookId,
                                bookTitle = detailForDialog.bookTitle,
                                cat = "",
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
                    container.favorites.removeFavorite(articleId)
                }
            },
        )
    }
}

@Composable
private fun ReaderTopBar(
    bookTitle: String,
    favorited: Boolean,
    hasArticle: Boolean,
    findOpen: Boolean,
    readProgress: Float,
    sidePadding: Dp,
    typographyMenuOpen: Boolean,
    settings: SettingsState,
    onBack: () -> Unit,
    onToggleFind: () -> Unit,
    onToggleTypography: () -> Unit,
    onDismissTypography: () -> Unit,
    onBookmark: () -> Unit,
) {
    val hairline = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    color = hairline,
                    topLeft = Offset(0f, size.height - 1f),
                    size = Size(size.width, 1f),
                )
                if (readProgress > 0f) {
                    val h = 2.dp.toPx()
                    drawRect(
                        color = accent,
                        topLeft = Offset(0f, size.height - h),
                        size = Size(size.width * readProgress.coerceIn(0f, 1f), h),
                    )
                }
            },
        color = MaterialTheme.colorScheme.background,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = sidePadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedBackButton(onBack)
            Spacer(Modifier.width(12.dp))
            Text(
                bookTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))

            if (hasArticle) {
                Surface(
                    onClick = onToggleFind,
                    modifier = Modifier.size(38.dp),
                    shape = MaterialTheme.shapes.small,
                    color = if (findOpen) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (findOpen) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = "篇内查找 (Ctrl/Cmd+F)",
                            tint = if (findOpen) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
            }

            // 快捷排版浮层入口（对齐 Stitch ArticleReader 的「Aa 排版」）
            Box {
                SubtleActionButton(
                    onClick = onToggleTypography,
                    highlighted = typographyMenuOpen,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Aa",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Serif),
                            color = if (typographyMenuOpen) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "排版",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (typographyMenuOpen) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                DropdownMenu(
                    expanded = typographyMenuOpen,
                    onDismissRequest = onDismissTypography,
                    containerColor = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    ReaderTypographyPopover(settings)
                }
            }

            if (hasArticle) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onBookmark,
                    modifier = Modifier.size(38.dp),
                    shape = MaterialTheme.shapes.small,
                    color = if (favorited) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (favorited) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (favorited) LocalIcons.Bookmark else LocalIcons.BookmarkBorder,
                            contentDescription = if (favorited) "管理收藏" else "收藏本篇",
                            tint = if (favorited) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderFindBar(
    query: String,
    matchCount: Int,
    currentIndex: Int,
    sidePadding: Dp,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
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
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = sidePadding, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.weight(1f).height(34.dp),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                                "在本文内查找…（支持空格多词）",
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
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onNext() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onPreviewKeyEvent { e ->
                                    if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                                        if (e.isShiftPressed) onPrev() else onNext()
                                        true
                                    } else {
                                        false
                                    }
                                },
                        )
                    }
                    if (query.isNotBlank()) {
                        Text(
                            if (matchCount > 0) "${currentIndex + 1} / $matchCount 段" else "0 处",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (matchCount > 0) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = onPrev,
                enabled = matchCount > 0,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowUp,
                    contentDescription = "上一处",
                    tint = if (matchCount > 0) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onNext,
                enabled = matchCount > 0,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = "下一处",
                    tint = if (matchCount > 0) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    Icons.Filled.Clear,
                    contentDescription = "关闭查找",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ReaderTypographyPopover(settings: SettingsState) {
    Column(
        Modifier
            .width(276.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 主题切换
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "阅读主题",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniChoiceChip("浅色", settings.themeMode == ThemeMode.LIGHT) {
                    settings.themeMode = ThemeMode.LIGHT
                }
                MiniChoiceChip("夜读", settings.themeMode == ThemeMode.DARK) {
                    settings.themeMode = ThemeMode.DARK
                }
                MiniChoiceChip("系统", settings.themeMode == ThemeMode.SYSTEM) {
                    settings.themeMode = ThemeMode.SYSTEM
                }
            }
        }

        // 字号微调
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "正文字号",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniChoiceChip("A−", false, enabled = settings.fontSize > 14) {
                    settings.fontSize -= 1
                }
                Text(
                    "${settings.fontSize}sp",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                MiniChoiceChip("A+", false, enabled = settings.fontSize < 28) {
                    settings.fontSize += 1
                }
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
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1.4f, 1.6f, 1.8f).forEach { sp ->
                    val selected = kotlin.math.abs(settings.lineSpacing - sp) < 0.08f
                    MiniChoiceChip("${sp}x", selected) {
                        settings.lineSpacing = sp
                    }
                }
            }
        }

        // 字体切换（全字库生僻字 vs 系统默认）
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "正文字符",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniChoiceChip("全字库", settings.useFullCjkFont) {
                    settings.useFullCjkFont = true
                }
                MiniChoiceChip("系统默认", !settings.useFullCjkFont) {
                    settings.useFullCjkFont = false
                }
            }
        }
    }
}

@Composable
private fun MiniChoiceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.extraSmall,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = when {
                !enabled -> MaterialTheme.colorScheme.outline
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun AddToCollectionDialog(
    articleTitle: String,
    collections: List<Collection>,
    currentCollectionId: Long?,
    favorited: Boolean,
    onDismiss: () -> Unit,
    onSelect: (Long?) -> Unit,
    onCreateCollection: (String) -> Unit,
    onRemove: () -> Unit,
) {
    var showNewField by remember { mutableStateOf(false) }
    var newCollName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (favorited) "移动到合集" else "添加到合集") },
        text = {
            Column {
                Text(
                    "「$articleTitle」",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                CollectionOptionRow(
                    name = "未分组",
                    selected = favorited && currentCollectionId == null,
                    onClick = { onSelect(null) },
                )
                collections.forEach { c ->
                    CollectionOptionRow(
                        name = c.name,
                        selected = favorited && currentCollectionId == c.id,
                        onClick = { onSelect(c.id) },
                    )
                }
                if (showNewField) {
                    OutlinedTextField(
                        value = newCollName,
                        onValueChange = { newCollName = it },
                        singleLine = true,
                        label = { Text("新合集名称") },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        trailingIcon = {
                            TextButton(
                                onClick = {
                                    if (newCollName.isNotBlank()) {
                                        onCreateCollection(newCollName.trim())
                                        newCollName = ""
                                        showNewField = false
                                    }
                                },
                            ) { Text("创建") }
                        },
                    )
                } else {
                    CollectionOptionRow(
                        name = "新建合集",
                        selected = false,
                        isAddNew = true,
                        onClick = { showNewField = true },
                    )
                }
            }
        },
        confirmButton = {
            if (favorited) {
                TextButton(onClick = onRemove) { Text("取消收藏") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
private fun ChapterNavBar(
    prevTitle: String?,
    nextTitle: String?,
    sidePadding: Dp,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val hairline = MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    color = hairline,
                    topLeft = Offset(0f, 0f),
                    size = Size(size.width, 1f),
                )
            },
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = sidePadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChapterNavItem(
                direction = "上一篇",
                title = prevTitle ?: "已是第一篇",
                enabled = prevTitle != null,
                onClick = onPrev,
                alignEnd = false,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .padding(horizontal = 12.dp)
                    .size(width = 1.dp, height = 26.dp)
                    .background(hairline),
            )
            ChapterNavItem(
                direction = "下一篇",
                title = nextTitle ?: "已是最后一篇",
                enabled = nextTitle != null,
                onClick = onNext,
                alignEnd = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ChapterNavItem(
    direction: String,
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
    alignEnd: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        color = androidx.compose.ui.graphics.Color.Transparent,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
        ) {
            if (!alignEnd) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
                Text(
                    direction,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (enabled) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.outline,
                )
            }
            if (alignEnd) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
