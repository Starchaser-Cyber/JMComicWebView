package io.github.starchaser.jmclient.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.HomeSection
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.ui.component.AlbumCardSmall
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.SectionHeader
import io.github.starchaser.jmclient.ui.component.SkeletonHome
import io.github.starchaser.jmclient.ui.vm.HomeViewModel
import io.github.starchaser.jmclient.ui.vm.VmFactory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repo: JmRepository,
    onOpenAlbum: (Album) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenWeb: () -> Unit,
    onOpenSection: (HomeSection) -> Unit,
    onOpenNotifications: () -> Unit = {},
    unreadCount: Int = 0,
    store: io.github.starchaser.jmclient.data.store.LocalStore? = null,
) {
    // ViewModel 活着的时候缓存就在，回退回来不会重新拉
    val vm: HomeViewModel = viewModel(factory = VmFactory { HomeViewModel(repo) })
    var homeLayoutTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var showModuleEditor by remember { androidx.compose.runtime.mutableStateOf(false) }
    val homeCtx = androidx.compose.ui.platform.LocalContext.current
    val localStore = store ?: remember { io.github.starchaser.jmclient.data.store.LocalStore(homeCtx) }
    val st by vm.state.collectAsState()
    val sections = st.sections
    val loading = st.loading
    val error = st.error

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 品牌标记：琥珀底 + 深色字（10.50:1）
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "禁",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "禁漫天堂",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenNotifications) {
                        if (unreadCount > 0) {
                            BadgedBox(badge = { Badge { Text("$unreadCount") } }) {
                                Icon(Icons.Default.Notifications, contentDescription = "通知")
                            }
                        } else {
                            Icon(Icons.Default.Notifications, contentDescription = "通知")
                        }
                    }
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Default.Search, contentDescription = "搜索")
                    }
                    IconButton(onClick = onOpenAccount) {
                        Icon(Icons.Default.AccountCircle, contentDescription = "我的")
                    }
                },
                // 顶栏与页面同色，靠内容滚动区分，不画一条分隔线
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        // 外层 MainScaffold 已经处理了状态栏/导航栏内边距，
        // 内层再算一次会让顶部多出一段空白。
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                // 骨架屏代替转圈：卡片位置先占住，图片到位时不重排
                loading && sections.isEmpty() -> SkeletonHome(sections = 3)
                error != null -> ErrorBox(
                    error = error!!,
                    onRetry = { vm.load(force = true) },
                    onOpenWeb = onOpenWeb,
                )
                sections.isEmpty() -> EmptyBox("没有取到内容")
                else -> {
                    // 滚动位置跨页面保留：切 tab 或进详情再返回时停在原位置
                    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
                    // D4 首页模块自定义：按用户顺序/隐藏设置排列，并支持单组换一批
                    val order = remember(homeLayoutTick) { localStore.homeSectionOrder() }
                    val hidden = remember(homeLayoutTick) { localStore.homeHiddenSections() }
                    var rotationMap by remember { androidx.compose.runtime.mutableStateOf(mapOf<String, Int>()) }
                    val orderedSections = order.mapNotNull { k -> sections.firstOrNull { it.key == k || (k == "mv-m" && it.key.isBlank() && it.title == "月排行") } }
                        .filter { it.key !in hidden && it.key !in hidden }

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        item(key = "home_custom_entry") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                                Text(
                                    "管理首页模块",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = io.github.starchaser.jmclient.ui.theme.LocalStatusColors.current.accentInk,
                                    modifier = Modifier.clickable { showModuleEditor = true }.padding(6.dp),
                                )
                            }
                        }
                        orderedSections.forEach { sec ->
                            item(key = "t_${sec.key}") {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Box(Modifier.weight(1f)) {
                                        SectionHeader(
                                            title = sec.title,
                                            action = "查看更多",
                                            onAction = { onOpenSection(sec) },
                                        )
                                    }
                                    Text(
                                        "换一批",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = io.github.starchaser.jmclient.ui.theme.LocalStatusColors.current.textTertiary,
                                        modifier = Modifier.clickable {
                                            val cur = rotationMap[sec.key] ?: 0
                                            rotationMap = rotationMap + (sec.key to (cur + 1))
                                        }.padding(end = 16.dp),
                                    )
                                }
                            }
                            item(key = "r_${sec.key}") {
                                val shift = rotationMap[sec.key] ?: 0
                                val rotated = if (sec.items.size <= 8) sec.items else {
                                    val off = (shift * 7) % sec.items.size
                                    (sec.items.drop(off) + sec.items.take(off)).take(20)
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(rotated, key = { "${sec.key}_${it.id}" }) { a ->
                                        AlbumCardSmall(album = a, onClick = { onOpenAlbum(a) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showModuleEditor) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { showModuleEditor = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp)) {
                Text("管理首页模块", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                val order = remember(homeLayoutTick) { localStore.homeSectionOrder() }
                val labels = mapOf("latest" to "最近更新", "mv-t" to "日排行", "mv-w" to "周排行", "mv-m" to "月排行", "tf-a" to "最多喜欢", "mv-a" to "最多观看")
                order.forEachIndexed { i, k ->
                    val hidden = localStore.homeHiddenSections().contains(k)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Switch(
                            checked = !hidden,
                            onCheckedChange = { on ->
                                val cur = localStore.homeHiddenSections().toMutableSet()
                                if (on) cur.remove(k) else cur.add(k)
                                localStore.setHomeHiddenSections(cur)
                                homeLayoutTick++
                            },
                        )
                        Text(labels[k] ?: k, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        TextButton(onClick = { localStore.moveHomeSection(k, true); homeLayoutTick++ }) { Text("上移") }
                        TextButton(onClick = { localStore.moveHomeSection(k, false); homeLayoutTick++ }) { Text("下移") }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

