package io.github.starchaser.jmclient.ui.library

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.store.LibraryStore
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.component.AlbumCard
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.JmCover
import io.github.starchaser.jmclient.ui.component.rememberCachedGridState
import io.github.starchaser.jmclient.ui.component.rememberCachedListState
import kotlinx.coroutines.launch

/**
 * 书架（Material 3）：收藏 / 历史 / 下载 三页 PrimaryTabRow + 同步状态行 + M3 搜索栏。
 * tab 值约定保持：0=收藏、1=历史、2=下载（与 MainActivity 的 Route 映射一致）。
 */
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
    var tab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var refresh by remember { mutableIntStateOf(0) }
    val downloadsState = rememberCachedListState("lib_downloads_$initialTab")
    val historyState = rememberCachedListState("lib_history_$initialTab")
    val gridState = rememberCachedGridState("lib_grid_${initialTab}_$tab")

    val library by LibraryStore.state.collectAsState()
    val session by io.github.starchaser.jmclient.data.net.SessionStore.state.collectAsState()
    val favorites = if (library.revision > 0L) library.favorites else store.visibleFavorites()
    val history = if (library.revision > 0L) library.history else store.history()
    val downloads = library.downloads
    val pendingSync = store.pendingSyncCount()
    val loggedIn = session.loggedIn || io.github.starchaser.jmclient.data.net.JmSession.hasSessionCookie(repo.activeMirror)

    val hydrator = remember(repo, store) { io.github.starchaser.jmclient.data.library.AlbumMetadataHydrator(repo, store) }
    var folderFilter by remember { mutableStateOf("0") }
    var shelfQuery by remember { mutableStateOf("") }
    var sortByRecent by remember { mutableStateOf(true) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    val filterAlbums: (List<Album>) -> List<Album> = { src ->
        val q = shelfQuery.trim()
        val filtered = if (q.isEmpty()) src else src.filter { it.title.contains(q, ignoreCase = true) || (it.author ?: "").contains(q, ignoreCase = true) }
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
    var lastSyncTime by remember { mutableStateOf(0L) }
    var syncingFavorites by remember { mutableStateOf(false) }
    var favSyncMsg by remember { mutableStateOf<String?>(null) }
    var lastFavSyncTime by remember { mutableStateOf(0L) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(loggedIn, refresh) {
        if (loggedIn) {
            syncing = true
            val remote = runCatching { repo.allHistory(maxPages = 5) }.getOrNull()
            if (remote != null && remote.isNotEmpty()) {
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
                        cloud.copy(title = cleanTitle, cover = cleanCover, author = cloud.author ?: old.author)
                    }
                }.distinctBy { it.id }
                store.replaceHistoryPreservingOrder(mergedForStore)
                lastSyncTime = System.currentTimeMillis()
                hydrator.enqueue(mergedForStore)
            }
            syncing = false
        }
        hydrator.enqueue(store.history())
    }

    LaunchedEffect(loggedIn) {
        if (!loggedIn) return@LaunchedEffect
        syncingFavorites = true
        val r = syncCoordinator?.sync(force = false) ?: syncEngine.syncAll()
        syncingFavorites = false
        favSyncMsg = r.message
        if (r.ok) lastFavSyncTime = System.currentTimeMillis()
        LibraryStore.publish()
        hydrator.enqueue(store.favorites())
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

    LaunchedEffect(library.favorites.size) { hydrator.enqueue(library.favorites) }

    val statusText = when {
        !loggedIn -> "未登录，收藏仅保存在本机"
        syncing || syncingFavorites -> "正在同步…"
        pendingSync > 0 -> "$pendingSync 条待同步"
        lastFavSyncTime > 0L && (favSyncMsg == null || favSyncMsg!!.startsWith("同步完成")) ->
            "已同步 · " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(lastFavSyncTime))
        favSyncMsg != null && favSyncMsg != "已同步" -> favSyncMsg!!
        else -> "尚未同步，点右侧按钮同步"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = if (onBack != null) TopAppBarDefaults.windowInsets else WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                title = { Text("书架", style = MaterialTheme.typography.titleLarge) },
                actions = {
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
                        IconButton(onClick = { confirmClearHistory = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "清空历史")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val pageLabels = listOf("收藏", "历史", "下载")
            PrimaryTabRow(
                selectedTabIndex = tab,
                containerColor = MaterialTheme.colorScheme.surface,
                divider = { androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
            ) {
                pageLabels.forEachIndexed { i, label ->
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = {
                            val count = when (i) { 0 -> favorites.size; 1 -> history.size; else -> downloads.size }
                            Text(if (count > 0) "$label $count" else label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        },
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (loggedIn) Icons.Default.CloudQueue else Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        refresh++
                        if (loggedIn) {
                            syncingFavorites = true
                            scope.launch {
                                val r = syncCoordinator?.sync(force = true) ?: syncEngine.syncAll()
                                syncingFavorites = false
                                favSyncMsg = r.message
                                if (r.ok) lastFavSyncTime = System.currentTimeMillis()
                                LibraryStore.publish()
                            }
                        }
                    },
                ) { Text(if (loggedIn) "刷新" else "去登录") }
            }

            if (tab != 2) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextField(
                        value = shelfQuery,
                        onValueChange = { shelfQuery = it },
                        placeholder = { Text(if (tab == 0) "搜索书架内标题 / 作者" else "搜索历史") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        shape = RoundedCornerShape(28.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { sortByRecent = !sortByRecent }) {
                        Icon(Icons.Default.Sort, contentDescription = if (sortByRecent) "当前按时间排序" else "当前按标题排序")
                    }
                }
            }

            if (tab == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val folders = listOf("0" to "全部") + customFolders.map { it to it } + ("default" to "默认分组")
                        items(folders, key = { it.first }) { (id, label) ->
                            val sel = folderFilter == id
                            FilterChip(
                                selected = sel,
                                onClick = { folderFilter = id },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                leadingIcon = if (sel) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                            )
                        }
                    }
                    TextButton(onClick = { newFolderName = ""; showFolderDialog = true }) { Text("管理分组") }
                }
            }

            Box(Modifier.weight(1f).fillMaxSize()) {
                when {
                    tab == 2 -> {
                        if (downloads.isEmpty()) {
                            EmptyBox("还没有下载，在详情页可单章或批量下载")
                        } else {
                            LazyColumn(
                                state = downloadsState,
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(downloads.size, key = { downloads[it].chapterId }) { idx ->
                                    val d = downloads[idx]
                                    Card(
                                        shape = MaterialTheme.shapes.medium,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                            Text(d.albumTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                d.chapterName + " · " + when (d.status) {
                                                    1 -> "下载中 ${d.donePages}/${d.totalPages}"
                                                    2 -> "已完成（点击离线阅读）"
                                                    3 -> "下载失败"
                                                    else -> "等待下载"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            if (d.totalPages > 0) {
                                                Spacer(Modifier.height(8.dp))
                                                LinearProgressIndicator(
                                                    progress = { (d.donePages.toFloat() / d.totalPages).coerceIn(0f, 1f) },
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                                if (d.donePages > 0) {
                                                    TextButton(onClick = {
                                                        if (onOpenLocalChapter != null) {
                                                            onOpenLocalChapter(d.chapterId, d.chapterName, d.albumId, d.albumTitle)
                                                        } else {
                                                            onOpenAlbum(Album(id = d.albumId, title = d.albumTitle))
                                                        }
                                                    }) { Text("离线阅读") }
                                                }
                                                if (d.status == 3 || d.status == 0) {
                                                    TextButton(onClick = {
                                                        val appCtx = io.github.starchaser.jmclient.data.net.JmHttp.appContext ?: return@TextButton
                                                        io.github.starchaser.jmclient.data.download.DownloadManager.enqueue(
                                                            appCtx, store, repo, d.albumId, d.albumTitle, d.chapterId, d.chapterName,
                                                        )
                                                        refresh++
                                                    }) { Text("重试") }
                                                }
                                                TextButton(onClick = {
                                                    val appCtx = io.github.starchaser.jmclient.data.net.JmHttp.appContext
                                                    if (appCtx != null) {
                                                        io.github.starchaser.jmclient.data.download.DownloadManager.remove(store, d.chapterId, true, appCtx)
                                                    }
                                                    refresh++
                                                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    tab == 1 && list.isNotEmpty() -> {
                        LazyColumn(
                            state = historyState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(list, key = { it.id }) { a ->
                                Card(
                                    onClick = { onOpenAlbum(a) },
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.size(56.dp, 72.dp)) {
                                            JmCover(url = a.cover, contentDescription = a.title, modifier = Modifier.fillMaxSize())
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(a.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Spacer(Modifier.height(4.dp))
                                            val prog = store.progress(a.id)
                                            Text(
                                                prog?.second ?: a.updateText ?: "点击查看详情",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (prog != null) {
                                                Spacer(Modifier.height(6.dp))
                                                LinearProgressIndicator(
                                                    progress = { 0.5f },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    list.isEmpty() -> {
                        if (shelfQuery.isNotBlank()) {
                            EmptyBox("书架内没有找到「$shelfQuery」", actionLabel = "清空搜索", onAction = { shelfQuery = "" })
                        } else {
                            EmptyBox(if (tab == 0) "还没有收藏，去首页逛逛" else "还没有浏览记录")
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(list, key = { it.id }) { a ->
                                Box {
                                    AlbumCard(album = a, onClick = { onOpenAlbum(a) }, onCoverFailed = { hydrator.onCoverFailed(a) })
                                    if (tab == 0) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                            onClick = { movingAlbumId = a.id },
                                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 68.dp),
                                        ) {
                                            Text("分组", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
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

    if (showFolderDialog) {
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("收藏分组管理") },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            placeholder = { Text("新分组名称") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = {
                            if (newFolderName.isNotBlank()) {
                                store.createFolder(newFolderName)
                                customFolders = store.customFolders()
                                newFolderName = ""
                                refresh++
                            }
                        }) { Text("新建") }
                    }
                    Spacer(Modifier.height(12.dp))
                    customFolders.forEach { f ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(f, style = MaterialTheme.typography.bodyLarge)
                            TextButton(onClick = {
                                store.deleteFolder(f)
                                customFolders = store.customFolders()
                                if (folderFilter == f) folderFilter = "0"
                                refresh++
                            }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFolderDialog = false }) { Text("完成") } },
        )
    }

    movingAlbumId?.let { aid ->
        AlertDialog(
            onDismissRequest = { movingAlbumId = null },
            title = { Text("移动到分组") },
            text = {
                Column {
                    Text(
                        "默认分组",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { store.assignFavoriteToFolder(aid, null); movingAlbumId = null; refresh++ }.padding(14.dp),
                    )
                    customFolders.forEach { f ->
                        Text(
                            f,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { store.assignFavoriteToFolder(aid, f); movingAlbumId = null; refresh++ }.padding(14.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movingAlbumId = null }) { Text("取消") } },
        )
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("清空浏览历史？") },
            text = { Text("将清空全部 ${history.size} 条历史记录（不影响收藏和下载）。") },
            confirmButton = {
                TextButton(onClick = { store.clearHistory(); confirmClearHistory = false; refresh++; LibraryStore.publish() }) {
                    Text("确认清空", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("取消") } },
        )
    }
}
