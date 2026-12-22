package org.xadfz.xianzhi.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import org.xadfz.xianzhi.settings.AndroidApp

private val cachedFullCjkFont: FontFamily by lazy {
    runCatching {
        FontFamily(Font(path = "fonts/xianzhi_cjk.ttf", assetManager = AndroidApp.context.assets))
    }.getOrDefault(FontFamily.SansSerif)
}

actual fun fullCjkFontFamily(): FontFamily = cachedFullCjkFont
