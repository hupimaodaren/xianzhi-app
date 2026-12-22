package org.xadfz.xianzhi.ui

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
import org.xadfz.xianzhi.util.ioDispatcher

/** 轻量内存 LRU 缓存：避免滚动段落时反复解码同一缺字图 */
private object AndroidBitmapCache {
    private const val MAX_ENTRIES = 96
    private val map = LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true)

    @Synchronized
    fun get(path: String): ImageBitmap? = map[path]

    @Synchronized
    fun put(path: String, bmp: ImageBitmap) {
        map[path] = bmp
        if (map.size > MAX_ENTRIES) {
            val oldest = map.keys.firstOrNull()
            if (oldest != null) map.remove(oldest)
        }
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
