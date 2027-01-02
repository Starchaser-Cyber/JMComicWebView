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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.HomeSection
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LibraryStore
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.AlbumCardSmall
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.JmCover
import io.github.starchaser.jmclient.ui.component.SkeletonGrid
import io.github.starchaser.jmclient.ui.component.rememberCachedListState
import io.github.starchaser.jmclient.ui.vm.HomeViewModel
import io.github.starchaser.jmclient.ui.vm.VmFactory

private val HOME_LABELS = linkedMapOf(
    "latest" to "最近更新",
    "mv-t" to "日排行",
    "mv-w" to "周排行",
    "mv-m" to "月排行",
    "tf-a" to "最多喜欢",
    "mv-a" to "最多观看",
)

/**
 * 首页（重设计版，Material 3）：
 *  - 顶栏：品牌琥珀标记 + 搜索 / 通知（消息红点）
 *  - 顶部搜索框（直达搜索 Tab，48dp 以上触控热区）
 *  - 继续阅读主卡：无历史时不硬占位；有历史时一键续读
 *  - 榜单分段 FilterChip：点哪个榜就只看哪个榜的完整三列网格，不再把 6 个榜单全部堆成一屏长列表
 *  - 渐进加载：哪个榜单先回来先显示哪个，单榜失败原地重试，骨架屏只出现在对应模块且不整页锁死
 *  - 底部保留其它榜单横向速览，方便顺手发现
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
    val listState = rememberCachedListState("home_main_v2")

    val sections = st.sections
    val hidden = remember(homeLayoutTick) { localStore.homeHiddenSections() }
    val order = remember(homeLayoutTick) { localStore.homeSectionOrder() }

    // 模块顺序以用户设置优先，缺省补齐默认顺序
    val effectiveKeys = remember(order) {
        (order + HOME_LABELS.keys).distinct().filter { it in HOME_LABELS.keys }
    }
    val visibleKeys = effectiveKeys.filter { it !in hidden }
    var selectedKey by remember { mutableStateOf("latest") }
    if (selectedKey !in visibleKeys && visibleKeys.isNotEmpty()) {
        selectedKey = visibleKeys.first()
    }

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
                    IconButton(onClick = { vm.load(force = true) }, enabled = !st.refreshing) {
                        if (st.refreshing) {
                            androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新首页", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        LazyColumn(
                state = listState,
                modifier = Modifier.padding(pad).fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                // 1. 顶部搜索栏
                item(key = "search_bar") {
                    Surface(
                        onClick = onOpenSearch,
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .heightIn(min = 52.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "搜索作品 / 作者 / 标签",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // 2. 继续阅读主卡
                item(key = "hero_continue") {
                    ContinueReadingCard(
                        favorites = library.favorites,
                        history = library.history,
                        onOpenAlbum = onOpenAlbum,
                        onRead = onRead,
                        onDiscover = onOpenSearch,
                    )
                }

                // 3. 榜单分段 FilterChips + 管理按钮
                item(key = "module_chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items(visibleKeys, key = { "chip_$it" }) { k ->
                            FilterChip(
                                selected = selectedKey == k,
                                onClick = { selectedKey = k },
                                label = { Text(HOME_LABELS[k] ?: k) },
                            )
                        }
                        item(key = "manage_chip") {
                            Surface(
                                onClick = { showModuleEditor = true },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.height(32.dp).width(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Tune,
                                        contentDescription = "管理首页模块",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. 当前选中榜单：完整三列网格（分批渐进展示，单榜失败原地重试）
                val currentSec = sections.firstOrNull { it.key == selectedKey }
                item(key = "active_head_$selectedKey") {
                    SectionActionRow(
                        title = HOME_LABELS[selectedKey] ?: (currentSec?.title ?: ""),
                        onMore = {
                            if (currentSec != null) onOpenSection(currentSec)
                            else onOpenSection(HomeSection(HOME_LABELS[selectedKey] ?: "", emptyList(), selectedKey))
                        },
                    )
                }

                when {
                    currentSec != null -> {
                        val rows = currentSec.items.take(12).chunked(3)
                        items(rows.size, key = { "active_row_${selectedKey}_$it" }) { rIdx ->
                            GridRowOfThree(
                                items = rows[rIdx],
                                rankOffset = if (selectedKey.startsWith("mv-") || selectedKey.startsWith("tf-")) rIdx * 3 else null,
                                onOpenAlbum = onOpenAlbum,
                            )
                        }
                    }
                    selectedKey in st.pendingKeys -> {
                        item(key = "pending_$selectedKey") {
                            Column {
                                SkeletonGrid(rows = 2, columns = 3)
                                Text(
                                    "正在加载「${HOME_LABELS[selectedKey]}」，其它榜单好了会先显示",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    else -> {
                        item(key = "failed_$selectedKey") {
                            FailedModuleCard(
                                title = HOME_LABELS[selectedKey] ?: selectedKey,
                                onRetry = { vm.retrySection(selectedKey) },
                                onOpenWeb = onOpenWeb,
                            )
                        }
                    }
                }

                // 5. 其它已加载榜单横向速览（顺手发现，不占长屏）
                val otherSections = visibleKeys
                    .filter { it != selectedKey }
                    .mapNotNull { k -> sections.firstOrNull { it.key == k } }
                if (otherSections.isNotEmpty()) {
                    item(key = "more_browse_title") {
                        Text(
                            "其它榜单速览",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
                        )
                    }
                    otherSections.forEach { sec ->
                        item(key = "mini_head_${sec.key}") {
                            SectionActionRow(
                                title = sec.title,
                                onMore = { onOpenSection(sec) },
                                compact = true,
                            )
                        }
                        item(key = "mini_row_${sec.key}") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(sec.items.take(10), key = { "${sec.key}_${it.id}" }) { a ->
                                    AlbumCardSmall(album = a, onClick = { onOpenAlbum(a) })
                                }
                            }
                        }
                    }
                }

                // 6. 全部请求结束但仍为空 → 给全局重试入口
                if (sections.isEmpty() && st.pendingKeys.isEmpty()) {
                    item(key = "global_empty") {
                        Column(
                            Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Button(onClick = { vm.load(force = true) }) { Text("全部重新加载") }
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = onOpenWeb) { Text("打开网页完成站点验证") }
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
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text("管理首页模块", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text("开关控制榜单是否出现在顶部切换栏，上下移动调整顺序。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(14.dp))
                val curOrder = remember(homeLayoutTick) { (localStore.homeSectionOrder() + HOME_LABELS.keys).distinct().filter { it in HOME_LABELS.keys } }
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                    Column {
                        curOrder.forEachIndexed { i, k ->
                            val isHidden = localStore.homeHiddenSections().contains(k)
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Switch(
                                    checked = !isHidden,
                                    onCheckedChange = { on ->
                                        val cur = localStore.homeHiddenSections().toMutableSet()
                                        if (on) cur.remove(k) else cur.add(k)
                                        localStore.setHomeHiddenSections(cur)
                                        homeLayoutTick++
                                    },
                                )
                                Text(HOME_LABELS[k] ?: k, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
                                TextButton(onClick = { localStore.moveHomeSection(k, true); homeLayoutTick++ }, enabled = i > 0) { Text("上移") }
                                TextButton(onClick = { localStore.moveHomeSection(k, false); homeLayoutTick++ }, enabled = i < curOrder.lastIndex) { Text("下移") }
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
private fun SectionActionRow(
    title: String,
    onMore: () -> Unit,
    compact: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = if (compact) 8.dp else 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onMore,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text("查看全部", style = MaterialTheme.typography.labelLarge)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun GridRowOfThree(
    items: List<Album>,
    rankOffset: Int?,
    onOpenAlbum: (Album) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (col in 0 until 3) {
            val a = items.getOrNull(col)
            if (a != null) {
                val rank = rankOffset?.let { it + col + 1 }
                Box(Modifier.weight(1f)) {
                    AlbumCard(album = a, onClick = { onOpenAlbum(a) }, rankBadge = if (rank != null) "#$rank" else null)
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FailedModuleCard(
    title: String,
    onRetry: () -> Unit,
    onOpenWeb: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("「$title」暂时没有加载出来", style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text("可能是当前线路响应慢或站点要求人机验证。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onOpenWeb) { Text("网页验证") }
                Button(onClick = onRetry) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("重试")
                }
            }
        }
    }
}

@Composable
private fun ContinueReadingCard(
    favorites: List<Album>,
    history: List<Album>,
    onOpenAlbum: (Album) -> Unit,
    onRead: ((chapterId: String, chapterName: String, albumId: String, albumTitle: String) -> Unit)?,
    onDiscover: () -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val store = remember { LocalStore(ctx) }
    val candidate = remember(history, favorites) { history.firstOrNull() ?: favorites.firstOrNull() }
    if (candidate == null) return

    val prog = remember(candidate.id, history) { store.progress(candidate.id) }

    Card(
        onClick = { onOpenAlbum(candidate) },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(width = 58.dp, height = 78.dp),
            ) {
                Box(Modifier.fillMaxSize()) {
                    JmCover(url = candidate.cover, contentDescription = candidate.title, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("继续阅读", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    candidate.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (prog != null) "${prog.second.ifBlank { "上次阅读" }} · 第 ${prog.third + 1} 页" else "未读完 · 点击查看章节",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                onClick = {
                    if (prog != null && onRead != null) onRead(prog.first, prog.second, candidate.id, candidate.title)
                    else onOpenAlbum(candidate)
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "继续阅读", modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}
