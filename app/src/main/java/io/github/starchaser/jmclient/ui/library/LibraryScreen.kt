package io.github.starchaser.jmclient.ui.library

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.data.store.LibraryStore
import androidx.compose.runtime.collectAsState
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    store: LocalStore,
    repo: io.github.starchaser.jmclient.data.repo.JmRepository,
    initialTab: Int = 0,
    onBack: (() -> Unit)? = null,
    onOpenAlbum: (Album) -> Unit,
    onOpenLocalChapter: ((chapterId: String, chapterName: String, albumId: String, albumTitle: String) -> Unit)? = null,
    syncEngine: io.github.starchaser.jmclient.data.sync.SyncEngine,
    syncCoordinator: io.github.starchaser.jmclient.data.sync.SyncCoordinator? = null,
) {
    // 用 key 参与 remember，避免三个路由复用同一组合时 initialTab 被缓存
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var refresh by remember { mutableIntStateOf(0) }
    // 滚动位置跨页面保留：进详情再返回时停在原位置
    val downloadsState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    // 全局统一数据源：登录、同步、详情写历史后这里立即刷新
    val library by LibraryStore.state.collectAsState()
    val session by io.github.starchaser.jmclient.data.net.SessionStore.state.collectAsState()
    val favorites = if (library.revision > 0L) library.favorites else remember(library.revision) { store.visibleFavorites() }
    val history = if (library.revision > 0L) library.history else remember(library.revision) { store.history() }
    val downloads = library.downloads
    val pendingSync = remember(library) { store.pendingSyncCount() }
    val loggedIn = session.loggedIn ||
        io.github.starchaser.jmclient.data.net.JmSession.hasSessionCookie(repo.activeMirror)

    val hydrator = remember(repo, store) {
        io.github.starchaser.jmclient.data.library.AlbumMetadataHydrator(repo, store)
    }
    var folderFilter by remember { mutableStateOf("0") }
    var shelfQuery by remember { mutableStateOf("") }
    var sortByRecent by remember { mutableStateOf(true) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    val filterAlbums: (List<Album>) -> List<Album> = { list ->
        val q = shelfQuery.trim()
        val filtered = if (q.isEmpty()) list else list.filter { it.title.contains(q, ignoreCase = true) || (it.author ?: "").contains(q, ignoreCase = true) }
        if (sortByRecent || q.isNotEmpty()) filtered else filtered.sortedBy { it.title }
    }
    var customFolders by remember(library) { mutableStateOf(store.customFolders()) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var movingAlbumId by remember { mutableStateOf<String?>(null) }
    val list = when (tab) {
        0 -> filterAlbums(if (folderFilter == "0") favorites else store.favoritesIn(folderFilter))
        1 -> filterAlbums(history)
        else -> emptyList()
    }

    var syncing by remember { mutableStateOf(false) }
    var syncMsg by remember { mutableStateOf<String?>(null) }
    var lastSyncTime by remember { mutableStateOf(0L) }
    var syncingFavorites by remember { mutableStateOf(false) }
    var favSyncMsg by remember { mutableStateOf<String?>(null) }
    var lastFavSyncTime by remember { mutableStateOf(0L) }
    val scope = rememberCoroutineScope()

    // 历史：登录且有会话 Cookie 时拉云端历史并合并，再自动补齐元数据
    LaunchedEffect(loggedIn, refresh) {
        if (loggedIn) {
            syncing = true
            val remote = runCatching { repo.allHistory(maxPages = 5) }.getOrNull()
            if (remote != null && remote.isNotEmpty()) {
                // 云端历史在前（时间更近），本地独有历史按原顺序跟在后面
                val local = store.history()
                val remoteIds = remote.map { it.id }.toSet()
                val ordered = remote + local.filter { it.id !in remoteIds }
                val localById = local.associateBy { it.id }
                val mergedForStore = ordered.map { cloud ->
                    val old = localById[cloud.id]
                    if (old == null) cloud else {
                        val cleanTitle = if (!store.isPlaceholderTitle(cloud.title)) cloud.title else old.title
                        val cleanCover = when {
                            !cloud.cover.isNullOrBlank() -> cloud.cover
                            else -> old.cover
                        }
                        val cleanAuthor = cloud.author ?: old.author
                        cloud.copy(title = cleanTitle, cover = cleanCover, author = cleanAuthor)
                    }
                }
                val dedup = mergedForStore.distinctBy { it.id }
                store.replaceHistoryPreservingOrder(dedup)
                lastSyncTime = System.currentTimeMillis()
                syncMsg = null
                hydrator.enqueue(dedup)
            }
            syncing = false
        }
        // 本地历史里有未命名/旧封面的条目，即使未登录（已缓存详情）或云端拉失败也补齐
        hydrator.enqueue(store.history())
    }

    // 收藏：进入书架且已登录时自动拉云端收藏；有严格安全保护，失败绝不清空本地
    LaunchedEffect(loggedIn) {
        if (!loggedIn) return@LaunchedEffect
        syncingFavorites = true
        val r = syncCoordinator?.sync(force = false) ?: syncEngine.syncAll()
        syncingFavorites = false
        favSyncMsg = r.message
        if (r.ok) lastFavSyncTime = System.currentTimeMillis()
        LibraryStore.publish()
        hydrator.enqueue(store.favorites())
        // B4 新话检测：只在手动同步成功或首次进入已登录书架时后台静默对比（最多前 20 部）
        if (r.ok) {
            val nc = io.github.starchaser.jmclient.data.remote.NotificationCenter(store)
            runCatching {
                syncEngine.checkNewChapters().forEach { (alb, diff) ->
                    nc.addOrUpdate(
                        id = "new_chap_${alb.id}_${alb.chapterCount}",
                        title = "追更提醒：《${alb.title.take(24)}》",
                        content = "更新了 $diff 话，当前共 ${alb.chapterCount} 话，点击继续阅读",
                        type = "album_${alb.id}",
                        versionCode = alb.chapterCount,
                        level = "info",
                    )
                }
            }
        }
    }

    // 本地收藏里有占位标题/失效封面的也一并补齐
    LaunchedEffect(library.favorites.size) {
        hydrator.enqueue(library.favorites)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                // 作为 tab（onBack == null）时由 MainScaffold 的外层 Scaffold 处理状态栏 inset；
                // 作为独立路由 push 出来时（收藏/历史/下载）需要自己吃 inset，否则顶栏会钻进状态栏
                windowInsets = if (onBack != null) TopAppBarDefaults.windowInsets else WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                title = {
                    Column {
                        Text("书架", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                        Text(
                            "收藏 ${favorites.size} · 历史 ${history.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // 同步状态
                        val statusText = when {
                            !loggedIn -> "未登录，收藏仅保存在本机"
                            syncingFavorites -> "正在同步收藏…"
                            pendingSync > 0 -> "$pendingSync 条待同步"
                            lastFavSyncTime > 0L && (favSyncMsg == null || favSyncMsg!!.startsWith("同步完成")) ->
                                "已同步 " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(lastFavSyncTime))
                            favSyncMsg != null && favSyncMsg != "已同步" -> favSyncMsg!!
                            else -> "尚未同步收藏，点右上角同步"
                        }
                        Text(
                            statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!loggedIn || pendingSync > 0)
                                MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                actions = {
                    // 手动同步（仅收藏 tab 且已登录）
                    if (tab == 0 && loggedIn) {
                        IconButton(
                            enabled = !syncingFavorites,
                                                            onClick = {
                                syncingFavorites = true
                                scope.launch {
                                    val r = syncCoordinator?.sync(force = true) ?: syncEngine.syncAll()
                                    syncingFavorites = false
                                    favSyncMsg = r.message
                                    if (r.ok) lastFavSyncTime = System.currentTimeMillis()
                                    LibraryStore.publish()
                                    refresh++
                                }
                            },
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "同步收藏")
                        }
                    }
                    if (tab == 1 && history.isNotEmpty()) {
                        IconButton(
                            onClick = { confirmClearHistory = true }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "清空历史")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                listOf("收藏 ${favorites.size}", "历史 ${history.size}", "下载 ${downloads.size}").forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = tab == i,
                        onClick = { tab = i },
                        shape = SegmentedButtonDefaults.itemShape(i, 3),
                    ) { Text(label, style = MaterialTheme.typography.labelMedium) }
                }
            }

            if (tab != 2) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = shelfQuery,
                        onValueChange = { shelfQuery = it },
                        placeholder = { Text(if (tab == 0) "搜索书架内标题 / 作者" else "搜索历史") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { sortByRecent = !sortByRecent }) {
                        Text(if (sortByRecent) "时间序" else "标题序")
                    }
                }
            }

            if (tab == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.foundation.lazy.LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listItems(
                            listOf("0" to "全部", "default" to "默认分组") +
                                customFolders.map { it to it },
                            key = { it.first },
                        ) { (id, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = folderFilter == id,
                                onClick = { folderFilter = id },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    androidx.compose.material3.TextButton(onClick = {
                        newFolderName = ""
                        showFolderDialog = true
                    }) { Text("管理分组", style = MaterialTheme.typography.labelSmall) }
                }
            }

            Box(Modifier.fillMaxSize()) {
                if (tab == 2) {
                    // 下载列表
                    if (downloads.isEmpty()) {
                        EmptyBox("还没有下载，在详情页点下载按钮")
                    } else {
                        androidx.compose.foundation.lazy.LazyColumn(
                            state = downloadsState,
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            items(downloads.size, key = { downloads[it].chapterId }) { idx ->
                                val d = downloads[idx]
                                androidx.compose.material3.Surface(
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                ) {
                                    Column(
                                        Modifier
                                            .padding(14.dp)
                                            .fillMaxWidth()
                                            .clickable(enabled = d.donePages > 0) {
                                                onOpenLocalChapter?.invoke(d.chapterId, d.chapterName, d.albumId, d.albumTitle)
                                            }
                                    ) {
                                        Text(d.albumTitle, style = MaterialTheme.typography.bodyMedium)
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            d.chapterName + " · " + when (d.status) {
                                                1 -> "下载中 ${d.donePages}/${d.totalPages}"
                                                2 -> "已完成"
                                                3 -> "失败"
                                                else -> "等待"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (d.totalPages > 0 && d.status == 1) {
                                            Spacer(Modifier.height(6.dp))
                                            androidx.compose.material3.LinearProgressIndicator(
                                                progress = { d.donePages.toFloat() / d.totalPages },
                                                modifier = Modifier.fillMaxWidth().height(3.dp),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                        ) {
                                            if (d.status == 3 || d.status == 0) {
                                                androidx.compose.material3.TextButton(onClick = {
                                                    io.github.starchaser.jmclient.data.download.DownloadManager.enqueue(
                                                        io.github.starchaser.jmclient.data.net.JmHttp.appContext ?: return@TextButton,
                                                        store, repo, d.albumId, d.albumTitle, d.chapterId, d.chapterName,
                                                    )
                                                    refresh++
                                                }) { Text("重试", style = MaterialTheme.typography.labelSmall) }
                                            }
                                            androidx.compose.material3.TextButton(onClick = {
                                                val ctx = io.github.starchaser.jmclient.data.net.JmHttp.appContext
                                                if (ctx != null) {
                                                    io.github.starchaser.jmclient.data.download.DownloadManager.remove(
                                                        store, d.chapterId, true, ctx,
                                                    )
                                                }
                                                refresh++
                                            }) {
                                                Text("删除", style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (list.isEmpty()) {
                    EmptyBox(if (tab == 0) "还没有收藏，去首页逛逛" else "还没有浏览记录")
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(list, key = { it.id }) { a ->
                            Box {
                                AlbumCard(
                                album = a,
                                onClick = { onOpenAlbum(a) },
                                onCoverFailed = { hydrator.onCoverFailed(a) },
                            )
                                if (tab == 0) {
                                    androidx.compose.material3.Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        onClick = { movingAlbumId = a.id },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp),
                                    ) {
                                        Text(
                                            "分组",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 新建/删除分组对话框
    if (showFolderDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("收藏分组管理") },
            text = {
                Column {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.OutlinedTextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            placeholder = { Text("分组名") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.TextButton(onClick = {
                            if (newFolderName.isNotBlank()) {
                                store.createFolder(newFolderName)
                                newFolderName = ""
                                refresh++
                            }
                        }) { Text("新建") }
                    }
                    customFolders.forEach { f ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(f)
                            androidx.compose.material3.TextButton(onClick = {
                                store.deleteFolder(f)
                                if (folderFilter == f) folderFilter = "0"
                                refresh++
                            }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showFolderDialog = false }) { Text("完成") }
            },
        )
    }

    // 移动到分组对话框
    movingAlbumId?.let { aid ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { movingAlbumId = null },
            title = { Text("移动到分组") },
            text = {
                Column {
                    Text("默认分组", modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            store.assignFavoriteToFolder(aid, null)
                            movingAlbumId = null
                            refresh++
                        }
                        .padding(12.dp))
                    customFolders.forEach { f ->
                        Text(f, modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                store.assignFavoriteToFolder(aid, f)
                                movingAlbumId = null
                                refresh++
                            }
                            .padding(12.dp))
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { movingAlbumId = null }) { Text("取消") }
            },
        )
    }

    if (confirmClearHistory) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("清空浏览历史？") },
            text = { Text("将清空全部 ${history.size} 条历史记录（不影响收藏和下载）。此操作不可撤销。") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    store.clearHistory()
                    confirmClearHistory = false
                    refresh++
                }) { Text("确认清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmClearHistory = false }) { Text("取消") }
            },
        )
    }
}


