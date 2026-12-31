package io.github.starchaser.jmclient.ui.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.remote.AppNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 通知中心列表。空态、点击已读、全部已读、清空都在这里。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationScreen(
    notifications: List<AppNotification>,
    onBack: () -> Unit,
    onClick: (AppNotification) -> Unit,
    onMarkAllRead: () -> Unit,
    onClear: () -> Unit,
    onDeleteOne: (String) -> Unit = {},
) {
    var showUnreadOnly by rememberSaveable { mutableStateOf(false) }
    val filtered = if (showUnreadOnly) notifications.filter { !it.read } else notifications
    // 滚动位置跨页面保留：进详情再返回时停在原位置
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("通知", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { showUnreadOnly = !showUnreadOnly }) {
                        Text(if (showUnreadOnly) "看全部" else "未读")
                    }
                    TextButton(onClick = onMarkAllRead) { Text("全部已读") }
                    TextButton(onClick = onClear) { Text("清空") }
                },
            )
        },
    ) { pad ->
        if (filtered.isEmpty()) {
            Box(
                Modifier.fillMaxSize().padding(pad),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "暂无通知",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }

        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            state = listState,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.id }) { n ->
                NotificationItem(n, onClick = { onClick(n) }, onDelete = { onDeleteOne(n.id) })
            }
        }
    }
}

@Composable
private fun NotificationItem(n: AppNotification, onClick: () -> Unit, onDelete: () -> Unit = {}) {
    val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (n.read) MaterialTheme.colorScheme.surfaceContainerLow
                else MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(n.title, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (n.read) FontWeight.Normal else FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(n.content, style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onDelete, contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.height(28.dp)) {
                    Text("删除", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (!n.read) {
                    Box(
                        Modifier.size(8.dp).clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(fmt.format(Date(n.timestamp)), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
