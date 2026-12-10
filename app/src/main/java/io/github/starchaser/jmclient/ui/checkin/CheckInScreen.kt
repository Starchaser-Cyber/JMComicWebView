package io.github.starchaser.jmclient.ui.checkin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.CheckInInfo
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import io.github.starchaser.jmclient.ui.component.EmptyBox
import io.github.starchaser.jmclient.ui.component.LoadingBox
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckInScreen(
    repo: JmRepository,
    onBack: () -> Unit,
    onLoginRequired: () -> Unit,
) {
    var info by remember { mutableStateOf<CheckInInfo?>(null) }
    var loading by remember { mutableStateOf(true) }
    var signing by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var notLoggedIn by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(refresh) {
        loading = true
        errorText = null
        runCatching { repo.checkInInfo() }
            .onSuccess { info = it; notLoggedIn = false }
            .onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                val err = (e as? RepoException)?.error
                // 只有真的是登录问题才提示去登录，别把网络错误也当成未登录
                notLoggedIn = err is AppError.LoginExpired || err is AppError.NotLoggedIn
                errorText = err?.message ?: e.message ?: "加载失败"
            }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text("每日签到", fontWeight = FontWeight.Bold)
                        info?.let {
                            Text(
                                if (it.streakDays > 0) "已连续 ${it.streakDays} 天" else "登录后每天签到领积分",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                loading -> LoadingBox()
                errorText != null && info == null -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        errorText!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    if (notLoggedIn) {
                        Button(onClick = onLoginRequired, shape = RoundedCornerShape(12.dp)) {
                            Text("去登录")
                        }
                    } else {
                        Button(
                            onClick = { refresh++ },
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("重试") }
                    }
                }
                info == null -> EmptyBox("没有取到签到信息")
                else -> {
                    val i = info!!
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // 状态卡
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (i.alreadyCheckedIn) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (i.alreadyCheckedIn) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.primaryContainer
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        if (i.alreadyCheckedIn) "✓" else "签",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (i.alreadyCheckedIn) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (i.alreadyCheckedIn) "今天已签到" else "今天还没签到",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (i.alreadyCheckedIn) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        if (i.streakDays > 0) "已连续 ${i.streakDays} 天"
                                        else if (i.alreadyCheckedIn) "明天继续来" else "点右边按钮签到",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (i.alreadyCheckedIn) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (!i.alreadyCheckedIn) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                signing = true
                                                runCatching { repo.doCheckIn(i.dailyId, i.streakDays) }
                                                    .onSuccess { info = it }
                                                    .onFailure { e ->
                                                        errorText = (e as? RepoException)?.error?.message
                                                            ?: "签到失败"
                                                    }
                                                signing = false
                                            }
                                        },
                                        enabled = !signing && i.dailyId.isNotBlank(),
                                        shape = RoundedCornerShape(12.dp),
                                    ) { Text(if (signing) "签到中…" else "签到") }
                                }
                            }
                        }

                        // 结果提示
                        if (i.message.isNotBlank()) {
                            Text(
                                i.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }

                        // 本月日历
                        Text(
                            "本月签到",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        MonthGrid(checked = i.checkedDaysThisMonth)

                        Text(
                            "签到数据来自站点，客户端不本地记账。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthGrid(checked: List<Int>) {
    val cal = Calendar.getInstance()
    val today = cal.get(Calendar.DAY_OF_MONTH)
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val checkedSet = checked.toSet()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            // 星期表头
            Row(Modifier.fillMaxWidth()) {
                listOf("日", "一", "二", "三", "四", "五", "六").forEach { d ->
                    Box(Modifier.weight(1f).padding(vertical = 4.dp), Alignment.Center) {
                        Text(
                            d,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            // 按当月 1 号是星期几做偏移，否则日期与星期对不上
            val firstDayOfWeek = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
            }.get(Calendar.DAY_OF_WEEK) - 1
            val totalCells = firstDayOfWeek + daysInMonth
            for (row in 0 until ((totalCells + 6) / 7)) {
                Row(Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val day = row * 7 + col - firstDayOfWeek + 1
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .padding(2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (day <= daysInMonth) {
                                val isChecked = checkedSet.contains(day)
                                val isToday = day == today
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        isChecked -> MaterialTheme.colorScheme.primary
                                        isToday -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            "$day",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                isChecked -> MaterialTheme.colorScheme.onPrimary
                                                isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                        )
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
