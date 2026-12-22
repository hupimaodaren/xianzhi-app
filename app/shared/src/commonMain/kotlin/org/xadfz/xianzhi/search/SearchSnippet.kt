package org.xadfz.xianzhi.search

/**
 * 全文检索结果的上下文片段。
 *
 * @param lines 命中原文片段（已去图片标记、去空行），含命中行及其前后各 [CONTEXT_LINES] 行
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

        private val IMG_MARKER = Regex("""⟦img:[^⟧]+⟧""")
        private val BLANK = Regex("""\s+""")

        /** 去掉图片标记与多余空白，得到纯文本行（无特殊符号时走快速路径，避免正则开销） */
        fun cleanLine(raw: String): String {
            var s = if ('⟦' in raw) IMG_MARKER.replace(raw, "") else raw
            s = s.trim()
            if (s.isEmpty()) return ""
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
         * 截断处补「…」。短行原样返回。
         */
        fun windowAroundKeyword(line: String, keyword: String): String {
            if (line.length <= LINE_WINDOW) return line
            val idx = line.indexOf(keyword).coerceAtLeast(0)
            val from = (idx - WINDOW_SIDE).coerceAtLeast(0)
            val to = (idx + keyword.length + WINDOW_SIDE).coerceAtMost(line.length)
            val head = if (from > 0) "…" else ""
            val tail = if (to < line.length) "…" else ""
            return head + line.substring(from, to) + tail
        }

        /**
         * 流式逐行提取命中上下文：无需把数万字正文全量 split/正则清洗，
         * 仅保留命中行前后各 [CONTEXT_LINES] 条非空行并在收齐后立即终止扫描。
         */
        fun build(body: String, keyword: String): SearchSnippet? {
            if (body.isEmpty()) return null
            val wantKeyword = keyword.isNotBlank()
            val headPreview = ArrayList<String>(CONTEXT_LINES + 1)
            val prevWindow = ArrayDeque<String>(CONTEXT_LINES)
            var nonEmptySeen = 0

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
                if (!hitFound) {
                    if (headPreview.size < CONTEXT_LINES + 1) {
                        headPreview.add(cleaned)
                    } else if (!wantKeyword) {
                        return SearchSnippet(headPreview, -1, false, true)
                    }

                    if (wantKeyword && cleaned.contains(keyword)) {
                        hitFound = true
                        hitLineText = windowAroundKeyword(cleaned, keyword)
                        truncatedBefore = nonEmptySeen > prevWindow.size
                    } else {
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
            if (!hitFound) {
                return SearchSnippet(
                    lines = headPreview,
                    hitLine = -1,
                    truncatedBefore = false,
                    truncatedAfter = nonEmptySeen > headPreview.size,
                )
            }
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
    }
}
