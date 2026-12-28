package org.xadfz.xianzhi.mcp

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.xadfz.xianzhi.AppInfo
import org.xadfz.xianzhi.db.Queries
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * 桌面端嵌入式 MCP Streamable HTTP 服务。
 *
 * - 使用 JDK 内置 `com.sun.net.httpserver.HttpServer`（零额外依赖）
 * - 严格绑定回环地址 `127.0.0.1`，仅提供只读地方志查询
 * - `POST /mcp`：MCP JSON-RPC 2.0（initialize / ping / tools/list / tools/call）
 * - `GET /health`：轻量健康检查与馆藏统计
 */
actual class McpServer actual constructor(
    private val queries: Queries,
    private val isImageEdition: Boolean,
) {
    private val protocol = McpProtocol(queries, isImageEdition)
    private val requests = AtomicLong(0L)
    private val lock = Any()

    @Volatile
    private var server: HttpServer? = null

    @Volatile
    private var executor: ExecutorService? = null

    private val _state = MutableStateFlow(
        McpServerState(
            supported = true,
            running = false,
            port = McpDefaults.DEFAULT_PORT,
        ),
    )
    actual val state: StateFlow<McpServerState> = _state

    actual fun start(port: Int) {
        val safePort = port.coerceIn(McpDefaults.MIN_PORT, McpDefaults.MAX_PORT)
        synchronized(lock) {
            stopLocked()
            try {
                val addr = InetSocketAddress(InetAddress.getByName("127.0.0.1"), safePort)
                val http = HttpServer.create(addr, 16)
                val pool = Executors.newFixedThreadPool(4) { r ->
                    Thread(r, "xianzhi-mcp").apply { isDaemon = true }
                }
                http.executor = pool
                http.createContext("/mcp") { ex -> handleMcp(ex) }
                http.createContext("/health") { ex -> handleHealth(ex) }
                http.start()
                server = http
                executor = pool
                _state.value = McpServerState(
                    supported = true,
                    running = true,
                    port = safePort,
                    requestCount = requests.get(),
                    error = null,
                )
            } catch (e: Throwable) {
                server = null
                executor = null
                _state.value = McpServerState(
                    supported = true,
                    running = false,
                    port = safePort,
                    requestCount = requests.get(),
                    error = "端口 $safePort 启动失败：${e.message ?: e::class.simpleName}",
                )
            }
        }
    }

    actual fun stop() {
        synchronized(lock) {
            stopLocked()
            _state.update {
                it.copy(running = false, error = null)
            }
        }
    }

    actual fun close() {
        synchronized(lock) {
            stopLocked()
        }
    }

    private fun stopLocked() {
        runCatching { server?.stop(0) }
        runCatching { executor?.shutdownNow() }
        server = null
        executor = null
    }

    private fun handleMcp(ex: HttpExchange) {
        addCors(ex)
        when (ex.requestMethod.uppercase()) {
            "OPTIONS" -> {
                ex.sendResponseHeaders(204, -1)
                ex.close()
            }
            "POST" -> {
                val body = ex.requestBody.use { it.readBytes().decodeToString() }
                val response = protocol.handle(body)
                val count = requests.incrementAndGet()
                _state.update { it.copy(requestCount = count) }
                if (response == null) {
                    ex.sendResponseHeaders(202, -1)
                    ex.close()
                } else {
                    sendJson(ex, 200, response)
                }
            }
            else -> sendJson(
                ex,
                405,
                MiniJson.stringify(MiniJson.obj("error" to "Method Not Allowed. Use POST /mcp.")),
            )
        }
    }

    private fun handleHealth(ex: HttpExchange) {
        addCors(ex)
        if (ex.requestMethod.equals("OPTIONS", ignoreCase = true)) {
            ex.sendResponseHeaders(204, -1)
            ex.close()
            return
        }
        val payload = MiniJson.obj(
            "ok" to true,
            "name" to "xianzhi",
            "version" to AppInfo.APP_VERSION,
            "edition" to if (isImageEdition) "image" else "text",
            "requests" to requests.get(),
            "tools" to McpProtocol.TOOL_NAMES,
        )
        sendJson(ex, 200, MiniJson.stringify(payload))
    }

    private fun addCors(ex: HttpExchange) {
        ex.responseHeaders.set("Access-Control-Allow-Origin", "*")
        ex.responseHeaders.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        ex.responseHeaders.set("Access-Control-Allow-Headers", "Content-Type, Accept, Mcp-Session-Id")
    }

    private fun sendJson(ex: HttpExchange, status: Int, body: String) {
        val bytes = body.encodeToByteArray()
        ex.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
        ex.sendResponseHeaders(status, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }
}
