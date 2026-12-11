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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.SkeletonGrid
import io.github.starchaser.jmclient.ui.theme.LocalStatusColors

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
    var type by remember { mutableStateOf(ContentType.All) }
    var sort by remember { mutableStateOf(SortOrder.Popular) }
    var range by remember { mutableStateOf(TimeRange.All) }
    // 附加筛选和热门标签都是「标签搜索」，选中后覆盖类型/排序/时间
    var activeTag by remember { mutableStateOf<String?>(null) }
    // 筛选区折叠态，存 LocalStore 下次进页面保持
    var collapsed by remember { mutableStateOf(store.categoryFiltersCollapsed) }

    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var hotTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var page by remember { mutableStateOf(1) }
    var totalPage by remember { mutableStateOf(1) }
    var reloadKey by remember { mutableStateOf(0) }
    // 跳页请求：非 null 时拉指定整页替换列表（区别于底部累加的预取）
    var jumpTo by remember { mutableStateOf<Int?>(null) }
    val gridState = rememberLazyGridState()

    LaunchedEffect(jumpTo) {
        val target = jumpTo ?: return@LaunchedEffect
        jumpTo = null
        if (target < 1 || target > totalPage || target == page) return@LaunchedEffect
        loading = true
        try {
            val r = activeTag?.let { repo.byTag(it, target) }
                ?: repo.category(type, sort, range, target)
            albums = r.albums
            totalPage = r.totalPage
            page = target
            gridState.scrollToItem(0)
        } catch (_: Throwable) {
        } finally {
            loading = false
        }
    }

    // 热门标签只在首次进页面时拉一次
    LaunchedEffect(Unit) {
        runCatching { repo.hotTags() }.onSuccess { hotTags = it }
    }

    // 换维度：重置列表和分页
    LaunchedEffect(type, sort, range, activeTag, reloadKey) {
        loading = true
        error = null
        page = 1
        try {
            val r = activeTag?.let { repo.byTag(it, 1) }
                ?: repo.category(type, sort, range, 1)
            albums = r.albums
            totalPage = r.totalPage
        } catch (e: RepoException) {
            error = e.error
        } catch (e: Exception) {
            error = AppError.Unknown(e.message)
        } finally {
            loading = false
        }
    }

    // 滑到最后两行就预取下一页
    val shouldLoadMore by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= albums.size - 3 && albums.isNotEmpty() &&
                page < totalPage && !loading && !loadingMore && store.infiniteScroll
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (!shouldLoadMore) return@LaunchedEffect
        loadingMore = true
        try {
            val next = page + 1
            val r = activeTag?.let { repo.byTag(it, next) }
                ?: repo.category(type, sort, range, next)
            val known = albums.map { it.id }.toSet()
            albums = albums + r.albums.filter { it.id !in known }
            page = next
        } catch (_: Exception) {
            // 预取失败不弹错，下次滑动会再试
        } finally {
            loadingMore = false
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

            // ── 内容区：占满剩余空间，自己滚 ──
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
                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(store.gridColumns),
                        state = gridState,
                        // 三列对齐官方：卡片宽 0.32 × 屏宽，间距 6dp
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(albums, key = { it.id }) { a ->
                            AlbumCard(album = a, onClick = { onOpenAlbum(a) })
                        }
                        // 翻页控件：无限下滑关闭时显示；开启时底部只显示加载状态
                        item(key = "page_footer") {
                            PageFooter(
                                page = page,
                                totalPage = totalPage,
                                loading = loadingMore,
                                infinite = store.infiniteScroll,
                                onPrev = { if (page > 1) jumpTo = page - 1 },
                                onNext = {
                                    // 下一页用累加预取（保留已加载内容），跳页用 jumpTo
                                    if (page < totalPage && !loadingMore) {
                                        jumpTo = page + 1
                                    }
                                },
                                onJump = { target -> jumpTo = target },
                                onToggleInfinite = { store.infiniteScroll = it },
                            )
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

/** 列表底部分页控件：无限下滑开关 + 上一页/页码/下一页 + 跳页输入。 */
@Composable
private fun PageFooter(
    page: Int,
    totalPage: Int,
    loading: Boolean,
    infinite: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onJump: (Int) -> Unit,
    onToggleInfinite: (Boolean) -> Unit,
) {
    var jumpText by remember { mutableStateOf("") }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (loading) {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
            )
        }
        // 无限下滑开关
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "无限下滑",
                style = MaterialTheme.typography.labelMedium,
                color = LocalStatusColors.current.textTertiary,
            )
            androidx.compose.material3.Switch(
                checked = infinite,
                onCheckedChange = onToggleInfinite,
                modifier = Modifier.height(24.dp),
            )
        }
        if (!infinite) {
            // 翻页控件
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.material3.OutlinedButton(onClick = onPrev, enabled = page > 1) {
                    Text("上一页")
                }
                Text(
                    "$page / $totalPage",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                androidx.compose.material3.OutlinedButton(
                    onClick = onNext,
                    enabled = page < totalPage,
                ) { Text("下一页") }
            }
            // 跳页
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                androidx.compose.material3.OutlinedTextField(
                    value = jumpText,
                    onValueChange = { jumpText = it.filter { c -> c.isDigit() } },
                    label = { Text("跳到第几页") },
                    singleLine = true,
                    modifier = Modifier.width(140.dp),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                    ),
                )
                androidx.compose.material3.Button(onClick = {
                    jumpText.toIntOrNull()?.let { onJump(it) }
                    jumpText = ""
                }) { Text("跳转") }
            }
        } else {
            Text(
                "下滑到底自动加载下一页",
                style = MaterialTheme.typography.labelSmall,
                color = LocalStatusColors.current.textTertiary,
            )
        }
    }
}
