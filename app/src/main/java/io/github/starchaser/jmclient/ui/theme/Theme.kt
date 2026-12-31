package io.github.starchaser.jmclient.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/** 主题模式：跟随系统 / 强制深色 / 强制浅色 */
enum class ThemeMode { System, Light, Dark }

/**
 * 语义色槽。
 *
 * material3 的 colorScheme 没有「成功/警告/信息」这三个位置，
 * 直接在业务代码里写死色值会让夜间模式漏改。
 * 统一走这里，切换主题时自动跟随。
 */
data class StatusColors(
    val positive: androidx.compose.ui.graphics.Color,
    val caution: androidx.compose.ui.graphics.Color,
    val info: androidx.compose.ui.graphics.Color,
    /** 强调色文字（白底上的琥珀字） */
    val accentInk: androidx.compose.ui.graphics.Color,
    /** 强调色浅底（选中项背景） */
    val accentWash: androidx.compose.ui.graphics.Color,
    /** 文字三级 */
    val textTertiary: androidx.compose.ui.graphics.Color,
    /** 分隔线 */
    val hairline: androidx.compose.ui.graphics.Color,
)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(
        positive = Positive,
        caution = Caution,
        info = Info,
        accentInk = AmberInk,
        accentWash = AmberWash,
        textTertiary = TextTertiary,
        hairline = Warm200,
    )
}

private val LightStatus = StatusColors(
    positive = Positive,
    caution = Caution,
    info = Info,
    accentInk = AmberInk,
    accentWash = AmberWash,
    textTertiary = TextTertiary,
    hairline = Warm200,
)

private val DarkStatus = StatusColors(
    positive = PositiveDark,
    caution = CautionDark,
    info = InfoDark,
    accentInk = Amber,
    accentWash = AmberDeep,
    textTertiary = TextTertiaryDark,
    hairline = Warm900,
)

/** 圆角刻度：卡片 16，控件 12，芯片 8，封面内角 12。 */
private val AppShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
)

private val AppTypography = Typography().let { base ->
    // 中文界面下把字阶整体收一点，避免标题过大挤压两列网格
    base.copy(
        // 27.1 五级视觉字阶：页面标题 26 / 区块标题 18 / 正文 15 / 小标题 14 / 辅助说明 12
        displaySmall = base.displaySmall.copy(fontSize = 32.sp, lineHeight = 40.sp),
        headlineLarge = base.headlineLarge.copy(fontSize = 28.sp, lineHeight = 36.sp),
        headlineMedium = base.headlineMedium.copy(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black),
        headlineSmall = base.headlineSmall.copy(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold),
        titleLarge = base.titleLarge.copy(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontSize = 16.sp, lineHeight = 24.sp),
        titleSmall = base.titleSmall.copy(fontSize = 14.sp, lineHeight = 20.sp),
        bodyLarge = base.bodyLarge.copy(fontSize = 15.sp, lineHeight = 23.sp),
        bodyMedium = base.bodyMedium.copy(fontSize = 14.sp, lineHeight = 22.sp),
        bodySmall = base.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 19.sp),
        labelLarge = base.labelLarge.copy(fontSize = 14.sp, lineHeight = 20.sp),
        labelMedium = base.labelMedium.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
        labelSmall = base.labelSmall.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
    )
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
        LocalStatusColors provides if (dark) DarkStatus else LightStatus
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
