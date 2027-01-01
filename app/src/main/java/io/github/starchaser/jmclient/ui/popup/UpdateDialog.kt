package io.github.starchaser.jmclient.ui.popup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.remote.DownloadProgress
import io.github.starchaser.jmclient.data.remote.RemoteMeta

/**
 * 更新弹窗。
 *
 * 三种状态：确认下载 → 下载中（进度条）→ 失败（可重试）。
 * 不用 emoji、不用破折号，文案直说事。
 */
@Composable
fun UpdateDialog(
    meta: RemoteMeta,
    progress: DownloadProgress?,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onInstall: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Text(
                if (progress != null && error == null) "正在下载更新" else "发现新版本",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${meta.versionName}（${meta.versionCode}）",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (meta.changelog.isNotEmpty()) {
                    Text("更新内容", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    meta.changelog.forEach { line ->
                        Text("· $line", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (error != null) {
                    Text(error, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error)
                }
                if (progress != null && error == null) {
                    Column {
                        LinearProgressIndicator(
                            progress = { if (progress.percent in 0..100) progress.percent / 100f else 0f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${progress.percent}%  ${progress.downloaded / 1024} / ${progress.total / 1024} KB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            when {
                error != null -> TextButton(onClick = onConfirm) { Text("重试") }
                progress != null -> TextButton(onClick = {}) { Text("下载中") }
                else -> TextButton(onClick = onConfirm) { Text("下载安装") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("稍后") }
        },
    )
}

/** 下载完成后弹出的安装确认框 */
@Composable
fun InstallReadyDialog(
    meta: RemoteMeta,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text("下载完成", fontWeight = FontWeight.Bold) },
        text = {
            Text("${meta.versionName} 已下载并校验通过，现在安装吗？系统可能要求授权安装未知应用。")
        },
        confirmButton = { TextButton(onClick = onInstall) { Text("安装") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
