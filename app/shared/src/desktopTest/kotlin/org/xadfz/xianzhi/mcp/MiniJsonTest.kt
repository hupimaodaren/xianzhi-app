package org.xadfz.xianzhi.mcp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MiniJsonTest {
    @Test
    fun roundTripObjectAndArray() {
        val src = MiniJson.obj(
            "jsonrpc" to "2.0",
            "id" to 42,
            "ok" to true,
            "empty" to null,
            "text" to "关中书院\n\"大雁塔\"\\西安",
            "items" to MiniJson.arr(1, "二", false),
        )
        val encoded = MiniJson.stringify(src)
        val decoded = MiniJson.parse(encoded) as JsonVal.Obj
        assertEquals("2.0", decoded.str("jsonrpc"))
        assertEquals(42, decoded.int("id"))
        assertEquals(42L, decoded.long("id"))
        assertEquals(true, decoded.bool("ok"))
        assertEquals(JsonVal.Null, decoded.entries["empty"])
        assertEquals("关中书院\n\"大雁塔\"\\西安", decoded.str("text"))
        assertEquals(3, decoded.arr("items")?.items?.size)
    }

    @Test
    fun parsesUnicodeEscape() {
        val decoded = MiniJson.parse("""{"city":"\u897f\u5b89"}""") as JsonVal.Obj
        assertEquals("西安", decoded.str("city"))
    }

    @Test
    fun configSnippetContainsLoopbackEndpoint() {
        val snippet = McpDefaults.configSnippet(8765)
        assertTrue("http://127.0.0.1:8765/mcp" in snippet)
        val parsed = MiniJson.parse(snippet) as JsonVal.Obj
        val url = parsed.obj("mcpServers")?.obj("xianzhi")?.str("url")
        assertEquals("http://127.0.0.1:8765/mcp", url)
    }
}
