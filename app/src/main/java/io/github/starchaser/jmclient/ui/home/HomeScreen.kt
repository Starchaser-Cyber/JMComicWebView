package io.github.starchaser.jmclient.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
) {
    // ViewModel 活着的时候缓存就在，回退回来不会重新拉
    val vm: HomeViewModel = viewModel(factory = VmFactory { HomeViewModel(repo) })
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
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        sections.forEach { sec ->
                            item(key = "t_${sec.title}") {
                                SectionHeader(
                                    title = sec.title,
                                    action = "查看更多",
                                    onAction = { onOpenSection(sec) },
                                )
                            }
                            item(key = "r_${sec.title}") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(sec.items, key = { "${sec.title}_${it.id}" }) { a ->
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
}
