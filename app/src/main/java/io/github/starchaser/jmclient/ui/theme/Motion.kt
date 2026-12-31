package io.github.starchaser.jmclient.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全局动效基础设施（27.1 视觉物理系统）。
 *
 * 统一弹簧参数，禁止页面散落写死 tween 时长；支持「减少动画」全局降级。
 */
object MotionTokens {
    /** 按压回弹：阻尼 0.72、刚度 420（像橡皮筋轻弹回原位） */
    val PressSpring: SpringSpec<Float> = spring(dampingRatio = 0.72f, stiffness = 420f)
    /** 选择器滑块/分段弹簧：带轻微过冲 */
    val SelectionSpring: SpringSpec<Float> = spring(dampingRatio = 0.72f, stiffness = 260f)
    /** 共享元素飞行弹簧：稳而不弹飞 */
    val SharedFlightSpring: SpringSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 340f)
    /** 图标/收藏弹性缩放 */
    val PopSpring: SpringSpec<Float> = spring(dampingRatio = 0.52f, stiffness = 520f)
    /** 高度平滑过渡（阅读器占位图高度过渡用） */
    val HeightSpring: SpringSpec<Dp> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f)
}

/** 「减少动画」状态由 MainActivity 通过 CompositionLocalProvider 下发 */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean = LocalReduceMotion.current

/** 触觉分级：只用在确认和重要动作，绝不每滑一下都震 */
object Haptics {
    val Tick: HapticFeedbackType = HapticFeedbackType.KeyboardTap       // 轻触（切换/开关）
    val Confirm: HapticFeedbackType = HapticFeedbackType.LongPress      // 中等确认（收藏/长按保存）
    val Boundary: HapticFeedbackType = HapticFeedbackType.LongPress     // 边界提醒
}

/**
 * 弹簧按压反馈 Modifier：按下缩到 0.96，松手弹簧回弹，附带轻触震动。
 * reduceMotion 开启时禁用缩放，仅保留透明淡入。
 */
fun Modifier.pressSpring(
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
    haptic: Boolean = true,
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion && enabled) pressedScale else 1f,
        animationSpec = MotionTokens.PressSpring,
        label = "pressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                if (haptic) haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
            },
        )
}
