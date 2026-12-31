package org.xadfz.xianzhi.render

/**
 * 正文富文本解析。body 规则：
 * - 段落以 \n\n 分隔
 * - 图片位置为 ⟦img:文件名⟧ 标记（正则 ⟦img:([^⟧]+)⟧）
 *
 * 文字版：缺字图随文字流内嵌（约 1.2em）；内容配图标记已在库构建时移除。
 * 带图版：内容图块级撑满显示，可点击放大。
 */
sealed interface RichSegment {
    data class Text(val text: String) : RichSegment
    data class Image(val file: String) : RichSegment
    /** 志书编委/人物名单中的悼念黑框人名（⟦box:姓名⟧），正文中以文字加细框渲染，检索与复制均保留姓名 */
    data class BoxedName(val name: String) : RichSegment
    /** 行内堆叠分式（⟦frac:分子;;分母⟧），如数学/水化学/杂交亲本分式 */
    data class Fraction(val numerator: String, val denominator: String) : RichSegment
    /** 行内上下标符号（⟦ss:基;;上标;;下标⟧），如水化学型 C_I^Na、S_I^Na、JZ_R^Y */
    data class SuperSub(val base: String, val sup: String, val sub: String) : RichSegment
    /** 行内求和符号（⟦sum:上限;;下限⟧），如 ∑_{i=1}^n */
    data class Summation(val upper: String, val lower: String) : RichSegment
    /** 上游网页导入损坏的残缺图片标签（如 <IMG src="..." OLDSRC=...>），原图已丢失 */
    data class MissingGlyphPlaceholder(val raw: String) : RichSegment
}

/**
 * 单个 `\n\n` 段落拆出的渲染子块：
 * - [Inline]：纯文字 / 内嵌缺字小图 / 悼念黑框人名 / 缺字占位符
 * - [BlockImage]：需要独立成行撑满显示的内容配图
 */
sealed interface ParagraphPart {
    data class Inline(val segments: List<RichSegment>) : ParagraphPart
    data class BlockImage(val file: String) : ParagraphPart
}

private val IMG_MARKER = Regex("""⟦img:([^⟧]+)⟧""")
private val BOX_MARKER = Regex("""⟦box:([^⟧]+)⟧""")
private val FRAC_MARKER = Regex("""⟦frac:([^⟧]+)⟧""")
private val SS_MARKER = Regex("""⟦ss:([^⟧]+)⟧""")
private val SUM_MARKER = Regex("""⟦sum:([^⟧]+)⟧""")
private val ZHUSHI_TAG = Regex("""<注释([^>]{1,12})>""")

// 文本型悼念黑框人名（如 ┌───┐ / │章　泽│ / └───┘，常见于邮电志、民航志、陕西年鉴）
private val ASCII_BOX_TOP_ONLY = Regex("""^[ \t\u3000]*(?:[┌┏][─━]{1,10}[┐┓][ \t\u3000]*)+$""")
private val ASCII_BOX_TOP_TAIL = Regex("""[ \t\u3000]+(?:[┌┏][─━]{1,10}[┐┓][ \t\u3000]*)+$""")
private val ASCII_BOX_BOT_ONLY = Regex("""^[ \t\u3000]*(?:[└┗][─━]{1,10}[┘┛][ \t\u3000]*)+$""")
private val ASCII_BOX_NAME_CELL = Regex("""[│┃][ \t\u3000]*([\u4E00-\u9FFF](?:[ \t\u3000]*[\u4E00-\u9FFF]){1,3})[ \t\u3000]*[│┃]""")
private val INTERNAL_SPACES = Regex("""[ \t\u3000]+""")

/**
 * 匹配上游方志网导入时损坏的残缺图片标签（原图已丢失）：
 * - `<IMG src="..." OLDSRC=...>` / `<img ...>`
 * - `<img=文件名.jpg>`
 * - `.JPG> src="..." OLDSRC=...>`（子长县志等）
 * - `IMG src="..." OLDSRC=...` / `IMGsrc="..."OLDSRC=...`（延川县志等缺尖括号）
 * - `OLDSRC=...>`（高陵县志等残留尾段）
 */
private val BROKEN_IMG_TAG = Regex(
    """(?i)(?:<\s*img(?:\s*=[^>\s]+|\b[^>]*?)>|\.jpe?g>\s*src\s*=\s*"[^"]*"\s*oldsrc\s*=[A-Za-z0-9._-]+>|(?<![A-Za-z0-9_])img\s*src\s*=\s*"[^"]*"\s*oldsrc\s*=[A-Za-z0-9._-]+>?|(?<![A-Za-z0-9_])oldsrc\s*=[A-Za-z0-9._-]+>)""",
)

private val RICH_TOKEN = Regex(
    """⟦img:([^⟧]+)⟧|⟦box:([^⟧]+)⟧|⟦frac:([^⟧]+)⟧|⟦ss:([^⟧]+)⟧|⟦sum:([^⟧]+)⟧|(${BROKEN_IMG_TAG.pattern})""",
)

/** 将一段（段落内）切分为 文本/图片/悼念黑框人名/行内公式/残缺标签占位 序列 */
fun parseSegments(paragraph: String): List<RichSegment> {
    val result = mutableListOf<RichSegment>()
    var last = 0
    for (m in RICH_TOKEN.findAll(paragraph)) {
        if (m.range.first > last) {
            result.add(RichSegment.Text(paragraph.substring(last, m.range.first)))
        }
        val imgFile = m.groups[1]?.value
        val boxName = m.groups[2]?.value
        val fracBody = m.groups[3]?.value
        val ssBody = m.groups[4]?.value
        val sumBody = m.groups[5]?.value
        when {
            imgFile != null -> result.add(RichSegment.Image(imgFile))
            boxName != null -> result.add(RichSegment.BoxedName(boxName))
            fracBody != null -> {
                val parts = fracBody.split(";;", limit = 2)
                if (parts.size == 2) result.add(RichSegment.Fraction(parts[0], parts[1]))
                else result.add(RichSegment.Text(fracBody))
            }
            ssBody != null -> {
                val parts = ssBody.split(";;", limit = 3)
                if (parts.size == 3) result.add(RichSegment.SuperSub(parts[0], parts[1], parts[2]))
                else result.add(RichSegment.Text(ssBody))
            }
            sumBody != null -> {
                val parts = sumBody.split(";;", limit = 2)
                if (parts.size == 2) result.add(RichSegment.Summation(parts[0], parts[1]))
                else result.add(RichSegment.Text("∑"))
            }
            else -> result.add(RichSegment.MissingGlyphPlaceholder(m.value))
        }
        last = m.range.last + 1
    }
    if (last < paragraph.length) {
        result.add(RichSegment.Text(paragraph.substring(last)))
    }
    return result
}

/**
 * 判断 `segments[index]` 这张图片在段落中是否处于「行边界/块级位置」：
 * - 前侧为段首、换行或空白，或后侧为段尾、换行或空白 → 视为块级配图位置（如表题后换行接图、图后接注、多图连排）；
 * - 两侧紧贴非空白字符（如 `土驭⟦img:...⟧人伐东国`、`两台⟦img:...⟧2000`）→ 视为行内生僻字/符号位置。
 */
internal fun isBlockImagePosition(segments: List<RichSegment>, index: Int): Boolean {
    val prev = segments.getOrNull(index - 1)
    val next = segments.getOrNull(index + 1)
    val beforeBoundary = when (prev) {
        null -> true
        is RichSegment.Text -> prev.text.isEmpty() || prev.text.last().isWhitespace() || prev.text.last() == '。' || prev.text.last() == '：'
        is RichSegment.Image -> true
        is RichSegment.BoxedName,
        is RichSegment.Fraction,
        is RichSegment.SuperSub,
        is RichSegment.Summation,
        is RichSegment.MissingGlyphPlaceholder,
        -> false
    }
    val afterBoundary = when (next) {
        null -> true
        is RichSegment.Text -> next.text.isEmpty() || next.text.first().isWhitespace()
        is RichSegment.Image -> true
        is RichSegment.BoxedName,
        is RichSegment.Fraction,
        is RichSegment.SuperSub,
        is RichSegment.Summation,
        is RichSegment.MissingGlyphPlaceholder,
        -> false
    }
    return beforeBoundary || afterBoundary
}

/**
 * 将单个段落的 [segments] 拆分为交替的文字块与块级配图。
 * 凡是处于块级位置且满足 [isBlockImage] 的图片段均拆为独立 [ParagraphPart.BlockImage]，
 * 避免与表题/图注/正文或另一张图同处一个 `\n\n` 段落时退化成纯文本 `［配图］`；
 * 夹在句中文字之间的图片保留在 [ParagraphPart.Inline] 中按行内字图渲染。
 */
fun splitParagraphParts(
    segments: List<RichSegment>,
    isBlockImage: (String) -> Boolean,
): List<ParagraphPart> {
    val parts = mutableListOf<ParagraphPart>()
    val buf = mutableListOf<RichSegment>()

    fun flushInline() {
        if (buf.isEmpty()) return
        val trimmed = buf.toMutableList()
        // 去掉块级配图切分边界处的纯换行符
        val first = trimmed.first()
        if (first is RichSegment.Text) {
            val cleaned = first.text.trimStart('\r', '\n')
            if (cleaned.isEmpty()) trimmed.removeAt(0) else trimmed[0] = RichSegment.Text(cleaned)
        }
        if (trimmed.isNotEmpty()) {
            val lastSeg = trimmed.last()
            if (lastSeg is RichSegment.Text) {
                val cleaned = lastSeg.text.trimEnd('\r', '\n')
                if (cleaned.isEmpty()) trimmed.removeAt(trimmed.lastIndex)
                else trimmed[trimmed.lastIndex] = RichSegment.Text(cleaned)
            }
        }
        val hasVisibleContent = trimmed.any { seg ->
            when (seg) {
                is RichSegment.Text -> seg.text.isNotBlank()
                is RichSegment.Image,
                is RichSegment.BoxedName,
                is RichSegment.Fraction,
                is RichSegment.SuperSub,
                is RichSegment.Summation,
                is RichSegment.MissingGlyphPlaceholder,
                -> true
            }
        }
        if (hasVisibleContent) {
            parts.add(ParagraphPart.Inline(trimmed))
        }
        buf.clear()
    }

    for (i in segments.indices) {
        val seg = segments[i]
        if (seg is RichSegment.Image && isBlockImagePosition(segments, i) && isBlockImage(seg.file)) {
            flushInline()
            parts.add(ParagraphPart.BlockImage(seg.file))
        } else {
            buf.add(seg)
        }
    }
    flushInline()
    return parts
}

/**
 * 规整段落中的上游残余排版标记：
 * 1. 将 2~3 行文本拼框悼念人名（`┌───┐ / │章　泽│ / └───┘`）转为内嵌 `⟦box:章泽⟧`；
 * 2. 将 `<注释①>` 规整为 `[①]`、将 HTML 实体 `&nbsp;` 还原为空格。
 * 快速路径：若不含特征字符则零分配原样返回。
 */
internal fun normalizeParagraphText(paragraph: String): String {
    var text = paragraph
    if ("&nbsp;" in text) {
        text = text.replace("&nbsp;", " ")
    }
    if ("<注释" in text) {
        text = ZHUSHI_TAG.replace(text, "[$1]")
    }
    if ('└' in text || '┗' in text) {
        text = collapseAsciiMourningBoxes(text)
    }
    return text
}

internal fun collapseAsciiMourningBoxes(paragraph: String): String {
    if ('│' !in paragraph && '┃' !in paragraph) return paragraph
    val rawLines = paragraph.split('\n').toMutableList()
    if (rawLines.size < 2) return paragraph

    val removeLine = BooleanArray(rawLines.size)
    var changed = false

    for (i in rawLines.indices) {
        val line = rawLines[i]
        if ('│' !in line && '┃' !in line) continue
        // 必须是独立悼念框：下一行应是纯底框线（└─┘ / ┗━┛，不含 ┴/┻）
        val hasBottom = i + 1 < rawLines.size && ASCII_BOX_BOT_ONLY.matches(rawLines[i + 1])
        val hasTopOnly = i > 0 && ASCII_BOX_TOP_ONLY.matches(rawLines[i - 1])
        val hasTopTail = i > 0 && !hasTopOnly && ASCII_BOX_TOP_TAIL.containsMatchIn(rawLines[i - 1])
        if (!hasBottom && !hasTopOnly) continue
        if (!ASCII_BOX_NAME_CELL.containsMatchIn(line)) continue

        val replaced = ASCII_BOX_NAME_CELL.replace(line) { m ->
            val name = INTERNAL_SPACES.replace(m.groupValues[1], "")
            "⟦box:$name⟧"
        }.replace("⟧⟦box:", "⟧ ⟦box:")
        if (replaced != line) {
            rawLines[i] = replaced
            if (hasBottom) removeLine[i + 1] = true
            if (hasTopOnly) removeLine[i - 1] = true
            else if (hasTopTail) {
                rawLines[i - 1] = ASCII_BOX_TOP_TAIL.replace(rawLines[i - 1], "")
            }
            changed = true
        }
    }

    if (!changed) return paragraph
    val out = StringBuilder(paragraph.length)
    for (i in rawLines.indices) {
        if (removeLine[i]) continue
        if (out.isNotEmpty()) out.append('\n')
        out.append(rawLines[i])
    }
    return out.toString().trim()
}

/**
 * 正文按 \n\n 拆为非空段落。
 * - 自动过滤文末残留的 Markdown 分隔线（`---`，见于新版西安市志及各区年鉴近 2 万篇条目）；
 * - 若相邻两段同属同一 Unicode 框线表（部分志书行间被空行打断），自动合并为同一段落，
 *   以便表格渲染器将其作为一张完整表格渲染；
 * - 规整文本型悼念黑框人名与 `<注释①>` / `&nbsp;` 残余标记。
 */
fun splitParagraphs(body: String): List<String> {
    val raw = body.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
    while (raw.isNotEmpty() && raw.last() == "---") {
        raw.removeAt(raw.lastIndex)
    }
    if (raw.isEmpty()) return emptyList()
    val merged = ArrayList<String>(raw.size)
    for (p in raw) {
        if (merged.isNotEmpty() && shouldMergeBoxTableParagraphs(merged.last(), p)) {
            merged[merged.lastIndex] = merged.last() + "\n" + p
        } else {
            merged.add(p)
        }
    }
    for (i in merged.indices) {
        merged[i] = normalizeParagraphText(merged[i])
    }
    return merged
}

private fun shouldMergeBoxTableParagraphs(prev: String, next: String): Boolean {
    val prevLast = prev.substringAfterLast('\n').trim()
    val nextFirst = next.substringBefore('\n').trim()
    // 上一段尾行与下一段首行均为框线表行，且上一段尚未以底框线（┗/└/╚）结束，下一段也不以顶框线（┏/┌/╔）重新开表
    if (!isBoxTableLine(prevLast) || !isBoxTableLine(nextFirst)) return false
    if (prevLast.startsWith('┗') || prevLast.startsWith('└') || prevLast.startsWith('╚')) return false
    if (nextFirst.startsWith('┏') || nextFirst.startsWith('┌') || nextFirst.startsWith('╔')) return false
    return true
}

/** 整篇正文是否仅含一个图片标记（带图版块级图的常见形态） */
fun soleImage(paragraph: String): String? {
    val trimmed = paragraph.trim()
    val m = IMG_MARKER.matchEntire(trimmed) ?: return null
    return m.groupValues[1]
}

/** 去掉图片标记与残缺图片标签、展开悼念黑框人名与行内公式标记后的纯文本（检索定位与摘要用） */
fun plainText(raw: String): String {
    var s = raw
    if ('⟦' in s) {
        s = IMG_MARKER.replace(s, "")
        s = BOX_MARKER.replace(s, "$1")
        if ("⟦frac:" in s) {
            s = FRAC_MARKER.replace(s) { m ->
                val p = m.groupValues[1].split(";;", limit = 2)
                if (p.size == 2) "${p[0]}/${p[1]}" else m.groupValues[1]
            }
        }
        if ("⟦ss:" in s) {
            s = SS_MARKER.replace(s) { m ->
                val p = m.groupValues[1].split(";;", limit = 3)
                if (p.size == 3) "${p[0]}${p[1]}${p[2]}" else m.groupValues[1]
            }
        }
        if ("⟦sum:" in s) {
            s = SUM_MARKER.replace(s) { "∑" }
        }
    }
    s = BROKEN_IMG_TAG.replace(s, "")
    if ("&nbsp;" in s) s = s.replace("&nbsp;", " ")
    if ("<注释" in s) s = ZHUSHI_TAG.replace(s, "[$1]")
    return s
}
