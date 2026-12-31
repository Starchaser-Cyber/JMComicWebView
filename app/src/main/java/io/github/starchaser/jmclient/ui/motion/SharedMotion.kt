package io.github.starchaser.jmclient.ui.motion

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 封面共享元素转场封装（Compose 官方 SharedTransitionLayout）。
 *
 * 设计原则：
 *  - 只有当前可见页面才由上层提供 non-null 的 SharedTransitionScope，后台保位页面不挂 sharedElement，
 *    杜绝「同一时刻两个可见节点同 key」导致的 Compose 崩溃。
 *  - reduceMotion 开启时不挂 sharedElement，自动退化为纯淡入。
 */
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

@Composable
fun SharedMotionProvider(
    sharedScope: SharedTransitionScope?,
    animScope: AnimatedVisibilityScope?,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalSharedScope provides sharedScope,
        LocalAnimatedVisibilityScope provides animScope,
        content = content,
    )
}

/**
 * 修饰封面为共享元素（key = album cover id）。
 * 若上层未提供共享 scope（如后台 Tab 或阅读器内部）则原样返回 Modifier。
 */
@Composable
fun albumCoverSharedElementOrSelf(base: Modifier, albumId: String): Modifier {
    val shared = LocalSharedScope.current
    val anim = LocalAnimatedVisibilityScope.current
    val reduce = io.github.starchaser.jmclient.ui.theme.LocalReduceMotion.current
    if (shared != null && anim != null && !reduce) {
        return with(shared) {
            base.sharedElement(
                sharedContentState = rememberSharedContentState(key = "cover_album_$albumId"),
                animatedVisibilityScope = anim,
            )
        }
    }
    return base
}
