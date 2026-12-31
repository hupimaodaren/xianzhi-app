package org.xadfz.xianzhi.db

/**
 * 数据库内置的压缩行内小图（4-bit 灰度像素，每字节 2 像素，高 4 位在前，0=黑、15=白）。
 * 渲染层据此生成抗锯齿透明墨迹蒙版，随正文墨色与字号自适应，无需在磁盘展开数万散文件。
 */
class PackedGlyph(
    val width: Int,
    val height: Int,
    val gray4: ByteArray,
)

/**
 * 内置行内小图读取器（`inline_glyphs` + `inline_glyph_blocks` 两张可选表）。
 *
 * 将原本散落在图文包中、文字版无法显示的 3 万余张 16px 行内音标/生僻字/符号小图，
 * 按书目篇目顺序打包为 64KB zlib 块并内嵌进 `xianzhi.db`（约 6~7 MB），两端通用：
 * - 若打开的是不含该表的旧版数据库，自动降级为不可用，完全向后兼容；
 * - 同篇目小图集中在相邻 1~2 块内，配 16 块 LRU 缓存（≤1 MB 内存），单次读取 <1ms。
 */
class InlineGlyphReader(private val db: Db) {

    /** 库内是否包含 inline_glyphs 表（惰性探测一次） */
    val available: Boolean by lazy {
        runCatching {
            db.query(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'inline_glyphs' LIMIT 1",
            ).isNotEmpty()
        }.getOrDefault(false)
    }

    /** 存在性轻量 LRU 缓存（含负缓存，避免 Compose 重组反复查表） */
    private val existCache = LinkedHashMap<String, Boolean>()

    /** 已解压 64KB 像素块 LRU 缓存 */
    private val blockCache = LinkedHashMap<Int, ByteArray>()

    @Synchronized
    fun has(name: String): Boolean {
        if (!available) return false
        existCache.remove(name)?.let { hit ->
            existCache[name] = hit
            return hit
        }
        val found = runCatching {
            db.query("SELECT 1 FROM inline_glyphs WHERE name = ? LIMIT 1", name).isNotEmpty()
        }.getOrDefault(false)
        if (existCache.size >= MAX_EXIST_CACHE) {
            existCache.remove(existCache.keys.first())
        }
        existCache[name] = found
        return found
    }

    @Synchronized
    fun read(name: String): PackedGlyph? {
        if (!available) return null
        val row = runCatching {
            db.query("SELECT blk, off, nb, w, h FROM inline_glyphs WHERE name = ?", name).firstOrNull()
        }.getOrNull() ?: return null
        val blk = row.getInt(0)
        val off = row.getInt(1)
        val nb = row.getInt(2)
        val w = row.getInt(3)
        val h = row.getInt(4)
        if (w <= 0 || h <= 0 || nb <= 0 || off < 0) return null
        val rawBlock = block(blk) ?: return null
        if (off + nb > rawBlock.size) return null
        return PackedGlyph(w, h, rawBlock.copyOfRange(off, off + nb))
    }

    private fun block(blk: Int): ByteArray? {
        blockCache.remove(blk)?.let { hit ->
            blockCache[blk] = hit
            return hit
        }
        val compressed = runCatching {
            db.query("SELECT data FROM inline_glyph_blocks WHERE blk = ?", blk)
                .firstOrNull()?.getBytes(0)
        }.getOrNull() ?: return null
        val inflated = runCatching { inflateZlib(compressed) }.getOrNull() ?: return null
        if (blockCache.size >= MAX_CACHED_BLOCKS) {
            blockCache.remove(blockCache.keys.first())
        }
        blockCache[blk] = inflated
        return inflated
    }

    companion object {
        private const val MAX_EXIST_CACHE = 4096
        private const val MAX_CACHED_BLOCKS = 16
    }
}
