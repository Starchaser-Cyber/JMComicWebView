package io.github.starchaser.jmclient.ui.misc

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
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
import io.github.starchaser.jmclient.ui.component.InfoNoteBox
import io.github.starchaser.jmclient.ui.component.LoadingBox
import io.github.starchaser.jmclient.ui.component.PageStateCache
import io.github.starchaser.jmclient.ui.component.rememberCachedGridState
import io.github.starchaser.jmclient.ui.component.rememberCachedListState
import io.github.starchaser.jmclient.ui.component.rememberCachedValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private class RankTabState {
    var albums by mutableStateOf<List<Album>>(emptyList())
    var page by mutableIntStateOf(1)
    var totalPage by mutableIntStateOf(1)
    var note by mutableStateOf("")
    var loading by mutableStateOf(false)
    var refreshing by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var error by mutableStateOf<AppError?>(null)
    var initialized by mutableStateOf(false)
    var job: Job? = null
}

/**
 * 排行榜（Material 3）：PrimaryTabRow（日榜 / 周榜 / 月榜 / 最多喜欢）
 * 每个 Tab 独立持有列表、页码与滚动位置；返回保位由 PageStateCache 持久化。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RankingScreen(
    repo: JmRepository,
    onBack: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenWeb: () -> Unit = {},
    initialTab: Int = 0,
) {
    val tabs = listOf(
        Triple("日榜", "mv", "t"),
        Triple("周榜", "mv", "w"),
        Triple("月榜", "mv", "m"),
        Triple("最多喜欢", "tf", "a"),
    )
    var selectedTab by rememberCachedValue("rank_selectedTab") { initialTab.coerceIn(0, tabs.size - 1) }
    val entryBase = io.github.starchaser.jmclient.ui.component.LocalPageEntryKey.current
    val states = remember(entryBase) {
        List(tabs.size) { i ->
            val k = "$entryBase::rank_tab_$i"
            RankTabState().apply {
                val saved = PageStateCache.get(k) as? List<*>
                if (saved != null && saved.isNotEmpty() && saved.first() is Album) {
                    @Suppress("UNCHECKED_CAST")
                    albums = saved as List<Album>
                    initialized = true
                    totalPage = PageStateCache.get("$k::tp", 1)
                    page = PageStateCache.get("$k::p", 1)
                    note = PageStateCache.get("$k::n", "")
                }
            }
        }
    }
    LaunchedEffect(entryBase) {
        states.forEachIndexed { i, ts ->
            combine(
                androidx.compose.runtime.snapshotFlow { ts.albums },
                androidx.compose.runtime.snapshotFlow { ts.page },
                androidx.compose.runtime.snapshotFlow { ts.totalPage },
            ) { a, p, tp -> Triple(a, p, tp) }.collect { (a, p, tp) ->
                val k = "$entryBase::rank_tab_$i"
                PageStateCache.put(k, a)
                PageStateCache.put("$k::p", p)
                PageStateCache.put("$k::tp", tp)
                PageStateCache.put("$k::n", ts.note)
            }
        }
    }
    val scope = rememberCoroutineScope()
    val tab = selectedTab.coerceIn(0, tabs.size - 1)
    val st = states[tab]
    val gridState = rememberCachedGridState("rank_grid_$tab")

    fun loadTab(idx: Int, force: Boolean) {
        val target = states[idx]
        if (target.loading || target.refreshing) return
        if (target.initialized && !force) return
        target.job?.cancel()
        target.job = scope.launch {
            val hasData = target.albums.isNotEmpty()
            if (hasData) target.refreshing = true else target.loading = true
            target.error = null
            try {
                val (title, order, time) = tabs[idx]
                val r = repo.section(HomeSection(title, emptyList(), "$order-$time"), 1)
                target.albums = r.albums
                target.totalPage = r.totalPage.coerceAtLeast(1)
                target.page = 1
                target.note = r.note
                target.initialized = true
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: RepoException) {
                target.error = e.error
            } catch (e: Exception) {
                target.error = AppError.Unknown(e.message)
            } finally {
                target.loading = false
                target.refreshing = false
            }
        }
    }

    LaunchedEffect(tab) {
        if (!st.initialized && !st.loading) loadTab(tab, force = false)
    }

    val nearEnd = remember(st.albums.size, tab, st.page, st.totalPage) {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            st.albums.isNotEmpty() && last >= st.albums.size - 6
        }
    }
    LaunchedEffect(nearEnd, tab) {
        if (nearEnd.value && st.initialized && !st.loading && !st.loadingMore && !st.refreshing && st.page < st.totalPage) {
            st.loadingMore = true
            try {
                val (title, order, time) = tabs[tab]
                val next = st.page + 1
                val r = repo.section(HomeSection(title, emptyList(), "$order-$time"), next)
                val known = st.albums.mapTo(HashSet()) { it.id }
                val fresh = r.albums.filter { it.id !in known }
                if (fresh.isEmpty()) {
                    st.totalPage = st.page
                } else {
                    st.albums = st.albums + fresh
                    st.page = next
                    st.totalPage = r.totalPage.coerceAtLeast(next)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
            } finally {
                st.loadingMore = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("排行榜", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { loadTab(tab, force = true) }, enabled = !st.refreshing && !st.loading) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            PrimaryTabRow(
                selectedTabIndex = tab,
                containerColor = MaterialTheme.colorScheme.surface,
                divider = { androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
            ) {
                tabs.forEachIndexed { i, (label, _, _) ->
                    Tab(
                        selected = tab == i,
                        onClick = { selectedTab = i },
                        text = { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1) },
                    )
                }
            }
            PullToRefreshBox(
                isRefreshing = st.refreshing,
                onRefresh = { loadTab(tab, force = true) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                Box(Modifier.fillMaxSize()) {
                    when {
                        st.loading && st.albums.isEmpty() -> LoadingBox()
                        st.error != null && st.albums.isEmpty() -> ErrorBox(
                            error = st.error!!,
                            onRetry = { loadTab(tab, force = true) },
                            onOpenWeb = onOpenWeb,
                        )
                        st.albums.isEmpty() -> Column(
                            Modifier.fillMaxSize().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                when (tab) {
                                    0 -> "今日榜单暂未更新，可下拉刷新或切到周榜"
                                    2 -> "本月榜单暂未更新，可下拉刷新或切到周榜"
                                    else -> "暂无排行数据，可下拉刷新重试"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(16.dp))
                            OutlinedButton(onClick = { loadTab(tab, force = true) }) { Text("重新加载") }
                            if (tab != 1) {
                                TextButton(onClick = { selectedTab = 1 }) { Text("去看周榜") }
                            }
                        }
                        else -> LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (st.note.isNotBlank()) {
                                item(key = "rank_note", span = { GridItemSpan(maxLineSpan) }) {
                                    InfoNoteBox(st.note)
                                }
                            }
                            itemsIndexed(st.albums, key = { _, a -> a.id }) { index, a ->
                                AlbumCard(
                                    album = a,
                                    onClick = { onOpenAlbum(a) },
                                    rankBadge = "#${index + 1}",
                                )
                            }
                            if (st.loadingMore) {
                                item(key = "rank_loading_more", span = { GridItemSpan(maxLineSpan) }) {
                                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 论坛（Material 3 列表卡） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumScreen(
    repo: JmRepository,
    onBack: () -> Unit,
    onOpenThread: (ForumThread) -> Unit,
    onOpenWeb: () -> Unit = {},
) {
    var threads by rememberCachedValue("threads") { emptyList<ForumThread>() }
    var loading by remember { mutableStateOf(threads.isEmpty()) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var noMore by remember { mutableStateOf(false) }
    var page by rememberCachedValue("page") { 1 }
    var reload by remember { mutableStateOf(0) }
    val forumListState = rememberCachedListState("forum_list")

    LaunchedEffect(page, reload) {
        if (threads.isNotEmpty() && reload == 0) { loading = false; return@LaunchedEffect }
        loading = true
        error = null
        try {
            val list = repo.forum(page)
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
                title = { Text("论坛", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                loading && threads.isEmpty() -> LoadingBox()
                error != null && threads.isEmpty() -> ErrorBox(error = error!!, onRetry = { reload++; page = 1 }, onOpenWeb = onOpenWeb)
                threads.isEmpty() -> EmptyBox("论坛暂无可读内容，或需要登录")
                else -> LazyColumn(state = forumListState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(threads, key = { it.id }) { t ->
                        Card(
                            onClick = { onOpenThread(t) },
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "${t.author.ifBlank { "匿名" }} · ${t.replyCount} 回复",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (!noMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                OutlinedButton(onClick = { page++ }) { Text("下一页") }
                            }
                        }
                    }
                }
            }
        }
    }
}
