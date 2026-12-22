package org.xadfz.xianzhi.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.render.RichSegment
import org.xadfz.xianzhi.render.parseSegments
import org.xadfz.xianzhi.render.soleImage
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
    } else {
        InlineParagraph(paragraph, container, fontSize, lineSpacing, keyword)
    }
}

@Composable
private fun InlineParagraph(
    paragraph: String,
    container: AppContainer,
    fontSize: Int,
    lineSpacing: Float,
    keyword: String?,
) {
    val extColors = LocalXianzhiColors.current
    val segments = remember(paragraph) { parseSegments(paragraph) }
    val missingFiles = remember(paragraph, container) {
        segments.mapNotNull { (it as? RichSegment.Image)?.file }
            .filter { fileExists(container.missingImagePath(it)) }
            .toSet()
    }
    val (annotated, inlineContents) = remember(
        paragraph,
        keyword,
        fontSize,
        container,
        missingFiles,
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
                    is RichSegment.Image -> {
                        if (seg.file in missingFiles) {
                            val id = "img$imgIndex"
                            imgIndex++
                            appendInlineContent(id, "[字]")
                            contents[id] = InlineTextContent(
                                Placeholder(1.2.em, 1.2.em, PlaceholderVerticalAlign.Center),
                            ) {
                                val painter = rememberFilePainter(container.missingImagePath(seg.file))
                                if (painter != null) {
                                    Image(
                                        painter = painter,
                                        contentDescription = "缺字",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((fontSize * 1.2f).dp),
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
    val indent = if (paragraph.length >= 20) TextIndent(firstLine = (fontSize * 2).sp) else TextIndent.None
    Text(
        text = annotated,
        inlineContent = inlineContents,
        style = TextStyle(
            fontSize = fontSize.sp,
            lineHeight = (fontSize * lineSpacing).sp,
            fontFamily = FontFamily.SansSerif,
            color = MaterialTheme.colorScheme.onSurface,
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
