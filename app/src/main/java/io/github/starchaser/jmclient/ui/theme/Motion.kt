package io.github.starchaser.jmclient.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 标准动效 token（时长 + 缓动）。
 *
 * 原则：
 *  - 页面转场一律用短促 decelerate / accelerate 曲线，不用带弹跳的弹簧做整页缩放（会晕、会重影）；
 *  - 退场比进场更快更轻（约 70% 时长）；
 *  - 弹簧只保留给极小的局部形变（高度收敛），阻尼接近 1，无过冲。
 */
object MotionTokens {
    // 时长（ms）
    const val DURATION_MICRO = 100
    const val DURATION_SHORT = 150
    const val DURATION_EXIT = 180
    const val DURATION_MEDIUM = 260
    const val DURATION_ENTER = 280

    // 缓动（M3 standard / emphasized）
    val EasingStandard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EasingDecelerate: Easing = CubicBezierEasing(0f, 0f, 0f, 1f)
    val EasingAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 1f, 1f)
    val EasingEmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    // 兼容保留：无过冲的微小高度/局部形变弹簧
    val PressSpring: SpringSpec<Float> = spring(dampingRatio = 1f, stiffness = 600f)
    val HeightSpring: SpringSpec<Dp> = spring(dampingRatio = 1f, stiffness = 420f)

    fun <T> enterTween(duration: Int = DURATION_ENTER) = tween<T>(durationMillis = duration, easing = EasingEmphasizedDecelerate)
    fun <T> standardTween(duration: Int = DURATION_MEDIUM) = tween<T>(durationMillis = duration, easing = EasingStandard)
    fun <T> exitTween(duration: Int = DURATION_EXIT) = tween<T>(durationMillis = duration, easing = EasingAccelerate)
}

/** 「减少动画」状态由 MainActivity 通过 CompositionLocalProvider 下发 */
val LocalReduceMotion = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean = LocalReduceMotion.current

/** 读取系统「移除动画」设置（开发者选项里 Animator duration scale = 0） */
fun isSystemReduceMotion(context: Context): Boolean {
    return try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (_: Throwable) {
        false
    }
}
