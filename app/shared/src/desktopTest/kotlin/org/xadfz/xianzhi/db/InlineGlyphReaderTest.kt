package org.xadfz.xianzhi.db

import org.xadfz.xianzhi.ui.packedGray4ToInkMaskPixels
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InlineGlyphReaderTest {

    private fun compressZlib(raw: ByteArray): ByteArray {
        val def = Deflater(9)
        def.setInput(raw)
        def.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!def.finished()) {
            val n = def.deflate(buf)
            if (n > 0) out.write(buf, 0, n)
        }
        def.end()
        return out.toByteArray()
    }

    @Test
    fun legacyDbWithoutTableDegradesGracefully() {
        val tmp = File(System.getProperty("java.io.tmpdir"), "xz_glyph_legacy_${System.nanoTime()}.db")
        val db = openWritableDatabase(tmp.absolutePath)
        try {
            db.exec("CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
            val reader = InlineGlyphReader(db)
            assertFalse(reader.available)
            assertFalse(reader.has("foo.jpg"))
            assertNull(reader.read("foo.jpg"))
        } finally {
            db.close()
            tmp.delete()
        }
    }

    @Test
    fun readsPackedGlyphsAcrossBlocksAndCachesExistence() {
        val tmp = File(System.getProperty("java.io.tmpdir"), "xz_glyph_packed_${System.nanoTime()}.db")
        val db = openWritableDatabase(tmp.absolutePath)
        try {
            db.exec(
                "CREATE TABLE inline_glyphs (" +
                    "name TEXT PRIMARY KEY, blk INT NOT NULL, off INT NOT NULL, " +
                    "nb INT NOT NULL, w INT NOT NULL, h INT NOT NULL)",
            )
            db.exec("CREATE TABLE inline_glyph_blocks (blk INTEGER PRIMARY KEY, data BLOB NOT NULL)")

            // 4x2 = 8 像素 -> 4 字节（高 4 位在前）
            val g1 = byteArrayOf(0xF0.toByte(), 0x0F.toByte(), 0xF8.toByte(), 0x8F.toByte())
            val g2 = byteArrayOf(0xFF.toByte(), 0x00.toByte(), 0xFF.toByte()) // 3x2 = 6 像素 -> 3 字节
            val blk0 = g1 + g2
            db.exec("INSERT INTO inline_glyph_blocks VALUES (0, ?)", compressZlib(blk0))
            db.exec("INSERT INTO inline_glyphs VALUES ('a.jpg', 0, 0, 4, 4, 2)")
            db.exec("INSERT INTO inline_glyphs VALUES ('b.jpg', 0, 4, 3, 3, 2)")

            val reader = InlineGlyphReader(db)
            assertTrue(reader.available)
            assertTrue(reader.has("a.jpg"))
            assertTrue(reader.has("b.jpg"))
            assertFalse(reader.has("missing.jpg"))
            // 再次查询命中缓存
            assertTrue(reader.has("a.jpg"))
            assertFalse(reader.has("missing.jpg"))

            val p1 = reader.read("a.jpg")
            assertNotNull(p1)
            assertEquals(4, p1.width)
            assertEquals(2, p1.height)
            assertContentEquals(g1, p1.gray4)

            val p2 = reader.read("b.jpg")
            assertNotNull(p2)
            assertEquals(3, p2.width)
            assertEquals(2, p2.height)
            assertContentEquals(g2, p2.gray4)

            assertNull(reader.read("missing.jpg"))
        } finally {
            db.close()
            tmp.delete()
        }
    }

    @Test
    fun packedGray4ConvertsToTransparentInkMask() {
        // 4x4 图：四周全白 (q=15)，中心 2x2 纯黑 (q=0)
        // 行 0: F F F F -> FF, FF
        // 行 1: F 0 0 F -> F0, 0F
        // 行 2: F 0 0 F -> F0, 0F
        // 行 3: F F F F -> FF, FF
        val gray4 = byteArrayOf(
            0xFF.toByte(), 0xFF.toByte(),
            0xF0.toByte(), 0x0F.toByte(),
            0xF0.toByte(), 0x0F.toByte(),
            0xFF.toByte(), 0xFF.toByte(),
        )
        val pixels = packedGray4ToInkMaskPixels(gray4, 4, 4)
        assertEquals(16, pixels.size)
        // 四周白底应完全透明（alpha == 0）
        assertEquals(0, (pixels[0] ushr 24) and 0xFF)
        assertEquals(0, (pixels[15] ushr 24) and 0xFF)
        // 中心黑墨应转为不透明白墨蒙版（alpha == 255, RGB == 0xFFFFFF）
        val center = pixels[1 * 4 + 1]
        assertEquals(255, (center ushr 24) and 0xFF)
        assertEquals(0x00FFFFFF, center and 0x00FFFFFF)
    }
}
