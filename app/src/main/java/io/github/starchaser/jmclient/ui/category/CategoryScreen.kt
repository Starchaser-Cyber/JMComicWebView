package io.github.starchaser.jmclient.ui.category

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.ContentType
import io.github.starchaser.jmclient.data.model.SortOrder
import io.github.starchaser.jmclient.data.model.TimeRange
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.EndOfList
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.SkeletonGrid
import io.github.starchaser.jmclient.ui.vm.CategoryViewModel
import io.github.starchaser.jmclient.ui.vm.VmFactory

private data class ExtraFilter(val label: String, val tag: String)

private val EXTRAS = listOf(
    ExtraFilter("漢化", "中文"),
    ExtraFilter("日語", "日語"),
    ExtraFilter("CG圖集", "CG集"),
    ExtraFilter("禁漫去碼", "無修正"),
    ExtraFilter("禁漫上色", "全彩"),
)

/**
 * 分类页（Material 3）：
 *  - 标准 TopAppBar「分类」+ 右侧 Filter 图标按钮（48dp 热区）
 *  - 三行 M3 FilterChip（类型 / 排序 / 时间，选中带 Check 图标）
 *  - 列表头部数量提示 + 高级筛选 AssistChip
 *  - 下拉刷新 + 保位网格 + L2 高级筛选 ModalBottomSheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryScreen(
    repo: JmRepository,
    store: LocalStore,
    onOpenAlbum: (Album) -> Unit,
    onOpenWeb: () -> Unit,
) {
    val vm: CategoryViewModel = viewModel(
        key = "category",
        factory = VmFactory { CategoryViewModel(repo) },
    )
    val st by vm.state.collectAsState()
    var showBlocked by remember { mutableStateOf(false) }
    val allAlbums = st.albums
    val albums = if (showBlocked) allAlbums else allAlbums.filterNot { store.isBlockedAlbum(it) }
    val hiddenBlockedCount = if (showBlocked) 0 else (allAlbums.size - albums.size)
    val loading = st.loading
    val refreshing = st.refreshing
    val error = st.error
    val type = st.type
    val sort = st.sort
    val range = st.range
    val activeTag = st.activeTag
    val hotTags = st.hotTags

    var showFilterSheet by remember { mutableStateOf(false) }

    val gridState = rememberSaveable(
        vm.cacheKey,
        saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver,
    ) {
        androidx.compose.foundation.lazy.grid.LazyGridState(
            firstVisibleItemIndex = st.firstVisibleIndex,
            firstVisibleItemScrollOffset = st.firstVisibleOffset,
        )
    }

    DisposableEffect(vm.cacheKey) {
        onDispose {
            vm.saveScrollPosition(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)
        }
    }
    LaunchedEffect(Unit) {
        vm.load(force = false)
        vm.loadHotTags()
    }
    LaunchedEffect(refreshing) {
        if (refreshing) gridState.scrollToItem(0)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("分类", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = { showFilterSheet = true }) {
                        Icon(Icons.Default.FilterList, contentDescription = if (activeTag != null) "筛选，已启用标签 $activeTag" else "高级筛选")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            ChipFilterRow(ContentType.entries, type) { vm.updateFilter(type = it, activeTag = null) }
            ChipFilterRow(SortOrder.entries, sort) { vm.updateFilter(sort = it, activeTag = null) }
            ChipFilterRow(TimeRange.entries, range) { vm.updateFilter(range = it, activeTag = null) }

            if (activeTag != null || hiddenBlockedCount > 0) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (activeTag != null) {
                        FilterChip(
                            selected = true,
                            onClick = { vm.updateFilter(clearTag = true) },
                            label = { Text("标签：$activeTag") },
                            trailingIcon = { Icon(Icons.Default.Check, contentDescription = "清除标签筛选", modifier = Modifier.size(16.dp)) },
                        )
                    }
                    if (hiddenBlockedCount > 0) {
                        Text(
                            "已隐藏屏蔽标签 $hiddenBlockedCount 部（点击显示）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(4.dp),
                        )
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (albums.isEmpty()) "浏览分类作品" else "共 ${albums.size} 部 · 已加载",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    AssistChip(
                        onClick = { showFilterSheet = true },
                        label = { Text("高级筛选") },
                        leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading && albums.isEmpty() -> SkeletonGrid(rows = 4, columns = store.gridColumns, modifier = Modifier.fillMaxSize())
                    error != null && albums.isEmpty() -> ErrorBox(
                        error = error!!,
                        onRetry = { vm.load(force = true) },
                        onOpenWeb = onOpenWeb,
                    )
                    albums.isEmpty() -> EmptyBox(
                        "这个筛选下没有内容",
                        actionLabel = "清空筛选",
                        onAction = { vm.updateFilter(type = ContentType.All, sort = SortOrder.Latest, range = TimeRange.All, clearTag = true) },
                    )
                    else -> PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = { if (!refreshing) vm.refresh() },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(store.gridColumns),
                            state = gridState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(albums, key = { it.id }) { a ->
                                AlbumCard(album = a, onClick = { onOpenAlbum(a) })
                            }
                            if (hiddenBlockedCount > 0 && !showBlocked) {
                                item(key = "blocked_hint", span = { GridItemSpan(maxLineSpan) }) {
                                    TextButton(onClick = { showBlocked = true }, modifier = Modifier.fillMaxWidth()) {
                                        Text("已按标签屏蔽隐藏 $hiddenBlockedCount 部 · 点击临时显示")
                                    }
                                }
                            }
                            item(key = "end_marker", span = { GridItemSpan(maxLineSpan) }) {
                                EndOfList()
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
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
                Text("高级筛选与热门标签", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text("选择附加标签或热门标签，再次点击可取消。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(18.dp))

                Text("附加筛选", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EXTRAS.chunked(3).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems.forEach { ex ->
                                val sel = activeTag == ex.tag
                                FilterChip(
                                    selected = sel,
                                    onClick = { vm.updateFilter(activeTag = if (sel) null else ex.tag, clearTag = sel) },
                                    label = { Text(ex.label) },
                                    leadingIcon = if (sel) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text("热门标签", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    hotTags.chunked(3).take(8).forEach { rowTags ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowTags.forEach { t ->
                                val sel = activeTag == t
                                FilterChip(
                                    selected = sel,
                                    onClick = { vm.updateFilter(activeTag = if (sel) null else t, clearTag = sel) },
                                    label = { Text("#$t", maxLines = 1) },
                                    leadingIcon = if (sel) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                                )
                            }
                        }
                    }
                }

                if (activeTag != null) {
                    Spacer(Modifier.height(14.dp))
                    TextButton(onClick = { vm.updateFilter(clearTag = true) }) { Text("清除当前标签筛选") }
                }
                Spacer(Modifier.height(14.dp))
                Button(onClick = { showFilterSheet = false }, modifier = Modifier.fillMaxWidth()) {
                    Text("完成")
                }
            }
        }
    }
}

@Composable
private fun <T> ChipFilterRow(
    items: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items) { item ->
            val label = when (item) {
                is ContentType -> item.label
                is SortOrder -> item.label
                is TimeRange -> item.label
                else -> item.toString()
            }
            val sel = item == selected
            FilterChip(
                selected = sel,
                onClick = { onSelect(item) },
                label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                leadingIcon = if (sel) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
            )
        }
    }
}
