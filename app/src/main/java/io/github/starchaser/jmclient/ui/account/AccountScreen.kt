package io.github.starchaser.jmclient.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.UserProfile
import io.github.starchaser.jmclient.data.net.JmSession
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.component.JmCover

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
    onOpenNotifications: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val session by io.github.starchaser.jmclient.data.net.SessionStore.state.collectAsState()
    val library by io.github.starchaser.jmclient.data.store.LibraryStore.state.collectAsState()
    val profile = session.profile
    val loading = session.status == io.github.starchaser.jmclient.data.net.SessionState.Status.Refreshing
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(refresh, refreshKey) {
        val hasSession = JmSession.hasSessionCookie(repo.activeMirror) || profile != null
        if (!hasSession) {
            if (profile == null) io.github.starchaser.jmclient.data.net.SessionStore.markLoggedOut(ctx)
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
                windowInsets = if (showBack) TopAppBarDefaults.windowInsets else WindowInsets(0, 0, 0, 0),
                title = { Text("我的", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 资料卡：圆形头像 + 用户名 + 等级信息
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(60.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val av = profile?.avatar
                            if (!av.isNullOrBlank()) {
                                JmCover(url = av, contentDescription = profile?.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Text((profile?.name ?: "JM").take(2), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(profile?.name ?: "未登录", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            if (profile != null) {
                                val extra = listOfNotNull(profile?.level, profile?.score?.let { "JCoins $it" })
                                if (extra.isNotEmpty()) extra.joinToString(" · ") else "已登录站点账号"
                            } else "登录后可同步收藏与历史",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (loading) {
                        Text("同步中", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (profile != null) {
                OutlinedButton(
                    onClick = {
                        JmSession.logout(ctx)
                        io.github.starchaser.jmclient.data.net.SessionStore.markLoggedOut(ctx)
                        onLogout()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("退出登录")
                }
            } else {
                Button(onClick = onLogin, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("登录禁漫账号")
                }
            }

            // 三项统计
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                    StatColumn("历史", hisCount, Modifier.weight(1f), onOpenHistory)
                    StatColumn("收藏", favCount, Modifier.weight(1f), onOpenFavorites)
                    StatColumn("下载", library.downloads.size, Modifier.weight(1f), onOpenDownloads)
                }
            }

            // 入口列表组（单一卡片内 ListItem + 弱化分割线）
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    EntryRow(Icons.Default.Leaderboard, "排行榜", "日 / 周 / 月榜", onOpenRanking)
                    EntryDivider()
                    EntryRow(Icons.Default.Notifications, "通知中心", "", onOpenNotifications)
                    EntryRow(Icons.Default.Bookmark, "我的收藏", "$favCount 部", onOpenFavorites)
                    EntryDivider()
                    EntryRow(Icons.Default.Download, "下载管理", "${library.downloads.size} 项", onOpenDownloads)
                    EntryDivider()
                    EntryRow(Icons.Default.CalendarMonth, "签到与任务", "", onOpenCheckIn)
                    EntryDivider()
                    EntryRow(Icons.Default.Forum, "论坛", "", onOpenForum)
                    EntryDivider()
                    EntryRow(Icons.Default.Settings, "设置", "外观 / 阅读 / 隐私", onOpenSettings)
                }
            }

            Text("关于 JMComic+", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("JMComic+ ${io.github.starchaser.jmclient.BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
                        Text("versionCode ${io.github.starchaser.jmclient.BuildConfig.VERSION_CODE} · GPL-3.0 开源", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}


@Composable
private fun StatColumn(label: String, value: Int, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, color = androidx.compose.ui.graphics.Color.Transparent, modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 6.dp)) {
            Text(value.toString(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EntryDivider() {
    HorizontalDivider(modifier = Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
}

@Composable
private fun EntryRow(icon: ImageVector, title: String, badge: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = androidx.compose.ui.graphics.Color.Transparent) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (badge.isNotBlank()) {
                Text(badge, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}
