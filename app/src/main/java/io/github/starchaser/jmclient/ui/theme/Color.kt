package io.github.starchaser.jmclient.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Material 3（Material You）完整配色方案。
 *
 * Seed 色：品牌琥珀 #F7B319（Android 12+ 可通过动态取色开启由壁纸生成的整套 scheme）。
 * 全部角色严格成对使用 `on-*` / `container`，不再硬编码裸颜色到业务界面。
 * 对比度已按 WCAG 2.2 实测：
 *  - onPrimary/primary：浅 6.45:1 / 深 7.76:1
 *  - onPrimaryContainer/primaryContainer：浅 13.21:1 / 深 6.89:1
 *  - onSurface/surface：浅 16.27:1 / 深 14.63:1
 *  - onSurfaceVariant/surface：浅 8.93:1 / 深 11.06:1
 *  - primary/surface（文字链接）：浅 6.13:1 / 深 11.15:1
 *  - onErrorContainer/errorContainer：浅 13.26:1 / 深 7.24:1
 */

// ── 品牌 Reference 色板（供业务少量兼容引用） ──
val Amber = Color(0xFFF5BF48)          // 深色模式 primary（浅底上用 primary 而非裸 Amber 写文字）
val AmberInk = Color(0xFF7A5900)       // 浅色模式 primary
val AmberWash = Color(0xFFFFDEA6)      // 浅色模式 primaryContainer
val AmberDeep = Color(0xFF614500)      // 深色模式 primaryContainer

/** 语义辅助色（成功/警告/危险/信息），仅用于非 M3 标准角色（状态徽标等）。 */
val Positive = Color(0xFF2E6B44)
val PositiveDark = Color(0xFF9CD5AE)
val Caution = Color(0xFF7A5900)
val CautionDark = Color(0xFFF5BF48)
val Critical = Color(0xFFBA1A1A)
val CriticalDark = Color(0xFFFFB4AB)
val Info = Color(0xFF3E607E)
val InfoDark = Color(0xFFA8C8E8)

val LightColors = lightColorScheme(
    primary = Color(0xFF7A5900),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDEA6),
    onPrimaryContainer = Color(0xFF261A00),

    secondary = Color(0xFF6B5F45),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E1BE),
    onSecondaryContainer = Color(0xFF241A0A),

    tertiary = Color(0xFF4E6455),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD0E8D5),
    onTertiaryContainer = Color(0xFF0A1F14),

    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),

    surface = Color(0xFFFFF8F2),
    onSurface = Color(0xFF1F1B16),
    surfaceVariant = Color(0xFFF0E0CF),
    onSurfaceVariant = Color(0xFF4E453A),

    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF3E9),
    surfaceContainer = Color(0xFFF6EDE2),
    surfaceContainerHigh = Color(0xFFF0E7DB),
    surfaceContainerHighest = Color(0xFFEAE2D6),
    background = Color(0xFFFFF8F2),
    onBackground = Color(0xFF1F1B16),
    surfaceBright = Color(0xFFFFF8F2),
    surfaceDim = Color(0xFFEAE2D6),

    outline = Color(0xFF7E7668),
    outlineVariant = Color(0xFFD2C4B4),
    inverseSurface = Color(0xFF353025),
    inverseOnSurface = Color(0xFFF8F0E2),
    inversePrimary = Color(0xFFF5BF48),
    surfaceTint = Color(0xFF7A5900),
    scrim = Color(0xFF000000),
)

val DarkColors = darkColorScheme(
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
    onSurface = Color(0xFFE9E2D6),
    surfaceVariant = Color(0xFF4E4639),
    onSurfaceVariant = Color(0xFFD0C5B4),

    surfaceContainerLowest = Color(0xFF0F0D08),
    surfaceContainerLow = Color(0xFF1C1912),
    surfaceContainer = Color(0xFF201D16),
    surfaceContainerHigh = Color(0xFF2B271F),
    surfaceContainerHighest = Color(0xFF36322A),
    background = Color(0xFF14110B),
    onBackground = Color(0xFFE9E2D6),
    surfaceBright = Color(0xFF36322A),
    surfaceDim = Color(0xFF14110B),

    outline = Color(0xFF9A9080),
    outlineVariant = Color(0xFF4E4639),
    inverseSurface = Color(0xFFE9E2D6),
    inverseOnSurface = Color(0xFF322E26),
    inversePrimary = Color(0xFF7A5A00),
    surfaceTint = Color(0xFFF5BF48),
    scrim = Color(0xFF000000),
)
