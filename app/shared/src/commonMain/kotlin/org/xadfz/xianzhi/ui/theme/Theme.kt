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
 * 视觉体系（源自 Stitch DESIGN.md）：宣纸 · 墨 · 朱砂
 * - 浅色（宣纸）：暖白宣纸底 (#FBF8F1)、卡片纯宣 (#FFFDF9)、松烟墨正文 (#1E1B18)、克制朱砂 (#8F241D)
 * - 深色（夜读）：暖调近墨底 (#171614)、浅墨卡片 (#24221E)、柔白正文 (#EAE4D9)、降饱和朱砂 (#E57A70)
 * - 强调层级靠纸色阶与 1dp 细线建立，避免厚重阴影与噪点控件
 */

@Immutable
data class XianzhiExtendedColors(
    val highlightBackground: Color,
    val onHighlight: Color,
    val railBackground: Color,
)

private val LightExtendedColors = XianzhiExtendedColors(
    highlightBackground = Color(0xFFFCEFC7),
    onHighlight = Color(0xFF2B1E08),
    railBackground = Color(0xFFF6F1E6),
)

private val DarkExtendedColors = XianzhiExtendedColors(
    highlightBackground = Color(0xFF4A3B14),
    onHighlight = Color(0xFFF9E8B2),
    railBackground = Color(0xFF1D1B18),
)

val LocalXianzhiColors = staticCompositionLocalOf { LightExtendedColors }

/** 当前生效的正文/内容字体：开启全字库时为内置 Noto Sans SC + Plangothic，关闭时为系统默认无衬线 */
val LocalBodyFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.SansSerif }

// ---------- 浅色：宣纸 ----------
private val LightColors = lightColorScheme(
    primary = Color(0xFF8F241D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF9E4E1),
    onPrimaryContainer = Color(0xFF6B1610),
    secondary = Color(0xFF665B4E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFECE4D7),
    onSecondaryContainer = Color(0xFF3D352C),
    background = Color(0xFFFBF8F1),
    onBackground = Color(0xFF1E1B18),
    surface = Color(0xFFFFFDF9),
    onSurface = Color(0xFF1E1B18),
    surfaceVariant = Color(0xFFEFE8DA),
    onSurfaceVariant = Color(0xFF5C554B),
    surfaceContainerLowest = Color(0xFFFFFDF9),
    surfaceContainerLow = Color(0xFFF6F1E6),
    surfaceContainer = Color(0xFFEFE8DA),
    surfaceContainerHigh = Color(0xFFE7DFCE),
    surfaceContainerHighest = Color(0xFFDFD5C2),
    outline = Color(0xFF8C8376),
    outlineVariant = Color(0xFFDDD4C4),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
)

// ---------- 深色：夜读 ----------
private val DarkColors = darkColorScheme(
    primary = Color(0xFFE57A70),
    onPrimary = Color(0xFF3B0A07),
    primaryContainer = Color(0xFF5C1813),
    onPrimaryContainer = Color(0xFFFFDAD5),
    secondary = Color(0xFFC9BEB0),
    onSecondary = Color(0xFF332C24),
    secondaryContainer = Color(0xFF403930),
    onSecondaryContainer = Color(0xFFEAE4D9),
    background = Color(0xFF171614),
    onBackground = Color(0xFFEAE4D9),
    surface = Color(0xFF24221E),
    onSurface = Color(0xFFEAE4D9),
    surfaceVariant = Color(0xFF2D2A25),
    onSurfaceVariant = Color(0xFFA8A095),
    surfaceContainerLowest = Color(0xFF12110F),
    surfaceContainerLow = Color(0xFF1D1B18),
    surfaceContainer = Color(0xFF24221E),
    surfaceContainerHigh = Color(0xFF2D2A25),
    surfaceContainerHighest = Color(0xFF37332D),
    outline = Color(0xFF7A7267),
    outlineVariant = Color(0xFF33302B),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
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
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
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
