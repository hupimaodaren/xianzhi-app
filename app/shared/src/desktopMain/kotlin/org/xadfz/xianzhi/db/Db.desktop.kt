package org.xadfz.xianzhi.db

import java.sql.DriverManager
import java.sql.ResultSet
import java.util.zip.Inflater

/** Desktop 用 sqlite-jdbc，只读打开（唯一三方依赖）。 */
actual fun openReadOnlyDatabase(path: String): Db {
    Class.forName("org.sqlite.JDBC")
    val conn = DriverManager.getConnection("jdbc:sqlite:$path")
    conn.createStatement().use { it.execute("PRAGMA query_only=ON") }
    return JdbcDb(conn)
}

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

/** Desktop 可写打开：收藏库等用户数据。 */
actual fun openWritableDatabase(path: String): WritableDb {
    Class.forName("org.sqlite.JDBC")
    val conn = DriverManager.getConnection("jdbc:sqlite:$path")
    return JdbcDb(conn)
}

/** 零分配游标视图：直接从 ResultSet 读取当前行字段 */
private class ResultSetRow(private val rs: ResultSet) : Row {
    override fun getString(index: Int): String? = rs.getString(index + 1)
    override fun getLong(index: Int): Long = rs.getLong(index + 1)
    override fun getInt(index: Int): Int = rs.getInt(index + 1)
    override fun getBytes(index: Int): ByteArray? = rs.getBytes(index + 1)
}

private class JdbcDb(private val conn: java.sql.Connection) : WritableDb {
    @Synchronized
    override fun query(sql: String, vararg args: Any?): List<Row> {
        conn.prepareStatement(sql).use { ps ->
            args.forEachIndexed { i, arg -> ps.setObject(i + 1, arg) }
            ps.executeQuery().use { rs ->
                val count = rs.metaData.columnCount
                val rows = ArrayList<Row>()
                while (rs.next()) {
                    rows.add(
                        ArrayRow(
                            Array(count) { i ->
                                val obj = rs.getObject(i + 1)
                                if (obj is java.sql.Blob) obj.getBytes(1, obj.length().toInt()) else obj
                            },
                        ),
                    )
                }
                return rows
            }
        }
    }

    @Synchronized
    override fun queryEach(sql: String, vararg args: Any?, onRow: (Row) -> Unit) {
        conn.prepareStatement(sql).use { ps ->
            args.forEachIndexed { i, arg -> ps.setObject(i + 1, arg) }
            ps.executeQuery().use { rs ->
                val row = ResultSetRow(rs)
                while (rs.next()) {
                    onRow(row)
                }
            }
        }
    }

    @Synchronized
    override fun exec(sql: String, vararg args: Any?) {
        conn.prepareStatement(sql).use { ps ->
            args.forEachIndexed { i, arg -> ps.setObject(i + 1, arg) }
            ps.executeUpdate()
        }
    }

    @Synchronized
    override fun close() = conn.close()
}
