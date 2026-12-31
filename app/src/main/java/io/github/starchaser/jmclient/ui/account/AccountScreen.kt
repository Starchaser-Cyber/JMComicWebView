package io.github.starchaser.jmclient.ui.account

import io.github.starchaser.jmclient.ui.component.JmCover
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.UserProfile
import io.github.starchaser.jmclient.data.net.JmSession
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LocalStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    repo: JmRepository,
    store: LocalStore,
    onBack: () -> Unit,
    showBack: Boolean = true,
    refreshKey: Int = 0,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenCheckIn: () -> Unit,
    onOpenForum: () -> Unit,
    onOpenRanking: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val ctx = LocalContext.current
    val session by io.github.starchaser.jmclient.data.net.SessionStore.state.collectAsState()
    val library by io.github.starchaser.jmclient.data.store.LibraryStore.state.collectAsState()
    // 有缓存资料时首帧直接展示，刷新期间绝不清空成未登录
    val profile = session.profile
    val loading = session.status == io.github.starchaser.jmclient.data.net.SessionState.Status.Refreshing
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(refresh, refreshKey) {
        val hasSession = JmSession.hasSessionCookie(repo.activeMirror) || profile != null
        if (!hasSession) {
            // 只有既没有有效会话 Cookie 也没有已保存资料时才显示未登录
            if (profile == null) {
                io.github.starchaser.jmclient.data.net.SessionStore.markLoggedOut(ctx)
            }
            return@LaunchedEffect
        }
        io.github.starchaser.jmclient.data.net.SessionStore.refreshStarted()
        val remote = runCatching { repo.profile() }.getOrNull()
        if (remote != null) {
            io.github.starchaser.jmclient.data.net.SessionStore.saveProfile(ctx, remote)
        } else {
            io.github.starchaser.jmclient.data.net.SessionStore.refreshFailed("资料暂未刷新")
        }
    }

    val favCount = library.favorites.size
    val hisCount = library.history.size

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("我的", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black) },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                actions = {
                    // 设置放顶栏：原来排在入口列表最后，2400px 高的屏上首屏根本看不到，
                    // 用户得先滚到底才找得到。顶栏常驻，点一下就到。
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 头部
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        val av = profile?.avatar
                        if (!av.isNullOrBlank()) {
                            JmCover(
                                url = av,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                (profile?.name ?: "游").take(1),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            profile?.name ?: "未登录",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            if (profile != null) {
                                val extra = listOfNotNull(profile?.level, profile?.score?.let { "JCoins $it" })
                                if (extra.isNotEmpty()) extra.joinToString(" · ") else "已登录站点账号"
                            } else "登录后可同步收藏与历史",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (loading) {
                        Text("…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // 登录 / 登出
            if (profile != null) {
                OutlinedButton(
                    onClick = {
                        JmSession.logout(ctx)
                        io.github.starchaser.jmclient.data.net.SessionStore.markLoggedOut(ctx)
                        onLogout()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("退出登录")
                }
            } else {
                Button(
                    onClick = onLogin,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("登录禁漫账号")
                }
            }

            // 统计
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("收藏", favCount.toString(), Modifier.weight(1f))
                StatCard("历史", hisCount.toString(), Modifier.weight(1f))
                StatCard("下载", store.downloads().size.toString(), Modifier.weight(1f))
            }

            Spacer(Modifier.height(4.dp))

            // 入口
            EntryRow(Icons.Default.Bookmark, "我的收藏", "$favCount 部", onOpenFavorites)
            EntryRow(Icons.Default.History, "浏览历史", "$hisCount 条", onOpenHistory)
            EntryRow(Icons.Default.Download, "下载管理", "${library.downloads.size} 项", onOpenDownloads)
            EntryRow(Icons.Default.CalendarMonth, "签到与任务", "", onOpenCheckIn)
            EntryRow(Icons.Default.Leaderboard, "排行榜", "", onOpenRanking)
            EntryRow(Icons.Default.Forum, "论坛", "", onOpenForum)

            // 底栏会盖住最后一行，留一段空
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(Modifier.padding(vertical = 12.dp, horizontal = 14.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EntryRow(icon: ImageVector, title: String, badge: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (badge.isNotBlank()) {
                Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
