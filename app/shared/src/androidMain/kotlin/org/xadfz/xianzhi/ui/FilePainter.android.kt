package org.xadfz.xianzhi.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.db.PackedGlyph
import org.xadfz.xianzhi.util.ioDispatcher

private class CachedAndroidGlyph(
    val bitmap: ImageBitmap,
    val aspectRatio: Float,
    val isInkMask: Boolean,
    val naturalWidth: Int,
    val naturalHeight: Int,
)

/** 轻量内存 LRU 缓存：避免滚动段落时反复解码同一配图/缺字图 */
private object AndroidBitmapCache {
    private const val MAX_ENTRIES = 96
    private const val MAX_GLYPH_ENTRIES = 384
    private val map = LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true)
    private val glyphMap = LinkedHashMap<String, CachedAndroidGlyph>(MAX_GLYPH_ENTRIES, 0.75f, true)

    @Synchronized
    fun get(path: String): ImageBitmap? = map[path]

    @Synchronized
    fun put(path: String, bmp: ImageBitmap) {
        map[path] = bmp
        if (map.size > MAX_ENTRIES) map.keys.firstOrNull()?.let { map.remove(it) }
    }

    @Synchronized
    fun getGlyph(path: String): CachedAndroidGlyph? = glyphMap[path]

    @Synchronized
    fun putGlyph(path: String, glyph: CachedAndroidGlyph) {
        glyphMap[path] = glyph
        if (glyphMap.size > MAX_GLYPH_ENTRIES) glyphMap.keys.firstOrNull()?.let { glyphMap.remove(it) }
    }
}

@Composable
actual fun rememberFilePainter(path: String): Painter? {
    var bitmap by remember(path) { mutableStateOf(AndroidBitmapCache.get(path)) }
    LaunchedEffect(path) {
        if (bitmap != null) return@LaunchedEffect
        val decoded = withContext(ioDispatcher) {
            BitmapFactory.decodeFile(path)?.asImageBitmap()
        }
        if (decoded != null) {
            AndroidBitmapCache.put(path, decoded)
            bitmap = decoded
        }
    }
    return remember(bitmap) { bitmap?.let { BitmapPainter(it) } }
}

private fun decodeMissingGlyphAndroid(path: String): CachedAndroidGlyph? {
    val src = BitmapFactory.decodeFile(path) ?: return null
    val w = src.width
    val h = src.height
    if (w <= 0 || h <= 0) {
        src.recycle()
        return null
    }
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val useInk = shouldUseInkMask(pixels, w, h)
    val aspect = (w.toFloat() / h.toFloat()).coerceIn(0.55f, 16.0f)
    if (!useInk) {
        val outBmp = src.asImageBitmap()
        return CachedAndroidGlyph(outBmp, aspect, false, w, h)
    }
    src.recycle()
    convertToInkMaskPixels(pixels, w, h)
    val out = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    return CachedAndroidGlyph(out.asImageBitmap(), aspect, true, w, h)
}

@Composable
actual fun rememberMissingGlyph(path: String): MissingGlyphAsset? {
    var cached by remember(path) { mutableStateOf(AndroidBitmapCache.getGlyph(path)) }
    LaunchedEffect(path) {
        if (cached != null) return@LaunchedEffect
        val decoded = withContext(ioDispatcher) { decodeMissingGlyphAndroid(path) }
        if (decoded != null) {
            AndroidBitmapCache.putGlyph(path, decoded)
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

private fun decodePackedGlyphAndroid(packed: PackedGlyph): CachedAndroidGlyph? {
    val w = packed.width
    val h = packed.height
    if (w <= 0 || h <= 0) return null
    val pixels = packedGray4ToInkMaskPixels(packed.gray4, w, h)
    val out = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    val aspect = (w.toFloat() / h.toFloat()).coerceIn(0.55f, 16.0f)
    return CachedAndroidGlyph(out.asImageBitmap(), aspect, true, w, h)
}

@Composable
actual fun rememberPackedGlyph(key: String, loader: () -> PackedGlyph?): MissingGlyphAsset? {
    val cacheKey = "packed:$key"
    var cached by remember(cacheKey) { mutableStateOf(AndroidBitmapCache.getGlyph(cacheKey)) }
    LaunchedEffect(cacheKey) {
        if (cached != null) return@LaunchedEffect
        val decoded = withContext(ioDispatcher) {
            loader()?.let { decodePackedGlyphAndroid(it) }
        }
        if (decoded != null) {
            AndroidBitmapCache.putGlyph(cacheKey, decoded)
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
