package org.xadfz.xianzhi.db

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.util.zip.Inflater

/** Android 用系统自带 SQLite（无三方依赖），只读打开。 */
actual fun openReadOnlyDatabase(path: String): Db =
    AndroidDb(SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY))

private val threadInflater = object : ThreadLocal<Inflater>() {
    override fun initialValue(): Inflater = Inflater()
}
private val threadScratch = object : ThreadLocal<ByteArray>() {
    override fun initialValue(): ByteArray = ByteArray(1 shl 18) // 256 KB
}

/** zlib 解压（正文块），复用当前线程的 Inflater 与缓冲区，消除重复分配与二次拷贝。 */
actual fun <T> withInflatedZlib(data: ByteArray, block: (bytes: ByteArray, length: Int) -> T): T {
    val inflater = threadInflater.get() ?: Inflater().also { threadInflater.set(it) }
    inflater.reset()
    inflater.setInput(data)
    var buf = threadScratch.get() ?: ByteArray(1 shl 18).also { threadScratch.set(it) }
    var total = 0
    while (!inflater.finished()) {
        if (total == buf.size) {
            buf = buf.copyOf(buf.size * 2)
            threadScratch.set(buf)
        }
        val n = inflater.inflate(buf, total, buf.size - total)
        if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
        total += n
    }
    return block(buf, total)
}

/** Android 可写打开：收藏库等用户数据。 */
actual fun openWritableDatabase(path: String): WritableDb =
    AndroidDb(SQLiteDatabase.openOrCreateDatabase(path, null))

/** 零分配游标视图：直接从 Cursor 读取当前行字段 */
private class CursorRow(private val cursor: Cursor) : Row {
    override fun getString(index: Int): String? =
        if (cursor.isNull(index)) null else cursor.getString(index)

    override fun getLong(index: Int): Long =
        if (cursor.isNull(index)) 0L else cursor.getLong(index)

    override fun getInt(index: Int): Int =
        if (cursor.isNull(index)) 0 else cursor.getInt(index)

    override fun getBytes(index: Int): ByteArray? =
        if (cursor.isNull(index)) null else cursor.getBlob(index)
}

private class AndroidDb(private val db: SQLiteDatabase) : WritableDb {
    override fun query(sql: String, vararg args: Any?): List<Row> {
        db.rawQuery(sql, Array(args.size) { args[it]?.toString() }).use { cursor ->
            val rows = ArrayList<Row>(cursor.count)
            while (cursor.moveToNext()) {
                rows.add(ArrayRow(Array(cursor.columnCount) { i -> cell(cursor, i) }))
            }
            return rows
        }
    }

    override fun queryEach(sql: String, vararg args: Any?, onRow: (Row) -> Unit) {
        db.rawQuery(sql, Array(args.size) { args[it]?.toString() }).use { cursor ->
            val row = CursorRow(cursor)
            while (cursor.moveToNext()) {
                onRow(row)
            }
        }
    }

    private fun cell(cursor: Cursor, i: Int): Any? = when (cursor.getType(i)) {
        Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(i)
        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i)
        Cursor.FIELD_TYPE_NULL -> null
        else -> cursor.getString(i)
    }

    override fun exec(sql: String, vararg args: Any?) {
        db.execSQL(sql, Array(args.size) { args[it]?.toString() })
    }

    override fun close() = db.close()
}
