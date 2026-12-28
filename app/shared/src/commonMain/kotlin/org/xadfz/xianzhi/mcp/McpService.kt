package org.xadfz.xianzhi.mcp

import kotlinx.coroutines.flow.StateFlow
import org.xadfz.xianzhi.db.Queries

/** 内置 MCP 服务实时状态 */
data class McpServerState(
    val supported: Boolean,
    val running: Boolean,
    val port: Int,
    val requestCount: Long = 0L,
    val error: String? = null,
) {
    val endpoint: String get() = "http://127.0.0.1:$port/mcp"
}

object McpDefaults {
    const val DEFAULT_PORT = 8765
    const val MIN_PORT = 1024
    const val MAX_PORT = 65535

    fun configSnippet(port: Int): String = """
        {
          "mcpServers": {
            "xianzhi": {
              "url": "http://127.0.0.1:$port/mcp"
            }
          }
        }
    """.trimIndent()
}

/**
 * 嵌入式 MCP HTTP 服务（桌面端基于 JDK 内置 HttpServer，Android 为空实现）。
 * 仅绑定 127.0.0.1，只读查询本地数据库。
 */
expect class McpServer(queries: Queries, isImageEdition: Boolean) {
    val state: StateFlow<McpServerState>
    fun start(port: Int)
    fun stop()
    fun close()
}
