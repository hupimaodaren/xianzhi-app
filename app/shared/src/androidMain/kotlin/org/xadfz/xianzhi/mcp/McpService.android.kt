package org.xadfz.xianzhi.mcp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.xadfz.xianzhi.db.Queries

/** Android 端占位实现（内置 MCP HTTP 服务仅桌面端开放） */
actual class McpServer actual constructor(
    queries: Queries,
    isImageEdition: Boolean,
) {
    private val _state = MutableStateFlow(
        McpServerState(
            supported = false,
            running = false,
            port = McpDefaults.DEFAULT_PORT,
        ),
    )
    actual val state: StateFlow<McpServerState> = _state

    actual fun start(port: Int) = Unit

    actual fun stop() = Unit

    actual fun close() = Unit
}
