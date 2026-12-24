package org.xadfz.xianzhi.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.xadfz.xianzhi.AppInfo
import org.xadfz.xianzhi.ui.LocalIcons
import org.xadfz.xianzhi.ui.LocalXianzhiColors
import org.xadfz.xianzhi.ui.formatCount

/** 桌面端学者工作台一级视图切换 */
enum class DesktopMode(val label: String) {
    WORKBENCH("查·阅·记同屏"),
    CATALOG("书库浏览"),
    LIBRARY("收藏与历史"),
    SETTINGS("设置"),
}

/**
 * 顶部紧凑考据工作台工具栏（对齐 Stitch 方案二 Header，高 52dp）：
 * 左：品牌 + 考据工作台徽标 + 实时馆藏统计
 * 中：行内全文检索框 + 实时命中状态徽标
 * 右：模式切换胶囊 + 左右栏折叠按钮
 */
@Composable
fun WorkbenchTopBar(
    mode: DesktopMode,
    catCount: Int,
    bookCount: Int,
    articleCount: Int,
    searchQuery: String,
    searching: Boolean,
    hitCount: Int,
    hasSearched: Boolean,
    leftPaneOpen: Boolean,
    rightPaneOpen: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onSelectMode: (DesktopMode) -> Unit,
    onToggleLeftPane: () -> Unit,
    onToggleRightPane: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalXianzhiColors.current
    val hairline = MaterialTheme.colorScheme.outlineVariant

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .drawBehind {
                drawRect(
                    color = hairline,
                    topLeft = Offset(0f, size.height - 1f),
                    size = Size(size.width, 1f),
                )
            },
        color = ext.toolbarBackground,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 左簇：品牌标识 + 馆藏规模
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.clickable { onSelectMode(DesktopMode.WORKBENCH) },
            ) {
                Icon(
                    imageVector = LocalIcons.AccountBalance,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = AppInfo.APP_NAME,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "考据工作台",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1,
                    )
                }
                if (articleCount > 0) {
                    Box(
                        Modifier
                            .padding(horizontal = 2.dp)
                            .width(1.dp)
                            .height(14.dp)
                            .background(hairline),
                    )
                    Text(
                        text = "${formatCount(catCount)} 类目 · ${formatCount(bookCount)} 部志书 · ${formatCount(articleCount)} 篇目",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 中簇：行内全文检索框
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 200.dp, max = 420.dp)
                    .height(32.dp),
                shape = RoundedCornerShape(6.dp),
                color = ext.paneBackground,
                border = BorderStroke(1.dp, hairline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "检索",
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(15.dp),
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "输入关键词全文检索，如：𰛴河、大雁塔",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.outline,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(onClick = onClearSearch),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = "清除检索",
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    val statusText = when {
                        searching -> "检索中…"
                        hasSearched -> "全文检索 · ${formatCount(hitCount)} 处"
                        else -> "回车检索"
                    }
                    Surface(
                        onClick = { if (searchQuery.isNotBlank()) onSubmitSearch() },
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, hairline),
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                            ),
                            color = if (hasSearched && hitCount > 0) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                        )
                    }
                }
            }

            // 右簇：视图切换 + 左右窗格折叠
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DesktopMode.entries.forEach { target ->
                    val selected = mode == target
                    Surface(
                        onClick = { onSelectMode(target) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent,
                    ) {
                        Text(
                            text = target.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            maxLines = 1,
                        )
                    }
                }

                if (mode == DesktopMode.WORKBENCH) {
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(16.dp)
                            .background(hairline),
                    )
                    PaneToggleButton(
                        icon = LocalIcons.SidebarLeft,
                        contentDescription = if (leftPaneOpen) "折叠左侧目录栏" else "展开左侧目录栏",
                        active = leftPaneOpen,
                        onClick = onToggleLeftPane,
                    )
                    PaneToggleButton(
                        icon = LocalIcons.SidebarRight,
                        contentDescription = if (rightPaneOpen) "折叠右侧考检栏" else "展开右侧考检栏",
                        active = rightPaneOpen,
                        onClick = onToggleRightPane,
                    )
                }
            }
        }
    }
}

@Composable
private fun PaneToggleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(5.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier = Modifier.size(28.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
