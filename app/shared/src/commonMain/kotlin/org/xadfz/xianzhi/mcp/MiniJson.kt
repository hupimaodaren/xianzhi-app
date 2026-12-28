package org.xadfz.xianzhi.mcp

/**
 * 轻量零依赖 JSON 解析与序列化（专用于内置 MCP JSON-RPC 2.0 协议，
 * 避免引入 kotlin-serialization 插件与额外传递依赖）。
 */
sealed interface JsonVal {
    data object Null : JsonVal
    data class Bool(val value: Boolean) : JsonVal
    data class Num(val raw: String) : JsonVal {
        val asInt: Int? get() = raw.toDoubleOrNull()?.toInt()
        val asLong: Long? get() = raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong()
    }
    data class Str(val value: String) : JsonVal
    data class Arr(val items: List<JsonVal>) : JsonVal
    data class Obj(val entries: Map<String, JsonVal>) : JsonVal {
        fun str(key: String): String? = (entries[key] as? Str)?.value
        fun int(key: String): Int? = (entries[key] as? Num)?.asInt
        fun long(key: String): Long? = (entries[key] as? Num)?.asLong
        fun bool(key: String): Boolean? = (entries[key] as? Bool)?.value
        fun obj(key: String): Obj? = entries[key] as? Obj
        fun arr(key: String): Arr? = entries[key] as? Arr
    }
}

object MiniJson {

    fun parse(input: String): JsonVal = Parser(input).parseValue()

    fun stringify(v: JsonVal): String = buildString { appendJson(v) }

    fun obj(vararg pairs: Pair<String, Any?>): JsonVal.Obj {
        val map = LinkedHashMap<String, JsonVal>(pairs.size)
        for ((k, v) in pairs) map[k] = wrap(v)
        return JsonVal.Obj(map)
    }

    fun arr(vararg items: Any?): JsonVal.Arr = JsonVal.Arr(items.map { wrap(it) })

    fun arrOf(items: List<JsonVal>): JsonVal.Arr = JsonVal.Arr(items)

    private fun wrap(v: Any?): JsonVal = when (v) {
        null -> JsonVal.Null
        is JsonVal -> v
        is Boolean -> JsonVal.Bool(v)
        is Number -> JsonVal.Num(v.toString())
        is String -> JsonVal.Str(v)
        is List<*> -> JsonVal.Arr(v.map { wrap(it) })
        is Map<*, *> -> JsonVal.Obj(
            LinkedHashMap<String, JsonVal>(v.size).also { m ->
                v.forEach { (k, value) -> if (k is String) m[k] = wrap(value) }
            },
        )
        else -> JsonVal.Str(v.toString())
    }

    private fun StringBuilder.appendJson(v: JsonVal) {
        when (v) {
            JsonVal.Null -> append("null")
            is JsonVal.Bool -> append(if (v.value) "true" else "false")
            is JsonVal.Num -> append(v.raw)
            is JsonVal.Str -> appendQuoted(v.value)
            is JsonVal.Arr -> {
                append('[')
                v.items.forEachIndexed { i, item ->
                    if (i > 0) append(',')
                    appendJson(item)
                }
                append(']')
            }
            is JsonVal.Obj -> {
                append('{')
                var first = true
                for ((k, value) in v.entries) {
                    if (!first) append(',')
                    first = false
                    appendQuoted(k)
                    append(':')
                    appendJson(value)
                }
                append('}')
            }
        }
    }

    private fun StringBuilder.appendQuoted(s: String) {
        append('"')
        for (ch in s) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u")
                    append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun parseValue(): JsonVal {
            skipWs()
            if (pos >= s.length) error("Unexpected end of JSON")
            val v = when (s[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonVal.Str(parseString())
                't' -> { expect("true"); JsonVal.Bool(true) }
                'f' -> { expect("false"); JsonVal.Bool(false) }
                'n' -> { expect("null"); JsonVal.Null }
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected char '${s[pos]}' at $pos")
            }
            return v
        }

        private fun parseObject(): JsonVal.Obj {
            pos++ // '{'
            skipWs()
            val map = LinkedHashMap<String, JsonVal>()
            if (pos < s.length && s[pos] == '}') { pos++; return JsonVal.Obj(map) }
            while (true) {
                skipWs()
                if (pos >= s.length || s[pos] != '"') error("Expected string key at $pos")
                val key = parseString()
                skipWs()
                if (pos >= s.length || s[pos] != ':') error("Expected ':' at $pos")
                pos++
                val value = parseValue()
                map[key] = value
                skipWs()
                if (pos >= s.length) error("Unterminated object")
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return JsonVal.Obj(map) }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): JsonVal.Arr {
            pos++ // '['
            skipWs()
            val items = ArrayList<JsonVal>()
            if (pos < s.length && s[pos] == ']') { pos++; return JsonVal.Arr(items) }
            while (true) {
                items.add(parseValue())
                skipWs()
                if (pos >= s.length) error("Unterminated array")
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return JsonVal.Arr(items) }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < s.length) {
                val ch = s[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= s.length) error("Unterminated escape")
                        when (val esc = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) error("Invalid unicode escape")
                                val hex = s.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> error("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun parseNumber(): JsonVal.Num {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && s[pos] in '0'..'9') pos++
            if (pos < s.length && s[pos] == '.') {
                pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            return JsonVal.Num(s.substring(start, pos))
        }

        private fun expect(token: String) {
            if (!s.startsWith(token, pos)) error("Expected '$token' at $pos")
            pos += token.length
        }

        private fun skipWs() {
            while (pos < s.length && s[pos] <= ' ') pos++
        }
    }
}
