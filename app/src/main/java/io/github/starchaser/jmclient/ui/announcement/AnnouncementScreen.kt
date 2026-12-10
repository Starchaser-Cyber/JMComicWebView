package io.github.starchaser.jmclient.ui.announcement

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.remote.Announcement

/** 公告详情页。从远端配置读取，纯展示。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnouncementScreen(
    announcement: Announcement,
    onBack: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(announcement.title.ifBlank { "公告" }, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                announcement.content,
                style = MaterialTheme.typography.bodyLarge,
                lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.4f,
            )
            if (announcement.link.isNotBlank()) {
                Spacer(Modifier.height(20.dp))
                Button(onClick = { onOpenLink(announcement.link) }) {
                    Text("查看详情")
                }
            }
        }
    }
}
