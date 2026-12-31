package io.github.starchaser.jmclient.ui.settings
import kotlinx.coroutines.launch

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.data.cache.CacheManager
import io.github.starchaser.jmclient.data.cache.CacheTier
import io.github.starchaser.jmclient.data.net.JmHttp
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LocalStore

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

    // 阅读/下载/显示
    var readerMode by remember { mutableIntStateOf(store.readerMode) }
    var quality by remember { mutableIntStateOf(store.imageQuality) }
    var preload by remember { mutableStateOf(store.preloadNextChapter) }
    var keepOn by remember { mutableStateOf(store.keepScreenOn) }
    var wifiOnly by remember { mutableStateOf(store.wifiOnlyDownload) }
    var dlParallel by remember { mutableIntStateOf(store.downloadParallel) }
    var columns by remember { mutableIntStateOf(store.gridColumns) }
    var autoUpdate by remember { mutableStateOf(store.autoCheckUpdate) }
    var showAbout by remember { mutableStateOf(false) }
    var speedTesting by remember { mutableStateOf(false) }
    var speedResults by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val scopeSpeed = androidx.compose.runtime.rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置", fontWeight = FontWeight.Bold) },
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
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 外观
            SectionTitle("外观")
            SettingCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("主题", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "跟随系统 / 浅色 / 深色",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("跟随系统", "浅色", "深色").forEachIndexed { i, label ->
                        FilterChip(
                            selected = themeMode == i,
                            onClick = {
                                themeMode = i
                                store.themeMode = i
                                onThemeChanged()
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("动态取色", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Android 12+ 用系统壁纸配色",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = dynamic,
                        onCheckedChange = {
                            dynamic = it
                            store.dynamicColor = it
                            onThemeChanged()
                        },
                    )
                }
            }

            // 阅读
            SectionTitle("阅读")
            SettingCard {
                Text("翻页方式", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("左右翻页", "上下滚动").forEachIndexed { i, label ->
                        FilterChip(
                            selected = readerMode == i,
                            onClick = { readerMode = i; store.readerMode = i },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text("图片清晰度", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "原图更清晰但更占内存，长图多时建议标清",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("标清", "高清", "原图").forEachIndexed { i, label ->
                        FilterChip(
                            selected = quality == i,
                            onClick = { quality = i; store.imageQuality = i },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text("背景", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("纸白", "米黄", "深灰", "纯黑").forEachIndexed { i, label ->
                        FilterChip(
                            selected = readerBg == i,
                            onClick = { readerBg = i; store.readerBackground = i },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                SwitchRow("预载下一章", "提前加载，翻章更顺滑", preload) {
                    preload = it; store.preloadNextChapter = it
                }
                Spacer(Modifier.height(10.dp))
                SwitchRow("屏幕常亮", "阅读时防止锁屏", keepOn) {
                    keepOn = it; store.keepScreenOn = it
                }
            }

            // 缓存
            SectionTitle("缓存")
            SettingCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("页面缓存", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "已用 ${CacheManager.formatSize(usedBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = cacheOn,
                        onCheckedChange = {
                            cacheOn = it
                            store.cacheEnabled = it
                            CacheManager.setEnabled(it)
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
                // REQ-08 说明：档位只管磁盘预算与手动清理，
                // 不影响「本次运行不淘汰」；下次启动照样清上一次。
                Text(
                    "本次运行期间不淘汰缓存，滑走再滑回不会重新加载。" +
                        "上一次的缓存在下次打开 App 时自动清除。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Text("磁盘占用上限", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(6.dp))
                // 五档在 360dp 宽度下放不进一行，改成横向可滚
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CacheTier.entries.forEach { tier ->
                        FilterChip(
                            selected = cacheTier == tier,
                            onClick = {
                                cacheTier = tier
                                store.cacheTier = tier.ordinal
                                CacheManager.applyTier(tier)
                                usedBytes = CacheManager.usedBytes()
                            },
                            label = { Text(tier.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = {
                        CacheManager.clearAll()
                        usedBytes = CacheManager.usedBytes()
                    }) { Text("立即清除缓存") }
                    Text(
                        if (cacheTier == CacheTier.UNLIMITED) "不按预算裁剪" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 下载
            SectionTitle("下载")
            SettingCard {
                SwitchRow("仅 Wi-Fi 下载", "关闭后可用移动数据", wifiOnly) {
                    wifiOnly = it; store.wifiOnlyDownload = it
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text("同时下载章节数", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..4).forEach { n ->
                        FilterChip(
                            selected = dlParallel == n,
                            onClick = { dlParallel = n; store.downloadParallel = n },
                            label = { Text("$n", style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }

            // 显示
            SectionTitle("显示")
            SettingCard {
                Text("列表列数", style = MaterialTheme.typography.bodyLarge)
                Text("分类和搜索页每行列出的封面数", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (2..4).forEach { n ->
                        FilterChip(
                            selected = columns == n,
                            onClick = { columns = n; store.gridColumns = n },
                            label = { Text("$n 列", style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }

            // 更新
            SectionTitle("更新")
            SettingCard {
                SwitchRow("启动时检查更新", "有新版本时提示下载", autoUpdate) {
                    autoUpdate = it; store.autoCheckUpdate = it
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("检查更新", style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = onCheckUpdate) { Text("立即检查") }
                }
            }

            // 网络
            SectionTitle("网络")
            SettingCard {
                Text("当前线路", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    mirror,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onOpenWeb(repo.activeMirror) }) { Text("打开网页验证") }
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
                if (speedResults.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    speedResults.forEach { (m, res) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(m, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                            Text(res, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            if (res.endsWith("ms")) {
                                TextButton(onClick = {
                                    repo.setMirror(m)
                                    mirror = m
                                }) { Text("切换") }
                            }
                        }
                    }
                }
            }

            // 无障碍与动效
            var reduceMotion by remember { mutableStateOf(store.reduceMotion) }
            SectionTitle("动效")
            SettingCard {
                SwitchRow(
                    title = "减少动画",
                    subtitle = "关闭弹簧与转场动效，只保留快速淡入淡出",
                    checked = reduceMotion,
                ) {
                    reduceMotion = it
                    store.reduceMotion = it
                    onThemeChanged()
                }
            }

            // 标签屏蔽管理（D1 用户自己加）
            var blockedSet by remember { mutableStateOf(store.blockedTags()) }
            var newBlockWord by remember { mutableStateOf("") }
            SectionTitle("标签屏蔽")
            SettingCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.OutlinedTextField(
                        value = newBlockWord,
                        onValueChange = { newBlockWord = it },
                        placeholder = { Text("输入要屏蔽的标签或关键词") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        if (newBlockWord.isNotBlank()) {
                            store.addBlockedTag(newBlockWord)
                            newBlockWord = ""
                            blockedSet = store.blockedTags()
                        }
                    }) { Text("添加") }
                }
                if (blockedSet.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("当前没有屏蔽标签。详情页长按标签胶囊也可快速屏蔽。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        blockedSet.forEach { tag ->
                            FilterChip(
                                selected = true,
                                onClick = { store.removeBlockedTag(tag); blockedSet = store.blockedTags() },
                                label = { Text("$tag ×", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }
            }

            // 隐私与协议
            var statsOn by remember { mutableStateOf(store.anonymousStatsEnabled) }
            var showAgreementView by remember { mutableStateOf(false) }
            SectionTitle("隐私与协议")
            SettingCard {
                SwitchRow(
                    title = "匿名启动统计",
                    subtitle = "仅统计启动次数与版本号，不含账号与浏览内容，可一键关闭",
                    checked = statsOn,
                ) {
                    statsOn = it
                    store.anonymousStatsEnabled = it
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("用户协议与隐私说明", style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { showAgreementView = true }) { Text("查看全文") }
                }
                Text(
                    "请勿在任何地方公开宣传本软件或本仓库，否则仓库可能随时转为私有或删除。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (showAgreementView) {
                val text = remember {
                    runCatching {
                        repo.http.let {
                            (io.github.starchaser.jmclient.data.net.JmHttp.appContext ?: return@runCatching "加载失败")
                                .assets.open("agreement_v1.txt").bufferedReader().use { r -> r.readText() }
                        }
                    }.getOrDefault("协议文件读取失败")
                }
                androidx.compose.ui.window.Dialog(onDismissRequest = { showAgreementView = false }) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                    ) {
                        Column(Modifier.padding(20.dp)) {
                            Text("用户协议与隐私说明", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)
                                    .verticalScroll(rememberScrollState()),
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { showAgreementView = false }) { Text("关闭") }
                            }
                        }
                    }
                }
            }

            // 关于
            SectionTitle("关于")
            SettingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("JMComic+ ${io.github.starchaser.jmclient.BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "版本 ${io.github.starchaser.jmclient.BuildConfig.VERSION_CODE} · GPL-3.0 开源",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { showAbout = !showAbout }) {
                        Text(if (showAbout) "收起" else "详情")
                    }
                }
                if (showAbout) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "JMComic+ 是禁漫天堂的第三方安卓客户端，无广告、轻量化。\n" +
                        "与站点无隶属关系，内容版权归原站与作者所有。\n" +
                        "本项目以 GPL-3.0 协议开源，源码见 GitHub 仓库 JMComicWebView。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
    )
}

@Composable
private fun SettingCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) { content() }
    }
}
