package io.github.starchaser.jmclient.ui.agreement

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * 正式用户协议页（Material 3，效果图 13）：
 * 品牌标记 + 居中标题 + 生效日期 + 正文卡 + 勾选框 + 全宽「同意并继续」主按钮 + 「不同意并退出」文字按钮。
 * 首启模式纯离线，同意前绝不发起任何网络请求。
 */
@Composable
fun AgreementScreen(
    gateMode: Boolean,
    initialText: String,
    onAccept: (() -> Unit)? = null,
    onDecline: (() -> Unit)? = null,
    onCloseView: (() -> Unit)? = null,
) {
    var checked by rememberSaveable(gateMode) { mutableStateOf(!gateMode) }
    val scrollState = rememberScrollState()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) { Text("禁", style = MaterialTheme.typography.titleMedium) }
                }
                Spacer(Modifier.width(10.dp))
                Text("JMComic+", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Spacer(Modifier.height(18.dp))
            Text(
                if (gateMode) "用户协议与隐私说明" else "用户协议与隐私说明",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "版本 v1 · 生效日期 2027-01",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(16.dp))

            Card(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    initialText.lines().forEach { line ->
                        if (line.isBlank()) {
                            Spacer(Modifier.height(4.dp))
                        } else {
                            val isHeader = line.matches(Regex("^第[一二三四五六七八九十]+条.*"))
                            val isBanClause = line.startsWith("第四条") || line.contains("禁止公开宣传")
                            Text(
                                text = line,
                                style = if (isHeader) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                                color = if (isBanClause) MaterialTheme.colorScheme.error
                                        else if (isHeader) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = if (isHeader) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier.fillMaxWidth().padding(vertical = if (isHeader) 4.dp else 0.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            if (gateMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Checkbox(checked = checked, onCheckedChange = { checked = it })
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "我已阅读并同意《用户协议》与《隐私说明》",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Button(
                    onClick = { if (checked) onAccept?.invoke() },
                    enabled = checked,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) { Text("同意并继续", style = MaterialTheme.typography.labelLarge) }
                TextButton(
                    onClick = { onDecline?.invoke() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("不同意并退出", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                }
            } else {
                Button(
                    onClick = { onCloseView?.invoke() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) { Text("关闭") }
            }
        }
    }
}
