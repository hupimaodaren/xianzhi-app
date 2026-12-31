package org.xadfz.xianzhi.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.xadfz.xianzhi.db.PackedGlyph
import org.xadfz.xianzhi.util.ioDispatcher
import java.io.File

private class CachedGlyph(
    val bitmap: ImageBitmap,
    val aspectRatio: Float,
    val isInkMask: Boolean,
    val naturalWidth: Int,
    val naturalHeight: Int,
)

/** 轻量内存 LRU 缓存：避免滚动段落时反复从磁盘解码同一配图/缺字图 */
private object DesktopBitmapCache {
    private const val MAX_ENTRIES = 128
    private const val MAX_GLYPH_ENTRIES = 512
    private val map = LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true)
    private val glyphMap = LinkedHashMap<String, CachedGlyph>(MAX_GLYPH_ENTRIES, 0.75f, true)

    @Synchronized
    fun get(path: String): ImageBitmap? = map[path]

    @Synchronized
    fun put(path: String, bmp: ImageBitmap) {
        map[path] = bmp
        if (map.size > MAX_ENTRIES) map.keys.firstOrNull()?.let { map.remove(it) }
    }

    @Synchronized
    fun getGlyph(path: String): CachedGlyph? = glyphMap[path]

    @Synchronized
    fun putGlyph(path: String, glyph: CachedGlyph) {
        glyphMap[path] = glyph
        if (glyphMap.size > MAX_GLYPH_ENTRIES) glyphMap.keys.firstOrNull()?.let { glyphMap.remove(it) }
    }
}

@Composable
actual fun rememberFilePainter(path: String): Painter? {
    var bitmap by remember(path) { mutableStateOf(DesktopBitmapCache.get(path)) }
    LaunchedEffect(path) {
        if (bitmap != null) return@LaunchedEffect
        val decoded = withContext(ioDispatcher) {
            val f = File(path)
            if (!f.exists()) null
            else runCatching { Image.makeFromEncoded(f.readBytes()).toComposeImageBitmap() }.getOrNull()
        }
        if (decoded != null) {
            DesktopBitmapCache.put(path, decoded)
            bitmap = decoded
        }
    }
    return remember(bitmap) { bitmap?.let { BitmapPainter(it) } }
}

private fun decodeMissingGlyphDesktop(path: String): CachedGlyph? {
    val f = File(path)
    if (!f.exists()) return null
    return runCatching {
        val skiaImg = Image.makeFromEncoded(f.readBytes())
        val w = skiaImg.width
        val h = skiaImg.height
        if (w <= 0 || h <= 0) return@runCatching null
        val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
        val srcBmp = Bitmap.makeFromImage(skiaImg)
        val raw = srcBmp.readPixels(info, w * 4, 0, 0) ?: return@runCatching null
        val pixels = IntArray(w * h)
        for (i in pixels.indices) {
            val idx = i * 4
            val b = raw[idx].toInt() and 0xFF
            val g = raw[idx + 1].toInt() and 0xFF
            val r = raw[idx + 2].toInt() and 0xFF
            val a = raw[idx + 3].toInt() and 0xFF
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        val useInk = shouldUseInkMask(pixels, w, h)
        val aspect = (w.toFloat() / h.toFloat()).coerceIn(0.55f, 16.0f)
        if (!useInk) {
            return@runCatching CachedGlyph(skiaImg.toComposeImageBitmap(), aspect, false, w, h)
        }
        convertToInkMaskPixels(pixels, w, h)
        val outBytes = ByteArray(w * h * 4)
        for (i in pixels.indices) {
            val p = pixels[i]
            val idx = i * 4
            outBytes[idx] = (p and 0xFF).toByte()
            outBytes[idx + 1] = ((p ushr 8) and 0xFF).toByte()
            outBytes[idx + 2] = ((p ushr 16) and 0xFF).toByte()
            outBytes[idx + 3] = ((p ushr 24) and 0xFF).toByte()
        }
        val outBmp = Bitmap()
        outBmp.allocPixels(info)
        outBmp.installPixels(info, outBytes, w * 4)
        val masked = Image.makeFromBitmap(outBmp).toComposeImageBitmap()
        CachedGlyph(masked, aspect, true, w, h)
    }.getOrNull()
}

@Composable
actual fun rememberMissingGlyph(path: String): MissingGlyphAsset? {
    var cached by remember(path) { mutableStateOf(DesktopBitmapCache.getGlyph(path)) }
    LaunchedEffect(path) {
        if (cached != null) return@LaunchedEffect
        val decoded = withContext(ioDispatcher) { decodeMissingGlyphDesktop(path) }
        if (decoded != null) {
            DesktopBitmapCache.putGlyph(path, decoded)
            cached = decoded
        }
    }
    return remember(cached) {
        cached?.let {
            MissingGlyphAsset(
                painter = BitmapPainter(it.bitmap),
                aspectRatio = it.aspectRatio,
                isInkMask = it.isInkMask,
                naturalWidth = it.naturalWidth,
                naturalHeight = it.naturalHeight,
            )
        }
    }
}

private fun decodePackedGlyphDesktop(packed: PackedGlyph): CachedGlyph? {
    val w = packed.width
    val h = packed.height
    if (w <= 0 || h <= 0) return null
    return runCatching {
        val pixels = packedGray4ToInkMaskPixels(packed.gray4, w, h)
        val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
        val outBytes = ByteArray(w * h * 4)
        for (i in pixels.indices) {
            val p = pixels[i]
            val idx = i * 4
            outBytes[idx] = (p and 0xFF).toByte()
            outBytes[idx + 1] = ((p ushr 8) and 0xFF).toByte()
            outBytes[idx + 2] = ((p ushr 16) and 0xFF).toByte()
            outBytes[idx + 3] = ((p ushr 24) and 0xFF).toByte()
        }
        val outBmp = Bitmap()
        outBmp.allocPixels(info)
        outBmp.installPixels(info, outBytes, w * 4)
        val masked = Image.makeFromBitmap(outBmp).toComposeImageBitmap()
        val aspect = (w.toFloat() / h.toFloat()).coerceIn(0.55f, 16.0f)
        CachedGlyph(masked, aspect, true, w, h)
    }.getOrNull()
}

@Composable
actual fun rememberPackedGlyph(key: String, loader: () -> PackedGlyph?): MissingGlyphAsset? {
    val cacheKey = "packed:$key"
    var cached by remember(cacheKey) { mutableStateOf(DesktopBitmapCache.getGlyph(cacheKey)) }
    LaunchedEffect(cacheKey) {
        if (cached != null) return@LaunchedEffect
        val decoded = withContext(ioDispatcher) {
            loader()?.let { decodePackedGlyphDesktop(it) }
        }
        if (decoded != null) {
            DesktopBitmapCache.putGlyph(cacheKey, decoded)
            cached = decoded
        }
    }
    return remember(cached) {
        cached?.let {
            MissingGlyphAsset(
                painter = BitmapPainter(it.bitmap),
                aspectRatio = it.aspectRatio,
                isInkMask = it.isInkMask,
                naturalWidth = it.naturalWidth,
                naturalHeight = it.naturalHeight,
            )
        }
    }
}
