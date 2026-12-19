package io.github.starchaser.jmclient.ui.library

import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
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
    val history = remember(refresh) { store.history() }
    val downloads = remember(refresh) { store.downloads() }
    val pendingSync = remember(refresh) { store.pendingSyncCount() }
    val list = when (tab) { 0 -> favorites; 1 -> history; else -> emptyList() }

    // 同步状态条（仅收藏 tab 显示）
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
                            AlbumCard(album = a, onClick = { onOpenAlbum(a) })
                        }
                    }
                }
            }
        }
    }
}
