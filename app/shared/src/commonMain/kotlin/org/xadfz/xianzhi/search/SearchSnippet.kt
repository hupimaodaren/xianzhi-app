package org.xadfz.xianzhi.search

import org.xadfz.xianzhi.render.plainText

private val TERM_SPLIT = Regex("""[\s\u3000]+""")

/** 将检索词按空白拆分为去重后的多词列表（支持空格分隔的多关键词 AND 检索） */
fun splitSearchTerms(raw: String): List<String> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()
    var hasSpace = false
    for (ch in trimmed) {
        if (ch <= ' ' || ch == '\u3000') {
            hasSpace = true
            break
        }
    }
    if (!hasSpace) return listOf(trimmed)
    return trimmed.split(TERM_SPLIT).filter { it.isNotEmpty() }.distinct()
}

/**
 * 全文检索结果的上下文片段。
 *
 * @param lines 命中原文片段（已去图片标记、展开黑框人名、清理表格框线、去空行），含命中行及其前后各 [CONTEXT_LINES] 行
 * @param hitLine 关键词所在行在 [lines] 中的下标；-1 表示仅标题命中、正文无关键词
 * @param truncatedBefore / truncatedAfter 片段前后是否还有未展示的行（界面用省略号提示）
 */
data class SearchSnippet(
    val lines: List<String>,
    val hitLine: Int,
    val truncatedBefore: Boolean,
    val truncatedAfter: Boolean,
) {
    val bodyHit: Boolean get() = hitLine >= 0

    companion object {
        /** 命中位置前后各取 2 行 */
        const val CONTEXT_LINES = 2

        /** 命中行超过该长度时，围绕关键词截取窗口，保证关键词在片段中居中可见 */
        const val LINE_WINDOW = 50

        /** 窗口内关键词前后各保留的字符数 */
        const val WINDOW_SIDE = 20

        private val BLANK = Regex("""[\s\u3000]+""")

        private fun isRuleOrBorderChar(ch: Char): Boolean = when (ch) {
            '┏', '┓', '┗', '┛', '┣', '┫', '┳', '┻', '╋', '━', '┃',
            '┌', '┐', '└', '┘', '├', '┤', '┬', '┴', '┼', '─', '│',
            '╔', '╗', '╚', '╝', '╠', '╣', '╦', '╩', '╬', '═', '║',
            '|', '-', ':', ' ', '\t', '\u3000', '\r',
            -> true
            else -> false
        }

        private fun isTableVertChar(ch: Char): Boolean =
            ch == '┃' || ch == '│' || ch == '║' || ch == '|'

        /**
         * 去掉图片标记、残缺 HTML 标签、展开 `⟦box:姓名⟧` 黑框人名、过滤纯表格横线与 `---`，
         * 并把表格竖线转换为干净空格，得到适合搜索结果卡片展示的纯文本行。
         */
        fun cleanLine(raw: String): String {
            var s = if ('⟦' in raw || '<' in raw || "OLDSRC" in raw || "IMG" in raw || "img" in raw) {
                plainText(raw)
            } else {
                raw
            }
            s = s.trim { it.isWhitespace() || it == '\u3000' }
            if (s.isEmpty()) return ""

            // 跳过纯框线分隔行（┏━┳┓ / ┣━╋┫ / ┗━┻┛ / --- / | --- |）
            var allBorder = true
            var hasTableBar = false
            for (ch in s) {
                if (!isRuleOrBorderChar(ch)) {
                    allBorder = false
                    break
                }
            }
            if (allBorder) return ""

            for (ch in s) {
                if (isTableVertChar(ch)) {
                    hasTableBar = true
                    break
                }
            }
            if (hasTableBar) {
                val sb = StringBuilder(s.length)
                for (ch in s) {
                    sb.append(if (isTableVertChar(ch)) ' ' else ch)
                }
                s = sb.toString().trim()
                if (s.isEmpty()) return ""
            }

            // 绝大多数中文正文行内部无连续空白或制表符，直接跳过正则
            var hasInternalBlank = false
            for (i in 0 until s.length) {
                val ch = s[i]
                if (ch <= ' ' || ch == '\u3000') {
                    if (ch != ' ' || (i + 1 < s.length && s[i + 1] <= ' ')) {
                        hasInternalBlank = true
                        break
                    }
                }
            }
            return if (hasInternalBlank) BLANK.replace(s, " ").trim() else s
        }

        /**
         * 超长命中行围绕关键词截取窗口：关键词前 [WINDOW_SIDE] 字、后 [WINDOW_SIDE] 字，
         * 截断处补「…」。多词检索时围绕最早出现的关键词截取。
         */
        fun windowAroundKeyword(line: String, keyword: String): String {
            if (line.length <= LINE_WINDOW) return line
            val terms = splitSearchTerms(keyword)
            var idx = -1
            var matchLen = keyword.length
            for (t in terms) {
                val pos = line.indexOf(t)
                if (pos >= 0 && (idx < 0 || pos < idx)) {
                    idx = pos
                    matchLen = t.length
                }
            }
            if (idx < 0) {
                idx = 0
                matchLen = 0
            }
            val from = (idx - WINDOW_SIDE).coerceAtLeast(0)
            val to = (idx + matchLen + WINDOW_SIDE).coerceAtMost(line.length)
            val head = if (from > 0) "…" else ""
            val tail = if (to < line.length) "…" else ""
            return head + line.substring(from, to) + tail
        }

        /**
         * 流式逐行提取命中上下文：无需把数万字正文全量 split/正则清洗，
         * 仅保留命中行前后各 [CONTEXT_LINES] 条非空行并在收齐后立即终止扫描。
         * 多词检索时优先命中同时包含全部关键词的行，若分散在不同行则取首个命中任一词的行。
         */
        fun build(body: String, keyword: String): SearchSnippet? {
            if (body.isEmpty()) return null
            val terms = splitSearchTerms(keyword)
            val wantKeyword = terms.isNotEmpty()
            val multiTerm = terms.size > 1

            val headPreview = ArrayList<String>(CONTEXT_LINES + 1)
            val prevWindow = ArrayDeque<String>(CONTEXT_LINES)
            var nonEmptySeen = 0

            // 最佳命中（多词全中优先；单次命中作为回退）
            var fallbackResult: SearchSnippet? = null
            var fallbackAfterRemaining = 0
            var fallbackPrev: List<String> = emptyList()
            var fallbackHitLine = ""
            var fallbackTruncBefore = false
            val fallbackAfter = ArrayList<String>(CONTEXT_LINES)

            var hitFound = false
            var hitLineText = ""
            var truncatedBefore = false
            val afterLines = ArrayList<String>(CONTEXT_LINES)
            var truncatedAfter = false

            var pos = 0
            val len = body.length
            while (pos <= len) {
                val nl = body.indexOf('\n', pos)
                val end = if (nl < 0) len else nl
                val cleaned = cleanLine(body.substring(pos, end))
                pos = if (nl < 0) len + 1 else nl + 1

                if (cleaned.isEmpty()) continue

                // 若已记录多词的回退单命中，继续补齐其后文行
                if (fallbackAfterRemaining > 0) {
                    fallbackAfter.add(cleaned)
                    fallbackAfterRemaining--
                    if (fallbackAfterRemaining == 0) {
                        val lines = ArrayList<String>(fallbackPrev.size + 1 + fallbackAfter.size)
                        lines.addAll(fallbackPrev)
                        val hi = lines.size
                        lines.add(fallbackHitLine)
                        lines.addAll(fallbackAfter)
                        fallbackResult = SearchSnippet(lines, hi, fallbackTruncBefore, true)
                    }
                }

                if (!hitFound) {
                    if (headPreview.size < CONTEXT_LINES + 1) {
                        headPreview.add(cleaned)
                    } else if (!wantKeyword) {
                        return SearchSnippet(headPreview, -1, false, true)
                    }

                    val matchedAll = wantKeyword && terms.all { cleaned.contains(it) }
                    val matchedAny = matchedAll || (multiTerm && terms.any { cleaned.contains(it) })

                    if (matchedAll) {
                        hitFound = true
                        hitLineText = windowAroundKeyword(cleaned, keyword)
                        truncatedBefore = nonEmptySeen > prevWindow.size
                    } else {
                        if (matchedAny && fallbackHitLine.isEmpty()) {
                            fallbackPrev = ArrayList(prevWindow)
                            fallbackHitLine = windowAroundKeyword(cleaned, keyword)
                            fallbackTruncBefore = nonEmptySeen > prevWindow.size
                            fallbackAfterRemaining = CONTEXT_LINES
                        }
                        if (prevWindow.size == CONTEXT_LINES) prevWindow.removeFirst()
                        prevWindow.addLast(cleaned)
                        nonEmptySeen++
                    }
                } else {
                    if (afterLines.size < CONTEXT_LINES) {
                        afterLines.add(cleaned)
                    } else {
                        truncatedAfter = true
                        break
                    }
                }
            }

            if (headPreview.isEmpty()) return null
            if (hitFound) {
                val result = ArrayList<String>(prevWindow.size + 1 + afterLines.size)
                result.addAll(prevWindow)
                val hitIndex = result.size
                result.add(hitLineText)
                result.addAll(afterLines)
                return SearchSnippet(
                    lines = result,
                    hitLine = hitIndex,
                    truncatedBefore = truncatedBefore,
                    truncatedAfter = truncatedAfter,
                )
            }
            if (fallbackHitLine.isNotEmpty()) {
                return fallbackResult ?: run {
                    val lines = ArrayList<String>(fallbackPrev.size + 1 + fallbackAfter.size)
                    lines.addAll(fallbackPrev)
                    val hi = lines.size
                    lines.add(fallbackHitLine)
                    lines.addAll(fallbackAfter)
                    SearchSnippet(lines, hi, fallbackTruncBefore, false)
                }
            }
            return SearchSnippet(
                lines = headPreview,
                hitLine = -1,
                truncatedBefore = false,
                truncatedAfter = nonEmptySeen > headPreview.size,
            )
        }
    }
}
