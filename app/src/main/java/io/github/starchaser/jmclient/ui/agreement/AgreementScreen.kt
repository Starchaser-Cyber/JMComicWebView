package io.github.starchaser.jmclient.ui.agreement

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

/**
 * 正式用户协议页面：支持首启模式（同意/退出）与设置内查看模式。
 *
 * 首启模式下只有勾选复选框后主按钮才点亮；首启页纯离线加载，绝不在本页发起任何网络请求。
 */
@Composable
fun AgreementScreen(
    gateMode: Boolean,
    initialText: String,
    onAccept: (() -> Unit)? = null,
    onDecline: (() -> Unit)? = null,
    onCloseView: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    var checked by rememberSaveable(gateMode) { mutableStateOf(!gateMode) }
    var scrollState = rememberScrollState()
    var copied by remember { mutableStateOf(false) }

    // 勾选后按钮缩放弹簧反馈
    val acceptScale by animateFloatAsState(
        targetValue = if (checked || !gateMode) 1f else 0.985f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 420f),
        label = "agreeScale",
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(20.dp))
            Text(
                if (gateMode) "JMComic+ · 欢迎使用" else "用户协议与隐私说明",
                style = MaterialTheme.typography.labelLarge,
                color = io.github.starchaser.jmclient.ui.theme.LocalStatusColors.current.accentInk,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (gateMode) "用户协议与隐私说明" else "JMComic+ 用户协议与隐私说明",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "版本 v1 · 2027 年 1 月生效 · 点击同意前我们不会联网或收集任何信息",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(14.dp))

            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(16.dp),
                ) {
                    val lines = initialText.lines()
                    lines.forEach { line ->
                        val isHeader = line.matches(Regex("^第[一二三四五六七八九十]+条.*")) || line.startsWith("JMComic+")
                        val isBanClause = line.startsWith("第四条")
                        Text(
                            text = line,
                            style = if (isHeader) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                            color = if (isBanClause) MaterialTheme.colorScheme.error
                            else if (isHeader) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = if (isHeader) 8.dp else 3.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(initialText))
                            copied = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                    ) { Text(if (copied) "已复制全文" else "复制协议全文") }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (gateMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = {
                            checked = it
                            haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                        },
                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                    )
                    Text(
                        "我已阅读并同意以上全部条款（含禁止公开宣传约定）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                            onDecline?.invoke()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(50.dp),
                    ) { Text("不同意并退出") }

                    Button(
                        onClick = {
                            if (checked) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onAccept?.invoke()
                            }
                        },
                        enabled = checked,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.weight(1.4f).height(50.dp).graphicsLayer {
                            scaleX = acceptScale; scaleY = acceptScale
                        },
                    ) { Text("同意并继续", fontWeight = FontWeight.Bold) }
                }
            } else {
                Button(
                    onClick = { onCloseView?.invoke() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("关闭", fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
