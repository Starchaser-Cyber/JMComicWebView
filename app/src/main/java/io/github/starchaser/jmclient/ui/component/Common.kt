package io.github.starchaser.jmclient.ui.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.ui.theme.LocalReduceMotion
import io.github.starchaser.jmclient.ui.theme.MotionTokens
import io.github.starchaser.jmclient.ui.theme.LocalStatusColors

/**
 * 封面/头像统一组件：带 Referer + UA（防盗链），失败时显示占位。
 * 统一走 data/image/Scrambler.kt 的 JmImage 管线（勿换 Coil 3，Bitmap 池复用曾触发闪退）。
 */
@Composable
fun JmCover(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onError: (() -> Unit)? = null,
) {
    if (url.isNullOrBlank()) {
        if (onError != null) {
            androidx.compose.runtime.LaunchedEffect(Unit) { onError() }
        }
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest))
        return
    }
    io.github.starchaser.jmclient.data.image.JmAsyncImage(
        url = url,
        scrambleId = "",
        aid = "",
        contentScale = contentScale,
        contentDescription = contentDescription,
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
        onError = onError,
    )
}

/**
 * Material 3 专辑卡片：无额外外框卡片包裹，封面 12dp 圆角 + 干净标题/副标题，
 * 触控热区覆盖整张卡（封面+标题），按压反馈继承 M3 state layer。
 */
@Composable
fun AlbumCard(
    album: Album,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onCoverFailed: (() -> Unit)? = null,
    rankBadge: String? = null,
) {
    Column(modifier.fillMaxWidth()) {
        Surface(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(3f / 4.2f).clip(MaterialTheme.shapes.medium)) {
                CoverImage(
                    url = album.cover,
                    description = album.title,
                    onError = onCoverFailed,
                    shared = true,
                    albumId = album.id,
                )
                if (!rankBadge.isNullOrBlank()) {
                    Surface(
                        color = if (rankBadge.removePrefix("#").toIntOrNull() in 1..3) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        contentColor = if (rankBadge.removePrefix("#").toIntOrNull() in 1..3) MaterialTheme.colorScheme.onPrimary
                                       else MaterialTheme.colorScheme.onSurface,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                    ) {
                        Text(
                            rankBadge,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Surface(onClick = onClick, color = Color.Transparent) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = album.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val rawSub = album.updateText
                val cleanUpdate = rawSub?.takeIf { it.isNotBlank() && it != "更新" && it != "最新" && it.length > 2 }
                val sub = cleanUpdate ?: album.category ?: album.author
                if (!sub.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 横向小卡：保留给需要横向浏览的位置。 */
@Composable
fun AlbumCardSmall(
    album: Album,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onCoverFailed: (() -> Unit)? = null,
) {
    Column(modifier.width(112.dp)) {
        Surface(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(3f / 4.2f)) {
                CoverImage(url = album.cover, description = album.title, onError = onCoverFailed, shared = false, albumId = album.id)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = album.title,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clickableNoRipple(onClick),
        )
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(Modifier)

@Composable
private fun CoverImage(
    url: String?,
    description: String?,
    onError: (() -> Unit)?,
    shared: Boolean,
    albumId: String,
) {
    val mod = Modifier
        .fillMaxSize()
        .let { if (shared) it.io_sharedCoverModifier(albumId) else it }
    if (!url.isNullOrBlank()) {
        JmCover(url = url, contentDescription = description, modifier = mod, onError = onError)
    } else {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(
                    listOf(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.surfaceContainerHighest)
                )
            )
        )
    }
}

@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    corner: Dp = 8.dp,
) {
    val reduce = LocalReduceMotion.current
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = if (reduce) 0.7f else 0.45f,
        targetValue = if (reduce) 0.7f else 0.9f,
        animationSpec = infiniteRepeatable(animation = tween(900), repeatMode = RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha))
    )
}

@Composable
fun AlbumCardSkeleton(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        SkeletonBlock(Modifier.fillMaxWidth().aspectRatio(3f / 4.2f), corner = 12.dp)
        Spacer(Modifier.height(8.dp))
        SkeletonBlock(Modifier.fillMaxWidth().height(14.dp), corner = 4.dp)
        Spacer(Modifier.height(4.dp))
        SkeletonBlock(Modifier.fillMaxWidth(0.65f).height(12.dp), corner = 4.dp)
    }
}

@Composable
fun SkeletonGrid(
    rows: Int = 2,
    columns: Int = 3,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(columns) {
                    Box(Modifier.weight(1f)) { AlbumCardSkeleton() }
                }
            }
        }
    }
}

@Composable
fun SkeletonHome(
    sections: Int = 3,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        repeat(sections) {
            Column {
                SkeletonBlock(Modifier.padding(start = 16.dp).width(96.dp).height(20.dp), corner = 4.dp)
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(3) {
                        Box(Modifier.width(108.dp)) { AlbumCardSkeleton() }
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier, text: String = "加载中") {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun ErrorBox(
    error: AppError,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit,
    onOpenWeb: (() -> Unit)? = null,
) {
    Box(modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(36.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = error.message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = when (error) {
                    is AppError.Cloudflare -> "站点要求人机验证，打开网页完成后回来重试。"
                    is AppError.Offline -> "检查网络或代理后重试。"
                    is AppError.Timeout -> "站点响应太慢，稍后再试。"
                    is AppError.Http -> "站点服务端异常，稍后再试。"
                    is AppError.Parse -> "站点页面结构变了，升级客户端后重试。"
                    is AppError.LoginExpired -> "重新登录后继续。"
                    is AppError.NotLoggedIn -> "登录后才有这个功能。"
                    else -> "重试一次通常能好。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            Button(onClick = onRetry) { Text("重试") }
            if (onOpenWeb != null && error is AppError.Cloudflare) {
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.TextButton(onClick = onOpenWeb) { Text("打开网页完成验证") }
            }
        }
    }
}

@Composable
fun EmptyBox(
    text: String = "这里还没有内容",
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                OutlinedButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

@Composable
fun EndOfList(modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "已经到底了",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Material 3 区块标题：titleMedium 强调 + 右侧「查看更多」文字动作 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (action != null && onAction != null) {
            androidx.compose.material3.TextButton(
                onClick = onAction,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(text = action, style = MaterialTheme.typography.labelLarge)
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** M3 提示条：放在榜单说明、补齐说明等位置 */
@Composable
fun InfoNoteBox(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp).padding(top = 1.dp),
            )
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun accentInkColor(): Color = LocalStatusColors.current.accentInk

@Composable
private fun Modifier.io_sharedCoverModifier(albumId: String): Modifier =
    io.github.starchaser.jmclient.ui.motion.albumCoverSharedElementOrSelf(this, albumId)
