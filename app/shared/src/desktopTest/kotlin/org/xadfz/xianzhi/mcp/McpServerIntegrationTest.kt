package org.xadfz.xianzhi.mcp

import org.xadfz.xianzhi.db.Queries
import org.xadfz.xianzhi.db.openReadOnlyDatabase
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class McpServerIntegrationTest {
    private fun findDb(): File? {
        val candidates = listOf(
            File("../data/xianzhi.db"),
            File("../../data/xianzhi.db"),
            File("data/xianzhi.db"),
        )
        return candidates.firstOrNull { it.isFile && it.length() > 1024 }
    }

    @Test
    fun httpEndpointsAndToolsWorkEndToEnd() {
        val dbFile = findDb() ?: return
        val db = openReadOnlyDatabase(dbFile.absolutePath)
        val server = McpServer(Queries(db), isImageEdition = false)
        val port = 18765
        try {
            server.start(port)
            assertTrue(server.state.value.running, "MCP server failed to start: ${server.state.value.error}")
            val client = HttpClient.newHttpClient()

            // 1. GET /health
            val health = client.send(
                HttpRequest.newBuilder(URI("http://127.0.0.1:$port/health")).GET().build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            assertEquals(200, health.statusCode())
            val healthJson = MiniJson.parse(health.body()) as JsonVal.Obj
            assertEquals(true, healthJson.bool("ok"))
            assertEquals("xianzhi", healthJson.str("name"))

            fun postMcp(payload: String): HttpResponse<String> = client.send(
                HttpRequest.newBuilder(URI("http://127.0.0.1:$port/mcp"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )

            // 2. initialize
            val initResp = postMcp("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{}}""")
            assertEquals(200, initResp.statusCode())
            val initJson = MiniJson.parse(initResp.body()) as JsonVal.Obj
            assertEquals("2025-03-26", initJson.obj("result")?.str("protocolVersion"))

            // 3. notifications/initialized -> 202
            val notifResp = postMcp("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
            assertEquals(202, notifResp.statusCode())

            // 4. tools/list
            val listResp = postMcp("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}""")
            assertEquals(200, listResp.statusCode())
            val listJson = MiniJson.parse(listResp.body()) as JsonVal.Obj
            val tools = listJson.obj("result")?.arr("tools")?.items.orEmpty()
            assertEquals(6, tools.size)

            // 5. corpus_stats
            val statsResp = postMcp("""{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"corpus_stats","arguments":{}}}""")
            assertEquals(200, statsResp.statusCode())
            val statsText = ((MiniJson.parse(statsResp.body()) as JsonVal.Obj)
                .obj("result")?.arr("content")?.items?.firstOrNull() as? JsonVal.Obj)?.str("text")
            assertNotNull(statsText)
            val statsJson = MiniJson.parse(statsText) as JsonVal.Obj
            assertEquals(371, statsJson.int("books"))

            // 6. search_articles -> get_article
            val searchResp = postMcp(
                """{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"search_articles","arguments":{"keyword":"关中书院","limit":3}}}""",
            )
            assertEquals(200, searchResp.statusCode())
            val searchText = ((MiniJson.parse(searchResp.body()) as JsonVal.Obj)
                .obj("result")?.arr("content")?.items?.firstOrNull() as? JsonVal.Obj)?.str("text")
            assertNotNull(searchText)
            val searchJson = MiniJson.parse(searchText) as JsonVal.Obj
            assertTrue((searchJson.int("total") ?: 0) > 0)
            val firstId = (searchJson.arr("hits")?.items?.firstOrNull() as? JsonVal.Obj)?.long("id")
            assertNotNull(firstId)

            val artResp = postMcp(
                """{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"get_article","arguments":{"article_id":$firstId,"max_chars":500}}}""",
            )
            assertEquals(200, artResp.statusCode())
            val artText = ((MiniJson.parse(artResp.body()) as JsonVal.Obj)
                .obj("result")?.arr("content")?.items?.firstOrNull() as? JsonVal.Obj)?.str("text")
            assertNotNull(artText)
            val artJson = MiniJson.parse(artText) as JsonVal.Obj
            assertTrue((artJson.str("body")?.length ?: 0) > 0)

            assertTrue(server.state.value.requestCount >= 5L)
        } finally {
            server.close()
            db.close()
        }
    }
}
