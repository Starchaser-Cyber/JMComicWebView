package io.github.starchaser.jmclient.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.cache.CacheManager
import io.github.starchaser.jmclient.data.cache.CacheTier
import io.github.starchaser.jmclient.data.net.JmHttp
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LocalStore
import kotlinx.coroutines.launch

/**
 * 设置页（Material 3）：分组小标题 + surfaceContainerLow 分组卡 + ListItem 式行 + Switch/SegmentedButton。
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    store: LocalStore,
    repo: JmRepository,
    onBack: () -> Unit,
    onOpenWeb: (String) -> Unit,
    onThemeChanged: () -> Unit,
    onCheckUpdate: () -> Unit = {},
) {
    var themeMode by remember { mutableIntStateOf(store.themeMode) }
    var dynamic by remember { mutableStateOf(store.dynamicColor) }
    var readerBg by remember { mutableIntStateOf(store.readerBackground) }
    var mirror by remember { mutableStateOf(repo.activeMirror) }
    var cacheOn by remember { mutableStateOf(store.cacheEnabled) }
    var cacheTier by remember { mutableStateOf(CacheTier.of(store.cacheTier)) }
    var usedBytes by remember { mutableLongStateOf(CacheManager.usedBytes()) }

    var readerMode by remember { mutableIntStateOf(store.readerMode) }
    var quality by remember { mutableIntStateOf(store.imageQuality) }
    var preload by remember { mutableStateOf(store.preloadNextChapter) }
    var keepOn by remember { mutableStateOf(store.keepScreenOn) }
    var twoFingerSave by remember { mutableStateOf(store.twoFingerSaveEnabled) }
    var wifiOnly by remember { mutableStateOf(store.wifiOnlyDownload) }
    var dlParallel by remember { mutableIntStateOf(store.downloadParallel) }
    var columns by remember { mutableIntStateOf(store.gridColumns) }
    var autoUpdate by remember { mutableStateOf(store.autoCheckUpdate) }
    var showAbout by remember { mutableStateOf(false) }
    var speedTesting by remember { mutableStateOf(false) }
    var speedResults by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val scopeSpeed = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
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
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 外观
            SectionTitle("外观")
            SettingCard {
                Text("主题模式", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(10.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("浅色", "深色", "跟随系统").forEachIndexed { idx, label ->
                        val m = idx // 0 浅色 / 1 深色 / 2 跟随系统；store.themeMode: 1=Light, 2=Dark, 0=System
                        val storeVal = when (idx) { 0 -> 1; 1 -> 2; else -> 0 }
                        val sel = themeMode == storeVal
                        SegmentedButton(
                            selected = sel,
                            onClick = { themeMode = storeVal; store.themeMode = storeVal; onThemeChanged() },
                            shape = SegmentedButtonDefaults.itemShape(idx, 3),
                            icon = { if (sel) Icon(Icons.Default.Check, null, Modifier.size(18.dp)) },
                        ) { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SwitchRow("动态取色（Material You）", "Android 12+ 使用系统壁纸生成的配色方案", dynamic) {
                    dynamic = it; store.dynamicColor = it; onThemeChanged()
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow("减少动画", "关闭弹簧与转场动效，保留快速反馈", store.reduceMotion) {
                    store.reduceMotion = it
                    onThemeChanged()
                }
            }

            // 阅读
            SectionTitle("阅读")
            SettingCard {
                Text("翻页方式", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("左右翻页" to 0, "上下连续长条" to 1).forEachIndexed { idx, pair ->
                        val (label, modeVal) = pair
                        val sel = readerMode == modeVal
                        SegmentedButton(
                            selected = sel,
                            onClick = { readerMode = modeVal; store.readerMode = modeVal },
                            shape = SegmentedButtonDefaults.itemShape(idx, 2),
                            icon = { if (sel) Icon(Icons.Default.Check, null, Modifier.size(18.dp)) },
                        ) { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("图片清晰度", style = MaterialTheme.typography.bodyLarge)
                Text("原图更清晰但占内存更高，长图较多建议高清", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("标清", "高清", "原图").forEachIndexed { i, label ->
                        FilterChip(
                            selected = quality == i,
                            onClick = { quality = i; store.imageQuality = i },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = if (quality == i) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("阅读背景", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("纸白", "米黄", "深灰", "纯黑").forEachIndexed { i, label ->
                        FilterChip(
                            selected = readerBg == i,
                            onClick = { readerBg = i; store.readerBackground = i },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = if (readerBg == i) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow("预载下一章", "提前加载，翻章更顺滑", preload) {
                    preload = it; store.preloadNextChapter = it
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow("屏幕常亮", "阅读时防止自动锁屏", keepOn) {
                    keepOn = it; store.keepScreenOn = it
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow("双指点击保存当前页", "默认关闭；开启后双指轻点即可保存当前页到相册", twoFingerSave) {
                    twoFingerSave = it; store.twoFingerSaveEnabled = it
                }
            }

            // 显示
            SectionTitle("显示")
            SettingCard {
                Text("列表每行列数", style = MaterialTheme.typography.bodyLarge)
                Text("分类、搜索与榜单页的封面列数", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (2..4).forEach { n ->
                        FilterChip(
                            selected = columns == n,
                            onClick = { columns = n; store.gridColumns = n },
                            label = { Text("$n 列", style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = if (columns == n) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                        )
                    }
                }
            }

            // 标签屏蔽
            SectionTitle("标签屏蔽")
            var blockedSet by remember { mutableStateOf(store.blockedTags()) }
            var newBlockWord by remember { mutableStateOf("") }
            SettingCard {
                Text("添加屏蔽标签", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newBlockWord,
                        onValueChange = { newBlockWord = it },
                        placeholder = { Text("输入要屏蔽的标签") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = {
                        val w = newBlockWord.trim()
                        if (w.isNotEmpty()) {
                            store.addBlockedTag(w)
                            newBlockWord = ""
                            blockedSet = store.blockedTags()
                        }
                    }) { Text("添加") }
                }
                Spacer(Modifier.height(8.dp))
                if (blockedSet.isEmpty()) {
                    Text("当前没有屏蔽标签。详情页长按标签也可快速屏蔽。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        blockedSet.forEach { tag ->
                            FilterChip(
                                selected = true,
                                onClick = { store.removeBlockedTag(tag); blockedSet = store.blockedTags() },
                                label = { Text(tag) },
                                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "移除屏蔽 $tag", modifier = Modifier.size(16.dp)) },
                            )
                        }
                    }
                }
            }

            // 隐私与协议
            SectionTitle("隐私与协议")
            var statsOn by remember { mutableStateOf(store.anonymousStatsEnabled) }
            var showAgreementView by remember { mutableStateOf(false) }
            SettingCard {
                SwitchRow("匿名启动统计", "仅统计启动次数与版本号，不含账号与浏览内容，可随时关闭", statsOn) {
                    statsOn = it; store.anonymousStatsEnabled = it
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Surface(onClick = { showAgreementView = true }, color = androidx.compose.ui.graphics.Color.Transparent) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("用户协议与隐私说明", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "请勿在任何公开渠道宣传本软件或本仓库，否则仓库可能随时转为私有或删除。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (showAgreementView) {
                val text = remember {
                    runCatching {
                        val app = JmHttp.appContext ?: return@runCatching "加载失败"
                        app.assets.open("agreement_v1.txt").bufferedReader().use { it.readText() }
                    }.getOrDefault("协议文件读取失败")
                }
                AlertDialog(
                    onDismissRequest = { showAgreementView = false },
                    title = { Text("用户协议与隐私说明", style = MaterialTheme.typography.headlineSmall) },
                    text = {
                        Text(
                            text,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        )
                    },
                    confirmButton = { TextButton(onClick = { showAgreementView = false }) { Text("关闭") } },
                )
            }

            // 缓存
            SectionTitle("缓存")
            SettingCard {
                SwitchRow("页面缓存", "已用 ${CacheManager.formatSize(usedBytes)}", cacheOn) {
                    cacheOn = it; store.cacheEnabled = it; CacheManager.setEnabled(it)
                }
                Spacer(Modifier.height(10.dp))
                Text("磁盘占用上限", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CacheTier.entries.forEach { tier ->
                        FilterChip(
                            selected = cacheTier == tier,
                            onClick = {
                                cacheTier = tier
                                store.cacheTier = tier.ordinal
                                CacheManager.applyTier(tier)
                                usedBytes = CacheManager.usedBytes()
                            },
                            label = { Text(tier.label, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { CacheManager.clearAll(); usedBytes = CacheManager.usedBytes() }) {
                    Text("立即清除缓存")
                }
            }

            // 下载
            SectionTitle("下载")
            SettingCard {
                SwitchRow("仅 Wi-Fi 下载", "关闭后可用移动数据下载", wifiOnly) {
                    wifiOnly = it; store.wifiOnlyDownload = it
                }
                Spacer(Modifier.height(10.dp))
                Text("同时下载章节数", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..4).forEach { n ->
                        FilterChip(
                            selected = dlParallel == n,
                            onClick = { dlParallel = n; store.downloadParallel = n },
                            label = { Text("$n 话", style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }

            // 网络
            SectionTitle("网络")
            SettingCard {
                Text("当前线路", style = MaterialTheme.typography.bodyLarge)
                Text(mirror, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onOpenWeb(repo.activeMirror) }) { Text("网页验证") }
                    TextButton(onClick = { JmHttp.clearCookies() }) { Text("清除 Cookie") }
                    TextButton(onClick = {
                        scopeSpeed.launch {
                            speedTesting = true
                            speedResults = repo.mirrors.associateWith { m ->
                                val t0 = System.currentTimeMillis()
                                runCatching {
                                    val req = okhttp3.Request.Builder().url(m).header("User-Agent", JmHttp.UA).build()
                                    JmHttp.client().newCall(req).execute().use { r -> r.code }
                                }.getOrDefault(0).let { code ->
                                    val ms = System.currentTimeMillis() - t0
                                    if (code in 200..399) "${ms}ms" else "不可达"
                                }
                            }
                            speedTesting = false
                        }
                    }) { Text(if (speedTesting) "测速中…" else "镜像测速") }
                }
                speedResults.forEach { (m, res) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(m, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(res, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        if (res.endsWith("ms")) {
                            TextButton(onClick = { repo.setMirror(m); mirror = m }) { Text("切换") }
                        }
                    }
                }
            }

            // 更新与关于
            SectionTitle("更新与关于")
            SettingCard {
                SwitchRow("启动时检查更新", "有新版本时提示下载", autoUpdate) {
                    autoUpdate = it; store.autoCheckUpdate = it
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Surface(onClick = onCheckUpdate, color = androidx.compose.ui.graphics.Color.Transparent) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("检查更新", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text("立即检查", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Text("JMComic+ ${io.github.starchaser.jmclient.BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                Text("versionCode ${io.github.starchaser.jmclient.BuildConfig.VERSION_CODE} · 年号.自由小版本命名 · GPL-3.0 开源", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { showAbout = !showAbout }) { Text(if (showAbout) "收起说明" else "关于本软件") }
                if (showAbout) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "JMComic+ 是禁漫天堂的第三方安卓客户端，无广告、轻量化。\n与站点无隶属关系，内容版权归原站与作者所有。\n本项目以 GPL-3.0 协议开源。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}


@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 14.dp, start = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingCard(content: @Composable () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}
