package io.github.starchaser.jmclient.ui.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.HomeSection
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.EndOfList
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.InfoNoteBox
import io.github.starchaser.jmclient.ui.component.LoadingBox
import io.github.starchaser.jmclient.ui.component.rememberCachedGridState
import io.github.starchaser.jmclient.ui.component.rememberCachedValue
import kotlinx.coroutines.launch

/** 分区「查看更多」列表页（Material 3） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionScreen(
    section: HomeSection,
    repo: JmRepository,
    onBack: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenWeb: () -> Unit,
) {
    var albums by rememberCachedValue("albums") { emptyList<Album>() }
    var loading by remember { mutableStateOf(albums.isEmpty()) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var page by rememberCachedValue("page") { 1 }
    var totalPage by rememberCachedValue("totalPage") { 1 }
    var note by rememberCachedValue("note") { "" }
    var loadJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope = rememberCoroutineScope()
    val gridState = rememberCachedGridState("grid")

    fun load(targetPage: Int, append: Boolean, isRefresh: Boolean = false) {
        if (append && loadingMore) return
        loadJob?.cancel()
        loadJob = scope.launch {
            when {
                append -> loadingMore = true
                isRefresh -> refreshing = true
                else -> loading = true
            }
            if (!append) error = null
            try {
                val r = repo.section(section, targetPage)
                val merged = if (append) (albums + r.albums).distinctBy { it.id } else r.albums
                if (append && merged.size == albums.size) {
                    totalPage = targetPage
                } else {
                    albums = merged
                    totalPage = r.totalPage.coerceAtLeast(1)
                    page = targetPage
                }
                note = r.note
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: RepoException) {
                error = e.error
            } catch (e: Exception) {
                error = AppError.Unknown(e.message)
            } finally {
                loading = false
                refreshing = false
                loadingMore = false
            }
        }
    }

    LaunchedEffect(section.key) {
        if (albums.isEmpty()) load(1, append = false) else { loading = false; error = null }
    }

    val reachedBottom by remember(albums.size) {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= albums.size - 4 && albums.isNotEmpty()
        }
    }
    LaunchedEffect(reachedBottom, albums.size, page, totalPage, loadingMore, loading) {
        if (reachedBottom && !loadingMore && !loading && !refreshing && error == null && page < totalPage) {
            load(page + 1, append = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(section.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (albums.isNotEmpty()) {
                            Text(
                                "共 ${albums.size} 本" + if (totalPage > 1) " · 第 $page/$totalPage 页" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { load(1, append = false, isRefresh = true) }, enabled = !refreshing) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { load(1, append = false, isRefresh = true) },
            modifier = Modifier.padding(pad).fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                when {
                    loading && albums.isEmpty() -> LoadingBox()
                    error != null && albums.isEmpty() -> ErrorBox(error = error!!, onRetry = { load(1, false) }, onOpenWeb = onOpenWeb)
                    albums.isEmpty() -> EmptyBox(
                        "这个分组暂时没有内容，可下拉刷新重试",
                        actionLabel = "重新加载",
                        onAction = { load(1, false) },
                    )
                    else -> LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (note.isNotBlank()) {
                            item(key = "section_note", span = { GridItemSpan(maxLineSpan) }) {
                                InfoNoteBox(note, modifier = Modifier.padding(bottom = 4.dp))
                            }
                        }
                        items(albums, key = { it.id }) { a ->
                            AlbumCard(album = a, onClick = { onOpenAlbum(a) })
                        }
                        if (loadingMore) {
                            item(key = "loading_more", span = { GridItemSpan(maxLineSpan) }) {
                                Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                                }
                            }
                        } else if (page >= totalPage) {
                            item(key = "end_of_section", span = { GridItemSpan(maxLineSpan) }) { EndOfList() }
                        }
                    }
                }
            }
        }
    }
}
