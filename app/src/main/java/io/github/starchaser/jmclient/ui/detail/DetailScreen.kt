package io.github.starchaser.jmclient.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.starchaser.jmclient.data.model.AlbumDetail
import io.github.starchaser.jmclient.data.model.Chapter
import io.github.starchaser.jmclient.data.model.TagItem
import io.github.starchaser.jmclient.data.model.TagType
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.JmCover
import io.github.starchaser.jmclient.ui.component.LoadingBox
import io.github.starchaser.jmclient.ui.component.rememberCachedListState
import io.github.starchaser.jmclient.ui.component.rememberCachedValue
import io.github.starchaser.jmclient.ui.theme.LocalReduceMotion
import io.github.starchaser.jmclient.ui.vm.DetailViewModel
import io.github.starchaser.jmclient.ui.vm.VmFactory
import kotlinx.coroutines.launch

/**
 * 详情页（Material 3，与确认稿一致）：
 * 封面大图 Hero → 圆角叠加信息面板（标题 / 作者·分类 / 统计行 / 主按钮继续阅读 + 收藏按钮）
 * → PrimaryTabRow（介绍 / 目录 / 评论）
 * 介绍内容顺序：简介文字 → 标签组（Chip） → 相关推荐（标签位于简介与相关推荐之间）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    albumId: String,
    fallbackTitle: String?,
    repo: JmRepository,
    store: LocalStore,
    onBack: () -> Unit,
    onRead: (Chapter) -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onOpenWeb: () -> Unit,
    onOpenComments: () -> Unit = {},
    onOpenTag: (String, String) -> Unit = { _, _ -> },
    onOpenAuthor: (String) -> Unit = {},
    syncEngine: io.github.starchaser.jmclient.data.sync.SyncEngine,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val vm: DetailViewModel = viewModel(
        key = "detail_$albumId",
        factory = VmFactory { DetailViewModel(repo, albumId) },
    )
    val st by vm.state.collectAsState()
    val detail = st.detail
    val loading = st.loading
    val error = st.error
    var fav by remember(albumId) {
        mutableStateOf(
            store.favorites().any { it.id == albumId && it.syncState != io.github.starchaser.jmclient.data.model.SyncState.PENDING_REMOVE }
        )
    }
    val scope = rememberCoroutineScope()

    LaunchedEffect(detail?.album?.id) {
        val a = detail?.album ?: return@LaunchedEffect
        fav = store.favorites().any {
            it.id == a.id && it.syncState != io.github.starchaser.jmclient.data.model.SyncState.PENDING_REMOVE
        }
        store.recordHistory(a)
    }

    fun toggleFav() {
        val a = detail?.album ?: return
        val loggedIn = syncEngine.isLoggedIn()
        val nowFav = store.toggleFavorite(a, loggedIn)
        fav = nowFav
        scope.launch {
            val msg = when {
                !nowFav -> "已取消收藏"
                loggedIn -> "已收藏，正在同步到账号"
                else -> "已收藏到本地，登录后自动同步"
            }
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
            if (loggedIn) syncEngine.syncAll()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = TopAppBarDefaults.windowInsets,
                title = {
                    Text(
                        detail?.album?.title ?: fallbackTitle ?: "作品详情",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { toggleFav() }) {
                        Icon(
                            if (fav) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = if (fav) "取消收藏" else "收藏",
                            tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                loading && detail == null -> LoadingBox()
                error != null && detail == null -> ErrorBox(error = error!!, onRetry = { vm.load(force = true) }, onOpenWeb = onOpenWeb)
                detail == null -> EmptyBox()
                else -> DetailContent(
                    detail = detail!!,
                    fav = fav,
                    onToggleFav = { toggleFav() },
                    onRead = onRead,
                    onOpenAlbum = onOpenAlbum,
                    onOpenComments = onOpenComments,
                    onOpenTag = onOpenTag,
                    onOpenAuthor = onOpenAuthor,
                    lastChapter = store.progress(albumId),
                    repo = repo,
                    store = store,
                )
            }
        }
    }
}

@Composable
private fun DetailContent(
    detail: AlbumDetail,
    fav: Boolean,
    onToggleFav: () -> Unit,
    lastChapter: Triple<String, String, Int>?,
    onRead: (Chapter) -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onOpenComments: () -> Unit,
    onOpenTag: (String, String) -> Unit = { _, _ -> },
    onOpenAuthor: (String) -> Unit = {},
    repo: io.github.starchaser.jmclient.data.repo.JmRepository? = null,
    store: LocalStore? = null,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val album = detail.album
    var selectMode by remember(detail.album.id) { mutableStateOf(false) }
    var selectedIds by remember(detail.album.id) { mutableStateOf(setOf<String>()) }
    var expandDesc by remember(detail.album.id) { mutableStateOf(false) }
    var tab by rememberCachedValue("detail_tab_${detail.album.id}") { 0 }
    var reverseChapter by rememberCachedValue("detail_rev_${detail.album.id}") { false }
    val listState = rememberCachedListState("detail_list")
    var showBatchDialog by remember { mutableStateOf(false) }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        // 1) Hero 封面大图（带暗角渐变，纯视觉）
        item(key = "hero") {
            Box(Modifier.fillMaxWidth().height(236.dp)) {
                JmCover(
                    url = album.cover,
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = io.github.starchaser.jmclient.ui.motion.albumCoverSharedElementOrSelf(Modifier.fillMaxSize(), album.id),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.08f),
                            0.65f to Color.Black.copy(alpha = 0.22f),
                            1f to MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
                        )
                    )
                )
            }
        }

        // 2) 圆角叠加信息面板
        item(key = "info_panel") {
            Surface(
                modifier = Modifier.fillMaxWidth().offset(y = (-28).dp),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        album.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!album.author.isNullOrBlank()) {
                            Text(
                                album.author,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { onOpenAuthor(album.author) },
                            )
                            Text("·", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            listOfNotNull(album.category?.takeIf { it.isNotBlank() }, album.updateText?.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { "已收录" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    // 统计行：话数 · 喜欢 · 推荐
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("${album.chapterCount} 话", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (album.isLiked) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder, contentDescription = null, tint = if (album.isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(formatCount(album.likes), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("车号 ${album.id}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    val target = when {
                        lastChapter != null -> detail.chapters.firstOrNull { it.id == lastChapter.first }
                        else -> null
                    } ?: detail.chapters.firstOrNull()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { target?.let(onRead) },
                            enabled = target != null,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(44.dp),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (lastChapter != null) "继续阅读 ${target?.name?.takeIf { it.isNotBlank() } ?: "第 ${target?.index ?: 1} 话"}" else "开始阅读",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        FilledTonalButton(
                            onClick = onToggleFav,
                            shape = CircleShape,
                            modifier = Modifier.size(44.dp),
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Icon(
                                if (fav) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = if (fav) "已收藏（点击取消）" else "收藏到书架",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }

        // 3) PrimaryTabRow
        item(key = "tabs") {
            Surface(modifier = Modifier.fillMaxWidth().offset(y = (-18).dp), color = MaterialTheme.colorScheme.surface) {
                PrimaryTabRow(
                    selectedTabIndex = tab.coerceIn(0, 2),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    divider = {
                        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    },
                ) {
                    val labels = listOf("介绍", "目录", "评论")
                    labels.forEachIndexed { i, label ->
                        Tab(
                            selected = tab == i,
                            onClick = { tab = i },
                            text = { Text(label, style = MaterialTheme.typography.titleSmall) },
                        )
                    }
                }
            }
        }

        item(key = "tab_spacer") { Spacer(Modifier.height(4.dp).offset(y = (-18).dp)) }

        when (tab.coerceIn(0, 2)) {
            0 -> {
                item(key = "intro") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).offset(y = (-10).dp)) {
                        val desc = album.description?.trim()?.takeIf { it.isNotBlank() && it != "詳情" && it != "详情" }
                            ?: "作者没有写简介。"
                        Text(
                            desc,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (expandDesc) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (desc.length > 60) {
                            Text(
                                if (expandDesc) "收起" else "展开全部",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { expandDesc = !expandDesc }.padding(vertical = 6.dp),
                            )
                        }

                        // 标签组：放在简介与相关推荐之间（用户指定位置）
                        Spacer(Modifier.height(8.dp))
                        TagGroups(album.tagItems, album.tags, onOpenTag, store)
                    }
                }
            }
            1 -> {
                item(key = "chapter_header") {
                    Surface(modifier = Modifier.fillMaxWidth().offset(y = (-8).dp), color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("章节 ${detail.chapters.size}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                TextButton(
                                    onClick = { reverseChapter = !reverseChapter },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) { Text(if (reverseChapter) "倒序" else "正序") }
                                TextButton(
                                    onClick = {
                                        if (selectMode && selectedIds.isNotEmpty()) {
                                            showBatchDialog = true
                                        } else {
                                            selectMode = !selectMode
                                            if (!selectMode) selectedIds = emptySet()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        when {
                                            selectMode && selectedIds.isNotEmpty() -> "下载已选 ${selectedIds.size} 话"
                                            selectMode -> "完成"
                                            else -> "批量下载"
                                        }
                                    )
                                }
                            }
                            if (selectMode) {
                                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = selectedIds.size == detail.chapters.size && detail.chapters.isNotEmpty(),
                                        onClick = {
                                            selectedIds = if (selectedIds.size == detail.chapters.size) emptySet()
                                            else detail.chapters.map { it.id }.toSet()
                                        },
                                        label = { Text(if (selectedIds.size == detail.chapters.size) "取消全选" else "全选") },
                                    )
                                    TextButton(onClick = { selectMode = false; selectedIds = emptySet() }) { Text("取消选择") }
                                }
                            }

                            if (detail.chapters.isEmpty()) {
                                EmptyBox("暂无章节，可能已下架", Modifier.height(120.dp))
                            } else {
                                val orderedChapters = if (reverseChapter) detail.chapters.reversed() else detail.chapters
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    orderedChapters.chunked(3).forEach { rowCh ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            rowCh.forEach { c ->
                                                val isLast = lastChapter?.first == c.id
                                                val sel = c.id in selectedIds
                                                Surface(
                                                    onClick = {
                                                        if (selectMode) {
                                                            selectedIds = if (sel) selectedIds - c.id else selectedIds + c.id
                                                        } else onRead(c)
                                                    },
                                                    shape = MaterialTheme.shapes.medium,
                                                    color = when {
                                                        sel -> MaterialTheme.colorScheme.primary
                                                        isLast -> MaterialTheme.colorScheme.primaryContainer
                                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                                    },
                                                    modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                                                ) {
                                                    Box(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            if (sel) {
                                                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
                                                                Spacer(Modifier.width(4.dp))
                                                            }
                                                            Text(
                                                                c.name,
                                                                style = MaterialTheme.typography.labelLarge,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                color = when {
                                                                    sel -> MaterialTheme.colorScheme.onPrimary
                                                                    isLast -> MaterialTheme.colorScheme.onPrimaryContainer
                                                                    else -> MaterialTheme.colorScheme.onSurface
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            repeat(3 - rowCh.size) { Spacer(Modifier.weight(1f)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                item(key = "comments_entry") {
                    Surface(modifier = Modifier.fillMaxWidth().offset(y = (-8).dp), color = MaterialTheme.colorScheme.surface) {
                        Card(
                            onClick = onOpenComments,
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("查看全部评论", style = MaterialTheme.typography.titleSmall)
                                    Text("去评论区看看大家的讨论", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // 4) 相关推荐（始终在标签之后）
        if (detail.recommend.isNotEmpty()) {
            item(key = "recommend") {
                Surface(modifier = Modifier.fillMaxWidth().offset(y = (-8).dp), color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        var recSeed by remember(detail.album.id) { mutableIntStateOf(0) }
                        val shuffledRec = remember(detail.recommend, recSeed) {
                            if (recSeed == 0) detail.recommend else detail.recommend.shuffled(java.util.Random(recSeed.toLong()))
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("相关推荐", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { recSeed++ }) { Text("换一批") }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            shuffledRec.take(12).chunked(3).forEach { rowItems ->
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    rowItems.forEach { a ->
                                        Box(Modifier.weight(1f)) {
                                            AlbumCard(album = a, onClick = { onOpenAlbum(a.id, a.title) })
                                        }
                                    }
                                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBatchDialog) {
        AlertDialog(
            onDismissRequest = { showBatchDialog = false },
            title = { Text("加入下载队列？") },
            text = { Text("将下载选中的 ${selectedIds.size} 话（共 ${selectedIds.size} 个章节）到本机。") },
            confirmButton = {
                Button(onClick = {
                    val targets = detail.chapters.filter { it.id in selectedIds }
                    if (targets.isNotEmpty() && store != null && repo != null) {
                        targets.forEach { c ->
                            io.github.starchaser.jmclient.data.download.DownloadManager.enqueue(
                                ctx, store, repo, album.id, album.title, c.id, c.name,
                            )
                        }
                        android.widget.Toast.makeText(ctx, "已加入 ${targets.size} 话下载", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    selectedIds = emptySet()
                    selectMode = false
                    showBatchDialog = false
                }) { Text("开始下载") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDialog = false }) { Text("取消") }
            },
        )
    }
}

private fun formatCount(n: Int): String = when {
    n >= 10000 -> String.format(java.util.Locale.US, "%.1f万", n / 10000.0)
    n >= 1000 -> String.format(java.util.Locale.US, "%.1fk", n / 1000.0)
    else -> n.toString()
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TagGroups(
    tagItems: List<TagItem>,
    flatTags: List<String>,
    onOpenTag: (String, String) -> Unit,
    store: LocalStore? = null,
) {
    val ctxTag = androidx.compose.ui.platform.LocalContext.current
    if (tagItems.isEmpty()) {
        if (flatTags.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                items(flatTags, key = { it }) { t ->
                    FilterChip(selected = false, onClick = { onOpenTag(t, "tag") }, label = { Text(t) })
                }
            }
        }
        return
    }
    val groups = remember(tagItems) { tagItems.groupBy { it.type } }
    Column(Modifier.fillMaxWidth()) {
        groups.forEach { (type, items) ->
            Text(
                type.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
            )
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items.forEach { t ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.combinedClickable(
                            onClick = { onOpenTag(t.query, type.scope) },
                            onLongClick = {
                                if (store != null) {
                                    store.addBlockedTag(t.value)
                                    android.widget.Toast.makeText(ctxTag, "已屏蔽标签「${t.value}」，可在设置中管理", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                        ),
                    ) {
                        Text(
                            t.value,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}
