package io.github.starchaser.jmclient.ui.aggregation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.EndOfList
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.LoadingBox

/**
 * 作者主页 / 标签聚合页。
 *
 * 两种页面结构一致：顶部标题 + 网格作品列表 + 触底自动加载下一页。
 * 作者走 SearchScope.Author（main_tag=2），标签走 SearchScope.Tag（main_tag=3）。
 */
enum class AggregationKind { Author, Tag }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AggregationScreen(
    kind: AggregationKind,
    name: String,
    repo: JmRepository,
    onBack: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenWeb: () -> Unit,
) {
    val cacheKey = "${kind.name}|$name"
    val snapshot = remember(cacheKey) { AggregationCache.getSnapshot(cacheKey) }

    var albums by remember(cacheKey) { mutableStateOf(snapshot?.albums ?: emptyList()) }
    var page by remember(cacheKey) { mutableStateOf(snapshot?.page ?: 1) }
    var totalPage by remember(cacheKey) { mutableStateOf(snapshot?.totalPage ?: 1) }
    var loading by remember(cacheKey) { mutableStateOf(snapshot == null) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember(cacheKey) { mutableStateOf<AppError?>(null) }
    val gridState = rememberSaveable(cacheKey, saver = LazyGridState.Saver) {
        LazyGridState(
            firstVisibleItemIndex = snapshot?.firstVisibleIndex ?: 0,
            firstVisibleItemScrollOffset = snapshot?.firstVisibleOffset ?: 0,
        )
    }

    suspend fun fetch(targetPage: Int) = if (kind == AggregationKind.Author) {
        repo.searchAuthor(name, targetPage)
    } else {
        repo.byTag(name, targetPage)
    }

    var reloadKey by remember { mutableStateOf(0) }
    LaunchedEffect(cacheKey, reloadKey) {
        if (snapshot == null || reloadKey > 0) {
            loading = true
            try {
                val r = fetch(1)
                albums = r.albums
                page = 1
                totalPage = r.totalPage
                error = null
            } catch (e: RepoException) {
                error = e.error
            } catch (e: Exception) {
                error = AppError.Unknown(e.message)
            } finally {
                loading = false
            }
        }
    }

    // 离开页面存快照，返回时恢复列表与位置
    androidx.compose.runtime.DisposableEffect(cacheKey) {
        onDispose {
            AggregationCache.put(
                cacheKey,
                AggregationSnapshot(albums, page, totalPage,
                    gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset),
            )
        }
    }

    // 触底加载下一页（带 page < totalPage 与 loadingMore 保护）
    val nearBottom by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            albums.isNotEmpty() && last >= albums.size - 6
        }
    }
    LaunchedEffect(nearBottom) {
        if (nearBottom && !loading && !loadingMore && page < totalPage) {
            loadingMore = true
            try {
                val next = page + 1
                val r = fetch(next)
                val known = albums.map { it.id }.toSet()
                val fresh = r.albums.filter { it.id !in known }
                if (fresh.isEmpty()) {
                    totalPage = page
                } else {
                    albums = (albums + fresh).distinctBy { it.id }
                    page = next
                    totalPage = r.totalPage.coerceAtLeast(next)
                }
            } catch (_: Exception) {
            } finally {
                loadingMore = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            name,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            if (kind == AggregationKind.Author) "作者 · 共 ${albums.size} 部" else "标签 · 共 ${albums.size} 部",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                loading -> LoadingBox()
                error != null && albums.isEmpty() -> ErrorBox(
                    error = error!!,
                    onRetry = {
                        loading = true
                        error = null
                        kotlinx.coroutines.runBlocking { }
                        onBack()
                    },
                    onOpenWeb = onOpenWeb,
                )
                albums.isEmpty() -> EmptyBox("没有相关作品")
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = gridState,
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(albums, key = { it.id }) { a ->
                        AlbumCard(album = a, onClick = { onOpenAlbum(a) })
                    }
                    if (loadingMore) {
                        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.padding(4.dp))
                            }
                        }
                    } else if (page >= totalPage) {
                        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            EndOfList()
                        }
                    }
                }
            }
        }
    }
}

internal data class AggregationSnapshot(
    val albums: List<Album>,
    val page: Int,
    val totalPage: Int,
    val firstVisibleIndex: Int,
    val firstVisibleOffset: Int,
)

internal object AggregationCache {
    private val map = HashMap<String, AggregationSnapshot>()
    private val lock = Any()

    fun getSnapshot(key: String): AggregationSnapshot? = synchronized(lock) { map[key] }

    fun put(key: String, snap: AggregationSnapshot) = synchronized(lock) {
        if (map.size >= 24) map.clear()
        map[key] = snap
    }
}
