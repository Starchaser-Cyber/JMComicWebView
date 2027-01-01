package io.github.starchaser.jmclient.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.HomeSection
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LibraryStore
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.SectionHeader
import io.github.starchaser.jmclient.ui.component.SkeletonHome
import io.github.starchaser.jmclient.ui.component.rememberCachedListState
import io.github.starchaser.jmclient.ui.vm.HomeViewModel
import io.github.starchaser.jmclient.ui.vm.VmFactory

/**
 * 首页（Material 3）：
 *  - 顶部品牌栏（琥珀圆角标记 + JMComic+ + 搜索/通知）
 *  - 继续阅读主卡片（primaryContainer 色调卡 + 进度条 + Filled 播放按钮）
 *  - 横向 FilterChip 快速定位各榜单模块
 *  - 各模块：SectionHeader + 三列封面网格（详情返回原位保留）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repo: JmRepository,
    onOpenAlbum: (Album) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenWeb: () -> Unit,
    onOpenSection: (HomeSection) -> Unit,
    onOpenNotifications: () -> Unit = {},
    unreadCount: Int = 0,
    store: LocalStore? = null,
    onRead: ((chapterId: String, chapterName: String, albumId: String, albumTitle: String) -> Unit)? = null,
) {
    val vm: HomeViewModel = viewModel(factory = VmFactory { HomeViewModel(repo) })
    var homeLayoutTick by remember { mutableIntStateOf(0) }
    var showModuleEditor by remember { mutableStateOf(false) }
    val homeCtx = androidx.compose.ui.platform.LocalContext.current
    val localStore = store ?: remember { LocalStore(homeCtx) }
    val st by vm.state.collectAsState()
    val library by LibraryStore.state.collectAsState()

    val sections = st.sections
    val loading = st.loading
    val error = st.error
    val refreshing = st.refreshing
    val listState = rememberCachedListState("home_main")

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("禁", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("JMComic+", style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Default.Search, contentDescription = "搜索")
                    }
                    IconButton(onClick = onOpenNotifications) {
                        if (unreadCount > 0) {
                            BadgedBox(badge = { Badge { Text(if (unreadCount > 99) "99+" else "$unreadCount") } }) {
                                Icon(Icons.Default.Notifications, contentDescription = "通知，$unreadCount 条未读")
                            }
                        } else {
                            Icon(Icons.Default.Notifications, contentDescription = "通知")
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                loading && sections.isEmpty() -> SkeletonHome(sections = 3)
                error != null && sections.isEmpty() -> ErrorBox(
                    error = error!!,
                    onRetry = { vm.load(force = true) },
                    onOpenWeb = onOpenWeb,
                )
                sections.isEmpty() -> EmptyBox(
                    "暂时没拉到首页内容",
                    actionLabel = "重新加载",
                    onAction = { vm.load(force = true) },
                )
                else -> {
                    val order = remember(homeLayoutTick) { localStore.homeSectionOrder() }
                    val hidden = remember(homeLayoutTick) { localStore.homeHiddenSections() }
                    var activeChip by remember { mutableStateOf("latest") }
                    var rotationMap by remember { mutableStateOf(mapOf<String, Int>()) }
                    val orderedSections = order.mapNotNull { k ->
                        sections.firstOrNull { it.key == k || (k == "mv-m" && it.key.isBlank() && it.title == "月排行") }
                    }.filter { it.key !in hidden }

                    PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = { vm.load(force = true) },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyVerticalGrid(
                            state = io.github.starchaser.jmclient.ui.component.rememberCachedGridState("home_grid"),
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            // 由本地列表状态驱动保位（flatItems 索引稳定）
                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "hero") {
                                ContinueReadingHero(
                                    favorites = library.favorites,
                                    history = library.history,
                                    onOpenAlbum = onOpenAlbum,
                                    onRead = onRead,
                                )
                            }
                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "chips") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                                    item {
                                        FilterChip(
                                            selected = activeChip == "all",
                                            onClick = { activeChip = "all" },
                                            label = { Text("全部") },
                                            leadingIcon = if (activeChip == "all") ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                                        )
                                    }
                                    items(orderedSections, key = { "chip_" + it.key }) { sec ->
                                        FilterChip(
                                            selected = activeChip == sec.key,
                                            onClick = { activeChip = if (activeChip == sec.key) "all" else sec.key },
                                            label = { Text(sec.title) },
                                        )
                                    }
                                    item {
                                        FilterChip(
                                            selected = false,
                                            onClick = { showModuleEditor = true },
                                            label = { Text("管理模块") },
                                            leadingIcon = { Icon(Icons.Default.Tune, null, Modifier.size(16.dp)) },
                                        )
                                    }
                                }
                            }

                            val visibleSections = if (activeChip == "all") orderedSections else orderedSections.filter { it.key == activeChip }
                            visibleSections.forEach { sec ->
                                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "head_${sec.key}") {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.weight(1f)) {
                                            SectionHeader(
                                                title = sec.title,
                                                action = "查看更多",
                                                onAction = { onOpenSection(sec) },
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                val cur = rotationMap[sec.key] ?: 0
                                                rotationMap = rotationMap + (sec.key to (cur + 1))
                                            },
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("换一批", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                                val shift = rotationMap[sec.key] ?: 0
                                val rotated = if (sec.items.size <= 6) sec.items else {
                                    val off = (shift * 5) % sec.items.size
                                    (sec.items.drop(off) + sec.items.take(off))
                                }
                                val isRank = sec.key.startsWith("mv-") || sec.key.startsWith("tf-")
                                items(rotated.take(6), key = { "${sec.key}_${it.id}" }) { a ->
                                    AlbumCard(
                                        album = a,
                                        onClick = { onOpenAlbum(a) },
                                        rankBadge = if (isRank) null else null,
                                    )
                                }
                            }
                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "end") {
                                Text(
                                    "仅展示各榜单前 6 部，点「查看更多」浏览完整榜单",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showModuleEditor) {
        ModalBottomSheet(
            onDismissRequest = { showModuleEditor = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            ) {
                Text("管理首页模块", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text("开关控制模块显示，上下移动调整顺序", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(14.dp))
                val order = remember(homeLayoutTick) { localStore.homeSectionOrder() }
                val labels = mapOf("latest" to "最近更新", "mv-t" to "日排行", "mv-w" to "周排行", "mv-m" to "月排行", "tf-a" to "最多喜欢", "mv-a" to "最多观看")
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                    Column {
                        order.forEachIndexed { i, k ->
                            val hidden = localStore.homeHiddenSections().contains(k)
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Switch(
                                    checked = !hidden,
                                    onCheckedChange = { on ->
                                        val cur = localStore.homeHiddenSections().toMutableSet()
                                        if (on) cur.remove(k) else cur.add(k)
                                        localStore.setHomeHiddenSections(cur)
                                        homeLayoutTick++
                                    },
                                )
                                Text(labels[k] ?: k, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
                                TextButton(onClick = { localStore.moveHomeSection(k, true); homeLayoutTick++ }, enabled = i > 0) { Text("上移") }
                                TextButton(onClick = { localStore.moveHomeSection(k, false); homeLayoutTick++ }, enabled = i < order.lastIndex) { Text("下移") }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Button(onClick = { showModuleEditor = false }, modifier = Modifier.fillMaxWidth()) { Text("完成") }
            }
        }
    }
}

@Composable
private fun ContinueReadingHero(
    favorites: List<Album>,
    history: List<Album>,
    onOpenAlbum: (Album) -> Unit,
    onRead: ((chapterId: String, chapterName: String, albumId: String, albumTitle: String) -> Unit)?,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val store = remember { LocalStore(ctx) }
    val allProgress = remember(libraryRevision(history)) { store.allProgress() }
    // 最近一条有阅读进度的记录优先；否则取历史第一条
    val candidate = remember(history, allProgress, favorites) {
        history.firstOrNull { allProgress.containsKey(it.id) }
            ?: history.firstOrNull()
            ?: favorites.firstOrNull()
    }
    val prog = candidate?.let { allProgress[it.id] } ?: candidate?.let { store.progress(it.id) }

    Card(
        onClick = { candidate?.let(onOpenAlbum) },
        enabled = candidate != null,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.width(60.dp),
            ) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(80.dp)) {
                    io.github.starchaser.jmclient.ui.component.JmCover(
                        url = candidate?.cover,
                        contentDescription = candidate?.title,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("继续阅读", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    candidate?.title ?: "去发现想看的作品",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        prog != null -> "${prog.second.ifBlank { "上次读到" }} · 第 ${prog.third + 1} 页"
                        candidate != null -> "点击进入详情开始阅读"
                        else -> "搜索或到分类里挑选作品"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (prog != null && prog.third > 0) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { 0.35f },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = {
                    if (candidate == null) return@Button
                    if (prog != null && onRead != null) onRead(prog.first, prog.second, candidate.id, candidate.title)
                    else onOpenAlbum(candidate)
                },
                enabled = candidate != null,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("阅读", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private fun libraryRevision(h: List<Album>): Int = h.size
