package io.github.starchaser.jmclient.ui.category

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
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.ContentType
import io.github.starchaser.jmclient.data.model.SortOrder
import io.github.starchaser.jmclient.data.model.TimeRange
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.EndOfList
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.SkeletonGrid
import io.github.starchaser.jmclient.ui.theme.LocalStatusColors
import io.github.starchaser.jmclient.ui.vm.CategorySnapshot
import io.github.starchaser.jmclient.ui.vm.PageCache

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
    var type by rememberSaveable { mutableStateOf(ContentType.All) }
    var sort by rememberSaveable { mutableStateOf(SortOrder.Popular) }
    var range by rememberSaveable { mutableStateOf(TimeRange.All) }
    // 附加筛选和热门标签都是「标签搜索」，选中后覆盖类型/排序/时间
    var activeTag by rememberSaveable { mutableStateOf<String?>(null) }
    // 筛选区折叠态，存 LocalStore 下次进页面保持
    var collapsed by remember { mutableStateOf(store.categoryFiltersCollapsed) }

    // 快照键：四个筛选维度决定一份列表。
    // 从详情页返回时先按它把列表和滚动位置一次性铺回去，再后台静默刷新。
    val cacheKey = "${type.name}|${sort.name}|${range.name}|${activeTag ?: ""}"
    val snapshot = remember(cacheKey) { PageCache.categoryGet(cacheKey) }

    var albums by remember(cacheKey) { mutableStateOf(snapshot?.albums ?: emptyList()) }
    var page by remember(cacheKey) { mutableStateOf(snapshot?.page ?: 1) }
    var hotTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember(cacheKey) { mutableStateOf(snapshot == null) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember(cacheKey) { mutableStateOf<AppError?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    val gridState = rememberSaveable(saver = LazyGridState.Saver) {
        LazyGridState(
            firstVisibleItemIndex = snapshot?.firstVisibleIndex ?: 0,
            firstVisibleItemScrollOffset = snapshot?.firstVisibleOffset ?: 0,
        )
    }

    // 离开页面时（进详情、切 tab、退出）存一份快照，返回时用它零闪烁还原
    DisposableEffect(cacheKey) {
        onDispose {
            PageCache.categoryPut(
                cacheKey,
                CategorySnapshot(
                    albums = albums,
                    page = page,
                    firstVisibleIndex = gridState.firstVisibleItemIndex,
                    firstVisibleOffset = gridState.firstVisibleItemScrollOffset,
                ),
            )
        }
    }

    // 热门标签只在首次进页面时拉一次
    LaunchedEffect(Unit) {
        runCatching { repo.hotTags() }.onSuccess { hotTags = it }
    }

    // 拉第一页。已有快照时不清空列表，后台静默替换，位置不动。
    LaunchedEffect(cacheKey, reloadKey) {
        val fromPull = refreshing
        val hadData = albums.isNotEmpty()
        if (!hadData) loading = true
        error = null
        try {
            val r = activeTag?.let { repo.byTag(it, 1) }
                ?: repo.category(type, sort, range, 1)
            albums = r.albums
            page = 1
            if (fromPull) gridState.scrollToItem(0)
        } catch (e: RepoException) {
            if (!hadData) error = e.error
        } catch (e: Exception) {
            if (!hadData) error = AppError.Unknown(e.message)
        } finally {
            loading = false
            refreshing = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        "分类",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        // 外层 MainScaffold 已经算过系统栏内边距
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // ── 吸顶筛选区 ──
            // 这一整块是固定高度，不参与内容滚动。
            // 内容区用 weight(1f) 吃掉剩余空间并自己滚，
            // 原来写的是 Box(fillMaxSize) —— 在 Column 里会被当成「尽可能占满」，
            // 导致整列内容超出屏幕，滑内容时筛选区被一起推走（实测）。
            TagRow(ContentType.entries, type.label, type) { type = it; activeTag = null }
            TagRow(SortOrder.entries, sort.label, sort) { sort = it; activeTag = null }
            TagRow(TimeRange.entries, range.label, range) { range = it; activeTag = null }

            // ── 附加筛选（标签搜索）──
            if (!collapsed) {
                LabelText("附加筛选")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(EXTRAS, key = { it.tag }) { ex ->
                        TagChip(
                            label = ex.label,
                            selected = activeTag == ex.tag,
                            bordered = true,
                        ) { activeTag = if (activeTag == ex.tag) null else ex.tag }
                    }
                }
            }

            // ── 热门标签 ──
            if (!collapsed && hotTags.isNotEmpty()) {
                LabelText("熱門標籤")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(hotTags, key = { it }) { t ->
                        TagChip(
                            label = "#$t",
                            selected = activeTag == t,
                            bordered = true,
                        ) { activeTag = if (activeTag == t) null else t }
                    }
                }
            }

            // 选中标签时给一行提示，能取消
            activeTag?.let { tag ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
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
                        style = MaterialTheme.typography.labelLarge,
                        color = LocalStatusColors.current.textTertiary,
                        modifier = Modifier.clickable { activeTag = null },
                    )
                }
            }

            // 收起/展开开关
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        collapsed = !collapsed
                        store.categoryFiltersCollapsed = collapsed
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (collapsed) "展开全部筛选" else "收起筛选",
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalStatusColors.current.textTertiary,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    if (collapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                    contentDescription = if (collapsed) "展开筛选" else "收起筛选",
                    tint = LocalStatusColors.current.textTertiary,
                    modifier = Modifier.size(16.dp),
                )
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
                        onRetry = { reloadKey++ },
                        onOpenWeb = onOpenWeb,
                    )
                    albums.isEmpty() -> EmptyBox("这个筛选下没有内容")
                    else -> PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = {
                            if (!refreshing) {
                                refreshing = true
                                reloadKey++
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(store.gridColumns),
                            state = gridState,
                            // 三列对齐官方：卡片宽 0.32 × 屏宽，间距 6dp
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(albums, key = { it.id }) { a ->
                                AlbumCard(album = a, onClick = { onOpenAlbum(a) })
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
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = LocalStatusColors.current.textTertiary,
        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
    )
}
