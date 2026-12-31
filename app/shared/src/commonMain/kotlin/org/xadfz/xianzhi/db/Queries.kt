package org.xadfz.xianzhi.db

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.xadfz.xianzhi.model.Article
import org.xadfz.xianzhi.model.ArticleDetail
import org.xadfz.xianzhi.model.Book
import org.xadfz.xianzhi.model.Category
import org.xadfz.xianzhi.model.Neighbor
import org.xadfz.xianzhi.model.SearchHit
import org.xadfz.xianzhi.search.SearchSnippet
import org.xadfz.xianzhi.search.splitSearchTerms
import org.xadfz.xianzhi.util.cpuCoreCount

/**
 * 全部数据查询，SQLite 内核两端通用。
 *
 * 库格式版本 2：正文以 zlib 压缩块（blocks 表）存储，arts 只存正文位置（blk/off/nb）。
 * 阅读取一篇解压单块（约 1ms）；全文检索流式读取块并由多核协程并行解压 + Horspool
 * 整块预筛匹配，语义与旧版 SQL instr 完全一致（大小写敏感子串、标题命中优先、再按 id）。
 */
class Queries(private val db: Db) {

    private val bodies = BodyReader(db)
    private val inlineGlyphs = InlineGlyphReader(db)

    /** 某图片是否已打包进数据库内置的 `inline_glyphs` 行内小图表 */
    fun hasInlineGlyph(name: String): Boolean = inlineGlyphs.has(name)

    /** 读取数据库内置的 4-bit 灰度压缩行内小图；不存在返回 null */
    fun readInlineGlyph(name: String): PackedGlyph? = inlineGlyphs.read(name)

    /** 最近一次全库扫描的结果缓存：countHits → search → searchPage 连续调用只扫一次 */
    @Volatile
    private var scanCache: Scan? = null

    /** 首页栏目（含栏目下书目，按 seq 排序保证中文卷序正确） */
    fun categories(): List<Category> {
        val byCat = LinkedHashMap<String, MutableList<Book>>()
        db.queryEach("SELECT cat, id, title, n FROM books ORDER BY seq, id") { r ->
            val cat = r.getString(0).orEmpty()
            byCat.getOrPut(cat) { mutableListOf() }.add(
                Book(
                    id = r.getString(1).orEmpty(),
                    title = r.getString(2).orEmpty(),
                    cat = cat,
                    n = r.getInt(3),
                ),
            )
        }
        val orderSet = DbSchema.CATEGORY_ORDER.toHashSet()
        val ordered = DbSchema.CATEGORY_ORDER.filter { byCat.containsKey(it) } +
            byCat.keys.filter { it !in orderSet }
        return ordered.map { Category(it, byCat.getValue(it)) }
    }

    /** 某大分类下的书目（按 seq、id 排序），避免为单个分类加载全部书目 */
    fun booksOfCategory(cat: String): List<Book> {
        val out = ArrayList<Book>()
        db.queryEach("SELECT id, title, cat, n FROM books WHERE cat = ? ORDER BY seq, id", cat) { r ->
            out.add(
                Book(
                    id = r.getString(0).orEmpty(),
                    title = r.getString(1).orEmpty(),
                    cat = r.getString(2).orEmpty(),
                    n = r.getInt(3),
                ),
            )
        }
        return out
    }

    /** 某书目的篇目列表（不取正文，快） */
    fun articlesOfBook(bookId: String): List<Article> {
        val out = ArrayList<Article>()
        db.queryEach(
            "SELECT id, title, vol, date, path FROM arts WHERE book = ? ORDER BY id",
            bookId,
        ) { r ->
            out.add(
                Article(
                    id = r.getLong(0),
                    title = r.getString(1).orEmpty(),
                    vol = r.getString(2).orEmpty(),
                    date = r.getString(3).orEmpty(),
                    path = r.getString(4).orEmpty(),
                ),
            )
        }
        return out
    }

    /** 阅读一篇（含所属书名与正文） */
    fun articleDetail(id: Long): ArticleDetail? {
        val r = db.query(
            """
            SELECT a.id, a.book, b.title, a.title, a.vol, a.date, a.blk, a.off, a.nb
            FROM arts a JOIN books b ON b.id = a.book
            WHERE a.id = ?
            """.trimIndent(),
            id,
        ).firstOrNull() ?: return null
        return ArticleDetail(
            id = r.getLong(0),
            bookId = r.getString(1).orEmpty(),
            bookTitle = r.getString(2).orEmpty(),
            title = r.getString(3).orEmpty(),
            vol = r.getString(4).orEmpty(),
            date = r.getString(5).orEmpty(),
            body = bodies.read(r.getInt(6), r.getInt(7), r.getInt(8)).decodeToString(),
        )
    }

    /** 同书内上一篇/下一篇 */
    fun neighbor(bookId: String, id: Long, next: Boolean): Neighbor? {
        val op = if (next) ">" else "<"
        val order = if (next) "ASC" else "DESC"
        val r = db.query(
            "SELECT id, title FROM arts WHERE book = ? AND id $op ? ORDER BY id $order LIMIT 1",
            bookId, id,
        ).firstOrNull() ?: return null
        return Neighbor(r.getLong(0), r.getString(1).orEmpty())
    }

    /**
     * 全文检索：客户端全库扫描（解压正文块后子串匹配），标题命中优先。
     * [limit] 全局最多返回条数（结果页按书目大分类分组展示）；
     * 每条携带命中行及其前后各 2 行上下文。
     */
    fun search(keyword: String, limit: Int = SEARCH_MAX_HITS): List<SearchHit> =
        searchPage(keyword, 0, limit)

    /**
     * 分批检索：与 [search] 同序（标题命中优先，再按 id），从 [offset] 起取 [limit] 条。
     * 阈值突破后分批续查并用已完成条数展示进度。
     */
    fun searchPage(keyword: String, offset: Int, limit: Int): List<SearchHit> {
        if (keyword.isBlank() || limit <= 0 || offset < 0) return emptyList()
        val hits = scan(keyword)
        val from = offset.coerceAtMost(hits.size)
        val to = (offset + limit).coerceAtMost(hits.size)
        return hits.subList(from, to).map { it.toSearchHit(keyword) }
    }

    companion object {
        /** 检索结果全局上限 */
        const val SEARCH_MAX_HITS = 500

        /** 阈值续查时每批取回的条数（每批复用同一次全库扫描的结果，批越大总耗时越短） */
        const val SEARCH_FETCH_BATCH = 500
    }

    /** 命中篇目数（检索框输入时的预览） */
    fun countHits(keyword: String): Int {
        if (keyword.isBlank()) return 0
        return scan(keyword).size
    }

    fun totalBooks(): Int =
        db.query("SELECT count(*) FROM books").firstOrNull()?.getInt(0) ?: 0

    fun totalArticles(): Int =
        db.query("SELECT count(*) FROM arts").firstOrNull()?.getInt(0) ?: 0

    private class BookMeta(val title: String, val cat: String)

    /** 待正文扫描的轻量候选（未命中标题的篇目按块聚组，减少重复查找） */
    private class Candidate(
        val id: Long,
        val title: String,
        val book: String,
        val off: Int,
        val nb: Int,
        /** 多词检索时记录尚未在标题中命中的词项掩码（bit k = 1 表示需在正文中匹配第 k 个词） */
        val missingMask: Int = 1,
    )

    /** 检索命中的轻量候选：正文按需解压，仅返回条目才构建片段 */
    private class Hit(
        val id: Long,
        val title: String,
        val book: String,
        val bookTitle: String,
        val cat: String,
        val blk: Int,
        val off: Int,
        val nb: Int,
    )

    private class Scan(val keyword: String, val hits: List<Hit>)

    private fun Hit.toSearchHit(keyword: String): SearchHit = SearchHit(
        id = id,
        title = title,
        book = book,
        bookTitle = bookTitle,
        cat = cat,
        snippet = SearchSnippet.build(
            bodies.read(blk, off, nb).decodeToString(), keyword,
        ),
    )

    /**
     * 全库扫描（支持空格分隔的多关键词 AND 检索）：
     * 1. 先查 371 行 books 映射，再流式遍历 arts 区分标题全命中与待正文扫描的按块候选；
     * 2. 流式读取 blocks 表送入有界通道，由多核协程并行 zlib 零分配解压 + Horspool 整块预筛；
     * 3. 单关键词走零分配单匹配器极速路径；多关键词先按块预筛各词首次命中位，整块缺词直接 O(1) 跳过；
     * 4. 正文命中按 id 归并排序，与 `ORDER BY titleHit DESC, id ASC` 逐条一致。
     */
    private fun scan(keyword: String): List<Hit> {
        scanCache?.let { if (it.keyword == keyword) return it.hits }
        val terms = splitSearchTerms(keyword).take(30)
        if (terms.isEmpty()) return emptyList()
        val matchers = Array(terms.size) { ByteMatcher(terms[it].encodeToByteArray()) }
        val singleTerm = terms.size == 1

        // 1. 轻量加载书目元数据（仅数百行），避免在 14.8 万篇扫描中反复 JOIN 复制字符串
        val books = HashMap<String, BookMeta>(512)
        db.queryEach("SELECT id, title, cat FROM books") { r ->
            books[r.getString(0).orEmpty()] = BookMeta(r.getString(1).orEmpty(), r.getString(2).orEmpty())
        }

        // 2. 流式遍历篇目元数据：标题命中全部关键词直接收集，其余记录缺失词掩码后按 blk 聚组
        val titleHits = ArrayList<Hit>()
        val byBlock = HashMap<Int, ArrayList<Candidate>>(4096)
        db.queryEach("SELECT id, title, book, blk, off, nb FROM arts ORDER BY id") { r ->
            val id = r.getLong(0)
            val title = r.getString(1).orEmpty()
            val bookId = r.getString(2).orEmpty()
            val blk = r.getInt(3)
            val off = r.getInt(4)
            val nb = r.getInt(5)
            val meta = books[bookId] ?: return@queryEach
            if (singleTerm) {
                if (terms[0] in title) {
                    titleHits.add(Hit(id, title, bookId, meta.title, meta.cat, blk, off, nb))
                } else if (nb > 0) {
                    byBlock.getOrPut(blk) { ArrayList(48) }.add(Candidate(id, title, bookId, off, nb, 1))
                }
            } else {
                var missing = 0
                for (k in terms.indices) {
                    if (terms[k] !in title) missing = missing or (1 shl k)
                }
                if (missing == 0) {
                    titleHits.add(Hit(id, title, bookId, meta.title, meta.cat, blk, off, nb))
                } else if (nb > 0) {
                    byBlock.getOrPut(blk) { ArrayList(48) }.add(Candidate(id, title, bookId, off, nb, missing))
                }
            }
        }

        if (byBlock.isEmpty()) {
            scanCache = Scan(keyword, titleHits)
            return titleHits
        }

        // 3. 流式读取压缩块并由多核协程并行解压 + Horspool 匹配
        val workers = cpuCoreCount.coerceIn(1, 8)
        val workerHits = Array(workers) { ArrayList<Hit>() }

        runBlocking {
            val channel = Channel<Pair<Int, ByteArray>>(capacity = workers * 2)
            val jobs = List(workers) { idx ->
                launch(Dispatchers.Default) {
                    val local = workerHits[idx]
                    val blockFirst = IntArray(matchers.size)
                    for ((blk, compressed) in channel) {
                        val candidates = byBlock[blk] ?: continue
                        withInflatedZlib(compressed) { raw, len ->
                            if (singleTerm) {
                                // 整块预筛：约 90%+ 的块不含关键词，一次检查跳过全块数十篇
                                val firstHit = matchers[0].indexOf(raw, 0, len)
                                if (firstHit < 0) return@withInflatedZlib
                                for (c in candidates) {
                                    val end = minOf(c.off + c.nb, len)
                                    if (end <= firstHit) continue
                                    val searchFrom = if (c.off < firstHit) firstHit else c.off
                                    if (matchers[0].indexOf(raw, searchFrom, end) >= 0) {
                                        val meta = books[c.book] ?: continue
                                        local.add(Hit(c.id, c.title, c.book, meta.title, meta.cat, blk, c.off, c.nb))
                                    }
                                }
                            } else {
                                // 整块预筛各词首次出现位置，并统计本块出现的词掩码
                                var blockPresentMask = 0
                                for (k in matchers.indices) {
                                    val pos = matchers[k].indexOf(raw, 0, len)
                                    blockFirst[k] = pos
                                    if (pos >= 0) blockPresentMask = blockPresentMask or (1 shl k)
                                }
                                if (blockPresentMask == 0) return@withInflatedZlib
                                for (c in candidates) {
                                    // 若某缺失词整块都未出现，直接 O(1) 淘汰
                                    if ((c.missingMask and blockPresentMask) != c.missingMask) continue
                                    val end = minOf(c.off + c.nb, len)
                                    var ok = true
                                    for (k in matchers.indices) {
                                        if ((c.missingMask and (1 shl k)) == 0) continue
                                        val firstHit = blockFirst[k]
                                        if (end <= firstHit) {
                                            ok = false
                                            break
                                        }
                                        val searchFrom = if (c.off < firstHit) firstHit else c.off
                                        if (matchers[k].indexOf(raw, searchFrom, end) < 0) {
                                            ok = false
                                            break
                                        }
                                    }
                                    if (ok) {
                                        val meta = books[c.book] ?: continue
                                        local.add(Hit(c.id, c.title, c.book, meta.title, meta.cat, blk, c.off, c.nb))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 单线程顺序流式读 SQLite blocks，受有界 Channel 背压控制，峰值内存极低
            try {
                db.queryEach("SELECT blk, data FROM blocks ORDER BY blk") { r ->
                    val blk = r.getInt(0)
                    if (byBlock.containsKey(blk)) {
                        val compressed = r.getBytes(1)
                        if (compressed != null) {
                            channel.trySendBlocking(blk to compressed)
                        }
                    }
                }
            } finally {
                channel.close()
            }
            jobs.forEach { it.join() }
        }

        // 4. 合并并按 id 恢复确定序（与原 ORDER BY titleHit DESC, id ASC 完全一致）
        val bodyHits = ArrayList<Hit>(workerHits.sumOf { it.size })
        for (list in workerHits) bodyHits.addAll(list)
        bodyHits.sortBy { it.id }

        val hits = ArrayList<Hit>(titleHits.size + bodyHits.size)
        hits.addAll(titleHits)
        hits.addAll(bodyHits)
        scanCache = Scan(keyword, hits)
        return hits
    }
}
