package org.xadfz.xianzhi.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 视觉体系（源自 Stitch Option 3）：学术期刊编辑风 · 雪花白 · 墨 · 牛津靛蓝
 * - 浅色（期刊）：冷调雪花白底 (#F5F6F8)、左侧栏 (#ECEEF2)、纯白卡片 (#FFFFFF)、炭墨正文 (#18181B)、牛津靛蓝 (#1E3A8A)
 * - 深色（档案）：深石板底 (#0F1115)、深色侧栏 (#161920)、微抬卡片 (#1B1F27)、柔白正文 (#E4E4E7)、柔和靛蓝 (#818CF8)
 * - 强调层级靠双线报头、1dp 极细分割线与利落小圆角（4dp/6dp）建立，无厚重阴影
 */

@Immutable
data class XianzhiExtendedColors(
    val highlightBackground: Color,
    val onHighlight: Color,
    val railBackground: Color,
)

private val LightExtendedColors = XianzhiExtendedColors(
    highlightBackground = Color(0xFFDBEAFE),
    onHighlight = Color(0xFF1E3A8A),
    railBackground = Color(0xFFECEEF2),
)

private val DarkExtendedColors = XianzhiExtendedColors(
    highlightBackground = Color(0xFF1E3A5F),
    onHighlight = Color(0xFFE0E7FF),
    railBackground = Color(0xFF161920),
)

val LocalXianzhiColors = staticCompositionLocalOf { LightExtendedColors }

/** 当前生效的正文/内容字体：开启全字库时为内置 Noto Sans SC + Plangothic，关闭时为系统默认无衬线 */
val LocalBodyFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.SansSerif }

// ---------- 浅色：学术期刊（Alabaster & Oxford Indigo） ----------
private val LightColors = lightColorScheme(
    primary = Color(0xFF1E3A8A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEEF2FF),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF475569),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF1E293B),
    background = Color(0xFFF5F6F8),
    onBackground = Color(0xFF18181B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF18181B),
    surfaceVariant = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFF52525B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F3F6),
    surfaceContainer = Color(0xFFECEEF2),
    surfaceContainerHigh = Color(0xFFE4E7EC),
    surfaceContainerHighest = Color(0xFFD8DCE3),
    outline = Color(0xFFD4D4D8),
    outlineVariant = Color(0xFFE4E4E7),
    error = Color(0xFFB91C1C),
    onError = Color(0xFFFFFFFF),
)

// ---------- 深色：深色档案夜读 ----------
private val DarkColors = darkColorScheme(
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF0F172A),
    primaryContainer = Color(0xFF1E2A4A),
    onPrimaryContainer = Color(0xFFC7D2FE),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF262C38),
    onSecondaryContainer = Color(0xFFE2E8F0),
    background = Color(0xFF0F1115),
    onBackground = Color(0xFFE4E4E7),
    surface = Color(0xFF1B1F27),
    onSurface = Color(0xFFE4E4E7),
    surfaceVariant = Color(0xFF20252F),
    onSurfaceVariant = Color(0xFFA1A1AA),
    surfaceContainerLowest = Color(0xFF0B0D11),
    surfaceContainerLow = Color(0xFF161920),
    surfaceContainer = Color(0xFF20252F),
    surfaceContainerHigh = Color(0xFF272D38),
    surfaceContainerHighest = Color(0xFF313846),
    outline = Color(0xFF3F4552),
    outlineVariant = Color(0xFF2A2F3A),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
)

private val Serif = FontFamily.Serif

private fun buildTypography(bodyFont: FontFamily, headingFont: FontFamily): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = headingFont, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 38.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = headingFont, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 34.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = headingFont, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = headingFont, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = headingFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = bodyFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(fontFamily = bodyFont, fontSize = 16.sp, lineHeight = 28.sp),
    bodyMedium = TextStyle(fontFamily = bodyFont, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = bodyFont, fontSize = 13.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

private val XianzhiShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

@Composable
fun XianzhiTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useFullCjkFont: Boolean = true,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val bodyFont = if (useFullCjkFont) fullCjkFontFamily() else FontFamily.SansSerif
    val headingFont = if (useFullCjkFont) fullCjkFontFamily() else Serif
    val typography = androidx.compose.runtime.remember(bodyFont, headingFont) {
        buildTypography(bodyFont, headingFont)
    }
    CompositionLocalProvider(
        LocalXianzhiColors provides if (dark) DarkExtendedColors else LightExtendedColors,
        LocalBodyFontFamily provides bodyFont,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = typography,
            shapes = XianzhiShapes,
            content = content,
        )
    }
}

/**
 * 宽屏阅读舒适边距：正文/列表内容最大宽度 [maxContent]，
 * 超出后左右自动留白并居中（桌面大窗、平板横屏适配）。
 */
fun BoxWithConstraintsScope.comfortableSidePadding(
    maxContent: Dp = 960.dp,
    min: Dp = 16.dp,
): Dp =
    if (maxWidth > maxContent + min * 2) {
        ((maxWidth - maxContent) / 2).coerceAtLeast(min)
    } else {
        min
    }

/** 宽屏判定阈值：达到后用固定左侧导航栏替代底部栏 */
val RailBreakpoint = 860.dp
