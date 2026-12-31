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
            } else if (fileExists(container.missingImagePath(file)) || container.queries.hasInlineGlyph(file)) {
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
    // 区分行内小图来源：磁盘文件（missing_chars / content_images）或库内压缩行内小图（inline_glyphs）
    val inlineGlyphSources: Map<String, String?> = remember(segments, container) {
        buildMap {
            for (seg in segments) {
                val file = (seg as? RichSegment.Image)?.file ?: continue
                if (file in this) continue
                val missingPath = container.missingImagePath(file)
                if (fileExists(missingPath)) {
                    put(file, missingPath)
                } else if (container.queries.hasInlineGlyph(file)) {
                    put(file, null) // null 表示走数据库内置 inline_glyphs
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
    val loadedGlyphs: Map<String, MissingGlyphAsset?> = if (inlineGlyphSources.isEmpty()) {
        emptyMap()
    } else {
        buildMap(inlineGlyphSources.size) {
            for ((file, path) in inlineGlyphSources) {
                val asset = if (path != null) {
                    rememberMissingGlyph(path)
                } else {
                    rememberPackedGlyph(file) { container.queries.readInlineGlyph(file) }
                }
                put(file, asset)
            }
        }
    }
    val glyphHeightSp = (fontSize * 1.15f).sp

    val (annotated, inlineContents) = remember(
        segments,
        keyword,
        fontSize,
        container,
        inlineGlyphSources,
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
                    is RichSegment.Fraction -> {
                        val id = "frac$imgIndex"
                        imgIndex++
                        val subSize = (fontSize * 0.72f).coerceAtLeast(10f)
                        val maxUnits = maxOf(
                            estimateCellDisplayUnits(seg.numerator),
                            estimateCellDisplayUnits(seg.denominator),
                        )
                        val widthSp = (maxUnits * subSize * 0.56f + 10f).sp
                        val heightSp = (subSize * 2.55f + 5f).sp
                        appendInlineContent(id, "${seg.numerator}/${seg.denominator}")
                        contents[id] = InlineTextContent(
                            Placeholder(
                                width = widthSp,
                                height = heightSp,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                            ),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp),
                            ) {
                                Text(
                                    text = seg.numerator,
                                    style = TextStyle(
                                        fontSize = subSize.sp,
                                        lineHeight = (subSize * 1.15f).sp,
                                        fontFamily = bodyFont,
                                        color = inkColor,
                                    ),
                                    maxLines = 1,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 1.dp)
                                        .height(1.dp)
                                        .background(inkColor.copy(alpha = 0.85f)),
                                )
                                Text(
                                    text = seg.denominator,
                                    style = TextStyle(
                                        fontSize = subSize.sp,
                                        lineHeight = (subSize * 1.15f).sp,
                                        fontFamily = bodyFont,
                                        color = inkColor,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    is RichSegment.SuperSub -> {
                        val id = "ss$imgIndex"
                        imgIndex++
                        val scriptSize = (fontSize * 0.64f).coerceAtLeast(9f)
                        val baseUnits = estimateCellDisplayUnits(seg.base)
                        val scriptUnits = maxOf(
                            if (seg.sup.isEmpty()) 0 else estimateCellDisplayUnits(seg.sup),
                            if (seg.sub.isEmpty()) 0 else estimateCellDisplayUnits(seg.sub),
                        )
                        val widthSp = (baseUnits * fontSize * 0.58f + scriptUnits * scriptSize * 0.56f + 6f).sp
                        val heightSp = (fontSize * 1.55f).sp
                        appendInlineContent(id, "${seg.base}${seg.sup}${seg.sub}")
                        contents[id] = InlineTextContent(
                            Placeholder(
                                width = widthSp,
                                height = heightSp,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                            ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxSize().padding(horizontal = 1.dp),
                            ) {
                                Text(
                                    text = seg.base,
                                    style = TextStyle(
                                        fontSize = fontSize.sp,
                                        fontFamily = bodyFont,
                                        color = inkColor,
                                    ),
                                    maxLines = 1,
                                )
                                Column(
                                    horizontalAlignment = Alignment.Start,
                                    modifier = Modifier.padding(start = 1.dp),
                                ) {
                                    Text(
                                        text = seg.sup,
                                        style = TextStyle(
                                            fontSize = scriptSize.sp,
                                            lineHeight = (scriptSize * 1.08f).sp,
                                            fontFamily = bodyFont,
                                            color = inkColor,
                                        ),
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = seg.sub,
                                        style = TextStyle(
                                            fontSize = scriptSize.sp,
                                            lineHeight = (scriptSize * 1.08f).sp,
                                            fontFamily = bodyFont,
                                            color = inkColor,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    is RichSegment.Summation -> {
                        val id = "sum$imgIndex"
                        imgIndex++
                        val limSize = (fontSize * 0.58f).coerceAtLeast(9f)
                        val maxUnits = maxOf(
                            2,
                            estimateCellDisplayUnits(seg.upper),
                            estimateCellDisplayUnits(seg.lower),
                        )
                        val widthSp = (maxUnits * limSize * 0.65f + 10f).sp
                        val heightSp = (fontSize * 2.65f).sp
                        appendInlineContent(id, "∑")
                        contents[id] = InlineTextContent(
                            Placeholder(
                                width = widthSp,
                                height = heightSp,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                            ),
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (seg.upper.isNotEmpty()) {
                                    Text(
                                        text = seg.upper,
                                        style = TextStyle(
                                            fontSize = limSize.sp,
                                            lineHeight = limSize.sp,
                                            fontFamily = bodyFont,
                                            color = inkColor,
                                        ),
                                        maxLines = 1,
                                        modifier = Modifier.align(Alignment.TopCenter),
                                    )
                                }
                                Text(
                                    text = "∑",
                                    style = TextStyle(
                                        fontSize = (fontSize * 1.15f).sp,
                                        lineHeight = (fontSize * 1.15f).sp,
                                        fontFamily = bodyFont,
                                        color = inkColor,
                                    ),
                                    maxLines = 1,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                                if (seg.lower.isNotEmpty()) {
                                    Text(
                                        text = seg.lower,
                                        style = TextStyle(
                                            fontSize = limSize.sp,
                                            lineHeight = limSize.sp,
                                            fontFamily = bodyFont,
                                            color = inkColor,
                                        ),
                                        maxLines = 1,
                                        modifier = Modifier.align(Alignment.BottomCenter),
                                    )
                                }
                            }
                        }
                    }
                    is RichSegment.MissingGlyphPlaceholder -> {
                        withStyle(SpanStyle(color = missingPlaceholderColor)) {
                            append("□")
                        }
                    }
                    is RichSegment.Image -> {
                        if (seg.file in inlineGlyphSources) {
                            val id = "img$imgIndex"
                            imgIndex++
                            val asset = loadedGlyphs[seg.file]
                            val aspect = asset?.aspectRatio ?: 1.0f
                            val isPhoto = asset != null && !asset.isInkMask && asset.naturalHeight >= 70
                            val hSp = if (isPhoto) (fontSize * 3.8f).sp else glyphHeightSp
                            val widthSp = if (isPhoto) (fontSize * 3.8f * aspect).sp else (fontSize * 1.15f * aspect).sp
                            appendInlineContent(id, if (isPhoto) "[图]" else "[字]")
                            contents[id] = InlineTextContent(
                                Placeholder(
                                    width = widthSp,
                                    height = hSp,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                                ),
                            ) {
                                if (asset != null) {
                                    Image(
                                        painter = asset.painter,
                                        contentDescription = if (isPhoto) "插图" else "缺字",
                                        contentScale = ContentScale.Fit,
                                        colorFilter = if (asset.isInkMask) ColorFilter.tint(inkColor) else null,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(
                                                if (isPhoto) {
                                                    Modifier
                                                        .padding(end = 4.dp)
                                                        .clip(RoundedCornerShape(3.dp))
                                                        .border(
                                                            0.75.dp,
                                                            MaterialTheme.colorScheme.outlineVariant,
                                                            RoundedCornerShape(3.dp),
                                                        )
                                                } else {
                                                    Modifier
                                                },
                                            ),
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
        // 统计行内 ⟦img:...⟧ 数量，避免纯小图单元格（如方言变调表）被估得过窄
        var imgCount = 0
        var searchFrom = 0
        while (true) {
            val pos = line.indexOf("⟦img:", searchFrom)
            if (pos < 0) break
            imgCount++
            searchFrom = pos + 5
        }
        val visible = org.xadfz.xianzhi.render.plainText(line)
        var units = imgCount * 2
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
    val isPacked = remember(file, container) {
        !fileExists(container.missingImagePath(file)) && container.queries.hasInlineGlyph(file)
    }
    if (isPacked) {
        val asset = rememberPackedGlyph(file) { container.queries.readInlineGlyph(file) } ?: return
        val inkColor = MaterialTheme.colorScheme.onSurface
        val hDp = 24.dp
        val wDp = (24f * asset.aspectRatio).dp
        Image(
            painter = asset.painter,
            contentDescription = "行内小图",
            contentScale = ContentScale.Fit,
            colorFilter = if (asset.isInkMask) ColorFilter.tint(inkColor) else null,
            modifier = Modifier.padding(vertical = 4.dp).width(wDp).height(hDp),
        )
        return
    }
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
