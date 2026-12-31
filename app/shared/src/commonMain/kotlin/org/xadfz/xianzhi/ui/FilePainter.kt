package org.xadfz.xianzhi.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import org.xadfz.xianzhi.db.PackedGlyph

/** 从本地绝对路径异步解码图片；不存在或解码失败返回 null。 */
@Composable
expect fun rememberFilePainter(path: String): Painter?

/**
 * 缺字小图渲染资产：
 * - [isInkMask] 为 true 表示已去扫描纸底的单色墨迹蒙版（随字号等比缩放并按 inkColor 着色）；
 * - [isInkMask] 为 false 表示彩色/连续色调人像照片或徽标，保留原图色彩与自然尺寸信息。
 */
data class MissingGlyphAsset(
    val painter: Painter,
    val aspectRatio: Float,
    val isInkMask: Boolean = true,
    val naturalWidth: Int = 0,
    val naturalHeight: Int = 0,
)

/**
 * 判断图片是否应转换为透明单色墨迹蒙版（生僻字/符号/白底签名），
 * 还是保留原色渲染（彩色/黑白人物证件照、彩色企业商标等，避免把人像染成纯黑剪影）。
 */
internal fun shouldUseInkMask(pixels: IntArray, width: Int, height: Int): Boolean {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return true
    val total = width * height
    val step = (total / 1200).coerceAtLeast(1)
    var sampled = 0
    var colorful = 0
    var midTone = 0
    var brightBg = 0

    var i = 0
    while (i < total) {
        val p = pixels[i]
        val a = (p ushr 24) and 0xFF
        if (a >= 128) {
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val chroma = maxOf(r, g, b) - minOf(r, g, b)
            val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            if (chroma >= 36) colorful++
            if (luma in 0.22f..0.78f) midTone++
            if (luma > 0.85f) brightBg++
            sampled++
        }
        i += step
    }
    if (sampled == 0) return true
    // 含明显彩色区域（彩色证件照、彩色商标）→ 保留原色
    if (colorful.toFloat() / sampled >= 0.04f && (width >= 40 || height >= 40)) return false
    // 较大尺寸且具备连续灰阶层次、非纯白纸底（黑白人物照等）→ 保留原图灰阶
    if (width >= 55 && height >= 70 &&
        midTone.toFloat() / sampled >= 0.22f &&
        brightBg.toFloat() / sampled < 0.65f
    ) {
        return false
    }
    return true
}

/** 从本地缺字小图路径解码并转为透明墨迹蒙版（含内存 LRU 缓存）。 */
@Composable
expect fun rememberMissingGlyph(path: String): MissingGlyphAsset?

/** 从数据库内置 4-bit 灰度压缩小图解码为透明墨迹蒙版（含内存 LRU 缓存）。 */
@Composable
expect fun rememberPackedGlyph(key: String, loader: () -> PackedGlyph?): MissingGlyphAsset?

/**
 * 将 `PackedGlyph` 的 4-bit 灰度字节数组（每字节 2 像素，高 4 位在前，0=黑、15=白）
 * 解包为 ARGB_8888 并转换为透明抗锯齿墨迹蒙版像素数组。
 */
internal fun packedGray4ToInkMaskPixels(gray4: ByteArray, width: Int, height: Int): IntArray {
    val total = width * height
    val pixels = IntArray(total)
    for (i in 0 until total) {
        val byteIdx = i ushr 1
        if (byteIdx >= gray4.size) {
            pixels[i] = 0xFFFFFFFF.toInt()
            continue
        }
        val b = gray4[byteIdx].toInt() and 0xFF
        val q = if ((i and 1) == 0) (b ushr 4) else (b and 0x0F)
        val lum = q * 17
        pixels[i] = (0xFF shl 24) or (lum shl 16) or (lum shl 8) or lum
    }
    convertToInkMaskPixels(pixels, width, height)
    return pixels
}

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
