package org.xadfz.xianzhi.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter

/** 从本地绝对路径异步解码图片；不存在或解码失败返回 null。 */
@Composable
expect fun rememberFilePainter(path: String): Painter?

/**
 * 缺字小图渲染资产：包含已去除扫描纸底（亮度转 Alpha 墨迹蒙版）的 [painter]
 * 以及真实宽高比 [aspectRatio]（width / height），供阅读页随字号等比缩放且自动适配深浅主题。
 */
data class MissingGlyphAsset(
    val painter: Painter,
    val aspectRatio: Float,
)

/** 从本地缺字小图路径解码并转为透明墨迹蒙版（含内存 LRU 缓存）。 */
@Composable
expect fun rememberMissingGlyph(path: String): MissingGlyphAsset?

/**
 * 通用像素去底算法（ARGB_8888 数组原地处理）：
 * - 采样图片四边不透明像素估计纸底亮度（兼容白底/偏黄扫描 JPG 及透明底 PNG/GIF）；
 * - 按像素相对纸底的暗度映射为透明墨迹 Alpha（R=G=B=255），配合 ColorFilter.tint(onSurface)
 *   可在宣纸浅色与夜读深色下完全无底框、与正文墨色自然融合。
 */
internal fun convertToInkMaskPixels(pixels: IntArray, width: Int, height: Int) {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return

    // 1. 采样四边不透明像素，估计扫描纸底亮度
    var borderLumaSum = 0f
    var borderOpaque = 0
    var borderTotal = 0
    fun sampleBorder(x: Int, y: Int) {
        borderTotal++
        val p = pixels[y * width + x]
        val a = (p ushr 24) and 0xFF
        if (a >= 128) {
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            if (luma > 0.5f) {
                borderLumaSum += luma
                borderOpaque++
            }
        }
    }
    for (x in 0 until width) {
        sampleBorder(x, 0)
        if (height > 1) sampleBorder(x, height - 1)
    }
    for (y in 1 until height - 1) {
        sampleBorder(0, y)
        if (width > 1) sampleBorder(width - 1, y)
    }
    val bgLuma = if (borderOpaque >= borderTotal / 4 && borderOpaque > 0) {
        (borderLumaSum / borderOpaque).coerceIn(0.65f, 1.0f)
    } else {
        1.0f
    }
    val span = (bgLuma - 0.12f).coerceAtLeast(0.25f)

    // 2. 逐像素生成抗锯齿透明白墨蒙版（Alpha = 墨迹浓度）
    for (i in 0 until width * height) {
        val p = pixels[i]
        val a = (p ushr 24) and 0xFF
        if (a < 16) {
            pixels[i] = 0
            continue
        }
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF
        val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        val rawInk = ((bgLuma - luma) / span).coerceIn(0f, 1f)
        // 滤除扫描纸底与 JPEG 压缩噪点（<14% 视为纯透明纸底）
        val cleanInk = if (rawInk <= 0.14f) 0f else ((rawInk - 0.14f) / 0.86f)
        val alphaF = (cleanInk * (a / 255f)).coerceIn(0f, 1f)
        // 轻微加实细笔画（sqrt 曲线过渡），缩放至大/小字号均清晰
        val boosted = if (alphaF > 0f) kotlin.math.sqrt(alphaF.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
        val outA = (boosted * 255f + 0.5f).toInt().coerceIn(0, 255)
        pixels[i] = (outA shl 24) or 0x00FFFFFF
    }
}
