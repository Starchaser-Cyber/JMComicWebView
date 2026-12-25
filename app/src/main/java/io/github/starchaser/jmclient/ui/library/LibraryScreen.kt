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
    syncEngine: io.github.starchaser.jmclient.data.sync.SyncEngine,
) {
    // 用 key 参与 remember，避免三个路由复用同一组合时 initialTab 被缓存
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var refresh by remember { mutableIntStateOf(0) }
    // 滚动位置跨页面保留：进详情再返回时停在原位置
    val downloadsState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    // 「待删除」的收藏仍留在存储里等同步，但不该显示给用户
    val favorites = remember(refresh) { store.visibleFavorites() }
    var cloudHistory by remember { mutableStateOf<List<io.github.starchaser.jmclient.data.model.Album>>(emptyList()) }
    val history by remember(refresh, cloudHistory) {
        androidx.compose.runtime.derivedStateOf {
            val local = store.history()
            val merged = (local + cloudHistory).distinctBy { it.id }
            merged
        }
    }
    val downloads = remember(refresh) { store.downloads() }
    val pendingSync = remember(refresh) { store.pendingSyncCount() }
    var folderFilter by remember { mutableStateOf("0") }
    var customFolders by remember(refresh) { mutableStateOf(store.customFolders()) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var movingAlbumId by remember { mutableStateOf<String?>(null) }
    val list = when (tab) {
        0 -> if (folderFilter == "0") favorites else store.favoritesIn(folderFilter)
        1 -> history
        else -> emptyList()
    }

    // 同步状态条（仅收藏 tab 显示）
    LaunchedEffect(refresh) {
        val ok = runCatching {
            io.github.starchaser.jmclient.data.net.JmSession.savedName(
                io.github.starchaser.jmclient.data.net.JmHttp.appContext ?: return@LaunchedEffect
            )?.isNotBlank() == true
        }.getOrDefault(false)
        if (ok) {
            runCatching { repo.history(1) }.onSuccess { remote ->
                cloudHistory = remote
                // 云端历史写回本地，换设备后历史不丢
                if (remote.isNotEmpty()) {
                    val localIds = store.history().map { it.id }.toSet()
                    val fresh = remote.filter { it.id !in localIds }
                    fresh.reversed().forEach { store.recordHistory(it) }
                }
            }
        }
    }

    val loggedIn = remember(refresh) {
        io.github.starchaser.jmclient.data.net.JmSession.savedName(
            io.github.starchaser.jmclient.data.net.JmHttp.appContext ?: return@remember false
        )?.isNotBlank() == true
    }
    var syncing by remember { mutableStateOf(false) }
    var syncMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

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
                        Text("书架", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "收藏 ${favorites.size} · 历史 ${history.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // 同步状态
                        val statusText = when {
                            syncing -> "正在同步…"
                            !loggedIn -> "未登录，收藏仅保存在本机"
                            pendingSync > 0 -> "$pendingSync 条待同步"
                            else -> syncMsg ?: "已同步"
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
                            enabled = !syncing,
                            onClick = {
                                syncing = true
                                scope.launch {
                                    val r = syncEngine.syncAll()
                                    syncing = false
                                    syncMsg = r.message
                                    refresh++
                                }
                            },
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "同步收藏")
                        }
                    }
                    if (tab == 1 && history.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                store.clearHistory()
                                refresh++
                            }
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
                                    Column(Modifier.padding(14.dp)) {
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
                                AlbumCard(album = a, onClick = { onOpenAlbum(a) })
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
}

