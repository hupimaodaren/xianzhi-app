package org.xadfz.xianzhi.mcp

import org.xadfz.xianzhi.AppInfo
import org.xadfz.xianzhi.db.DbSchema
import org.xadfz.xianzhi.db.Queries
import org.xadfz.xianzhi.render.plainText

/**
 * 西安志内置 MCP JSON-RPC 2.0 协议处理器（平台无关、只读查询）。
 *
 * 暴露 6 个工具供外部 Agent 调用：
 * - corpus_stats
 * - list_categories
 * - list_books
 * - get_book_toc
 * - search_articles
 * - get_article
 */
class McpProtocol(
    private val queries: Queries,
    private val isImageEdition: Boolean,
) {
    /**
     * 处理一条 JSON-RPC 请求文本。
     * @return 响应 JSON 文本；若输入为 notification（无需回复），返回 null。
     */
    fun handle(body: String): String? {
        val req = try {
            MiniJson.parse(body) as? JsonVal.Obj
                ?: return errorResp(JsonVal.Null, -32600, "Invalid Request: expected JSON object")
        } catch (e: Throwable) {
            return errorResp(JsonVal.Null, -32700, "Parse error: ${e.message}")
        }

        val method = req.str("method")
            ?: return errorResp(req.entries["id"] ?: JsonVal.Null, -32600, "Missing method")

        val hasId = req.entries.containsKey("id")
        val id = req.entries["id"] ?: JsonVal.Null

        // Notification（如 notifications/initialized）不需要返回响应体
        if (!hasId || method.startsWith("notifications/")) {
            return null
        }

        val params = req.obj("params") ?: JsonVal.Obj(emptyMap())
        return try {
            when (method) {
                "initialize" -> okResp(
                    id,
                    MiniJson.obj(
                        "protocolVersion" to "2025-03-26",
                        "capabilities" to MiniJson.obj("tools" to MiniJson.obj()),
                        "serverInfo" to MiniJson.obj(
                            "name" to "xianzhi",
                            "version" to AppInfo.APP_VERSION,
                        ),
                    ),
                )
                "ping" -> okResp(id, MiniJson.obj())
                "tools/list" -> okResp(id, MiniJson.obj("tools" to toolDefinitions()))
                "tools/call" -> handleToolCall(id, params)
                else -> errorResp(id, -32601, "Method not found: $method")
            }
        } catch (e: Throwable) {
            errorResp(id, -32603, "Internal error: ${e.message ?: e.toString()}")
        }
    }

    private fun handleToolCall(id: JsonVal, params: JsonVal.Obj): String {
        val name = params.str("name") ?: return errorResp(id, -32602, "Missing tool name")
        val args = params.obj("arguments") ?: JsonVal.Obj(emptyMap())

        val result = try {
            val payload = when (name) {
                "corpus_stats" -> callCorpusStats()
                "list_categories" -> callListCategories()
                "list_books" -> callListBooks(args)
                "get_book_toc" -> callGetBookToc(args)
                "search_articles" -> callSearchArticles(args)
                "get_article" -> callGetArticle(args)
                else -> return errorResp(id, -32602, "Unknown tool: $name")
            }
            MiniJson.obj(
                "content" to MiniJson.arr(
                    MiniJson.obj("type" to "text", "text" to MiniJson.stringify(payload)),
                ),
                "isError" to false,
            )
        } catch (e: IllegalArgumentException) {
            MiniJson.obj(
                "content" to MiniJson.arr(
                    MiniJson.obj("type" to "text", "text" to (e.message ?: "Invalid arguments")),
                ),
                "isError" to true,
            )
        }
        return okResp(id, result)
    }

    private fun callCorpusStats(): JsonVal.Obj {
        val cats = queries.categories()
        return MiniJson.obj(
            "app" to AppInfo.APP_NAME,
            "version" to AppInfo.APP_VERSION,
            "edition" to if (isImageEdition) "image" else "text",
            "categories" to cats.size,
            "books" to cats.sumOf { it.books.size },
            "articles" to cats.sumOf { it.articleCount },
        )
    }

    private fun callListCategories(): JsonVal.Obj {
        val cats = queries.categories()
        val byName = cats.associateBy { it.name }
        val knownSet = DbSchema.CATEGORY_ORDER.toHashSet()
        val regionByCat = buildMap {
            DbSchema.CATEGORY_GROUPS.forEach { (region, names) ->
                names.forEach { put(it, region) }
            }
        }
        val items = cats.map { cat ->
            MiniJson.obj(
                "name" to cat.name,
                "region" to (regionByCat[cat.name] ?: if (cat.name !in knownSet) "其他" else ""),
                "books" to cat.books.size,
                "articles" to cat.articleCount,
            )
        }
        return MiniJson.obj(
            "total" to byName.size,
            "categories" to MiniJson.arrOf(items),
        )
    }

    private fun callListBooks(args: JsonVal.Obj): JsonVal.Obj {
        val category = args.str("category")?.trim().orEmpty()
        val keyword = args.str("keyword")?.trim().orEmpty()
        val raw = if (category.isNotEmpty()) {
            queries.booksOfCategory(category)
        } else {
            queries.categories().flatMap { it.books }
        }
        val filtered = if (keyword.isEmpty()) raw else raw.filter { keyword in it.title || keyword in it.cat }
        return MiniJson.obj(
            "total" to filtered.size,
            "books" to MiniJson.arrOf(
                filtered.map { b ->
                    MiniJson.obj(
                        "id" to b.id,
                        "title" to b.title,
                        "category" to b.cat,
                        "articles" to b.n,
                    )
                },
            ),
        )
    }

    private fun callGetBookToc(args: JsonVal.Obj): JsonVal.Obj {
        val bookId = args.str("book_id")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw IllegalArgumentException("缺少参数 book_id")
        val offset = (args.int("offset") ?: 0).coerceAtLeast(0)
        val limit = (args.int("limit") ?: 200).coerceIn(1, 500)
        val all = queries.articlesOfBook(bookId)
        val from = offset.coerceAtMost(all.size)
        val to = (offset + limit).coerceAtMost(all.size)
        return MiniJson.obj(
            "book_id" to bookId,
            "total" to all.size,
            "offset" to from,
            "limit" to limit,
            "articles" to MiniJson.arrOf(
                all.subList(from, to).map { a ->
                    MiniJson.obj(
                        "id" to a.id,
                        "title" to a.title,
                        "vol" to a.vol,
                        "date" to a.date,
                        "path" to a.path,
                    )
                },
            ),
        )
    }

    private fun callSearchArticles(args: JsonVal.Obj): JsonVal.Obj {
        val keyword = args.str("keyword")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw IllegalArgumentException("缺少参数 keyword")
        val offset = (args.int("offset") ?: 0).coerceAtLeast(0)
        val limit = (args.int("limit") ?: 20).coerceIn(1, 100)
        val total = queries.countHits(keyword)
        val hits = queries.searchPage(keyword, offset, limit)
        return MiniJson.obj(
            "keyword" to keyword,
            "total" to total,
            "offset" to offset,
            "limit" to limit,
            "hits" to MiniJson.arrOf(
                hits.map { h ->
                    MiniJson.obj(
                        "id" to h.id,
                        "title" to h.title,
                        "book_id" to h.book,
                        "book_title" to h.bookTitle,
                        "category" to h.cat,
                        "snippet" to (h.snippet?.lines?.joinToString("\n").orEmpty()),
                    )
                },
            ),
        )
    }

    private fun callGetArticle(args: JsonVal.Obj): JsonVal.Obj {
        val articleId = args.long("article_id")
            ?: throw IllegalArgumentException("缺少参数 article_id")
        val maxChars = (args.int("max_chars") ?: 12000).coerceIn(200, 100000)
        val keepMarkers = args.bool("keep_image_markers") ?: false
        val detail = queries.articleDetail(articleId)
            ?: throw IllegalArgumentException("未找到篇目：$articleId")
        val prev = queries.neighbor(detail.bookId, articleId, next = false)
        val next = queries.neighbor(detail.bookId, articleId, next = true)
        val fullBody = if (keepMarkers) detail.body else plainText(detail.body)
        val truncated = fullBody.length > maxChars
        val body = if (truncated) fullBody.substring(0, maxChars) else fullBody
        return MiniJson.obj(
            "id" to detail.id,
            "book_id" to detail.bookId,
            "book_title" to detail.bookTitle,
            "title" to detail.title,
            "vol" to detail.vol,
            "date" to detail.date,
            "body" to body,
            "total_chars" to fullBody.length,
            "truncated" to truncated,
            "prev" to prev?.let { MiniJson.obj("id" to it.id, "title" to it.title) },
            "next" to next?.let { MiniJson.obj("id" to it.id, "title" to it.title) },
        )
    }

    private fun toolDefinitions(): JsonVal.Arr = MiniJson.arr(
        toolDef(
            name = "corpus_stats",
            description = "获取西安志本地库统计信息（类目数、书目数、篇目数、版本与文字/带图版）。",
            properties = MiniJson.obj(),
            required = emptyList(),
        ),
        toolDef(
            name = "list_categories",
            description = "列出三大板块（西安市 / 陕西省 / 其他市县）及全部 24 个书目类目与各自书数、篇数。",
            properties = MiniJson.obj(),
            required = emptyList(),
        ),
        toolDef(
            name = "list_books",
            description = "列出书目列表，可按类目名 category 或标题关键词 keyword 过滤。",
            properties = MiniJson.obj(
                "category" to MiniJson.obj("type" to "string", "description" to "类目名，例如「西安市 · 市志」"),
                "keyword" to MiniJson.obj("type" to "string", "description" to "书名过滤关键词"),
            ),
            required = emptyList(),
        ),
        toolDef(
            name = "get_book_toc",
            description = "获取指定书目（book_id）的篇目目录，支持 offset/limit 分页。",
            properties = MiniJson.obj(
                "book_id" to MiniJson.obj("type" to "string", "description" to "书目 ID（来自 list_books）"),
                "offset" to MiniJson.obj("type" to "integer", "description" to "起始偏移，默认 0"),
                "limit" to MiniJson.obj("type" to "integer", "description" to "返回条数，1..500，默认 200"),
            ),
            required = listOf("book_id"),
        ),
        toolDef(
            name = "search_articles",
            description = "在西安志全库 14.8 万篇正文中进行全文检索（标题命中优先，支持空格分隔多关键词 AND 组合），返回命中总数与上下文片段。",
            properties = MiniJson.obj(
                "keyword" to MiniJson.obj("type" to "string", "description" to "检索关键词，支持空格分隔多词，如「关中书院」「西安 城墙」"),
                "offset" to MiniJson.obj("type" to "integer", "description" to "起始偏移，默认 0"),
                "limit" to MiniJson.obj("type" to "integer", "description" to "返回条数，1..100，默认 20"),
            ),
            required = listOf("keyword"),
        ),
        toolDef(
            name = "get_article",
            description = "根据 article_id 读取某篇地方志全文及元数据（所属书名、卷次、日期与上一篇/下一篇）。",
            properties = MiniJson.obj(
                "article_id" to MiniJson.obj("type" to "integer", "description" to "篇目 ID（来自 search_articles 或 get_book_toc）"),
                "max_chars" to MiniJson.obj("type" to "integer", "description" to "最多返回字符数，200..100000，默认 12000"),
                "keep_image_markers" to MiniJson.obj("type" to "boolean", "description" to "是否保留 ⟦img:...⟧ 图片标记，默认 false"),
            ),
            required = listOf("article_id"),
        ),
    )

    private fun toolDef(
        name: String,
        description: String,
        properties: JsonVal.Obj,
        required: List<String>,
    ): JsonVal.Obj = MiniJson.obj(
        "name" to name,
        "description" to description,
        "inputSchema" to MiniJson.obj(
            "type" to "object",
            "properties" to properties,
            "required" to required,
        ),
    )

    private fun okResp(id: JsonVal, result: JsonVal): String =
        MiniJson.stringify(
            MiniJson.obj("jsonrpc" to "2.0", "id" to id, "result" to result),
        )

    private fun errorResp(id: JsonVal, code: Int, message: String): String =
        MiniJson.stringify(
            MiniJson.obj(
                "jsonrpc" to "2.0",
                "id" to id,
                "error" to MiniJson.obj("code" to code, "message" to message),
            ),
        )

    companion object {
        val TOOL_NAMES = listOf(
            "corpus_stats",
            "list_categories",
            "list_books",
            "get_book_toc",
            "search_articles",
            "get_article",
        )
    }
}
