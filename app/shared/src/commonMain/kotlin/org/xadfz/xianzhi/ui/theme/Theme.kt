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
 * 视觉体系（源自 Stitch 方案二 · 学者多栏研究工作台）：
 * - 浅色（考据纸墨）：冷灰画布 (#F2F4F7)、侧栏浅灰 (#F8F9FB)、阅读纸面 (#FFFFFF)、
 *   墨青蓝主色 (#2C4A6E)、朱砂点缀 (#9E3E2B)、琥珀高亮 (#FEF3C7)
 * - 深色（夜读案头）：深靛灰底 (#111419)、侧栏深灰 (#151920)、阅读深纸 (#1B2028)、
 *   柔青蓝主色 (#7EA6D6)、柔朱砂 (#E07A68)、暗琥珀高亮 (#4B3B13)
 */

@Immutable
data class XianzhiExtendedColors(
    val highlightBackground: Color,
    val onHighlight: Color,
    val railBackground: Color,
    val paneBackground: Color,
    val toolbarBackground: Color,
    val subtleDivider: Color,
    val accentCinnabar: Color,
    val accentCinnabarContainer: Color,
)

private val LightExtendedColors = XianzhiExtendedColors(
    highlightBackground = Color(0xFFFEF3C7),
    onHighlight = Color(0xFF181C24),
    railBackground = Color(0xFFF8F9FB),
    paneBackground = Color(0xFFF8F9FB),
    toolbarBackground = Color(0xFFFFFFFF),
    subtleDivider = Color(0xFFECEFF4),
    accentCinnabar = Color(0xFF9E3E2B),
    accentCinnabarContainer = Color(0xFFFBECE9),
)

private val DarkExtendedColors = XianzhiExtendedColors(
    highlightBackground = Color(0xFF4B3B13),
    onHighlight = Color(0xFFFDE8A8),
    railBackground = Color(0xFF151920),
    paneBackground = Color(0xFF151920),
    toolbarBackground = Color(0xFF151920),
    subtleDivider = Color(0xFF242A35),
    accentCinnabar = Color(0xFFE07A68),
    accentCinnabarContainer = Color(0xFF3B221E),
)

val LocalXianzhiColors = staticCompositionLocalOf { LightExtendedColors }

/** 当前生效的正文/内容字体：开启全字库时为内置 Noto Sans SC + Plangothic，关闭时为系统默认无衬线 */
val LocalBodyFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.SansSerif }

// ---------- 浅色：考据工作台 ----------
private val LightColors = lightColorScheme(
    primary = Color(0xFF2C4A6E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9EFF6),
    onPrimaryContainer = Color(0xFF1C3554),
    secondary = Color(0xFF4D5566),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8ECF2),
    onSecondaryContainer = Color(0xFF252D3D),
    background = Color(0xFFF2F4F7),
    onBackground = Color(0xFF181C24),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181C24),
    surfaceVariant = Color(0xFFECEFF4),
    onSurfaceVariant = Color(0xFF4D5566),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F9FB),
    surfaceContainer = Color(0xFFECEFF4),
    surfaceContainerHigh = Color(0xFFE4E8F0),
    surfaceContainerHighest = Color(0xFFD9DFE9),
    outline = Color(0xFF5D6678),
    outlineVariant = Color(0xFFDFE3EA),
    error = Color(0xFF9E3E2B),
    onError = Color(0xFFFFFFFF),
)

// ---------- 深色：夜读案头 ----------
private val DarkColors = darkColorScheme(
    primary = Color(0xFF7EA6D6),
    onPrimary = Color(0xFF0D1B2A),
    primaryContainer = Color(0xFF213349),
    onPrimaryContainer = Color(0xFFD6E6FA),
    secondary = Color(0xFFA9B3C4),
    onSecondary = Color(0xFF1B212C),
    secondaryContainer = Color(0xFF28303E),
    onSecondaryContainer = Color(0xFFDCE2EC),
    background = Color(0xFF111419),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF1B2028),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF212731),
    onSurfaceVariant = Color(0xFF9AA4B4),
    surfaceContainerLowest = Color(0xFF0D1014),
    surfaceContainerLow = Color(0xFF151920),
    surfaceContainer = Color(0xFF212731),
    surfaceContainerHigh = Color(0xFF2A313E),
    surfaceContainerHighest = Color(0xFF343D4C),
    outline = Color(0xFF7B8699),
    outlineVariant = Color(0xFF2B3240),
    error = Color(0xFFE27C6A),
    onError = Color(0xFF3E120B),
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
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(20.dp),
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

/** 学者多栏研究工作台判定阈值：达到后启用三栏同屏「查·阅·记」工作台 */
val WorkbenchBreakpoint = 960.dp
