package org.xadfz.xianzhi.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.model.Collection
import org.xadfz.xianzhi.model.Favorite
import org.xadfz.xianzhi.ui.AppNavigator
import org.xadfz.xianzhi.ui.CollectionOptionRow
import org.xadfz.xianzhi.ui.CountBadge
import org.xadfz.xianzhi.ui.EmptyState
import org.xadfz.xianzhi.ui.LocalIcons
import org.xadfz.xianzhi.ui.SealBadge
import org.xadfz.xianzhi.ui.SubtleActionButton
import org.xadfz.xianzhi.ui.comfortableSidePadding
import org.xadfz.xianzhi.ui.formatCount
import org.xadfz.xianzhi.ui.sealGlyph
import org.xadfz.xianzhi.util.ioDispatcher

/** 合集过滤：null=全部，-1=未分组，其余为合集 id */
private data class CollFilter(val label: String, val id: Long?)

@Composable
fun FavoritesScreen(
    container: AppContainer,
    navigator: AppNavigator,
    modifier: Modifier = Modifier,
    showHeaderTitle: Boolean = true,
) {
    val repo = container.favorites
    val scope = rememberCoroutineScope()

    val collections by produceState<List<Collection>>(emptyList(), repo.version) {
        value = withContext(ioDispatcher) { repo.listCollections() }
    }
    val filters = remember(collections) {
        listOf(CollFilter("全部", null), CollFilter("未分组", -1L)) +
            collections.map { CollFilter(it.name, it.id) }
    }

    var selectedId by remember { mutableStateOf<Long?>(null) }
    val favorites by produceState<List<Favorite>>(emptyList(), repo.version, selectedId) {
        value = withContext(ioDispatcher) { repo.listFavorites(selectedId) }
    }

    var showNewColl by remember { mutableStateOf(false) }
    var renamingColl by remember { mutableStateOf<Collection?>(null) }
    var movingFavorite by remember { mutableStateOf<Favorite?>(null) }

    val selectedColl = remember(collections, selectedId) {
        collections.firstOrNull { it.id == selectedId }
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isCompact = maxWidth < 600.dp
            val side = comfortableSidePadding(maxContent = 920.dp, min = if (isCompact) 16.dp else 32.dp)

            Column(Modifier.fillMaxSize()) {
                // 标题与合集管理栏
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = side,
                            end = side,
                            top = if (!showHeaderTitle) 14.dp else if (isCompact) 18.dp else 28.dp,
                        ),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (showHeaderTitle) {
                                Text(
                                    "我的收藏",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            CountBadge("${formatCount(favorites.size)} 篇", accent = favorites.isNotEmpty())
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            selectedColl?.let { coll ->
                                SubtleActionButton(onClick = { renamingColl = coll }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            LocalIcons.DriveFileRenameOutline,
                                            contentDescription = "重命名合集",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        if (!isCompact) {
                                            Spacer(Modifier.width(5.dp))
                                            Text("重命名", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                                SubtleActionButton(
                                    onClick = {
                                        selectedId = null
                                        scope.launch(ioDispatcher) { repo.deleteCollection(coll.id) }
                                    },
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "删除合集",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        if (!isCompact) {
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                "删除合集",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                            SubtleActionButton(onClick = { showNewColl = true }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = "新建合集",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "新建合集",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // 合集筛选胶囊条
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        filters.forEach { f ->
                            val selected = selectedId == f.id
                            Surface(
                                onClick = { selectedId = f.id },
                                shape = RoundedCornerShape(percent = 50),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Text(
                                    f.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                if (favorites.isEmpty()) {
                    EmptyState(
                        glyph = "藏",
                        title = "还没有收藏",
                        hint = if (collections.isNotEmpty()) "阅读时点击右上角书签即可收藏本篇"
                        else "阅读时点击书签图标收藏，可按主题新建合集分组管理",
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = side, end = side, top = 14.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(favorites, key = { it.id }) { fav ->
                            FavoriteItemCard(
                                fav = fav,
                                onClick = { navigator.openChapter(fav.articleId) },
                                onMove = { movingFavorite = fav },
                                onRemove = {
                                    scope.launch(ioDispatcher) { repo.removeFavorite(fav.articleId) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewColl) {
        CollectionNameDialog(
            title = "新建合集",
            initial = "",
            onDismiss = { showNewColl = false },
            onConfirm = { name ->
                showNewColl = false
                scope.launch(ioDispatcher) { repo.createCollection(name) }
            },
        )
    }
    renamingColl?.let { coll ->
        CollectionNameDialog(
            title = "重命名合集",
            initial = coll.name,
            onDismiss = { renamingColl = null },
            onConfirm = { name ->
                renamingColl = null
                scope.launch(ioDispatcher) { repo.renameCollection(coll.id, name) }
            },
        )
    }
    movingFavorite?.let { fav ->
        MoveCollectionDialog(
            favorite = fav,
            collections = collections,
            onDismiss = { movingFavorite = null },
            onConfirm = { collId ->
                movingFavorite = null
                scope.launch(ioDispatcher) { repo.moveToCollection(fav.articleId, collId) }
            },
        )
    }
}

@Composable
private fun FavoriteItemCard(
    fav: Favorite,
    onClick: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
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
            SealBadge(text = sealGlyph(fav.title).ifBlank { "藏" }, size = 38.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    fav.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (fav.cat.isBlank() || fav.bookTitle.startsWith(fav.cat)) fav.bookTitle
                    else "${fav.cat} · ${fav.bookTitle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "更多操作",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("移动到合集") },
                        onClick = { menuOpen = false; onMove() },
                    )
                    DropdownMenuItem(
                        text = { Text("取消收藏") },
                        onClick = { menuOpen = false; onRemove() },
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionNameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("合集名称") },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.trim().isNotEmpty()) onConfirm(name) },
                enabled = name.trim().isNotEmpty(),
            ) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun MoveCollectionDialog(
    favorite: Favorite,
    collections: List<Collection>,
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("移动到合集") },
        text = {
            Column {
                Text(
                    "「${favorite.title}」",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                CollectionOptionRow("未分组", selected = favorite.collectionId == null) {
                    onConfirm(null)
                }
                collections.forEach { c ->
                    CollectionOptionRow(c.name, selected = favorite.collectionId == c.id) {
                        onConfirm(c.id)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
