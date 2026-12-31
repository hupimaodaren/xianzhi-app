package org.xadfz.xianzhi.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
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
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.render.ParagraphPart
import org.xadfz.xianzhi.render.RichSegment
import org.xadfz.xianzhi.render.parseSegments
import org.xadfz.xianzhi.render.soleImage
import org.xadfz.xianzhi.render.splitParagraphParts
import org.xadfz.xianzhi.util.fileExists

/**
 * 单个段落（或块级配图）的渲染。阅读页把每个段落作为独立的懒列表项，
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
    val indent = if (annotated.length >= 20) TextIndent(firstLine = (fontSize * 2).sp) else TextIndent.None
    Text(
        text = annotated,
        inlineContent = inlineContents,
        style = TextStyle(
            fontSize = fontSize.sp,
            lineHeight = (fontSize * lineSpacing).sp,
            fontFamily = bodyFont,
            color = inkColor,
            textIndent = indent,
        ),
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
    )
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
