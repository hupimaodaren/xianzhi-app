package org.xadfz.xianzhi.favorites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.xadfz.xianzhi.db.Row
import org.xadfz.xianzhi.db.WritableDb
import org.xadfz.xianzhi.db.openWritableDatabase
import org.xadfz.xianzhi.model.Collection
import org.xadfz.xianzhi.model.Favorite
import org.xadfz.xianzhi.util.userDataDirPath

/**
 * 收藏数据仓库：用户可写的 favorites.db，独立于只读志书主库。
 *
 * 一篇文章最多收藏一次（article_id UNIQUE），属于一个合集；
 * collection_id 为 NULL 表示「未分组」。删除合集时其下收藏自动移至未分组。
 *
 * [version] 每次写操作后自增，供 Compose UI 订阅刷新（`produceState(repo.version)`）。
 */
class FavoritesRepository(dbPath: String = "${userDataDirPath()}/favorites.db") {
    private val db: WritableDb = openWritableDatabase(dbPath)

    var version by mutableIntStateOf(0)
        private set

    init {
        db.exec(
            """
            CREATE TABLE IF NOT EXISTS collections (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL UNIQUE,
                sort INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.exec(
            """
            CREATE TABLE IF NOT EXISTS favorites (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                article_id INTEGER NOT NULL UNIQUE,
                title TEXT NOT NULL,
                book_id TEXT NOT NULL,
                book_title TEXT NOT NULL,
                cat TEXT NOT NULL DEFAULT '',
                collection_id INTEGER,
                created_at INTEGER NOT NULL,
                FOREIGN KEY (collection_id) REFERENCES collections(id) ON DELETE SET NULL
            )
            """.trimIndent(),
        )
        // article_id 已声明 UNIQUE，SQLite 自动维护唯一索引，仅需为 collection_id 建索引
        db.exec("CREATE INDEX IF NOT EXISTS idx_fav_coll ON favorites(collection_id)")
        db.exec("CREATE INDEX IF NOT EXISTS idx_fav_created ON favorites(created_at DESC)")
        // SQLite 默认关闭外键，需显式开启，否则 ON DELETE SET NULL 不生效
        db.exec("PRAGMA foreign_keys=ON")
    }

    private fun bump() { version++ }

    /** 全部合集（按 sort、id 排序） */
    @Synchronized
    fun listCollections(): List<Collection> =
        db.query("SELECT id, name, sort FROM collections ORDER BY sort, id").map {
            Collection(it.getLong(0), it.getString(1).orEmpty(), it.getInt(2))
        }

    /** 新建合集；返回新合集 id，名称为空或重名时返回 null */
    @Synchronized
    fun createCollection(name: String): Long? {
        val n = name.trim()
        if (n.isEmpty()) return null
        return runCatching {
            val sort = db.query("SELECT COALESCE(MAX(sort),0)+1 FROM collections")
                .firstOrNull()?.getInt(0) ?: 1
            db.exec("INSERT INTO collections(name, sort) VALUES(?, ?)", n, sort)
            bump()
            db.query("SELECT id FROM collections WHERE name = ?", n).firstOrNull()?.getLong(0)
        }.getOrNull()
    }

    @Synchronized
    fun renameCollection(id: Long, name: String): Boolean {
        val n = name.trim()
        if (n.isEmpty()) return false
        return runCatching {
            db.exec("UPDATE collections SET name = ? WHERE id = ?", n, id)
            bump()
            true
        }.getOrDefault(false)
    }

    /** 删除合集；其下收藏因 ON DELETE SET NULL 自动变为未分组 */
    @Synchronized
    fun deleteCollection(id: Long) {
        db.exec("DELETE FROM collections WHERE id = ?", id)
        bump()
    }

    /**
     * 列出收藏。
     * @param collectionId 合集 id；null=全部，0 或负数=未分组
     */
    @Synchronized
    fun listFavorites(collectionId: Long?): List<Favorite> {
        val sql = when {
            collectionId == null ->
                "SELECT id, article_id, title, book_id, book_title, cat, collection_id, created_at FROM favorites ORDER BY created_at DESC"
            collectionId <= 0 ->
                "SELECT id, article_id, title, book_id, book_title, cat, collection_id, created_at FROM favorites WHERE collection_id IS NULL ORDER BY created_at DESC"
            else ->
                "SELECT id, article_id, title, book_id, book_title, cat, collection_id, created_at FROM favorites WHERE collection_id = ? ORDER BY created_at DESC"
        }
        val rows = if (collectionId != null && collectionId > 0) db.query(sql, collectionId) else db.query(sql)
        return rows.map { it.toFavorite() }
    }

    @Synchronized
    fun isFavorited(articleId: Long): Boolean =
        db.query("SELECT 1 FROM favorites WHERE article_id = ?", articleId).isNotEmpty()

    /** 按篇号取收藏（阅读页每次打开都要查一次，故直接按唯一索引定位，不做全表加载） */
    @Synchronized
    fun getFavoriteByArticleId(articleId: Long): Favorite? =
        db.query(
            "SELECT id, article_id, title, book_id, book_title, cat, collection_id, created_at " +
                "FROM favorites WHERE article_id = ?",
            articleId,
        ).firstOrNull()?.toFavorite()

    private fun Row.toFavorite(): Favorite = Favorite(
        id = getLong(0),
        articleId = getLong(1),
        title = getString(2).orEmpty(),
        bookId = getString(3).orEmpty(),
        bookTitle = getString(4).orEmpty(),
        cat = getString(5).orEmpty(),
        collectionId = getString(6)?.let { getLong(6) },
        createdAt = getLong(7),
    )

    /** 收藏到指定合集；collectionId=null 表示未分组。已收藏则更新合集归属。 */
    @Synchronized
    fun addFavorite(
        articleId: Long,
        title: String,
        bookId: String,
        bookTitle: String,
        cat: String,
        collectionId: Long? = null,
    ) {
        val now = System.currentTimeMillis()
        // 兼容 Android API 24（SQLite 3.9，不支持 ON CONFLICT DO UPDATE）
        val exists = db.query("SELECT id FROM favorites WHERE article_id = ?", articleId).firstOrNull()
        if (exists != null) {
            db.exec(
                "UPDATE favorites SET collection_id = ?, created_at = ? WHERE article_id = ?",
                collectionId, now, articleId,
            )
        } else {
            db.exec(
                "INSERT INTO favorites(article_id, title, book_id, book_title, cat, collection_id, created_at) VALUES(?,?,?,?,?,?,?)",
                articleId, title, bookId, bookTitle, cat, collectionId, now,
            )
        }
        bump()
    }

    @Synchronized
    fun removeFavorite(articleId: Long) {
        db.exec("DELETE FROM favorites WHERE article_id = ?", articleId)
        bump()
    }

    /** 切换收藏状态：未收藏→加入未分组；已收藏→移除。返回操作后的收藏状态。 */
    @Synchronized
    fun toggleFavorite(
        articleId: Long,
        title: String,
        bookId: String,
        bookTitle: String,
        cat: String,
    ): Boolean {
        return if (isFavorited(articleId)) {
            removeFavorite(articleId)
            false
        } else {
            addFavorite(articleId, title, bookId, bookTitle, cat, collectionId = null)
            true
        }
    }

    /** 把某篇收藏移动到指定合集；collectionId=null 移至未分组 */
    @Synchronized
    fun moveToCollection(articleId: Long, collectionId: Long?) {
        db.exec("UPDATE favorites SET collection_id = ? WHERE article_id = ?", collectionId, articleId)
        bump()
    }

    @Synchronized
    fun close() = db.close()
}
