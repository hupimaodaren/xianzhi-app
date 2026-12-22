package org.xadfz.xianzhi.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font

private val cachedFullCjkFont: FontFamily by lazy {
    runCatching {
        val bytes = Thread.currentThread().contextClassLoader
            ?.getResourceAsStream("fonts/xianzhi_cjk.ttf")
            ?.use { it.readBytes() }
            ?: return@runCatching FontFamily.SansSerif
        FontFamily(Font(identity = "xianzhi_cjk", data = bytes))
    }.getOrDefault(FontFamily.SansSerif)
}

actual fun fullCjkFontFamily(): FontFamily = cachedFullCjkFont
