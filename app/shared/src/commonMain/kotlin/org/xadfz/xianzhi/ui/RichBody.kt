package org.xadfz.xianzhi.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.render.ParagraphPart
import org.xadfz.xianzhi.render.ParsedTable
import org.xadfz.xianzhi.render.RichSegment
import org.xadfz.xianzhi.render.parseSegments
import org.xadfz.xianzhi.render.parseTableParagraph
import org.xadfz.xianzhi.render.soleImage
import org.xadfz.xianzhi.render.splitParagraphParts
import org.xadfz.xianzhi.util.fileExists

/**
 * 单个段落（或块级配图 / 表格）的渲染。阅读页把每个段落作为独立的懒列表项，
 * 以便按段落滚动定位（检索跳入居中）。
 */
@Composable
fun ParagraphBlock(
    paragraph: String,
    container: AppContainer,
    fontSize: Int,
    lineSpacing: Float,
    keyword: String?,
) {
    val imageOnly = remember(paragraph) { soleImage(paragraph) }
    if (imageOnly != null) {
        BlockImage(imageOnly, container)
        return
    }
    if (paragraph.trim() == "---") {
        HorizontalDivider(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        return
    }
    val parsedTable = remember(paragraph) { parseTableParagraph(paragraph) }
    if (parsedTable != null) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (parsedTable.leadingText.isNotEmpty()) {
                InlineParagraph(
                    segments = remember(parsedTable.leadingText) { parseSegments(parsedTable.leadingText) },
                    container = container,
                    fontSize = fontSize,
                    lineSpacing = lineSpacing,
                    keyword = keyword,
                    allowIndent = false,
                )
            }
            RenderedTable(
                table = parsedTable,
                container = container,
                fontSize = fontSize,
                lineSpacing = lineSpacing,
                keyword = keyword,
            )
            if (parsedTable.trailingText.isNotEmpty()) {
                InlineParagraph(
                    segments = remember(parsedTable.trailingText) { parseSegments(parsedTable.trailingText) },
                    container = container,
                    fontSize = fontSize,
                    lineSpacing = lineSpacing,
                    keyword = keyword,
                    allowIndent = false,
                )
            }
        }
        return
    }
    val parts = remember(paragraph, container) {
        val segments = parseSegments(paragraph)
        splitParagraphParts(segments) { file ->
            if (!container.isImageEdition) {
                false
            } else if (fileExists(container.missingImagePath(file))) {
                false
            } else {
                val contentPath = container.contentImagePath(file)
                contentPath != null && fileExists(contentPath)
            }
        }
    }
    if (parts.size == 1) {
        when (val only = parts[0]) {
            is ParagraphPart.BlockImage -> BlockImage(only.file, container)
            is ParagraphPart.Inline -> InlineParagraph(only.segments, container, fontSize, lineSpacing, keyword)
        }
    } else if (parts.isNotEmpty()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            for (part in parts) {
                when (part) {
                    is ParagraphPart.BlockImage -> BlockImage(part.file, container)
                    is ParagraphPart.Inline -> InlineParagraph(part.segments, container, fontSize, lineSpacing, keyword)
                }
            }
        }
    }
}

@Composable
private fun InlineParagraph(
    segments: List<RichSegment>,
    container: AppContainer,
    fontSize: Int,
    lineSpacing: Float,
    keyword: String?,
    allowIndent: Boolean = true,
    fontWeight: FontWeight = FontWeight.Normal,
    textAlign: TextAlign = TextAlign.Start,
    modifier: Modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
) {
    val extColors = LocalXianzhiColors.current
    val bodyFont = LocalBodyFontFamily.current
    val inkColor = MaterialTheme.colorScheme.onSurface
    val missingPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val inlineGlyphPaths: Map<String, String> = remember(segments, container) {
        buildMap {
            for (seg in segments) {
                val file = (seg as? RichSegment.Image)?.file ?: continue
                if (file in this) continue
                val missingPath = container.missingImagePath(file)
                if (fileExists(missingPath)) {
                    put(file, missingPath)
                } else {
                    val contentPath = container.contentImagePath(file)
                    if (contentPath != null && fileExists(contentPath)) {
                        put(file, contentPath)
                    }
                }
            }
        }
    }
    // 预加载本段所有行内缺字/符号小图（已去扫描底框转透明墨迹蒙版 + 真实宽高比），随字号等比缩放
    val loadedGlyphs: Map<String, MissingGlyphAsset?> = if (inlineGlyphPaths.isEmpty()) {
        emptyMap()
    } else {
        buildMap(inlineGlyphPaths.size) {
            for ((file, path) in inlineGlyphPaths) {
                put(file, rememberMissingGlyph(path))
            }
        }
    }
    val glyphHeightSp = (fontSize * 1.15f).sp

    val (annotated, inlineContents) = remember(
        segments,
        keyword,
        fontSize,
        container,
        inlineGlyphPaths,
        loadedGlyphs,
        inkColor,
        missingPlaceholderColor,
        extColors.highlightBackground,
        extColors.onHighlight,
    ) {
        val contents = HashMap<String, InlineTextContent>()
        val text = buildAnnotatedString {
            var imgIndex = 0
            for (seg in segments) {
                when (seg) {
                    is RichSegment.Text -> appendHighlightedText(
                        seg.text,
                        keyword,
                        extColors.highlightBackground,
                        extColors.onHighlight,
                    )
                    is RichSegment.BoxedName -> {
                        val id = "box$imgIndex"
                        imgIndex++
                        val boxWidthSp = (fontSize * (seg.name.length * 1.05f + 0.55f)).sp
                        val boxHeightSp = (fontSize * 1.3f).sp
                        val boxAnnotated = buildAnnotatedString {
                            appendHighlightedText(
                                seg.name,
                                keyword,
                                extColors.highlightBackground,
                                extColors.onHighlight,
                            )
                        }
                        appendInlineContent(id, seg.name)
                        contents[id] = InlineTextContent(
                            Placeholder(
                                width = boxWidthSp,
                                height = boxHeightSp,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                            ),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 1.dp, vertical = 1.dp)
                                    .border(1.dp, inkColor),
                            ) {
                                Text(
                                    text = boxAnnotated,
                                    style = TextStyle(
                                        fontSize = (fontSize * 0.92f).sp,
                                        fontFamily = bodyFont,
                                        color = inkColor,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    is RichSegment.MissingGlyphPlaceholder -> {
                        withStyle(SpanStyle(color = missingPlaceholderColor)) {
                            append("□")
                        }
                    }
                    is RichSegment.Image -> {
                        if (seg.file in inlineGlyphPaths) {
                            val id = "img$imgIndex"
                            imgIndex++
                            val asset = loadedGlyphs[seg.file]
                            val aspect = asset?.aspectRatio ?: 1.0f
                            val widthSp = (fontSize * 1.15f * aspect).sp
                            appendInlineContent(id, "[字]")
                            contents[id] = InlineTextContent(
                                Placeholder(
                                    width = widthSp,
                                    height = glyphHeightSp,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                                ),
                            ) {
                                if (asset != null) {
                                    Image(
                                        painter = asset.painter,
                                        contentDescription = "缺字",
                                        contentScale = ContentScale.Fit,
                                        colorFilter = ColorFilter.tint(inkColor),
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        } else if (container.isImageEdition) {
                            append("［配图］")
                        }
                    }
                }
            }
        }
        text to contents
    }
    val indent = if (allowIndent && annotated.length >= 20) TextIndent(firstLine = (fontSize * 2).sp) else TextIndent.None
    Text(
        text = annotated,
        inlineContent = inlineContents,
        style = TextStyle(
            fontSize = fontSize.sp,
            lineHeight = (fontSize * lineSpacing).sp,
            fontFamily = bodyFont,
            fontWeight = fontWeight,
            color = inkColor,
            textAlign = textAlign,
            textIndent = indent,
        ),
        modifier = modifier,
    )
}

private fun estimateCellDisplayUnits(text: String): Int {
    if (text.isEmpty()) return 2
    var maxLine = 0
    for (line in text.lines()) {
        // 去掉 ⟦img:...⟧ 等内部标记后再估算显示宽度
        val visible = org.xadfz.xianzhi.render.plainText(line)
        var units = 0
        for (ch in visible) {
            units += if (ch.code < 0x80) 1 else 2
        }
        if (units > maxLine) maxLine = units
    }
    return maxLine.coerceAtLeast(2)
}

@Composable
private fun RenderedTable(
    table: ParsedTable,
    container: AppContainer,
    fontSize: Int,
    lineSpacing: Float,
    keyword: String?,
) {
    val cellFontSize = (fontSize - 2).coerceAtLeast(12)
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val headerBottomBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val headerBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f)
    val zebraBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.16f)

    val colWidths: List<Dp> = remember(table, cellFontSize) {
        val maxUnits = IntArray(table.colCount) { 4 }
        for (row in table.rows) {
            var col = 0
            for (cell in row.cells) {
                if (col >= table.colCount) break
                val units = estimateCellDisplayUnits(cell.text)
                if (cell.colSpan == 1) {
                    if (units > maxUnits[col]) maxUnits[col] = units
                } else {
                    val perCol = (units + cell.colSpan - 1) / cell.colSpan
                    for (k in 0 until cell.colSpan) {
                        if (col + k < table.colCount && perCol > maxUnits[col + k]) {
                            maxUnits[col + k] = perCol
                        }
                    }
                }
                col += cell.colSpan
            }
        }
        val unitDp = cellFontSize * 0.58f
        maxUnits.map { u ->
            (u * unitDp + 18f).coerceIn(52f, 220f).dp
        }
    }
    val totalTableWidth: Dp = remember(colWidths) {
        colWidths.fold(0.dp) { acc, w -> acc + w } +
            (0.75f * (colWidths.size - 1).coerceAtLeast(0)).dp
    }

    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState),
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .border(1.dp, borderColor, RoundedCornerShape(4.dp)),
            ) {
            var bodyRowIdx = 0
            for ((rowIdx, row) in table.rows.withIndex()) {
                val bg = when {
                    row.isHeader -> headerBg
                    bodyRowIdx % 2 == 1 -> zebraBg
                    else -> Color.Transparent
                }
                if (!row.isHeader) bodyRowIdx++

                Row(
                    modifier = Modifier
                        .height(IntrinsicSize.Min)
                        .background(bg),
                ) {
                    var col = 0
                    for ((cellIdx, cell) in row.cells.withIndex()) {
                        if (col >= table.colCount) break
                        val span = cell.colSpan.coerceAtMost(table.colCount - col)
                        var cellWidth = 0.dp
                        for (k in 0 until span) {
                            cellWidth += colWidths[col + k]
                        }
                        // 跨列单元格把被跨过的竖线宽度一并计入，确保上下对齐
                        if (span > 1) {
                            cellWidth += (0.75f * (span - 1)).dp
                        }
                        col += span

                        if (cellIdx > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(0.75.dp)
                                    .background(borderColor),
                            )
                        }
                        Box(
                            contentAlignment = if (row.isHeader && span > 1) Alignment.Center else Alignment.CenterStart,
                            modifier = Modifier
                                .width(cellWidth)
                                .fillMaxHeight()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            if (cell.text.isNotEmpty()) {
                                val segs = remember(cell.text) { parseSegments(cell.text) }
                                InlineParagraph(
                                    segments = segs,
                                    container = container,
                                    fontSize = cellFontSize,
                                    lineSpacing = (lineSpacing - 0.15f).coerceAtLeast(1.25f),
                                    keyword = keyword,
                                    allowIndent = false,
                                    fontWeight = if (row.isHeader) FontWeight.Medium else FontWeight.Normal,
                                    textAlign = if (row.isHeader && span > 1) TextAlign.Center else TextAlign.Start,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
                if (rowIdx < table.rows.lastIndex) {
                    val isHeaderBoundary = row.isHeader && !table.rows[rowIdx + 1].isHeader
                    Box(
                        modifier = Modifier
                            .width(totalTableWidth)
                            .height(if (isHeaderBoundary) 1.dp else 0.75.dp)
                            .background(if (isHeaderBoundary) headerBottomBorderColor else borderColor),
                    )
                }
            }
        }
        }
        if (scrollState.maxValue > 0) {
            Text(
                text = "← 左右滑动查看完整表格 →",
                style = TextStyle(
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                ),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun BlockImage(file: String, container: AppContainer) {
    val path = remember(file, container) {
        if (fileExists(container.missingImagePath(file))) {
            container.missingImagePath(file)
        } else {
            container.contentImagePath(file)
        }
    } ?: return
    val painter = rememberFilePainter(path) ?: return
    var zoomed by remember { mutableStateOf(false) }
    Image(
        painter = painter,
        contentDescription = "配图",
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable { zoomed = true },
    )
    if (zoomed) {
        Dialog(onDismissRequest = { zoomed = false }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .clickable { zoomed = false },
            ) {
                Image(painter = painter, contentDescription = "配图大图", modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
