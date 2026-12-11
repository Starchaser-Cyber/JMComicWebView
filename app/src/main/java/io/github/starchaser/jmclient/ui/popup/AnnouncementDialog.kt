package io.github.starchaser.jmclient.ui.popup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.remote.Announcement

/**
 * 启动公告弹窗：窗口化（非全屏），内容多时内部可滚，底部明确确认键。
 * 点击通知打开的详情仍用独立的 AnnouncementScreen 全屏页，两者不冲突。
 */
@Composable
fun AnnouncementDialog(
    announcement: Announcement,
    onDismiss: () -> Unit,
    onOpenLink: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                announcement.title.ifBlank { "公告" },
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    announcement.content,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.35f,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (announcement.link.isNotBlank()) onOpenLink()
                else onDismiss()
            }) { Text(if (announcement.link.isNotBlank()) "查看详情" else "知道了") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}
