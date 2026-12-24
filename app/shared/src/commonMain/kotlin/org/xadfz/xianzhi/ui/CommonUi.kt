package org.xadfz.xianzhi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import org.xadfz.xianzhi.model.Collection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全站通用构件与格式化工具（对齐 Stitch DESIGN.md）：
 * - 印章徽标、数字千分位格式化、计数胶囊、分组标题、细线图标按钮、空状态、关键词高亮、合集选项行。
 */

/** 千分位格式化整数（如 148044 -> "148,044"） */
fun formatCount(n: Int): String {
    val s = n.toString()
    if (s.length <= 3) return s
    val sb = StringBuilder(s.length + s.length / 3)
    val start = if (s[0] == '-') 1 else 0
    if (start == 1) sb.append('-')
    val len = s.length - start
    for (i in 0 until len) {
        if (i > 0 && (len - i) % 3 == 0) sb.append(',')
        sb.append(s[start + i])
    }
    return sb.toString()
}

/** 取一个适合做印章的字：跳过书名号、方括号、空白等无意义的排版符号 */
fun sealGlyph(source: String): String {
    for (ch in source) {
        if (ch.isLetterOrDigit()) return ch.toString()
    }
    return source.trim().take(1)
}

/** 印章式徽标：朱砂或淡朱砂圆角方内衬线汉字 */
@Composable
fun SealBadge(
    text: String,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    solid: Boolean = false,
    container: Color = if (solid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
    content: Color = if (solid) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = content,
        )
    }
}

/** 计数标签：淡底胶囊 + 等宽数字，承载「N 部」「N 篇」类统计信息 */
@Composable
fun CountBadge(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    container: Color = if (accent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    content: Color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            color = content,
        )
    }
}

/** 分组小标题：左侧朱砂竖线 + 右侧标题文字 */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(width = 3.dp, height = 13.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 细线圆角返回按钮（与 Stitch 桌面/移动上下文顶栏一致） */
@Composable
fun OutlinedBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onBack,
        modifier = modifier.size(38.dp),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回上一级",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/** 细线小按钮（顶栏「全部展开 / 全部收起」「Aa 排版」等次级操作） */
@Composable
fun SubtleActionButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val bg = when {
        highlighted -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        highlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = if (enabled) bg else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (enabled) borderColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Box(
            Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/** 空状态：圆形印章字 + 主标题 + 辅助说明 */
@Composable
fun EmptyState(
    glyph: String,
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Surface(
                modifier = Modifier.size(72.dp),
                shape = RoundedCornerShape(percent = 50),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        glyph,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 合集选择行（收藏页移动合集与阅读页添加合集复用，消除重复实现） */
@Composable
fun CollectionOptionRow(
    name: String,
    selected: Boolean,
    isAddNew: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (isAddNew) Icons.Filled.Add
            else if (selected) LocalIcons.Bookmark
            else LocalIcons.BookmarkBorder,
            contentDescription = null,
            tint = if (selected || isAddNew) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            name,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/** 主题自适应关键词高亮（浅色藤黄宣纸底 / 深色琥珀夜读底，全站统一复用） */
fun AnnotatedString.Builder.appendHighlightedText(
    text: String,
    keyword: String?,
    highlightBg: Color,
    onHighlight: Color,
) {
    if (keyword.isNullOrBlank()) {
        append(text)
        return
    }
    var start = 0
    while (true) {
        val idx = text.indexOf(keyword, start)
        if (idx < 0) {
            append(text.substring(start))
            break
        }
        append(text.substring(start, idx))
        withStyle(
            SpanStyle(
                background = highlightBg,
                color = onHighlight,
                fontWeight = FontWeight.Medium,
            ),
        ) {
            append(text.substring(idx, idx + keyword.length))
        }
        start = idx + keyword.length
    }
}

fun buildHighlightedText(
    text: String,
    keyword: String,
    highlightBg: Color,
    onHighlight: Color,
): AnnotatedString {
    if (keyword.isBlank()) return AnnotatedString(text)
    return buildAnnotatedString {
        appendHighlightedText(text, keyword, highlightBg, onHighlight)
    }
}

/** 收藏到合集弹窗（工作台与移动端阅读页共用） */
@Composable
fun AddToCollectionDialog(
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
