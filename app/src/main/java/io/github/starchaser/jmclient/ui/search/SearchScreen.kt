package io.github.starchaser.jmclient.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import io.github.starchaser.jmclient.ui.component.InfoNoteBox
import io.github.starchaser.jmclient.ui.component.LoadingBox
import io.github.starchaser.jmclient.ui.component.rememberCachedGridState
import io.github.starchaser.jmclient.ui.component.rememberCachedValue
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    repo: JmRepository,
    store: LocalStore,
    onOpenAlbum: (Album) -> Unit,
    onOpenWeb: () -> Unit,
    initialKeyword: String = "",
    initialScope: String = "",
    standalone: Boolean = false,
    onBack: () -> Unit = {},
    onAlbumNotFound: (String) -> Unit = {},
) {
    var keyword by rememberCachedValue("search_keyword") { initialKeyword }
    var results by rememberCachedValue("search_results") { emptyList<Album>() }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var searched by rememberCachedValue("search_searched") { false }
    var history by remember { mutableStateOf(store.searchHistory()) }
    var scope by rememberCachedValue("search_scope") {
        when (initialScope) {
            "works" -> SearchScope.Work
            "author" -> SearchScope.Author
            "tag" -> SearchScope.Tag
            "actor" -> SearchScope.Actor
            else -> SearchScope.Work
        }
    }
    var order by rememberCachedValue("search_order") { SortOrder.Latest }
    var timeRangeSel by rememberCachedValue("search_timeRange") { "a" }
    var categorySel by rememberCachedValue("search_category") { "" }
    var showAdvancedFilter by remember { mutableStateOf(false) }
    var showBlockedInSearch by remember { mutableStateOf(false) }
    var page by rememberCachedValue("search_page") { 1 }
    var totalPage by rememberCachedValue("search_totalPage") { 1 }
    var requestTicket by remember { mutableIntStateOf(0) }
    val scopeJob = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val displayResults = if (showBlockedInSearch) results else results.filterNot { store.isBlockedAlbum(it) }
    val resultsGridState = rememberCachedGridState("search_results_grid")

    fun runSearch(targetPage: Int, append: Boolean) {
        if (keyword.isBlank()) return
        val ticket = ++requestTicket
        scopeJob.launch {
            if (append) loadingMore = true else loading = true
            error = null
            searched = true
            try {
                val filter = SearchFilter(scope = scope, order = order, timeRange = timeRangeSel, category = categorySel)
                val r = repo.search(keyword, targetPage, filter)
                if (ticket != requestTicket) return@launch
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

    var jmIdHint by remember { mutableStateOf(false) }
    val jmIdPattern = remember { Regex("(?i)^jm\\d+$") }

    fun doSearch() {
        val q = keyword.trim()
        if (q.isBlank()) return
        store.addSearch(q)
        history = store.searchHistory()
        keyboard?.hide()
        val m = jmIdPattern.matchEntire(q)
        if (m != null) {
            val id = q.substring(2)
            scopeJob.launch {
                loading = true
                error = null
                searched = true
                try {
                    val detail = repo.album(id)
                    onOpenAlbum(detail.album)
                } catch (e: Throwable) {
                    val appError = (e as? RepoException)?.error
                    when (appError) {
                        is AppError.AlbumNotFound -> onAlbumNotFound(id)
                        is AppError.Cloudflare,
                        is AppError.Offline,
                        is AppError.Timeout -> error = appError
                        else -> {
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
                    TextField(
                        value = keyword,
                        onValueChange = {
                            keyword = it
                            jmIdHint = jmIdPattern.matchEntire(it.trim()) != null
                        },
                        placeholder = { Text("搜索作品 / 作者 / 标签", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        shape = RoundedCornerShape(28.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        trailingIcon = {
                            if (keyword.isNotBlank()) {
                                IconButton(onClick = { keyword = ""; jmIdHint = false }) {
                                    Icon(Icons.Default.Close, contentDescription = "清空")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                    )
                },
                actions = {
                    TextButton(onClick = { doSearch() }, enabled = keyword.isNotBlank()) { Text("搜索") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // 搜索范围分段按钮（作品 / 作者 / 标签 / 角色）
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                SearchScope.entries.forEachIndexed { i, s ->
                    SegmentedButton(
                        selected = scope == s,
                        onClick = {
                            scope = s
                            if (searched && keyword.isNotBlank()) runSearch(1, false)
                        },
                        shape = SegmentedButtonDefaults.itemShape(i, SearchScope.entries.size),
                        icon = { if (scope == s) Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    ) { Text(s.label, style = MaterialTheme.typography.labelLarge) }
                }
            }

            LazyRowSort(
                selected = order,
                onSelect = {
                    order = it
                    if (searched && keyword.isNotBlank()) runSearch(1, false)
                },
            )

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val activeCount = (if (timeRangeSel != "a") 1 else 0) + (if (categorySel.isNotEmpty()) 1 else 0)
                TextButton(onClick = { showAdvancedFilter = !showAdvancedFilter }) {
                    Text(if (showAdvancedFilter) "收起高级筛选" else if (activeCount > 0) "高级筛选（$activeCount）" else "高级筛选")
                }
                Spacer(Modifier.weight(1f))
                if (searched && keyword.isNotBlank()) {
                    Text(
                        "找到 $page/$totalPage 页 · 已加载 ${displayResults.size} 部",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (showAdvancedFilter) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    listOf("a" to "全部时间", "t" to "今天", "w" to "本周", "m" to "本月").forEach { (v, label) ->
                        FilterChip(
                            selected = timeRangeSel == v,
                            onClick = { timeRangeSel = v; runSearch(1, false) },
                            label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                            leadingIcon = if (timeRangeSel == v) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    listOf("" to "全部类型", "hanman" to "韓漫", "doujin" to "同人", "single" to "單本", "short" to "短篇").forEach { (v, label) ->
                        FilterChip(
                            selected = categorySel == v,
                            onClick = { categorySel = v; runSearch(1, false) },
                            label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                            leadingIcon = if (categorySel == v) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                        )
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    jmIdHint -> Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text("检测到漫画号格式，点「搜索」或键盘回车直接打开该作品。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(14.dp))
                        androidx.compose.material3.Button(onClick = { doSearch() }) { Text("打开漫画号") }
                    }
                    loading && results.isEmpty() -> LoadingBox()
                    error != null && results.isEmpty() -> ErrorBox(error = error!!, onRetry = { runSearch(1, false) }, onOpenWeb = onOpenWeb)
                    !searched -> {
                        if (history.isEmpty()) {
                            EmptyBox("输入关键词开始搜索，或输入 JM 编号直达作品")
                        } else {
                            LazyColumn(Modifier.fillMaxSize()) {
                                item {
                                    Row(
                                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("最近搜索", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { store.clearSearch(); history = emptyList() }) { Text("清空记录") }
                                    }
                                }
                                item {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                    ) {
                                        history.take(18).forEach { k ->
                                            SuggestionChip(
                                                onClick = { keyword = k; doSearch() },
                                                label = { Text(k, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            )
                                        }
                                    }
                                }
                                item { Spacer(Modifier.height(16.dp)) }
                                item {
                                    Text("历史关键词列表", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                }
                                items(history, key = { it }) { k ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { keyword = k; doSearch() }
                                            .padding(start = 16.dp, end = 8.dp)
                                            .heightIn(min = 48.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(12.dp))
                                        Text(
                                            k,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = { store.removeSearch(k); history = store.searchHistory() },
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "删除这条记录", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    results.isEmpty() -> EmptyBox("没有找到相关作品，换个关键词或改搜索范围")
                    else -> {
                        val blockedCount = results.size - displayResults.size
                        if (blockedCount > 0) {
                            TextButton(onClick = { showBlockedInSearch = !showBlockedInSearch }, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(if (showBlockedInSearch) "隐藏已屏蔽标签作品（$blockedCount 部）" else "已按标签屏蔽 $blockedCount 部 · 点击显示")
                            }
                        }
                        LazyVerticalGrid(
                            state = resultsGridState,
                            columns = GridCells.Fixed(store.gridColumns),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(displayResults, key = { it.id }) { a ->
                                AlbumCard(album = a, onClick = { onOpenAlbum(a) })
                            }
                            if (error != null && results.isNotEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    InfoNoteBox(text = "下一页加载失败：${error!!.message}")
                                }
                            }
                            if (page < totalPage) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "search_load_more") {
                                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                        if (loadingMore) {
                                            CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
                                        } else {
                                            androidx.compose.material3.OutlinedButton(onClick = { runSearch(page + 1, append = true) }) {
                                                Text("加载更多（第 ${page + 1}/$totalPage 页）")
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
    }
}

@Composable
private fun LazyRowSort(selected: SortOrder, onSelect: (SortOrder) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(SortOrder.entries.size) { i ->
            val o = SortOrder.entries[i]
            val sel = selected == o
            FilterChip(
                selected = sel,
                onClick = { onSelect(o) },
                label = { Text(o.label, style = MaterialTheme.typography.labelLarge) },
                leadingIcon = if (sel) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
            )
        }
    }
}
