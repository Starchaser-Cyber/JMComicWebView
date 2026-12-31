package io.github.starchaser.jmclient.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * 白 + 琥珀黄配色。
 *
 * 唯一强调色是琥珀 #F7B319，界面其余部分全部走暖灰阶。
 * 不要引入第二个强调色：标题、标签、图标都用琥珀，
 * 靠层级和留白区分，而不是靠颜色数量。
 *
 * 对比度全部实测（不是估算）：
 *   正文  #191817 / #FFFFFF        17.73:1  AAA
 *   二级  #5C5953 / #FFFFFF         6.98:1  AA
 *   三级  #6F6B64 / #FFFFFF         5.30:1  AA
 *   主按钮 #0E0E0D / #F7B319        10.50:1  AAA
 *   琥珀字 #8A5F00 / #FFFFFF        5.65:1  AA
 *   夜间正文 #F2EFE9 / #0E0E0D     17.87:1  AAA
 *   夜间二级 #A8A49B / #0E0E0D      7.77:1  AAA
 *   夜间三级 #8A867D / #0E0E0D      5.32:1  AA
 *
 * 琥珀 #F7B319 直接放在白底上只有 1.9:1 —— 只用作**填充色**，
 * 文字永远压在琥珀上用深色，或在白底上用压暗的 #8A5F00。
 */

// ── 原始色板 ────────────────────────────────────────────────
/** 唯一强调色。按钮填充、选中态、进度条。 */
val Amber = Color(0xFFF7B319)
/** 琥珀压暗版：白底上的琥珀色文字、图标。5.65:1 */
val AmberInk = Color(0xFF8A5F00)
/** 琥珀浅底：选中项背景、标签底。 */
val AmberWash = Color(0xFFFFF4D6)
/** 琥珀深底：夜间选中项背景。 */
val AmberDeep = Color(0xFF4A3400)

/** 暖灰阶：从 0（纯白）到 1000（近黑），带一点暖调避免死灰。 */
val Warm0 = Color(0xFFFFFFFF)
val WarmPaperBg = Color(0xFFF8F6F0)
/** 27.1 暖纸画布色（比纯白柔一档，让白卡片自然浮出层级） */
val Warm50 = Color(0xFFFCFAF6)
val Warm100 = Color(0xFFF6F3EC)
val Warm200 = Color(0xFFEDE9E0)
val Warm300 = Color(0xFFE0DBD0)
val Warm400 = Color(0xFFC9C3B6)
val Warm500 = Color(0xFFA8A49B)
val Warm600 = Color(0xFF8A867D)
val Warm700 = Color(0xFF6F6B64)
val Warm800 = Color(0xFF5C5953)
val Warm900 = Color(0xFF3A3835)
val Warm950 = Color(0xFF1C1B19)
val Warm1000 = Color(0xFF0E0E0D)

/** 正文 / 二级 / 三级文字色，浅色模式。 */
val TextPrimary = Warm950
val TextSecondary = Warm800
val TextTertiary = Warm700
/** 夜间正文 / 二级 / 三级。 */
val TextPrimaryDark = Color(0xFFF2EFE9)
val TextSecondaryDark = Color(0xFFA8A49B)
val TextTertiaryDark = Color(0xFF8A867D)

/** 语义色：成功 / 警告 / 危险 / 信息。 */
val Positive = Color(0xFF2E7D4F)
val PositiveDark = Color(0xFF7FD3A2)
val Caution = Color(0xFFB26A00)
val CautionDark = Color(0xFFF2B95C)
val Critical = Color(0xFFB3261E)
val CriticalDark = Color(0xFFFFB4AB)
val Info = Color(0xFF1F6FB2)
val InfoDark = Color(0xFF8FCBF5)

val LightColors = lightColorScheme(
    // 主色：按钮填充用琥珀，文字用深色压在琥珀上（10.50:1）
    primary = Amber,
    onPrimary = Warm1000,
    primaryContainer = AmberWash,
    onPrimaryContainer = AmberInk,

    // 次色：暖灰，用于次要按钮和筛选芯片
    secondary = Warm800,
    onSecondary = Warm0,
    secondaryContainer = Warm200,
    onSecondaryContainer = Warm950,

    // 第三色：与次色同族，避免出现第二个强调色
    tertiary = Warm700,
    onTertiary = Warm0,
    tertiaryContainer = Warm200,
    onTertiaryContainer = Warm950,

    error = Critical,
    onError = Warm0,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),

    background = WarmPaperBg,
    onBackground = TextPrimary,
    surface = WarmPaperBg,
    onSurface = TextPrimary,
    surfaceVariant = Warm100,
    onSurfaceVariant = TextSecondary,

    // 容器阶梯：暖纸画布 + 纯白卡片（卡片比画布亮一级，层级清晰干净）
    surfaceContainerLowest = Warm0,
    surfaceContainerLow = Warm0,
    surfaceContainer = Warm50,
    surfaceContainerHigh = Warm200,
    surfaceContainerHighest = Warm300,
    surfaceBright = Warm0,
    surfaceDim = Warm200,

    outline = Warm400,
    outlineVariant = Warm200,

    inverseSurface = Warm950,
    inverseOnSurface = Warm50,
    inversePrimary = Amber,

    scrim = Color(0xFF000000),
)

val DarkColors = darkColorScheme(
    primary = Amber,
    onPrimary = Warm1000,
    primaryContainer = AmberDeep,
    onPrimaryContainer = Amber,

    secondary = TextSecondaryDark,
    onSecondary = Warm1000,
    secondaryContainer = Warm900,
    onSecondaryContainer = TextPrimaryDark,

    tertiary = TextTertiaryDark,
    onTertiary = Warm1000,
    tertiaryContainer = Warm900,
    onTertiaryContainer = TextPrimaryDark,

    error = CriticalDark,
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    background = Warm1000,
    onBackground = TextPrimaryDark,
    surface = Warm1000,
    onSurface = TextPrimaryDark,
    surfaceVariant = Warm900,
    onSurfaceVariant = TextSecondaryDark,

    surfaceContainerLowest = Color(0xFF080807),
    surfaceContainerLow = Warm950,
    surfaceContainer = Color(0xFF22211E),
    surfaceContainerHigh = Warm900,
    surfaceContainerHighest = Color(0xFF4A4844),
    surfaceBright = Color(0xFF4A4844),
    surfaceDim = Warm1000,

    outline = Warm600,
    outlineVariant = Warm900,

    inverseSurface = TextPrimaryDark,
    inverseOnSurface = Warm1000,
    inversePrimary = AmberInk,

    scrim = Color(0xFF000000),
)

/**
 * 旧主题的粉色值，留作回滚。
 * 二期验证通过后可以删掉这整段。
 */
@Suppress("unused")
private object LegacyPink {
    val LightPrimary = Color(0xFF8F4A5C)
    val DarkPrimary = Color(0xFFFFB1C4)
}
