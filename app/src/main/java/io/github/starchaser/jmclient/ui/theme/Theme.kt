package io.github.starchaser.jmclient.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** 主题模式：跟随系统 / 强制深色 / 强制浅色 */
enum class ThemeMode { System, Light, Dark }

/**
 * MaterialTheme.colorScheme 之外的辅助语义槽。
 * 所有槽位都从当前 ColorScheme 映射，避免业务写死颜色导致深色漏改。
 */
data class StatusColors(
    val positive: Color,
    val caution: Color,
    val info: Color,
    val accentInk: Color,
    val accentWash: Color,
    val textTertiary: Color,
    val hairline: Color,
)

private fun statusColorsFor(dark: Boolean): StatusColors {
    val s = if (dark) DarkColors else LightColors
    return StatusColors(
        positive = if (dark) PositiveDark else Positive,
        caution = if (dark) CautionDark else Caution,
        info = if (dark) InfoDark else Info,
        accentInk = s.primary,
        accentWash = s.primaryContainer,
        textTertiary = s.onSurfaceVariant,
        hairline = s.outlineVariant,
    )
}

val LocalStatusColors = staticCompositionLocalOf { statusColorsFor(false) }

/** Material 3 形状刻度：extraSmall 4 / small 8 / medium 12 / large 16 / extraLarge 28 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Material 3 基线 15 档字阶（Roboto + 系统中文字体回退） */
private val AppTypography = Typography()

private val ReaderDarkColors = darkColorScheme(
    primary = Color(0xFFF5BF48),
    onPrimary = Color(0xFF3F2E00),
    primaryContainer = Color(0xFF614500),
    onPrimaryContainer = Color(0xFFFFDEA6),
    secondary = Color(0xFFD6C5A5),
    onSecondary = Color(0xFF3A301A),
    secondaryContainer = Color(0xFF524630),
    onSecondaryContainer = Color(0xFFF3E1BE),
    tertiary = Color(0xFFB4CCC0),
    onTertiary = Color(0xFF1E3529),
    tertiaryContainer = Color(0xFF344D3F),
    onTertiaryContainer = Color(0xFFD0E8D5),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    surface = Color(0xFF14110B),
    onSurface = Color(0xFFEFE9DD),
    surfaceVariant = Color(0xFF4B4336),
    onSurfaceVariant = Color(0xFFBDB3A2),
    surfaceContainerLowest = Color(0xFF0D0B07),
    surfaceContainerLow = Color(0xFF15120D),
    surfaceContainer = Color(0xFF1C1811),
    surfaceContainerHigh = Color(0xFF2A2519),
    surfaceContainerHighest = Color(0xFF383125),
    background = Color(0xFF070604),
    onBackground = Color(0xFFEFE9DD),
    surfaceBright = Color(0xFF383125),
    surfaceDim = Color(0xFF070604),
    outline = Color(0xFF978D7E),
    outlineVariant = Color(0xFF4B4336),
    inverseSurface = Color(0xFFEFE9DD),
    inverseOnSurface = Color(0xFF322E26),
    inversePrimary = Color(0xFF7A5A00),
    surfaceTint = Color(0xFFF5BF48),
    scrim = Color(0xFF000000),
)

/**
 * 阅读器弹层专用主题（纯黑琥珀深色方案），
 * 保证阅读设置/目录里的 FilterChip、Switch、Slider 等 M3 组件选中态与暗色背景匹配。
 */
@Composable
fun ReaderTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalStatusColors provides statusColorsFor(true)) {
        MaterialTheme(
            colorScheme = ReaderDarkColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

@Composable
fun JmTheme(
    mode: ThemeMode = ThemeMode.System,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(
        LocalStatusColors provides statusColorsFor(dark)
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
