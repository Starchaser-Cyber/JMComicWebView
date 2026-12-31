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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.ui.theme.LocalStatusColors

/**
 * 封面/头像统一组件：带 Referer + UA（防盗链），失败时显示占位。
 *
 * **不要用 coil3.compose.AsyncImage**：Coil 3 的 bitmap 池会回收
 * 已经交给 Compose 节点的 Bitmap，详情页/首页重绘时命中已回收的图，
 * 直接抛 "Canvas: trying to use a recycled bitmap" 闪退（实测复现）。
 * 这里统一走 data/image/Scrambler.kt 的 JmImage 管线：
 * 同一个 OkHttp（带防盗链 header）+ 同一套永不 recycle 的缓存。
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
 * 封面卡片：两列栅格用。
 *
 * 层级只有三级：封面 → 标题 → 副标题。
 * 不加描边、不加阴影，封面本身是唯一的视觉重量。
 */
@Composable
fun AlbumCard(
    album: Album,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onCoverFailed: (() -> Unit)? = null,
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = io.github.starchaser.jmclient.ui.theme.LocalReduceMotion.current
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.96f else 1f,
        animationSpec = io.github.starchaser.jmclient.ui.theme.MotionTokens.PressSpring,
        label = "cardPress",
    )
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.padding(3.dp)) {
            CoverFrame(
                url = album.cover,
                description = album.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .io_sharedCoverModifier(album.id),
                category = album.category,
                categoryColor = album.categoryColor,
                onError = onCoverFailed,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = album.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            val sub = album.updateText ?: album.author
            if (!sub.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalStatusColors.current.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
    }
}

/** 横向小卡：首页分类横排用。 */
@Composable
fun AlbumCardSmall(
    album: Album,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onCoverFailed: (() -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.width(128.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(3.dp)) {
            CoverFrame(
                url = album.cover,
                description = album.title,
                modifier = Modifier.fillMaxWidth(),
                corner = 6.dp,
                category = album.category,
                categoryColor = album.categoryColor,
                onError = onCoverFailed,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = album.title,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * 3:4 封面框：统一圆角 + 统一的失败占位 + 右上角分类角标。
 *
 * 角标位置对齐官方 App 的 StyleSheet.listCategory：right 10 / top 12。
 * 底色优先用站点给的 inline background-color，没有就按分类名查官方调色板。
 */
@Composable
private fun CoverFrame(
    url: String?,
    description: String?,
    modifier: Modifier = Modifier,
    corner: androidx.compose.ui.unit.Dp = 6.dp,
    category: String? = null,
    categoryColor: String? = null,
    onError: (() -> Unit)? = null,
) {
    Box(
        modifier
            .aspectRatio(3f / 4f)
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        if (!url.isNullOrBlank()) {
            JmCover(
                url = url,
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = onError,
            )
        } else {
            // 无封面时用暖灰渐变，不用强调色，避免空白格看起来像选中态
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    )
                )
            )
        }
        if (!category.isNullOrBlank()) {
            CategoryBadge(
                text = category,
                colorHex = categoryColor,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 10.dp),
            )
        }
    }
}

/** 官方 App 的分类调色板（bundle 里出现的四个色值），站点没给颜色时兜底。 */
private val CATEGORY_COLORS = mapOf(
    "韓漫" to 0xFFFF7A00,
    "同人" to 0xFF027DB4,
    "單本" to 0xFF70B603,
    "短篇" to 0xFF6300BF,
    "其他類" to 0xFF8E8E8E,
    "English Manga" to 0xFF027DB4,
)

private fun parseHexColor(hex: String?): androidx.compose.ui.graphics.Color? {
    if (hex.isNullOrBlank()) return null
    return runCatching {
        val s = hex.removePrefix("#")
        val v = when (s.length) {
            3 -> s.map { it }.joinToString("") { "$it$it" }.toLong(16) or 0xFF000000L
            6 -> s.toLong(16) or 0xFF000000L
            8 -> s.toLong(16)
            else -> return null
        }
        androidx.compose.ui.graphics.Color(v)
    }.getOrNull()
}

@Composable
private fun CategoryBadge(
    text: String,
    colorHex: String?,
    modifier: Modifier = Modifier,
) {
    val bg = parseHexColor(colorHex)
        ?: androidx.compose.ui.graphics.Color(CATEGORY_COLORS[text] ?: 0xFFFF7A00)
    Box(
        modifier
            .clip(RoundedCornerShape(3.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = androidx.compose.ui.graphics.Color.White,
            maxLines = 1,
        )
    }
}

/**
 * 骨架屏占位。
 *
 * 比转圈更能撑住布局：卡片位置不跳，图片到位时不会整页重排。
 * 动画用 900ms 往返，幅度小，不抢注意力。
 */
@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    corner: androidx.compose.ui.unit.Dp = 8.dp,
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha))
    )
}

/**
 * AlbumCard 的骨架版本：几何与真实卡片逐像素一致。
 *
 * 真实卡片是 8dp 圆角 + 3dp 内边距 + 6dp 封面圆角 + 8dp/2dp 文字间距，
 * 骨架按同样的盒子排，图片到位时不会发生任何重排。
 */
@Composable
fun AlbumCardSkeleton(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(3.dp)) {
            SkeletonBlock(
                Modifier.fillMaxWidth().aspectRatio(3f / 4f),
                corner = 6.dp,
            )
            Spacer(Modifier.height(8.dp))
            SkeletonBlock(Modifier.fillMaxWidth().height(14.dp), corner = 3.dp)
            Spacer(Modifier.height(4.dp))
            SkeletonBlock(Modifier.fillMaxWidth(0.6f).height(10.dp), corner = 3.dp)
        }
    }
}

/**
 * 栅格骨架：三列，与 CategoryScreen 的真实网格同参数。
 *
 * 真实网格是 GridCells.Fixed(3) + 6dp 间距 + 6dp 内容边距，
 * 骨架用同一套数字，卡片落位时不跳。
 */
@Composable
fun SkeletonGrid(
    rows: Int = 2,
    columns: Int = 3,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(rows) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(columns) {
                    AlbumCardSkeleton(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * 首页骨架：SectionHeader + 一行横向小卡。
 *
 * 首页不是网格，是「标题 + 横排」的重复结构，
 * 用栅格骨架会让首屏出现一批永远不存在的三列卡片。
 */
@Composable
fun SkeletonHome(
    sections: Int = 3,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        repeat(sections) {
            Column {
                SkeletonBlock(
                    Modifier.padding(start = 12.dp).width(96.dp).height(18.dp),
                    corner = 4.dp,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(3) {
                        Column(Modifier.width(128.dp)) {
                            SkeletonBlock(
                                Modifier.fillMaxWidth().aspectRatio(3f / 4f),
                                corner = 6.dp,
                            )
                            Spacer(Modifier.height(6.dp))
                            SkeletonBlock(Modifier.fillMaxWidth().height(12.dp), corner = 3.dp)
                            Spacer(Modifier.height(4.dp))
                            SkeletonBlock(Modifier.fillMaxWidth(0.55f).height(12.dp), corner = 3.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier, text: String = "加载中") {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(32.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 错误态：先说发生了什么，再说下一步。
 * 主操作是「重试」，次要操作（打开网页过验证）用文字按钮，不抢主位。
 */
@Composable
fun ErrorBox(
    error: AppError,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit,
    onOpenWeb: (() -> Unit)? = null,
) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
                style = MaterialTheme.typography.bodySmall,
                color = LocalStatusColors.current.textTertiary,
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) { Text("重试") }
            if (onOpenWeb != null && error is AppError.Cloudflare) {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onOpenWeb) { Text("打开网页完成验证") }
            }
        }
    }
}

@Composable
fun EmptyBox(text: String = "这里还没有内容", modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalStatusColors.current.textTertiary,
        )
    }
}

/**
 * 列表底部「已经到底了」。
 *
 * 分类页滑到底后不再自动加载下一页，这里给出明确的终止反馈；
 * 想刷新只能回到顶部下拉。文字用三级灰，不抢内容。
 */
@Composable
fun EndOfList(modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "已经到底了",
            style = MaterialTheme.typography.labelMedium,
            color = LocalStatusColors.current.textTertiary,
        )
    }
}

/**
 * 分区标题 + 「查看更多」。
 *
 * 标题用 titleMedium 加粗，链接用强调色文字（不是琥珀底），
 * 避免页面上出现两个同等重量的琥珀块。
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(
                    text = action,
                    style = MaterialTheme.typography.labelLarge,
                    color = LocalStatusColors.current.accentInk,
                )
            }
        }
    }
}

/** 强调色文字：白底上用压暗琥珀，夜间用纯琥珀。 */
@Composable
fun accentInkColor(): Color = LocalStatusColors.current.accentInk


/** 给封面套上共享元素 modifier（无共享 scope 或开启减少动画时原样返回） */
@Composable
private fun Modifier.io_sharedCoverModifier(albumId: String): Modifier =
    io.github.starchaser.jmclient.ui.motion.albumCoverSharedElementOrSelf(this, albumId)
