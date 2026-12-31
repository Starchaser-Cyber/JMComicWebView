package io.github.starchaser.jmclient.ui.category

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding

import androidx.compose.foundation.layout.Arrangement

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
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
import io.github.starchaser.jmclient.ui.theme.LocalStatusColors
import io.github.starchaser.jmclient.ui.vm.CategoryViewModel
import io.github.starchaser.jmclient.ui.vm.VmFactory

/**
 * 附加筛选。站点没有独立页面，但这五项都是标签，走标签搜索实现。
 * 标签名取自站点真实标签（首页卡片标签区里出现过）。
 */
private data class ExtraFilter(val label: String, val tag: String)

private val EXTRAS = listOf(
    ExtraFilter("漢化", "中文"),
    ExtraFilter("日語", "日語"),
    ExtraFilter("CG圖集", "CG集"),
    ExtraFilter("禁漫去碼", "無修正"),
    ExtraFilter("禁漫上色", "全彩"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryScreen(
    repo: JmRepository,
    store: LocalStore,
    onOpenAlbum: (Album) -> Unit,
    onOpenWeb: () -> Unit,
) {
    // ViewModel 在页面回退时存活，列表和位置都不丢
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

    // 筛选区折叠态，存 LocalStore 下次进页面保持
    var showFilterSheet by remember { mutableStateOf(false) }

    // 滚动位置：ViewModel 存活期间保持，回退时恢复
    val gridState = rememberSaveable(
        vm.cacheKey,
        saver = LazyGridState.Saver,
    ) {
        LazyGridState(
            firstVisibleItemIndex = st.firstVisibleIndex,
            firstVisibleItemScrollOffset = st.firstVisibleOffset,
        )
    }

    // 页面销毁或切 tab 时保存位置到 ViewModel
    DisposableEffect(vm.cacheKey) {
        onDispose {
            vm.saveScrollPosition(
                gridState.firstVisibleItemIndex,
                gridState.firstVisibleItemScrollOffset,
            )
        }
    }

    // 首次进入加载数据；已有数据时跳过（ViewModel 命中缓存）
    LaunchedEffect(Unit) {
        vm.load(force = false)
        vm.loadHotTags()
    }

    // 下拉刷新时回顶
    LaunchedEffect(refreshing) {
        if (refreshing) gridState.scrollToItem(0)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        "分类",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                    )
                },
                actions = {
                    androidx.compose.material3.TextButton(
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text(
                            if (activeTag != null) "筛选 · 1" else "筛选",
                            color = if (activeTag != null) MaterialTheme.colorScheme.primary
                            else LocalStatusColors.current.accentInk,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // ── 吸顶筛选区 ──
            TagRow(ContentType.entries, type.label, type) { vm.updateFilter(type = it, activeTag = null) }
            TagRow(SortOrder.entries, sort.label, sort) { vm.updateFilter(sort = it, activeTag = null) }
            TagRow(TimeRange.entries, range.label, range) { vm.updateFilter(range = it, activeTag = null) }

            // 已选附加标签提示（L1 首屏只保留已生效条件，不占额外空间）
            activeTag?.let { tag ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "标签：$tag",
                        style = MaterialTheme.typography.labelLarge,
                        color = LocalStatusColors.current.accentInk,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "清除",
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalStatusColors.current.textTertiary,
                        modifier = Modifier.clickable { vm.updateFilter(activeTag = null) },
                    )
                }
            }

            // ── 内容区：占满剩余空间，自己滚；下拉刷新是唯一的刷新入口 ──
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading && albums.isEmpty() -> SkeletonGrid(
                        rows = 4,
                        columns = store.gridColumns,
                        modifier = Modifier.fillMaxSize().padding(top = 6.dp),
                    )
                    error != null -> ErrorBox(
                        error = error!!,
                        onRetry = { vm.load(force = true) },
                        onOpenWeb = onOpenWeb,
                    )
                    albums.isEmpty() -> EmptyBox("这个筛选下没有内容")
                    else -> PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = { if (!refreshing) vm.refresh() },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(store.gridColumns),
                            state = gridState,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(albums, key = { it.id }) { a ->
                                AlbumCard(album = a, onClick = { onOpenAlbum(a) })
                            }
                            if (hiddenBlockedCount > 0) {
                                item(key = "blocked_hint", span = { GridItemSpan(maxLineSpan) }) {
                                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            "已按你的设置隐藏 $hiddenBlockedCount 部（点击查看）",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.clickable { showBlocked = true }.padding(8.dp),
                                        )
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

        // L2 渐进披露：高级筛选放进半屏 BottomSheet，首屏保持干净
        if (showFilterSheet) {
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { showFilterSheet = false },
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("高级筛选与热门标签", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    LabelText("附加筛选")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(EXTRAS, key = { it.tag }) { ex ->
                            TagChip(
                                label = ex.label,
                                selected = activeTag == ex.tag,
                                bordered = true,
                            ) { vm.updateFilter(activeTag = if (activeTag == ex.tag) null else ex.tag) }
                        }
                    }
                    LabelText("熱門標籤")
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val rows = hotTags.chunked(4)
                        items(rows.size) { r ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rows[r].forEach { t ->
                                    TagChip(
                                        label = "#$t",
                                        selected = activeTag == t,
                                        bordered = true,
                                    ) { vm.updateFilter(activeTag = if (activeTag == t) null else t) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.Button(
                        onClick = { showFilterSheet = false },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("完成", fontWeight = FontWeight.Bold) }
                }
            }
        }
}

/**
 * 一行横向可滚的标签。
 *
 * 对齐官方：纯文字，不是胶囊。选中项琥珀色加粗，未选中暖灰。
 */
@Composable
private fun <T> TagRow(
    items: List<T>,
    selectedLabel: String,
    selected: T,
    onSelect: (T) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(items) { item ->
            val label = when (item) {
                is ContentType -> item.label
                is SortOrder -> item.label
                is TimeRange -> item.label
                else -> item.toString()
            }
            TagChip(label = label, selected = item == selected) { onSelect(item) }
        }
    }
}

/** 单个标签：纯文字选中态，或带细边框的胶囊（附加筛选/热门标签用）。 */
@Composable
private fun TagChip(
    label: String,
    selected: Boolean,
    bordered: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = LocalStatusColors.current.accentInk
    val tertiary = LocalStatusColors.current.textTertiary
    Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) accent else tertiary,
        modifier = Modifier
            .then(
                if (bordered) Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer
                    )
                else Modifier
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** 区块小标题。 */
@Composable
private fun LabelText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = LocalStatusColors.current.textTertiary,
        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
    )
}
