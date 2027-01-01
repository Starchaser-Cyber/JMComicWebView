package io.github.starchaser.jmclient.ui.comments

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.github.starchaser.jmclient.ui.component.rememberCachedListState
import io.github.starchaser.jmclient.ui.component.rememberCachedValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Comment
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.LoadingBox
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import kotlinx.coroutines.launch

/** 评论发送状态 */
private enum class SendState { Idle, Sending, Failed }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsScreen(
    albumId: String,
    title: String,
    repo: JmRepository,
    store: io.github.starchaser.jmclient.data.store.LocalStore,
    onBack: () -> Unit,
    onLoginRequired: () -> Unit,
) {
    var comments by rememberCachedValue("comments_$albumId") { emptyList<Comment>() }
    var loading by remember { mutableStateOf(comments.isEmpty()) }
    var loadingMore by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(store.commentDraft(albumId)) }
    var sendState by remember { mutableStateOf(SendState.Idle) }
    var replyTo by remember { mutableStateOf<Comment?>(null) }
    var page by rememberCachedValue("page_$albumId") { 1 }
    var nextPage by remember { mutableStateOf(if (comments.isNotEmpty()) page + 1 else 2) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var noMore by remember { mutableStateOf(comments.isNotEmpty() && comments.size % 20 != 0) }
    val scope = rememberCoroutineScope()
    // 滚动位置跨页面保留：进回复/详情再返回时停在原位置
    val listState = rememberCachedListState("comments_list_$albumId")

    var reloadTick by remember { mutableStateOf(0) }
    LaunchedEffect(albumId, reloadTick) {
        if (comments.isNotEmpty() && reloadTick == 0) { loading = false; return@LaunchedEffect }
        loading = true
        try {
            comments = repo.comments(albumId, 1)
            page = 1
            nextPage = 2
            errorText = null
            noMore = comments.isEmpty()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = (e as? RepoException)?.error?.message ?: "评论加载失败"
        } finally {
            loading = false
        }
    }

    fun loadMore() {
        if (loadingMore || loading || noMore) return
        scope.launch {
            loadingMore = true
            try {
                val fetched = repo.comments(albumId, nextPage)
                comments = (comments + fetched).distinctBy { it.id }
                page = nextPage
                nextPage = nextPage + 1
                if (fetched.isEmpty()) noMore = true
                errorText = null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                errorText = (e as? RepoException)?.error?.message ?: "加载更多失败"
            } finally {
                loadingMore = false
            }
        }
    }

    fun doSend() {
        if (text.isBlank()) return
        scope.launch {
            sendState = SendState.Sending
            val draft = text
            val target = replyTo
            val ok = try {
                repo.postComment(albumId, draft, target?.id)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: RepoException) {
                // 未登录时引导登录，草稿保留
                if (e.error is AppError.NotLoggedIn) {
                    errorText = "需要登录后才能评论"
                    onLoginRequired()
                } else {
                    errorText = e.error.message
                }
                false
            } catch (e: Exception) {
                errorText = e.message ?: "发送失败"
                false
            }
            if (ok) {
                store.clearCommentDraft(albumId)
                text = ""
                replyTo = null
                errorText = null
                sendState = SendState.Idle
                comments = try {
                    repo.comments(albumId, 1)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    comments
                }
                page = 1
            } else {
                sendState = SendState.Failed
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("评论", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text(
                            title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (replyTo != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "回复 @${replyTo!!.author}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { replyTo = null }) { Text("取消", style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = {
                                text = it.take(500)
                                store.saveCommentDraft(albumId, text)
                                if (sendState == SendState.Failed) sendState = SendState.Idle
                            },
                            placeholder = { Text("说点什么…", style = MaterialTheme.typography.bodySmall) },
                            maxLines = 3,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        if (sendState == SendState.Sending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            IconButton(onClick = { doSend() }, enabled = text.isNotBlank()) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "发送",
                                    tint = if (text.isNotBlank()) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                )
                            }
                        }
                    }
                    if (sendState == SendState.Failed) {
                        Text(
                            "发送失败，内容已保留，可重试",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                loading && comments.isEmpty() -> LoadingBox()
                comments.isEmpty() -> {
                    if (errorText != null) ErrorBox(
                        error = AppError.Unknown(errorText!!),
                        onRetry = { reloadTick++ },
                        onOpenWeb = { },
                    ) else EmptyBox("还没有评论，来发第一条")
                }
                else -> LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(comments, key = { it.id }) { c ->
                        val likedSet = store.likedCommentIds()
                        CommentRow(
                            comment = c,
                            initialLiked = c.id in likedSet || c.isLiked,
                            onReply = { replyTo = c },
                            onLike = { newLiked ->
                                // 乐观更新已生效，后台提交到站点，失败回滚
                                store.setCommentLiked(c.id, newLiked)
                                scope.launch {
                                    val ok = runCatching { repo.likeComment(albumId, c.id) }.getOrDefault(false)
                                    if (!ok) {
                                        store.setCommentLiked(c.id, !newLiked)
                                        errorText = "点赞暂未同步到站点（已恢复原状态）"
                                    }
                                }
                            },
                        )
                    }
                    if (loadingMore) {
                        item(key = "loading_more") {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                        }
                    } else if (!noMore) {
                        item(key = "load_more_btn") {
                            Column(
                                Modifier.fillMaxWidth().padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (errorText != null) {
                                    Text(
                                        errorText!!,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                TextButton(onClick = { loadMore() }) { Text("加载更多") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: Comment,
    initialLiked: Boolean = comment.isLiked,
    onReply: () -> Unit,
    onLike: (Boolean) -> Unit = {},
) {
    var liked by remember(comment.id, initialLiked) { mutableStateOf(initialLiked) }
    var likeCount by remember(comment.likes, initialLiked) { mutableStateOf(comment.likes) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    comment.author.take(1),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(comment.author, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                if (comment.time.isNotBlank()) {
                    Text(
                        comment.time,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (comment.floor != null) {
                Text(
                    "#${comment.floor}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            comment.content,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 39.dp),
        )
        Row(
            Modifier.padding(start = 39.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { liked = !liked; likeCount = (likeCount + if (liked) 1 else -1).coerceAtLeast(0); onLike(liked) }, modifier = Modifier.size(28.dp)) {
                Icon(
                    if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "点赞",
                    tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                "$likeCount",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            TextButton(onClick = onReply, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("回复", style = MaterialTheme.typography.labelSmall)
            }
        }
        // 楼中楼回复缩进显示（A3）
        if (comment.replies.isNotEmpty()) {
            Column(Modifier.padding(start = 39.dp, top = 6.dp).fillMaxWidth()) {
                comment.replies.take(10).forEach { r ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text("@${r.author}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(r.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}
