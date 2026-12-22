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
import org.jetbrains.skia.Image
import org.xadfz.xianzhi.util.ioDispatcher
import java.io.File

/** 轻量内存 LRU 缓存：避免滚动段落时反复从磁盘解码同一缺字图 */
private object DesktopBitmapCache {
    private const val MAX_ENTRIES = 128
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
