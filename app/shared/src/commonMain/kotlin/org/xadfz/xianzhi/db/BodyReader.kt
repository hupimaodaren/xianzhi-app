package org.xadfz.xianzhi.db

/**
 * Boyer-Moore-Horspool 字节子串匹配器。
 *
 * 中文 UTF-8 关键词每字占 3 字节（2~4 字即 6~12 字节），坏字符跳转表在未命中区间
 * 每次可跳过 6~12 字节，全库 790 MB 正文扫描比逐字节比对快数倍；语义与 SQLite
 * `instr`（字节级精确匹配）完全等价（UTF-8 自同步编码无跨字符假命中）。
 */
class ByteMatcher(private val needle: ByteArray) {
    private val m = needle.size
    private val last = m - 1
    private val lastByte: Byte = if (m > 0) needle[last] else 0
    private val shift: IntArray = IntArray(256) { m }.also { table ->
        for (i in 0 until last) {
            table[needle[i].toInt() and 0xFF] = last - i
        }
    }

    /** 在 [haystack] 的 [from, end) 区间内查找 [needle]，返回首字节下标；未命中返回 -1 */
    fun indexOf(haystack: ByteArray, from: Int, end: Int): Int {
        if (m == 0) return from
        val limit = end - m
        if (from > limit) return -1
        if (m == 1) {
            val target = lastByte
            for (i in from..limit) {
                if (haystack[i] == target) return i
            }
            return -1
        }
        var i = from
        val lastIdx = last
        val lb = lastByte
        val sh = shift
        val ndl = needle
        while (i <= limit) {
            val tail = haystack[i + lastIdx]
            if (tail == lb) {
                var j = lastIdx - 1
                while (j >= 0 && haystack[i + j] == ndl[j]) j--
                if (j < 0) return i
            }
            i += sh[tail.toInt() and 0xFF]
        }
        return -1
    }
}

/**
 * 正文块读取器（格式版本 2）。
 *
 * 正文按篇对齐拼接成 256KB 块、整块 zlib 压缩存于 blocks 表。任意一篇只落在单个块内，
 * 解压一篇只需取一块；相邻篇目常共块，这里保留最近访问的若干块作 LRU 缓存。
 */
class BodyReader(private val db: Db) {

    /** 已解压块 LRU 缓存：blk → 原始字节（最近访问移至末尾） */
    private val cache = LinkedHashMap<Int, ByteArray>()

    @Synchronized
    fun read(blk: Int, off: Int, nb: Int): ByteArray {
        val data = block(blk)
        return data.copyOfRange(off, off + nb)
    }

    /** 块内 [off, off+nb) 字节区间是否包含 [needle]（UTF-8 字节子串匹配） */
    @Synchronized
    fun contains(blk: Int, off: Int, nb: Int, needle: ByteArray): Boolean {
        val data = block(blk)
        return bytesIndexOf(data, off, off + nb, needle) >= 0
    }

    private fun block(blk: Int): ByteArray {
        cache.remove(blk)?.let { hit ->
            cache[blk] = hit // 移至末尾，维持 LRU 序
            return hit
        }
        val compressed = db.query("SELECT data FROM blocks WHERE blk = ?", blk)
            .firstOrNull()?.getBytes(0) ?: error("正文块缺失：blk=$blk")
        val inflated = inflateZlib(compressed)
        if (cache.size >= MAX_CACHED_BLOCKS) {
            cache.remove(cache.keys.first())
        }
        cache[blk] = inflated
        return inflated
    }

    companion object {
        /** 缓存块数上限：每块解压后约 256KB，8 块约 2MB */
        const val MAX_CACHED_BLOCKS = 8

        /** 字节子串搜索，返回命中下标；未命中 -1。语义与 SQLite instr 一致。 */
        fun bytesIndexOf(haystack: ByteArray, from: Int, end: Int, needle: ByteArray): Int =
            ByteMatcher(needle).indexOf(haystack, from, end)
    }
}

/** 库格式版本常量与探测。 */
object DbFormat {
    /** 当前库格式版本（scripts/build_app_db.py 写入 meta 表） */
    const val FORMAT_VERSION = 2

    /**
     * 读取库格式版本。无 meta 表的 v1 旧库查询会抛错，按版本 1 处理，
     * 由部署层据此触发一次性升级（重新部署内置库）。
     */
    fun readVersion(db: Db): Int =
        runCatching {
            db.query("SELECT v FROM meta WHERE k = 'format_version'")
                .firstOrNull()?.getString(0)?.trim()?.toIntOrNull()
        }.getOrNull() ?: 1
}
