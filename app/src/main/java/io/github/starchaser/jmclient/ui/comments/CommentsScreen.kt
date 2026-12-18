package io.github.starchaser.jmclient.ui.comments

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.runtime.saveable.rememberSaveable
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
    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf(store.commentDraft(albumId)) }
    var sendState by remember { mutableStateOf(SendState.Idle) }
    var replyTo by remember { mutableStateOf<Comment?>(null) }
    var page by remember { mutableStateOf(1) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var noMore by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // 滚动位置跨页面保留：进回复/详情再返回时停在原位置
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    LaunchedEffect(albumId, page) {
        loading = true
        // 第 1 页替换，后续页追加（原来每次都整体替换，翻页会丢掉前面的评论）
        val fetched = try {
            repo.comments(albumId, page)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = (e as? RepoException)?.error?.message ?: "评论加载失败"
            emptyList()
        }
        comments = if (page == 1) fetched else (comments + fetched).distinctBy { it.id }
        // 本页没有新增就说明到底了，别再让用户点「加载更多」
        if (page > 1 && fetched.isEmpty()) noMore = true
        loading = false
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
                windowInsets = WindowInsets(0, 0, 0, 0),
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
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                            shape = RoundedCornerShape(18.dp),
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
                loading -> LoadingBox()
                comments.isEmpty() -> EmptyBox("还没有评论，来发第一条")
                else -> LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(comments, key = { it.id }) { c ->
                        CommentRow(
                            comment = c,
                            onReply = { replyTo = c },
                            onLike = { /* 点赞接口不稳定，暂只本地反馈 */ },
                        )
                    }
                    if (!noMore) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                TextButton(onClick = { page++ }) { Text("加载更多") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(comment: Comment, onReply: () -> Unit, onLike: () -> Unit) {
    var liked by remember { mutableStateOf(comment.isLiked) }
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
            IconButton(onClick = { liked = !liked; onLike() }, modifier = Modifier.size(28.dp)) {
                Icon(
                    if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "点赞",
                    tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                "${comment.likes}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            TextButton(onClick = onReply, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("回复", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
