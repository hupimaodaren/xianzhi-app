package org.xadfz.xianzhi.render

/**
 * 志书正文中的表格解析器。
 *
 * 支持两类在方志库中高频出现的纯文本表格（合计 4.7 万+ 表格段落）：
 * 1. Unicode 制表符框线表：重线（┏━┳┓┃┣╋┫┗┻┛）、细线（┌─┬┐│├─┼┤└┴┘）、双线（╔═╦╗║╠╬╣╚╩╝），
 *    支持同一逻辑行内的多行单元格合并、多级合并表头（colSpan）以及表前表题/表后附注剥离。
 * 2. Markdown 竖线表（`| col1 | col2 |` + `| --- | --- |`）。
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
    if (maxCols < 2) return null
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
