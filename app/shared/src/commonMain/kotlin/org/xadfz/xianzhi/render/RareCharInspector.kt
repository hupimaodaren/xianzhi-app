package org.xadfz.xianzhi.render

/** 单个检出的扩展生僻字信息 */
data class RareCharInfo(
    val glyph: String,
    val codePoint: Int,
    val unicodeLabel: String,
    val blockName: String,
    val count: Int,
)

/** 单篇文章的字符与缺字考检报告 */
data class ArticleGlyphReport(
    val rareChars: List<RareCharInfo>,
    val missingImageFiles: List<String>,
    val plainCharCount: Int,
)

/** 返回该 Unicode 码点所属的 CJK 扩展/兼容区块名；常用 BMP 汉字与非汉字返回 null */
fun rareCjkBlockName(codePoint: Int): String? = when (codePoint) {
    in 0x3400..0x4DBF -> "CJK Ext-A"
    in 0xF900..0xFAFF, in 0x2F800..0x2FA1F -> "CJK 兼容字"
    in 0x20000..0x2A6DF -> "CJK Ext-B"
    in 0x2A700..0x2B73F -> "CJK Ext-C"
    in 0x2B740..0x2B81F -> "CJK Ext-D"
    in 0x2B820..0x2CEAF -> "CJK Ext-E"
    in 0x2CEB0..0x2EBEF -> "CJK Ext-F"
    in 0x2EBF0..0x2EE5F -> "CJK Ext-I"
    in 0x30000..0x3134F -> "CJK Ext-G"
    in 0x31350..0x323AF -> "CJK Ext-H"
    else -> null
}

/**
 * 考检篇目标题与正文中的扩展生僻字（Ext-A~I / 兼容字）与缺字扫描图，
 * 保留首次出现顺序并统计出现次数与纯文本字数。
 */
fun inspectArticleGlyphs(
    title: String,
    body: String,
    existingMissingFilter: (String) -> Boolean = { true },
): ArticleGlyphReport {
    val rareCounts = LinkedHashMap<Int, Int>()
    val rareBlocks = HashMap<Int, String>()
    val rareGlyphs = HashMap<Int, String>()

    fun scanText(text: String) {
        var i = 0
        val len = text.length
        while (i < len) {
            val ch = text[i]
            val cp: Int
            val step: Int
            if (ch in '\uD800'..'\uDBFF' && i + 1 < len && text[i + 1] in '\uDC00'..'\uDFFF') {
                val hi = ch.code - 0xD800
                val lo = text[i + 1].code - 0xDC00
                cp = 0x10000 + (hi shl 10) + lo
                step = 2
            } else {
                cp = ch.code
                step = 1
            }
            val block = rareCjkBlockName(cp)
            if (block != null) {
                rareCounts[cp] = (rareCounts[cp] ?: 0) + 1
                rareBlocks.getOrPut(cp) { block }
                rareGlyphs.getOrPut(cp) { text.substring(i, i + step) }
            }
            i += step
        }
    }

    val strippedBody = plainText(body)
    scanText(title)
    scanText(strippedBody)

    val missingFiles = LinkedHashSet<String>()
    for (seg in parseSegments(body)) {
        if (seg is RichSegment.Image && existingMissingFilter(seg.file)) {
            missingFiles.add(seg.file)
        }
    }

    var charCount = 0
    var j = 0
    while (j < strippedBody.length) {
        val c = strippedBody[j]
        if (c in '\uD800'..'\uDBFF' && j + 1 < strippedBody.length && strippedBody[j + 1] in '\uDC00'..'\uDFFF') {
            charCount++
            j += 2
        } else {
            if (!c.isWhitespace()) charCount++
            j++
        }
    }

    val rareChars = rareCounts.entries.map { (cp, count) ->
        RareCharInfo(
            glyph = rareGlyphs.getValue(cp),
            codePoint = cp,
            unicodeLabel = "U+" + cp.toString(16).uppercase().padStart(4, '0'),
            blockName = rareBlocks.getValue(cp),
            count = count,
        )
    }

    return ArticleGlyphReport(
        rareChars = rareChars,
        missingImageFiles = missingFiles.toList(),
        plainCharCount = charCount,
    )
}
