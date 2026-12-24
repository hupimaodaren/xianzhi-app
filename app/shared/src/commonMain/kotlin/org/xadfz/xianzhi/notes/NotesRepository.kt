package org.xadfz.xianzhi.notes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.xadfz.xianzhi.db.Row
import org.xadfz.xianzhi.db.WritableDb
import org.xadfz.xianzhi.db.openWritableDatabase
import org.xadfz.xianzhi.util.userDataDirPath

/** 一条考据摘录或批注，关联到某篇志书篇目 */
data class ArticleNote(
    val id: Long,
    val articleId: Long,
    val articleTitle: String,
    val bookId: String,
    val bookTitle: String,
    val content: String,
    val createdAt: Long,
)

/**
 * 考据摘录与批注仓库：用户可写的 notes.db，独立于只读志书主库。
 *
 * 每篇文章可挂多条批注，按创建时间倒序展示；timestamps 通过 [nextStamp] 严格递增，
 * 保证同毫秒内连续写入仍能排出确定先后。
 */
class NotesRepository(dbPath: String = "${userDataDirPath()}/notes.db") {
    private val db: WritableDb = openWritableDatabase(dbPath)

    var version by mutableIntStateOf(0)
        private set

    private var lastStamp: Long = 0L

    init {
        db.exec(
            """
            CREATE TABLE IF NOT EXISTS article_notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                article_id INTEGER NOT NULL,
                article_title TEXT NOT NULL,
                book_id TEXT NOT NULL,
                book_title TEXT NOT NULL,
                content TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.exec("CREATE INDEX IF NOT EXISTS idx_notes_article ON article_notes(article_id, created_at DESC)")
        db.exec("CREATE INDEX IF NOT EXISTS idx_notes_created ON article_notes(created_at DESC)")
        lastStamp = db.query("SELECT COALESCE(MAX(created_at), 0) FROM article_notes")
            .firstOrNull()?.getLong(0) ?: 0L
    }

    private fun bump() { version++ }

    private fun nextStamp(): Long {
        val now = maxOf(System.currentTimeMillis(), lastStamp + 1)
        lastStamp = now
        return now
    }

    /** 新增一条摘录/批注；空内容直接忽略并返回 null */
    @Synchronized
    fun add(
        articleId: Long,
        articleTitle: String,
        bookId: String,
        bookTitle: String,
        content: String,
    ): Long? {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return null
        val now = nextStamp()
        db.exec(
            """
            INSERT INTO article_notes(article_id, article_title, book_id, book_title, content, created_at)
            VALUES(?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            articleId, articleTitle, bookId, bookTitle, trimmed, now,
        )
        bump()
        return db.query(
            "SELECT id FROM article_notes WHERE article_id = ? AND created_at = ? ORDER BY id DESC LIMIT 1",
            articleId, now,
        ).firstOrNull()?.getLong(0)
    }

    @Synchronized
    fun listForArticle(articleId: Long): List<ArticleNote> =
        db.query(
            """
            SELECT id, article_id, article_title, book_id, book_title, content, created_at
            FROM article_notes WHERE article_id = ? ORDER BY created_at DESC, id DESC
            """.trimIndent(),
            articleId,
        ).map { it.toNote() }

    @Synchronized
    fun listAll(): List<ArticleNote> =
        db.query(
            """
            SELECT id, article_id, article_title, book_id, book_title, content, created_at
            FROM article_notes ORDER BY created_at DESC, id DESC
            """.trimIndent(),
        ).map { it.toNote() }

    @Synchronized
    fun remove(noteId: Long) {
        db.exec("DELETE FROM article_notes WHERE id = ?", noteId)
        bump()
    }

    @Synchronized
    fun close() = db.close()

    private fun Row.toNote(): ArticleNote = ArticleNote(
        id = getLong(0),
        articleId = getLong(1),
        articleTitle = getString(2).orEmpty(),
        bookId = getString(3).orEmpty(),
        bookTitle = getString(4).orEmpty(),
        content = getString(5).orEmpty(),
        createdAt = getLong(6),
    )
}
