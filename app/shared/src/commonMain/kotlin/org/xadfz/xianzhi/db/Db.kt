package org.xadfz.xianzhi.db

/**
 * 只读数据库抽象，两端 actual：
 * - Android：系统自带 android.database.sqlite.SQLiteDatabase（无三方依赖）
 * - Desktop：sqlite-jdbc（org.sqlite.JDBC）
 */
interface Row {
    fun getString(index: Int): String?
    fun getLong(index: Int): Long
    fun getInt(index: Int): Int
    fun getBytes(index: Int): ByteArray?
}

/** 通用数组行实现（Android / Desktop 共享，消除两端重复转换逻辑） */
class ArrayRow(private val values: Array<Any?>) : Row {
    override fun getString(index: Int): String? = when (val v = values[index]) {
        null -> null
        is String -> v
        is ByteArray -> v.decodeToString()
        else -> v.toString()
    }

    override fun getLong(index: Int): Long = when (val v = values[index]) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull() ?: 0L
        else -> 0L
    }

    override fun getInt(index: Int): Int = when (val v = values[index]) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: 0
        else -> 0
    }

    override fun getBytes(index: Int): ByteArray? = when (val v = values[index]) {
        is ByteArray -> v
        is String -> v.encodeToByteArray()
        else -> null
    }
}

interface Db {
    fun query(sql: String, vararg args: Any?): List<Row>

    /**
     * 流式遍历查询结果：仅在回调内读取当前行，避免全表扫描时构造数十万个 Row 对象。
     * 默认回退到 [query]，两端平台实现直接复用游标。
     */
    fun queryEach(sql: String, vararg args: Any?, onRow: (Row) -> Unit) {
        for (row in query(sql, *args)) onRow(row)
    }

    fun close()
}

/** 可写数据库：收藏等用户数据使用，支持 DDL/DML 与查询 */
interface WritableDb : Db {
    fun exec(sql: String, vararg args: Any?)
}

/** 以只读方式打开 SQLite 数据库文件 */
expect fun openReadOnlyDatabase(path: String): Db

/** 以可写方式打开（不存在则创建）SQLite 数据库文件 */
expect fun openWritableDatabase(path: String): WritableDb

/**
 * 使用线程复用 Inflater 与缓冲区解压 zlib 正文块，并将结果区间 [0, length) 传给 [block]。
 * 缓冲区仅在回调内有效（不可逃逸），全库扫描时可实现零临时数组分配。
 */
expect fun <T> withInflatedZlib(data: ByteArray, block: (bytes: ByteArray, length: Int) -> T): T

/** zlib（deflate）解压并返回独立字节数组（阅读单篇/缓存用） */
fun inflateZlib(data: ByteArray): ByteArray =
    withInflatedZlib(data) { bytes, len -> bytes.copyOf(len) }
