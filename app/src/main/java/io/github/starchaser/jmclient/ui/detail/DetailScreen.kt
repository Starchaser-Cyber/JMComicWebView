package io.github.starchaser.jmclient.ui.detail

import io.github.starchaser.jmclient.ui.component.JmCover
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.AlbumDetail
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.Chapter
import io.github.starchaser.jmclient.data.model.TagItem
import io.github.starchaser.jmclient.data.model.TagType
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.LoadingBox
import io.github.starchaser.jmclient.ui.theme.LocalStatusColors
import io.github.starchaser.jmclient.ui.vm.DetailViewModel
import io.github.starchaser.jmclient.ui.vm.VmFactory
import kotlinx.coroutines.launch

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
    // 详情走 ViewModel：返回再进来直接命中缓存，不重新拉
    val vm: DetailViewModel = viewModel(
        key = "detail_$albumId",
        factory = VmFactory { DetailViewModel(repo, albumId) },
    )
    val st by vm.state.collectAsState()
    val detail = st.detail
    val loading = st.loading
    val error = st.error
    // 「待删除」的条目仍留在存储里等同步，但用户视角算未收藏
    var fav by remember(albumId) {
        mutableStateOf(
            store.favorites().any { it.id == albumId && it.syncState != io.github.starchaser.jmclient.data.model.SyncState.PENDING_REMOVE }
        )
    }
    val scope = rememberCoroutineScope()

    // 首次拿到详情时记一次浏览历史（缓存命中也会走，不重复记）
    LaunchedEffect(detail?.album?.id) {
        val a = detail?.album ?: return@LaunchedEffect
        fav = store.favorites().any {
            it.id == a.id && it.syncState != io.github.starchaser.jmclient.data.model.SyncState.PENDING_REMOVE
        }
        store.recordHistory(a)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        detail?.album?.title ?: fallbackTitle ?: "详情",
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
                    IconButton(
                        onClick = {
                            val a = detail?.album ?: return@IconButton
                            // 未登录也能收藏：先写本地，登录后由 SyncEngine 推到账号
                            val loggedIn = syncEngine.isLoggedIn()
                            val nowFav = store.toggleFavorite(a, loggedIn)
                            fav = nowFav
                            scope.launch {
                                val msg = when {
                                    !nowFav -> "已取消收藏"
                                    loggedIn -> "已收藏，正在同步到账号"
                                    else -> "已收藏到本地，登录后自动同步"
                                }
                                android.widget.Toast
                                    .makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT)
                                    .show()
                                // 已登录时立即推一次，失败也没关系（保留 PENDING_* 下次重试）
                                if (loggedIn) syncEngine.syncAll()
                            }
                        }
                    ) {
                        Icon(
                            if (fav) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = if (fav) "取消收藏" else "收藏",
                            tint = if (fav) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
                loading -> LoadingBox()
                error != null -> ErrorBox(error = error!!, onRetry = { vm.load(force = true) }, onOpenWeb = onOpenWeb)
                detail == null -> EmptyBox()
                else -> DetailContent(
                    detail = detail!!,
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
    lastChapter: Triple<String, String, Int>?,
    onRead: (Chapter) -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onOpenComments: () -> Unit,
    onOpenTag: (String, String) -> Unit = { _, _ -> },
    onOpenAuthor: (String) -> Unit = {},
    repo: io.github.starchaser.jmclient.data.repo.JmRepository? = null,
    store: io.github.starchaser.jmclient.data.store.LocalStore? = null,
) {
    var selectMode by remember(detail.album.id) { mutableStateOf(false) }
    var selectedIds by remember(detail.album.id) { mutableStateOf(setOf<String>()) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val album = detail.album
    // 三个标签页：介绍 / 目录 / 评论。目录是默认页，
    // 因为绝大多数人点进来就是要选话看。
    // 1.1 的 bug：原来写 `remember { mutableIntStateOf(1) }`，缺 key。
    // Compose 在同一 Activity 内复用组合，remember 的值被上一个详情页污染——
    // 上次切到「漫畫介紹」后，之后进任何漫画都停在介绍页。
    // 现在按 albumId 加 key（换漫画必重置），默认值 0 = 漫畫介紹（按需求指定）。
    var tab by remember(detail.album.id) { mutableIntStateOf(0) }
    var reverseChapter by remember(detail.album.id) { mutableStateOf(false) }

    // 滚动位置跨页面保留：从阅读器返回时停在原来的目录位置
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 28.dp)) {
        // ── Hero：模糊封面铺底 + 标题叠在图上 ──
        item {
            Box(Modifier.fillMaxWidth().height(300.dp).clipToBounds()) {
                JmCover(
                    url = album.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = io.github.starchaser.jmclient.ui.motion.albumCoverSharedElementOrSelf(Modifier.fillMaxSize(), album.id),
                )
                // 自下而上的暗化渐变：保证叠在图上的白字可读
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.15f),
                            0.45f to Color.Black.copy(alpha = 0.35f),
                            1f to Color.Black.copy(alpha = 0.85f),
                        )
                    )
                )
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    Text(
                        album.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        album.author ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.clickable { album.author?.let(onOpenAuthor) },
                    )
                    Text(
                        "${album.chapterCount} 话",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                    )
                }
            }
        }

        // ── 全宽琥珀主按钮 ──
        item {
          StaggerOnce(album.id, delayMs = 85) {
            val target = when {
                lastChapter != null -> detail.chapters.firstOrNull { it.id == lastChapter.first }
                else -> null
            } ?: detail.chapters.firstOrNull()
            Button(
                onClick = { target?.let(onRead) },
                enabled = target != null,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                contentPadding = PaddingValues(vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (lastChapter != null) "继续阅读 第 ${target?.index ?: 1} 话" else "开始阅读",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
          }
        }

        // ── 三个标签页 ──
        item {
          StaggerOnce(album.id, delayMs = 115) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                listOf("漫畫介紹", "目錄", "評論").forEachIndexed { i, label ->
                    val selected = tab == i
                    Column(
                        Modifier
                            .clickable { tab = i }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onSurface
                            else LocalStatusColors.current.textTertiary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier
                                .width(28.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else Color.Transparent
                                )
                        )
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(LocalStatusColors.current.hairline)
            )
          }
        }

        when (tab) {
            // ── 介绍：统计 + 車號 + 简介 ──
            0 -> {
                item {
                  StaggerOnce(album.id, delayMs = 145) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        StatCell("${album.likes}", "喜歡")
                        StatCell("${album.chapterCount}", "話數")
                        StatCell("${detail.chapters.size}", "章節")
                        StatCell(album.author ?: "-", "作者")
                        StatCell("${detail.recommend.size}", "推薦")
                        StatCell(if (album.isLiked) "已讚" else "未讚", "狀態")
                    }
                  }
                }
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            "車號",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(6.dp))
                        SelectableText(album.id, LocalStatusColors.current.accentInk)
                        Spacer(Modifier.height(20.dp))
                        Text(
                            "简介",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(6.dp))
                        // 站点在无简介时会填占位词「詳情」/「详情」，不是真内容
                        // 解析器已过滤站点占位词（詳情/简介/叙述…），
                        // 这里拿到 null 就是站点真的没写简介。
                        val desc = album.description?.trim()?.takeIf { it.isNotBlank() }
                            ?: "作者没有写简介。"
                        Text(
                            desc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                }
                if (album.tagItems.isNotEmpty()) {
                    item {
                        TagGroups(album.tagItems, onOpenTag, store)
                        Spacer(Modifier.height(16.dp))
                    }
                } else if (album.tags.isNotEmpty()) {
                    // 旧数据（1.1 及更早存的收藏/历史）只有扁平 tags，兜底平铺
                    item {
                        FlowTags(album.tags) { t -> onOpenTag(t, "tag") }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }

            // ── 目录：两列章节网格 ──
            1 -> {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "章节 ${detail.chapters.size}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (reverseChapter) "倒序" else "正序",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalStatusColors.current.accentInk,
                            modifier = Modifier.clickable { reverseChapter = !reverseChapter }.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                        Text(
                            if (selectMode) "完成" else "批量下载",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalStatusColors.current.accentInk,
                            modifier = Modifier.clickable {
                                if (selectMode) {
                                    // 点击「完成」触发下载
                                    val targets = detail.chapters.filter { it.id in selectedIds }
                                    if (targets.isNotEmpty()) {
                                        targets.forEach { c ->
                                            io.github.starchaser.jmclient.data.download.DownloadManager.enqueue(
                                                ctx, store!!, repo!!, album.id, album.title, c.id, c.name,
                                            )
                                        }
                                        android.widget.Toast.makeText(ctx, "已加入 ${targets.size} 话下载", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                    selectedIds = emptySet()
                                }
                                selectMode = !selectMode
                            }.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                        if (selectMode) {
                            Text(
                                if (selectedIds.size == detail.chapters.size) "取消全选" else "全选",
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalStatusColors.current.accentInk,
                                modifier = Modifier.clickable {
                                    selectedIds = if (selectedIds.size == detail.chapters.size) emptySet()
                                    else detail.chapters.map { it.id }.toSet()
                                }.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                if (detail.chapters.isEmpty()) {
                    item { EmptyBox("暂无章节，可能已下架", Modifier.height(120.dp)) }
                } else {
                    item {
                        val orderedChapters = if (reverseChapter) detail.chapters.reversed() else detail.chapters
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.height((((detail.chapters.size + 2) / 3) * 58 + 8).dp),
                            userScrollEnabled = false,
                        ) {
                            items(orderedChapters, key = { it.id }) { c ->
                                val isLast = lastChapter?.first == c.id
                                val selected = c.id in selectedIds
                                Surface(
                                    onClick = {
                                        if (selectMode) {
                                            selectedIds = if (selected) selectedIds - c.id else selectedIds + c.id
                                        } else onRead(c)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else if (isLast) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerLow,
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            c.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                                            else if (isLast) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── 评论：入口卡片，点进去看全部 ──
            2 -> {
                item {
                    Surface(
                        onClick = onOpenComments,
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Menu,
                                contentDescription = null,
                                tint = LocalStatusColors.current.accentInk,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "查看全部评论",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                ">",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocalStatusColors.current.textTertiary,
                            )
                        }
                    }
                }
            }
        }

        // ── 相关推荐（任何标签页下都显示，支持换一批）──
        if (detail.recommend.isNotEmpty()) {
            item {
                var recSeed by remember(detail.album.id) { mutableStateOf(0) }
                val shuffledRec = remember(detail.recommend, recSeed) {
                    if (recSeed == 0) detail.recommend else detail.recommend.shuffled(java.util.Random(recSeed.toLong()))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("相关推荐", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("换一批", style = MaterialTheme.typography.labelLarge, color = LocalStatusColors.current.accentInk, modifier = Modifier.clickable { recSeed++ }.padding(8.dp))
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height((((shuffledRec.size + 2) / 3) * 240).dp),
                    userScrollEnabled = false,
                ) {
                    items(shuffledRec, key = { it.id }) { a ->
                        AlbumCard(album = a, onClick = { onOpenAlbum(a.id, a.title) })
                    }
                }
            }
        }
    }
}

/** 六项统计里的一格：数值在上，标签在下。 */
@Composable
private fun StatCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = LocalStatusColors.current.textTertiary,
        )
    }
}

/** 可长按复制的車號。 */
@Composable
private fun SelectableText(text: String, color: androidx.compose.ui.graphics.Color) {
    androidx.compose.foundation.text.selection.SelectionContainer {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            modifier = Modifier
                .background(
                    MaterialTheme.colorScheme.surfaceContainerLow,
                    RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/**
 * 词条分组展示。
 *
 * 按站点 data-type 分组（作品 / 登场人物 / 分类标签 / 作者 / 上传者），
 * 每组带小标题，组内词条横排可滑动。
 * 点击时把词条类型对应的搜索范围一起带过去（见 TagType.scope）。
 */
@Composable
private fun TagGroups(tagItems: List<TagItem>, onOpenTag: (String, String) -> Unit, store: io.github.starchaser.jmclient.data.store.LocalStore? = null) {
    val ctxTag = androidx.compose.ui.platform.LocalContext.current
    // 保持站点原顺序分组
    val groups = remember(tagItems) { tagItems.groupBy { it.type } }
    Column(Modifier.padding(horizontal = 16.dp)) {
        groups.forEach { (type, items) ->
            Text(
                type.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.type.name + it.value }) { t ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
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
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 扁平标签横排（旧数据兜底）。点击跳转搜索该标签。 */
@Composable
private fun FlowTags(tags: List<String>, onOpenTag: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tags) { t ->
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                onClick = { onOpenTag(t) },
            ) {
                Text(
                    t,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}


/** 错峰入场动画：只在首次进入详情时按延迟播放一次，返回保位不重播；开启减少动画时直接显示 */
@Composable
private fun StaggerOnce(albumId: String, delayMs: Int, content: @Composable () -> Unit) {
    val reduce = io.github.starchaser.jmclient.ui.theme.LocalReduceMotion.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var visible by remember(albumId) { mutableStateOf(reduce) }
    LaunchedEffect(albumId) {
        if (!reduce) {
            kotlinx.coroutines.delay(delayMs.toLong())
            visible = true
        }
    }
    val alpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduce) androidx.compose.animation.core.tween(80)
        else androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f),
        label = "staggerAlpha",
    )
    val ty by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (visible) 0.dp else 8.dp,
        animationSpec = if (reduce) androidx.compose.animation.core.tween(80)
        else androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f),
        label = "staggerOffset",
    )
    Box(Modifier.graphicsLayer { this.alpha = alpha; translationY = ty.toPx() }) { content() }
}
