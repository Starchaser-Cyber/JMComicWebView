package io.github.starchaser.jmclient.ui.section

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.HomeSection
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.LoadingBox
import kotlinx.coroutines.launch

/** 分组「查看更多」：两列网格，滑到底自动加载下一页 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionScreen(
    section: HomeSection,
    repo: JmRepository,
    onBack: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenWeb: () -> Unit,
) {
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var page by remember { mutableStateOf(1) }
    var totalPage by remember { mutableStateOf(1) }
    val scope = rememberCoroutineScope()
    // 滚动位置跨页面保留：进详情再返回时停在原位置
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    fun load(targetPage: Int, append: Boolean) {
        scope.launch {
            if (append) loadingMore = true else loading = true
            error = null
            try {
                val r = repo.section(section, targetPage)
                albums = if (append) (albums + r.albums).distinctBy { it.id } else r.albums
                totalPage = r.totalPage
                page = targetPage
            } catch (e: RepoException) {
                error = e.error
            } catch (e: Exception) {
                error = AppError.Unknown(e.message)
            } finally {
                loading = false
                loadingMore = false
            }
        }
    }

    LaunchedEffect(section.key) { load(1, append = false) }

    // 滑到底触发加载下一页
    val reachedBottom by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= albums.size - 4 && albums.isNotEmpty()
        }
    }
    LaunchedEffect(reachedBottom) {
        if (reachedBottom && !loadingMore && !loading && page < totalPage) {
            load(page + 1, append = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(section.title, fontWeight = FontWeight.Bold)
                        Text(
                            "共 ${albums.size} 本" + if (totalPage > 1) " · 第 $page/$totalPage 页" else "",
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
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                loading -> LoadingBox()
                error != null -> ErrorBox(error = error!!, onRetry = { load(1, false) }, onOpenWeb = onOpenWeb)
                albums.isEmpty() -> EmptyBox("这个分组没有内容")
                else -> LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(albums, key = { it.id }) { a ->
                        AlbumCard(album = a, onClick = { onOpenAlbum(a) })
                    }
                    if (loadingMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.padding(8.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
