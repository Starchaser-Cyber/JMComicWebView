package io.github.starchaser.jmclient.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.SearchFilter
import io.github.starchaser.jmclient.data.model.SearchScope
import io.github.starchaser.jmclient.data.model.SortOrder
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.LoadingBox
import io.github.starchaser.jmclient.ui.theme.LocalStatusColors
import kotlinx.coroutines.launch

/** 搜索结果列表的保存器：Album 是 @Serializable，用 JSON 字符串跨页面保留结果。 */
private val SearchJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

private val AlbumListSaver: Saver<List<Album>, String> = Saver(
    save = { SearchJson.encodeToString(it) },
    restore = { runCatching { SearchJson.decodeFromString<List<Album>>(it) }.getOrDefault(emptyList()) },
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    repo: JmRepository,
    store: LocalStore,
    onOpenAlbum: (Album) -> Unit,
    onOpenWeb: () -> Unit,
    initialKeyword: String = "",
    /**
     * 初始搜索范围（详情页点词条跳转时带上）。
     * 取值见 TagType.scope：works / author / tag / actor / all。
     * 认不出的一律回退「作品」，避免落到不存在的范围。
     */
    initialScope: String = "",
    /**
     * 是否为独立页面（从详情页词条/未找到页 push 出来的 Route.SearchWithKeyword）。
     * false = 搜索 tab，由 MainScaffold 的外层 Scaffold 处理状态栏 inset；
     * true = 独立路由，顶栏自己吃 inset，否则会钻进状态栏。
     */
    standalone: Boolean = false,
    /** 独立页面返回（仅 standalone=true 时显示返回箭头） */
    onBack: () -> Unit = {},
    /** 漫画号不存在时回调（REQ-07） */
    onAlbumNotFound: (String) -> Unit = {},
) {
    // 关键词、结果、筛选、页码与滚动位置跨页面保留：进详情再返回时不丢搜索结果
    var keyword by rememberSaveable { mutableStateOf(initialKeyword) }
    var results by rememberSaveable(stateSaver = AlbumListSaver) { mutableStateOf<List<Album>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var searched by rememberSaveable { mutableStateOf(false) }
    var history by remember { mutableStateOf(store.searchHistory()) }
    var scope by rememberSaveable {
        mutableStateOf(
            when (initialScope) {
                "works" -> SearchScope.Work
                "author" -> SearchScope.Author
                "tag" -> SearchScope.Tag
                "actor" -> SearchScope.Actor
                else -> SearchScope.Work
            }
        )
    }
    var order by rememberSaveable { mutableStateOf(SortOrder.Latest) }
    var timeRangeSel by rememberSaveable { mutableStateOf("a") }
    var categorySel by rememberSaveable { mutableStateOf("") }
    var showAdvancedFilter by remember { mutableStateOf(false) }
    var showBlockedInSearch by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(1) }
    var totalPage by rememberSaveable { mutableStateOf(1) }
    var requestTicket by remember { mutableIntStateOf(0) }
    val scopeJob = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val historyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val displayResults = if (showBlockedInSearch) results else results.filterNot { store.isBlockedAlbum(it) }
    val resultsGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    fun runSearch(targetPage: Int, append: Boolean) {
        if (keyword.isBlank()) return
        // 竞态保护：快速改筛选条件时，旧的请求结果不能覆盖新的
        val ticket = ++requestTicket
        scopeJob.launch {
            if (append) loadingMore = true else loading = true
            error = null
            searched = true
            try {
                val filter = SearchFilter(scope = scope, order = order, timeRange = timeRangeSel, category = categorySel)
                val r = repo.search(keyword, targetPage, filter)
                if (ticket != requestTicket) return@launch   // 已被更新的请求取代
                results = if (append) (results + r.albums).distinctBy { it.id } else r.albums
                totalPage = r.totalPage
                page = targetPage
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: RepoException) {
                if (ticket == requestTicket) error = e.error
            } catch (e: Exception) {
                if (ticket == requestTicket) error = AppError.Unknown(e.message)
            } finally {
                if (ticket == requestTicket) {
                    loading = false
                    loadingMore = false
                }
            }
        }
    }

    // 漫画号直达提示："JM1196553" 这类编号
    var jmIdHint by remember { mutableStateOf(false) }
    val jmIdPattern = remember { Regex("(?i)^jm\\d+$") }

    fun doSearch() {
        val q = keyword.trim()
        if (q.isBlank()) return
        store.addSearch(q)
        history = store.searchHistory()
        keyboard?.hide()
        // 漫画号：JM + 数字，直达详情页
        val m = jmIdPattern.matchEntire(q)
        if (m != null) {
            val id = q.substring(2) // 去掉 "JM"
            scopeJob.launch {
                loading = true
                error = null
                searched = true
                try {
                    val detail = repo.album(id)
                    onOpenAlbum(detail.album)
                } catch (e: Throwable) {
                    // 区分错误类型，不能一律回落关键词搜索：
                    //  - 编号确实不存在 → 独立「未找到」页面（REQ-07）
                    //  - 网络/超时/Cloudflare → 普通错误态，可重试，不误报「未找到」
                    val appError = (e as? io.github.starchaser.jmclient.data.repo.RepoException)?.error
                    when (appError) {
                        is AppError.AlbumNotFound -> onAlbumNotFound(id)
                        is AppError.Cloudflare,
                        is AppError.Offline,
                        is AppError.Timeout -> error = appError
                        else -> {
                            // 解析失败等其它情况：按关键词搜索兜底
                            jmIdHint = false
                            runSearch(1, append = false)
                        }
                    }
                } finally {
                    loading = false
                }
            }
            return
        }
        runSearch(1, append = false)
    }

    // 从词条跳转进来时自动搜索（须放在 doSearch 定义之后）
    // 已搜索过（从详情返回恢复的状态）就不再重发请求，保留结果与滚动位置
    LaunchedEffect(initialKeyword) {
        if (initialKeyword.isNotBlank() && !searched) doSearch()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = if (standalone) TopAppBarDefaults.windowInsets else WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    if (standalone) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                title = {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = {
                            keyword = it
                            jmIdHint = jmIdPattern.matchEntire(it.trim()) != null
                        },
                        placeholder = { Text("搜索作品 / 作者 / 标签，或输入 JM 编号", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            if (keyword.isNotBlank()) {
                                IconButton(onClick = { keyword = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "清空")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                    )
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
                jmIdHint -> EmptyBox("检测到漫画号，点搜索/回车直接打开该漫画")
                loading -> LoadingBox()
                error != null -> ErrorBox(error = error!!, onRetry = { runSearch(1, false) }, onOpenWeb = onOpenWeb)
                !searched -> {
                    if (history.isEmpty()) {
                        EmptyBox("输入关键词开始搜索")
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), state = historyListState) {
                            item {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "搜索记录",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = {
                                        store.clearSearch()
                                        history = emptyList()
                                    }) { Text("清除搜索记录", style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                            items(history, key = { it }) { k ->
                                // 对齐官方 StyleSheet：history paddingVertical 5 / paddingHorizontal 10 / borderBottomWidth 1
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { keyword = k; doSearch() }
                                        .padding(horizontal = 10.dp)
                                        .heightIn(min = 40.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        k,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            store.removeSearch(k)
                                            history = store.searchHistory()
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "删除这条记录",
                                            modifier = Modifier.size(16.dp),
                                            tint = LocalStatusColors.current.textTertiary,
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = LocalStatusColors.current.hairline,
                                )
                            }
                        }
                    }
                }
                results.isEmpty() -> EmptyBox("没有找到相关作品，换个关键词或改搜索范围")
                else -> Column(Modifier.fillMaxSize()) {
                    // 范围与排序筛选
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        SearchScope.entries.forEach { s ->
                            FilterChip(
                                selected = scope == s,
                                onClick = { scope = s; runSearch(1, false) },
                                label = { Text(s.label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    ) {
                        SortOrder.entries.forEach { o ->
                            FilterChip(
                                selected = order == o,
                                onClick = { order = o; runSearch(1, false) },
                                label = { Text(o.label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    // D2 高级筛选折叠入口（渐进披露）
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { showAdvancedFilter = !showAdvancedFilter }) {
                            val activeCount = (if (timeRangeSel != "a") 1 else 0) + (if (categorySel.isNotEmpty()) 1 else 0)
                            Text(if (showAdvancedFilter) "收起筛选 ^" else "筛选${if (activeCount > 0) " ($activeCount)" else ""}")
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    if (showAdvancedFilter) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            listOf("a" to "全部", "t" to "今天", "w" to "本周", "m" to "本月").forEach { (v, label) ->
                                FilterChip(
                                    selected = timeRangeSel == v,
                                    onClick = { timeRangeSel = v; runSearch(1, false) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            listOf("" to "全部类型", "hanman" to "韩漫", "doujin" to "同人", "single" to "单本", "short" to "短篇").forEach { (v, label) ->
                                FilterChip(
                                    selected = categorySel == v,
                                    onClick = { categorySel = v; runSearch(1, false) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "已加载 ${results.size} 本 · 第 $page/$totalPage 页",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (page < totalPage) {
                            TextButton(
                                onClick = { runSearch(page + 1, append = true) },
                                enabled = !loadingMore,
                            ) {
                                if (loadingMore) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.height(14.dp).padding(horizontal = 4.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                } else {
                                    Text("下一页", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    LazyVerticalGrid(
                        state = resultsGridState,
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(displayResults, key = { it.id }) { a ->
                            AlbumCard(album = a, onClick = { onOpenAlbum(a) })
                        }
                    }
                }
            }
        }
    }
}
