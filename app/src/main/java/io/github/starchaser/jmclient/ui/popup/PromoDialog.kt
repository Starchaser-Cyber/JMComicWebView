package io.github.starchaser.jmclient.ui.popup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.remote.Promo

/** 运营推广弹窗。只在远端 enabled=true 时弹，用户关掉后本次会话不再弹。 */
@Composable
fun PromoDialog(
    promo: Promo,
    onDismiss: () -> Unit,
    onAction: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(promo.title, fontWeight = FontWeight.Bold) },
        text = { Text(promo.content) },
        confirmButton = {
            if (promo.link.isNotBlank()) {
                TextButton(onClick = onAction) { Text("查看详情") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("知道了") } },
    )
}
