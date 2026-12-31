package org.xadfz.xianzhi.render

/**
 * 志书正文中的表格解析器。
 *
 * 支持三类在方志库中高频出现的纯文本表格（合计 4.7 万+ 表格段落）：
 * 1. Unicode 制表符框线表：重线（┏━┳┓┃┣╋┫┗┻┛）、细线（┌─┬┐│├─┼┤└┴┘）、双线（╔═╦╗║╠╬╣╚╩╝），
 *    支持同一逻辑行内的多行单元格合并、多级合并表头（colSpan）以及表前表题/表后附注剥离。
 * 2. Markdown 竖线表（`| col1 | col2 |` + `| --- | --- |`）。
 * 3. 无框空白对齐表（全角空格/多空格/制表符垂直列对齐的统计表与名录表），通过列投影空白通道
 *    与严格表格特征门控识别，并自动排除编委会名单等非表格内容。
 */
data class TableCell(
    val text: String,
    val colSpan: Int = 1,
)

data class TableRow(
    val cells: List<TableCell>,
    val isHeader: Boolean = false,
)

data class ParsedTable(
    val colCount: Int,
    val rows: List<TableRow>,
    val leadingText: String = "",
    val trailingText: String = "",
)

private val BOX_VERT_CHARS = charArrayOf('┃', '│', '║')
private val BOX_HORIZ_CHARS = setOf('━', '─', '═')
private val BOX_BORDER_CHARS = setOf(
    '┏', '┓', '┗', '┛', '┣', '┫', '┳', '┻', '╋', '━', '┃',
    '┌', '┐', '└', '┘', '├', '┤', '┬', '┴', '┼', '─', '│',
    '╔', '╗', '╚', '╝', '╠', '╣', '╦', '╩', '╬', '═', '║',
)

private val MD_SEP_LINE = Regex("""^\s*\|?(?:\s*:?-{2,}:?\s*\|)+\s*:?-{2,}:?\s*\|?\s*$""")

/**
 * 若单个 `\n\n` 段落包含可可靠解析的框线表或 Markdown 表，返回 [ParsedTable]；否则返回 null。
 */
fun parseTableParagraph(paragraph: String): ParsedTable? {
    val lines = paragraph.lines()
    if (lines.size < 2) return null

    // 1. 优先尝试 Unicode 制表符框线表（需至少含 2 个竖线框符或顶/底横线）
    if (paragraph.indexOfAny(BOX_VERT_CHARS) >= 0) {
        parseBoxTable(lines)?.let { return it }
    }

    // 2. 尝试 Markdown 竖线表
    if ('|' in paragraph) {
        parseMarkdownTable(lines)?.let { return it }
    }

    // 3. 尝试无框空白对齐表（需至少 4 行，且不含框线符）
    if (lines.size >= 4 && paragraph.none { it in BOX_BORDER_CHARS }) {
        parseWhitespaceTable(lines)?.let { return it }
    }

    return null
}

internal fun isBoxTableLine(line: String): Boolean {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return false
    var vertCount = 0
    var horizCount = 0
    for (ch in trimmed) {
        if (ch == '┃' || ch == '│' || ch == '║') vertCount++
        else if (ch in BOX_HORIZ_CHARS) horizCount++
    }
    return vertCount >= 1 || (horizCount >= 3 && trimmed.first() in BOX_BORDER_CHARS)
}

private fun isFullHorizontalRule(line: String): Boolean {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return false
    var horizCount = 0
    for (ch in trimmed) {
        if (ch in BOX_HORIZ_CHARS) horizCount++
        else if (ch !in BOX_BORDER_CHARS && !ch.isWhitespace()) return false
    }
    return horizCount >= 2 && trimmed.none { it == '┃' || it == '│' || it == '║' }
}

private fun isPartialHorizontalRule(line: String): Boolean {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return false
    var horizCount = 0
    var hasVert = false
    for (ch in trimmed) {
        when {
            ch in BOX_HORIZ_CHARS -> horizCount++
            ch == '┃' || ch == '│' || ch == '║' -> hasVert = true
            ch in BOX_BORDER_CHARS || ch.isWhitespace() -> Unit
            else -> return false
        }
    }
    return hasVert && horizCount >= 2
}

private fun charDisplayWidth(ch: Char): Int {
    val code = ch.code
    return if (code < 0x80) 1 else 2
}

/** 提取一行中每个单元格的起止显示列宽坐标及清理后的文本 */
private data class RawBoxCell(
    val startPos: Int,
    val endPos: Int,
    val text: String,
)

private fun parseBoxDataLine(line: String, openSided: Boolean = false): List<RawBoxCell>? {
    val positions = mutableListOf<Int>()
    val indices = mutableListOf<Int>()
    var col = 0
    for (i in line.indices) {
        val ch = line[i]
        if (ch == '┃' || ch == '│' || ch == '║') {
            positions.add(col)
            indices.add(i)
        }
        col += charDisplayWidth(ch)
    }
    val totalWidth = col
    if (!openSided) {
        if (indices.size < 2) return null
        val cells = mutableListOf<RawBoxCell>()
        for (k in 0 until indices.size - 1) {
            val raw = line.substring(indices[k] + 1, indices[k + 1])
            cells.add(RawBoxCell(positions[k], positions[k + 1], cleanCellText(raw)))
        }
        return cells
    } else {
        if (indices.isEmpty()) return null
        val cells = mutableListOf<RawBoxCell>()
        // 左侧开放列（[0, indices[0])）
        cells.add(RawBoxCell(0, positions[0], cleanCellText(line.substring(0, indices[0]))))
        // 中间各列
        for (k in 0 until indices.size - 1) {
            val raw = line.substring(indices[k] + 1, indices[k + 1])
            cells.add(RawBoxCell(positions[k], positions[k + 1], cleanCellText(raw)))
        }
        // 右侧开放列（(indices.last(), line.length)）
        cells.add(RawBoxCell(positions.last(), totalWidth, cleanCellText(line.substring(indices.last() + 1))))
        return cells
    }
}

private fun cleanCellText(raw: String): String {
    // 去掉首尾普通空格与全角空格，把内部连续空白压成单空格
    val trimmed = raw.trim { it.isWhitespace() || it == '\u3000' }
    if (trimmed.isEmpty()) return ""
    return trimmed.replace(Regex("""[ \t\u3000]{2,}"""), " ")
}

private fun parseBoxTable(lines: List<String>): ParsedTable? {
    val firstIdx = lines.indexOfFirst { isBoxTableLine(it) }
    val lastIdx = lines.indexOfLast { isBoxTableLine(it) }
    if (firstIdx < 0 || lastIdx <= firstIdx) return null

    val tableLines = lines.subList(firstIdx, lastIdx + 1)
    val leading = lines.subList(0, firstIdx).joinToString("\n").trim()
    val trailing = lines.subList(lastIdx + 1, lines.size).joinToString("\n").trim()

    // 判断是否为「左右无外边框的开放式三线表」（无 ┏/┌/╔ 顶框角符，而以 ━━━┳━━━ 等横线开表）
    val openSided = tableLines.any { l ->
        val t = l.trim()
        t.isNotEmpty() && t.first() in BOX_HORIZ_CHARS && ('┳' in t || '╋' in t || '┻' in t || '┬' in t || '┼' in t || '┴' in t)
    } && tableLines.none { l ->
        val t = l.trim()
        t.startsWith('┏') || t.startsWith('┌') || t.startsWith('╔')
    }

    // 检查是否存在内部水平分隔线（┣━╋━┫ / ├─┼─┤），以决定多行数据行是合并为单行还是按行独立
    val hasInternalRules = tableLines.drop(1).dropLast(1).any {
        isFullHorizontalRule(it) || isPartialHorizontalRule(it)
    }

    // 按水平分隔线切成逻辑行组；每组包含 1..N 条数据行
    val rawGroups = mutableListOf<MutableList<List<RawBoxCell>>>()
    var currentGroup = mutableListOf<List<RawBoxCell>>()

    fun flushGroup() {
        if (currentGroup.isNotEmpty()) {
            rawGroups.add(currentGroup)
            currentGroup = mutableListOf()
        }
    }

    for (line in tableLines) {
        if (isFullHorizontalRule(line) || isPartialHorizontalRule(line)) {
            flushGroup()
            continue
        }
        val parsed = parseBoxDataLine(line, openSided) ?: continue
        val isAllBlank = parsed.all { it.text.isEmpty() }
        if (isAllBlank) {
            if (!hasInternalRules) {
                flushGroup()
            }
            continue
        }
        if (!hasInternalRules) {
            // 无内部横线时：若当前组已非空且本行第 0 列有内容，视作新行；否则视为上一行的续行
            if (currentGroup.isNotEmpty() && parsed.firstOrNull()?.text?.isNotEmpty() == true) {
                flushGroup()
            }
        }
        currentGroup.add(parsed)
    }
    flushGroup()

    if (rawGroups.isEmpty()) return null

    // 合并每个逻辑行组内的多行单元格（按列索引对齐）
    data class MergedRow(val cells: List<RawBoxCell>)

    val mergedRows = mutableListOf<MergedRow>()
    for (group in rawGroups) {
        // 以组内列数最多的那条线作为基准列结构
        val maxInGroup = group.maxOf { it.size }
        val baseLine = group.first { it.size == maxInGroup }
        val acc = Array(maxInGroup) { StringBuilder() }
        for (lineCells in group) {
            if (lineCells.size == maxInGroup) {
                for (c in 0 until maxInGroup) {
                    val t = lineCells[c].text
                    if (t.isNotEmpty()) {
                        if (acc[c].isNotEmpty()) acc[c].append('\n')
                        acc[c].append(t)
                    }
                }
            } else {
                // 组内某行因 OCR 漏框导致列数不同：按显示列中点吸附到最近列
                for (cell in lineCells) {
                    if (cell.text.isEmpty()) continue
                    val mid = (cell.startPos + cell.endPos) / 2
                    var bestCol = 0
                    var bestDist = Int.MAX_VALUE
                    for (c in 0 until maxInGroup) {
                        val bMid = (baseLine[c].startPos + baseLine[c].endPos) / 2
                        val dist = kotlin.math.abs(mid - bMid)
                        if (dist < bestDist) {
                            bestDist = dist
                            bestCol = c
                        }
                    }
                    if (acc[bestCol].isNotEmpty()) acc[bestCol].append('\n')
                    acc[bestCol].append(cell.text)
                }
            }
        }
        val mergedCells = (0 until maxInGroup).map { c ->
            RawBoxCell(baseLine[c].startPos, baseLine[c].endPos, acc[c].toString())
        }
        if (mergedCells.any { it.text.isNotEmpty() }) {
            mergedRows.add(MergedRow(mergedCells))
        }
    }

    if (mergedRows.isEmpty()) return null

    // 计算全表标准列数与列边界（取最常见且最大的列数所在行的垂直线坐标）
    val maxCols = mergedRows.maxOf { it.cells.size }
    // 防御 OCR 折行压扁的畸形单行（如 1×67 列）：列数上限 40，且超过 8 列的表至少须有 2 行
    if (maxCols > 40) return null
    if (mergedRows.size < 2 && maxCols > 8) return null
    if (maxCols < 2) {
        // 允许封闭式单列多层卡片框（如土壤剖面图 ┏━┓ / ┃耕层┃ / ┣━┫ / ┃心土层┃ / ┗━┛）
        val firstTrim = tableLines.first().trim()
        val lastTrim = tableLines.last().trim()
        val isEnclosedCard = !openSided &&
            mergedRows.size >= 2 &&
            (firstTrim.startsWith('┏') || firstTrim.startsWith('┌') || firstTrim.startsWith('╔')) &&
            (lastTrim.startsWith('┗') || lastTrim.startsWith('└') || lastTrim.startsWith('╚'))
        if (!isEnclosedCard) return null
    }
    val refRow = mergedRows.first { it.cells.size == maxCols }
    // 列边界共 maxCols + 1 个显示坐标
    val boundaries = IntArray(maxCols + 1)
    for (c in 0 until maxCols) {
        boundaries[c] = refRow.cells[c].startPos
    }
    boundaries[maxCols] = refRow.cells.last().endPos

    fun snapBoundary(pos: Int, minIdx: Int, maxIdx: Int): Int {
        var best = minIdx
        var bestDist = Int.MAX_VALUE
        for (i in minIdx..maxIdx) {
            val d = kotlin.math.abs(boundaries[i] - pos)
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        return best
    }

    // 决定表头行数：若前 1..2 行出现 colSpan > 1 的分组表头，则连同紧随其后的子表头一并标为 header
    val tableRows = mutableListOf<TableRow>()
    for ((rowIdx, mr) in mergedRows.withIndex()) {
        val cells = if (mr.cells.size == maxCols) {
            mr.cells.map { TableCell(it.text, colSpan = 1) }
        } else {
            // 将列数少于 maxCols 的行（常见于多级表头）按边界坐标吸附计算 colSpan
            val out = mutableListOf<TableCell>()
            var curCol = 0
            for ((idx, rc) in mr.cells.withIndex()) {
                val remaining = mr.cells.size - 1 - idx
                val maxEnd = maxCols - remaining
                val endCol = if (idx == mr.cells.lastIndex) {
                    maxCols
                } else {
                    snapBoundary(rc.endPos, curCol + 1, maxEnd)
                }
                val span = (endCol - curCol).coerceAtLeast(1)
                out.add(TableCell(rc.text, colSpan = span))
                curCol += span
            }
            // 防御性补齐
            if (curCol < maxCols) {
                out.add(TableCell("", colSpan = maxCols - curCol))
            }
            out
        }
        tableRows.add(TableRow(cells, isHeader = (rowIdx == 0)))
    }

    // 若第 0 行存在跨列分组表头且总行数 >= 3，将第 1 行也标为子表头
    val finalRows = if (tableRows.size >= 3 && tableRows[0].cells.any { it.colSpan > 1 }) {
        tableRows.mapIndexed { idx, r -> if (idx <= 1) r.copy(isHeader = true) else r }
    } else {
        tableRows
    }

    return ParsedTable(
        colCount = maxCols,
        rows = finalRows,
        leadingText = leading,
        trailingText = trailing,
    )
}

private fun parseMarkdownTable(lines: List<String>): ParsedTable? {
    val sepIdx = lines.indexOfFirst { MD_SEP_LINE.matches(it) }
    if (sepIdx <= 0) return null

    // 向上找表头行，向下找所有数据行
    var startIdx = sepIdx - 1
    if ('|' !in lines[startIdx]) return null
    while (startIdx > 0 && lines[startIdx - 1].trim().startsWith("|")) {
        startIdx--
    }
    var endIdx = sepIdx
    while (endIdx + 1 < lines.size && '|' in lines[endIdx + 1]) {
        endIdx++
    }
    if (endIdx <= sepIdx) return null

    val leading = lines.subList(0, startIdx).joinToString("\n").trim()
    val trailing = lines.subList(endIdx + 1, lines.size).joinToString("\n").trim()

    fun splitPipeRow(line: String): List<String> {
        var s = line.trim()
        if (s.startsWith("|")) s = s.substring(1)
        if (s.endsWith("|")) s = s.substring(0, s.length - 1)
        return s.split('|').map { cleanCellText(it) }
    }

    val rawRows = mutableListOf<Pair<List<String>, Boolean>>()
    for (i in startIdx..endIdx) {
        if (i == sepIdx) continue
        if (MD_SEP_LINE.matches(lines[i])) continue
        val cells = splitPipeRow(lines[i])
        if (cells.any { it.isNotEmpty() }) {
            rawRows.add(cells to (i < sepIdx))
        }
    }
    if (rawRows.isEmpty()) return null

    val colCount = rawRows.maxOf { it.first.size }
    if (colCount < 2) return null

    val rows = rawRows.map { (cells, isHeader) ->
        val padded = if (cells.size < colCount) {
            cells + List(colCount - cells.size) { "" }
        } else {
            cells
        }
        TableRow(
            cells = padded.map { TableCell(it, colSpan = 1) },
            isHeader = isHeader,
        )
    }

    return ParsedTable(
        colCount = colCount,
        rows = rows,
        leadingText = leading,
        trailingText = trailing,
    )
}

// ============================================================================
// 无框空白对齐表解析器（全角空格 / 多空格 / 制表符垂直列投影）
// ============================================================================

private val WS_REJECT_PATTERN = Regex("""(?:以姓氏笔[画划]为序|按姓氏笔[画划]|编纂委员会|编辑委员会)""")
private val WS_KV_COLON_LINE = Regex("""^\s*[\u4e00-\u9fff\s\u3000]{2,10}[：:]""")
private val WS_CAPTION_LINE = Regex(
    """^\s*(?:表\s*[\d一二三四五六七八九十]|[\d\-]+表|续表|附表|单位[：:]|（\d{4}.*）|\(\d{4}.*\)|.*(?:统计表|一览表|情况表|对比表|明细表|汇总表|分布表|年表|简表|里程表|增长速度|粒度成分)\s*$)""",
)
private val WS_FOOTNOTE_LINE = Regex("""^\s*(?:注[：:\d①②③]|说明[：:]|资料来源[：:]|备注[：:])""")
private val WS_HEADER_KW = Regex(
    """(?:姓名|籍贯|职务|任职时间|单位|地址|电话|邮编|备注|年\s*份|项\s*目|名\s*称|地\s*区|序号|时间|地点|类别|数量|金额|合计|总计|增长率|经济指标|产\s*地|线别|站\s*名|肥力指标|产品名称|产量|年\s*度|县名)""",
)
private val WS_PURE_NAME = Regex("""^[\u4e00-\u9fff]{2,4}(?:[（(]女[）)])?$""")
private val WS_SINGLE_CJK = Regex("""^[\u4e00-\u9fff]$""")
private val WS_DATA_NUMBER = Regex("""(?:^|[^\u4e00-\u9fff])\d+(?:[.,]\d+)?(?:\s*[—～~\-]\s*\d+(?:[.,]\d+)?)?(?:[%‰％万亿千百元米吨人户个家条次件]|\b|$)""")
private val WS_YEAR_HEADER = Regex("""^\d{4}年$""")

private fun wsCharWidth(ch: Char): Int = when {
    ch == '\t' -> 4
    ch.code < 0x80 -> 1
    else -> 2
}

private fun wsDisplayWidth(line: String): Int {
    var w = 0
    for (ch in line) w += wsCharWidth(ch)
    return w
}

private fun hasWsGap(line: String): Boolean {
    val t = line.trim { it.isWhitespace() || it == '\u3000' }
    return '\u3000' in t || '\t' in t || "  " in t
}

private fun hasStrongWsGap(line: String): Boolean {
    val t = line.trim { it.isWhitespace() || it == '\u3000' }
    return '\u3000' in t || '\t' in t || "   " in t
}

private data class WsToken(
    val startCol: Int,
    val endCol: Int,
    val text: String,
)

/**
 * 按宽空白间隙（>= 2 显示列宽，即全角空格、制表符或 >=2 连续半角空格）切分单行，
 * 保留每个词元在等宽网格中的显示列起止区间。
 */
private fun isCjkChar(ch: Char): Boolean = ch in '\u4E00'..'\u9FFF'

/**
 * 把「单字汉字 + 1..2 个半角空格 + 单字汉字」（如 "太  要"、"站  名"、"周  鸣"）
 * 视作中文二字两端对齐的内嵌留白而非列间空白通道，在投影直方图与分词时一并保持完整。
 */
private fun isInternalTwoCharCjkPad(line: String, idx: Int): Boolean {
    if (line[idx] != ' ') return false
    // 找到包含 idx 的连续半角空格区间 [s, e)
    var s = idx
    while (s > 0 && line[s - 1] == ' ') s--
    var e = idx + 1
    while (e < line.length && line[e] == ' ') e++
    val len = e - s
    if (len !in 1..2) return false
    if (s == 0 || e >= line.length) return false
    if (!isCjkChar(line[s - 1]) || !isCjkChar(line[e])) return false
    // 两侧须均为孤立单字（左侧前一位和右侧后一位均不是汉字，避免误伤 "地区  海拔" 这类多字列）
    val leftSingle = (s - 2 < 0) || !isCjkChar(line[s - 2])
    val rightSingle = (e + 1 >= line.length) || !isCjkChar(line[e + 1])
    return leftSingle && rightSingle
}

private fun tokenizeWsLine(line: String): List<WsToken> {
    val trimmedEnd = line.trimEnd { it == ' ' || it == '\t' || it == '\u3000' }
    if (trimmedEnd.isEmpty()) return emptyList()
    val tokens = mutableListOf<WsToken>()
    val buf = StringBuilder()
    var col = 0
    var tokStart = -1
    var tokEnd = -1
    var spaceWidth = 0
    val pendingSpaces = StringBuilder()

    for (i in trimmedEnd.indices) {
        val ch = trimmedEnd[i]
        val w = wsCharWidth(ch)
        val isWs = (ch == ' ' || ch == '\t' || ch == '\u3000') && !isInternalTwoCharCjkPad(trimmedEnd, i)
        if (isWs) {
            if (tokStart >= 0) {
                spaceWidth += w
                pendingSpaces.append(ch)
            }
        } else {
            if (tokStart >= 0 && spaceWidth >= 2) {
                tokens.add(WsToken(tokStart, tokEnd, cleanCellText(buf.toString())))
                buf.clear()
                pendingSpaces.clear()
                spaceWidth = 0
                tokStart = col
            } else if (tokStart >= 0 && spaceWidth > 0) {
                buf.append(pendingSpaces)
                pendingSpaces.clear()
                spaceWidth = 0
            } else if (tokStart < 0) {
                tokStart = col
            }
            buf.append(ch)
            tokEnd = col + w
        }
        col += w
    }
    if (tokStart >= 0 && buf.isNotEmpty()) {
        tokens.add(WsToken(tokStart, tokEnd, cleanCellText(buf.toString())))
    }
    return tokens
}

private fun assignTokensToSpans(tokens: List<WsToken>, spans: List<Pair<Int, Int>>): MutableList<String> {
    val out = MutableList(spans.size) { "" }
    for (tok in tokens) {
        var bestCol = -1
        var bestOverlap = -1
        for (c in spans.indices) {
            val (s, e) = spans[c]
            val overlap = minOf(tok.endCol, e) - maxOf(tok.startCol, s)
            if (overlap > bestOverlap) {
                bestOverlap = overlap
                bestCol = c
            }
        }
        if (bestCol < 0) {
            val mid = (tok.startCol + tok.endCol) / 2
            bestCol = spans.indices.minByOrNull { c ->
                val (s, e) = spans[c]
                kotlin.math.abs((s + e) / 2 - mid)
            } ?: 0
        }
        if (out[bestCol].isEmpty()) {
            out[bestCol] = tok.text
        } else {
            out[bestCol] = out[bestCol] + " " + tok.text
        }
    }
    return out
}

private fun parseWhitespaceTable(lines: List<String>): ParsedTable? {
    val nonBlank = lines.filter { it.isNotBlank() }
    if (nonBlank.size < 4) return null
    if (nonBlank.any { WS_REJECT_PATTERN.containsMatchIn(it) }) return null
    if (nonBlank.count { WS_KV_COLON_LINE.containsMatchIn(it) } >= 2) return null

    // 剥离表前表题/说明句与表后附注
    var startIdx = 0
    while (startIdx < nonBlank.size - 3) {
        val t = nonBlank[startIdx].trim { it.isWhitespace() || it == '\u3000' }
        if (WS_CAPTION_LINE.matches(t) || t.endsWith('。') || t.endsWith('：') || t.endsWith(':') || !hasWsGap(t)) {
            startIdx++
        } else {
            break
        }
    }
    var endIdx = nonBlank.lastIndex
    while (endIdx > startIdx + 2) {
        val t = nonBlank[endIdx].trim { it.isWhitespace() || it == '\u3000' }
        if (WS_FOOTNOTE_LINE.matches(t) || (!hasWsGap(t) && t.length > 25)) {
            endIdx--
        } else {
            break
        }
    }

    val core = nonBlank.subList(startIdx, endIdx + 1)
    if (core.size < 4) return null

    val strongGapCount = core.count { hasStrongWsGap(it) }
    if (strongGapCount < maxOf(3, (core.size * 0.6).toInt())) return null

    val maxW = core.maxOf { wsDisplayWidth(it.trimEnd { c -> c == ' ' || c == '\t' || c == '\u3000' }) }
    if (maxW < 16 || maxW > 260) return null

    // 计算等宽显示列投影直方图
    val occ = IntArray(maxW)
    for (ln in core) {
        val trimmed = ln.trimEnd { c -> c == ' ' || c == '\t' || c == '\u3000' }
        var col = 0
        for (i in trimmed.indices) {
            val ch = trimmed[i]
            val w = wsCharWidth(ch)
            val isWs = (ch == ' ' || ch == '\u3000' || ch == '\t') && !isInternalTwoCharCjkPad(trimmed, i)
            if (!isWs) {
                for (k in 0 until w) {
                    if (col + k < maxW) occ[col + k]++
                }
            }
            col += w
        }
    }

    val firstNonZero = occ.indexOfFirst { it > 0 }
    val lastNonZero = occ.indexOfLast { it > 0 }
    if (firstNonZero < 0 || lastNonZero <= firstNonZero) return null

    val thresh = (core.size * 0.12).toInt()
    val gutters = mutableListOf<Pair<Int, Int>>()
    var inGutter = false
    var gStart = 0
    for (i in firstNonZero..lastNonZero) {
        if (occ[i] <= thresh) {
            if (!inGutter) {
                inGutter = true
                gStart = i
            }
        } else if (inGutter) {
            if (i - gStart >= 2) gutters.add(gStart to i)
            inGutter = false
        }
    }
    if (gutters.isEmpty()) return null

    val bounds = mutableListOf(0)
    for ((gs, ge) in gutters) bounds.add((gs + ge) / 2)
    bounds.add(maxW + 1)

    val spans = MutableList(bounds.size - 1) { i -> bounds[i] to bounds[i + 1] }
    if (spans.size !in 2..16) return null

    val lineTokens = core.map { tokenizeWsLine(it) }
    var grid = lineTokens.map { assignTokensToSpans(it, spans) }.toMutableList()

    // 合并被误切开的 2 字中文词/姓名（如 "周  鸣" / "太  要"）
    var merged = true
    while (merged && spans.size > 2) {
        merged = false
        for (c in 0 until spans.size - 1) {
            var bothSingle = 0
            var nonEmpty = 0
            for (r in grid) {
                if (r[c].isNotEmpty() || r[c + 1].isNotEmpty()) nonEmpty++
                if (WS_SINGLE_CJK.matches(r[c]) && WS_SINGLE_CJK.matches(r[c + 1])) bothSingle++
            }
            if (nonEmpty > 0 && bothSingle.toDouble() / nonEmpty >= 0.4) {
                spans[c] = spans[c].first to spans[c + 1].second
                spans.removeAt(c + 1)
                grid = lineTokens.map { assignTokensToSpans(it, spans) }.toMutableList()
                merged = true
                break
            }
        }
    }

    // 删除全表皆空的幽灵列
    val nonEmptyCols = spans.indices.filter { c -> grid.any { it[c].isNotEmpty() } }
    if (nonEmptyCols.size < 2) return null
    if (nonEmptyCols.size < spans.size) {
        grid = grid.map { r -> nonEmptyCols.map { r[it] }.toMutableList() }.toMutableList()
    }
    val colCount = nonEmptyCols.size

    // 检查多列填充一致性
    val multiFilled = grid.count { row -> row.count { it.isNotEmpty() } >= 2 }
    if (multiFilled.toDouble() / grid.size < 0.65) return null

    // 严格表格特征门控（防止误伤普通文本或人名矩阵）
    val bodyCandidates = grid.drop(1)
    val digitRows = bodyCandidates.count { row -> row.any { it.any(Char::isDigit) } }
    val digitRatio = digitRows.toDouble() / bodyCandidates.size.coerceAtLeast(1)
    val headerHasKw = grid[0].any { WS_HEADER_KW.containsMatchIn(it) } ||
        (grid.size > 1 && grid[1].any { WS_HEADER_KW.containsMatchIn(it) })
    val hasCaption = startIdx > 0 && (0 until startIdx).any { WS_CAPTION_LINE.matches(nonBlank[it].trim()) }

    if (colCount == 2) {
        val ok = (digitRatio >= 0.7 && bodyCandidates.size >= 4) || (hasCaption && digitRatio >= 0.5)
        if (!ok) return null
    } else {
        if (!(digitRatio >= 0.5 || headerHasKw || hasCaption)) return null
    }

    // 排除纯人名矩阵（如劳模名录、编委名单）
    val allBodyCells = bodyCandidates.flatten()
        .map { it.replace(" ", "").replace("\u3000", "") }
        .filter { it.isNotEmpty() }
    if (allBodyCells.isNotEmpty() && digitRatio < 0.25 && !headerHasKw) {
        val nameRatio = allBodyCells.count { WS_PURE_NAME.matches(it) }.toDouble() / allBodyCells.size
        if (nameRatio >= 0.55) return null
    }

    // 判定表头行数（0、1 或 2 行）
    fun looksLikeHeaderRow(row: List<String>): Boolean {
        val nonEmpty = row.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) return false
        if (nonEmpty.any { WS_HEADER_KW.containsMatchIn(it) }) return true
        // 若所有含数字单元格均是 "1980年" 类年份列头，也视为表头
        val withDigit = nonEmpty.filter { it.any(Char::isDigit) }
        if (withDigit.isEmpty()) return true
        return withDigit.all { WS_YEAR_HEADER.matches(it) }
    }

    fun looksLikeUnitSubHeader(row: List<String>): Boolean {
        val nonEmpty = row.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) return false
        val hasParenOrUnit = nonEmpty.all {
            it.startsWith('(') || it.startsWith('（') || it == "%" || it == "％" || !it.any(Char::isDigit)
        }
        return hasParenOrUnit && nonEmpty.none { WS_DATA_NUMBER.containsMatchIn(it) }
    }

    var headerRows = 0
    if (looksLikeHeaderRow(grid[0])) {
        headerRows = 1
        if (grid.size > 2 && looksLikeUnitSubHeader(grid[1])) {
            headerRows = 2
        }
    }

    // 合并续行（如备注列折行 "老站1931" / "新站1960"）：仅当首列为空且整行仅 1 列非空时并入上一行
    val foldedRows = mutableListOf<Pair<MutableList<String>, Boolean>>()
    for (idx in grid.indices) {
        val row = grid[idx]
        val isHdr = idx < headerRows
        if (!isHdr && foldedRows.isNotEmpty() && !foldedRows.last().second && row[0].isEmpty()) {
            val filledCols = row.indices.filter { row[it].isNotEmpty() }
            if (filledCols.size == 1 && foldedRows.last().first[filledCols[0]].isNotEmpty()) {
                val c = filledCols[0]
                foldedRows.last().first[c] = foldedRows.last().first[c] + "\n" + row[c]
                continue
            }
        }
        foldedRows.add(row.toMutableList() to isHdr)
    }

    if (foldedRows.size < 3) return null

    val leading = nonBlank.subList(0, startIdx).joinToString("\n").trim()
    val trailing = nonBlank.subList(endIdx + 1, nonBlank.size).joinToString("\n").trim()

    return ParsedTable(
        colCount = colCount,
        rows = foldedRows.map { (cells, isHdr) ->
            TableRow(cells = cells.map { TableCell(it, colSpan = 1) }, isHeader = isHdr)
        },
        leadingText = leading,
        trailingText = trailing,
    )
}
