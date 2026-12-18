package io.github.starchaser.jmclient.ui.misc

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.ForumThread
import io.github.starchaser.jmclient.data.model.HomeSection
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.LoadingBox

/** 排行榜 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RankingScreen(
    repo: JmRepository,
    onBack: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenWeb: () -> Unit = {},
) {
    var sections by remember { mutableStateOf<List<HomeSection>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var reload by remember { mutableStateOf(0) }
    // 滚动位置跨页面保留：进详情再返回时停在原位置
    val rankGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    LaunchedEffect(reload) {
        loading = true
        error = null
        try {
            sections = repo.ranking()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: RepoException) {
            error = e.error
        } catch (e: Exception) {
            error = AppError.Unknown(e.message)
        } finally {
            loading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("排行榜", fontWeight = FontWeight.Bold) },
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
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                loading -> LoadingBox()
                error != null -> ErrorBox(error = error!!, onRetry = { reload++ }, onOpenWeb = onOpenWeb)
                sections.isEmpty() -> EmptyBox("没有取到排行榜，可能站点改版或需要登录")
                else -> {
                    val albums = sections.flatMap { it.items }.distinctBy { it.id }
                    LazyVerticalGrid(
                        state = rankGridState,
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(albums, key = { it.id }) { a ->
                            AlbumCard(album = a, onClick = { onOpenAlbum(a) })
                        }
                    }
                }
            }
        }
    }
}

/** 论坛 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumScreen(
    repo: JmRepository,
    onBack: () -> Unit,
    onOpenThread: (ForumThread) -> Unit,
    onOpenWeb: () -> Unit = {},
) {
    var threads by remember { mutableStateOf<List<ForumThread>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var noMore by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(1) }
    var reload by remember { mutableStateOf(0) }
    // 滚动位置跨页面保留：进帖子详情再返回时停在原位置
    val forumListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    LaunchedEffect(page, reload) {
        loading = true
        error = null
        try {
            val list = repo.forum(page)
            // 第 1 页替换，后续追加（原来每次覆盖，翻页会丢掉前面的帖子）
            threads = if (page == 1) list else (threads + list).distinctBy { it.id }
            if (page > 1 && list.isEmpty()) noMore = true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: RepoException) {
            error = e.error
        } catch (e: Exception) {
            error = AppError.Unknown(e.message)
        } finally {
            loading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("论坛", fontWeight = FontWeight.Bold) },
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
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                loading -> LoadingBox()
                error != null -> ErrorBox(error = error!!, onRetry = { reload++; page = 1 }, onOpenWeb = onOpenWeb)
                threads.isEmpty() -> EmptyBox("论坛暂无可读内容，或需要登录")
                else -> LazyColumn(state = forumListState, contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(threads, key = { it.id }) { t ->
                        Surface(
                            onClick = { onOpenThread(t) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    t.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        t.author.ifBlank { "匿名" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "${t.replyCount} 回复",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    if (!noMore) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                TextButton(onClick = { page++ }) { Text("下一页") }
                            }
                        }
                    }
                }
            }
        }
    }
}
