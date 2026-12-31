package io.github.starchaser.jmclient.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.starchaser.jmclient.data.image.JmAsyncImage
import io.github.starchaser.jmclient.data.image.JmImage
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.ChapterImages
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.component.ErrorBox
import io.github.starchaser.jmclient.ui.component.LoadingBox
import io.github.starchaser.jmclient.ui.vm.PageCache
import io.github.starchaser.jmclient.ui.vm.ReaderViewModel
import io.github.starchaser.jmclient.ui.vm.VmFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 阅读背景四档 */
private fun readerBg(idx: Int): Color = when (idx) {
    0 -> Color(0xFFFFFFFF)
    1 -> Color(0xFFF6F0E0)
    2 -> Color(0xFF1E1E1E)
    else -> Color(0xFF000000)
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    chapterId: String,
    chapterName: String,
    albumId: String,
    repo: JmRepository,
    store: LocalStore,
    onBack: () -> Unit,
    onOpenWeb: () -> Unit,
    albumTitle: String = "",
    /** 离线直读：非 null 时直接用本地文件 URL，不请求网络 */
    offlineUrls: List<String>? = null,
) {
    // 阅读器内原地换章状态（选集/下一话直接在原地切，无需出栈）
    var activeChapterId by remember(chapterId) { mutableStateOf(chapterId) }
    var activeChapterName by remember(chapterName) { mutableStateOf(chapterName) }
    var chapterSwitchTick by remember { mutableIntStateOf(0) }
    // 章节图片走 ViewModel：返回再进来直接命中缓存
    val offlineForced = offlineUrls != null
    val isOffline = offlineForced
    val vm: ReaderViewModel = viewModel(
        key = "reader_${activeChapterId}_${chapterSwitchTick}",
        factory = VmFactory { ReaderViewModel(repo, activeChapterId, activeChapterName) },
    )
    val st by vm.state.collectAsState()
    val localUrls = if (isOffline) loadLocalChapterUrls(LocalContext.current, albumId, activeChapterId) else null
    val images = if (localUrls != null) io.github.starchaser.jmclient.data.model.ChapterImages(
        chapterId = activeChapterId, chapterName = activeChapterName, urls = localUrls, scrambleId = "", aid = "",
    ) else st.images
    val loading = if (localUrls != null) false else st.loading
    val error = if (localUrls != null) null else st.error
    var showBars by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var brightness by remember { mutableStateOf(0.7f) }
    var draggingZoom by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val animScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (draggingZoom) scale else scale,
        animationSpec = io.github.starchaser.jmclient.ui.theme.MotionTokens.PressSpring,
        label = "zoomSpring",
    )
    var chaptersList by remember { mutableStateOf<List<io.github.starchaser.jmclient.data.model.Chapter>>(emptyList()) }
    var nextChapterInfo by remember { mutableStateOf<Pair<String, String>?>(null) }
    val sheetCtx = LocalContext.current

    LaunchedEffect(albumId, activeChapterId) {
        if (localUrls != null) {
            val list = store.downloads().filter { it.albumId == albumId && it.donePages > 0 }
                .sortedBy { it.createdAt }
                .map { io.github.starchaser.jmclient.data.model.Chapter(it.chapterId, it.chapterName, 0) }
            chaptersList = list
            val idx = list.indexOfFirst { it.id == activeChapterId }
            nextChapterInfo = list.getOrNull(idx + 1)?.let { Pair(it.id, it.name) }
        } else {
            runCatching { repo.album(albumId) }.onSuccess { d ->
                // 站点章节列表通常是倒序（最新在前），按详情原顺序的「下一项」即阅读顺序的下一话：
                // 官方 App 逻辑：原列表 index+1 是下一话（第1话→第2话）；若 idx 匹配不到用当前章节名兜底
                val ordered = d.chapters // 详情解析出来的列表原顺序即第1、第2...话顺序
                chaptersList = ordered
                var idx = ordered.indexOfFirst { it.id == activeChapterId }
                if (idx < 0) idx = ordered.indexOfFirst { it.id == chapterId }
                nextChapterInfo = ordered.getOrNull(idx + 1)?.let { Pair(it.id, it.name) }
            }
        }
    }

    val actWin = (sheetCtx as? android.app.Activity)?.window
    LaunchedEffect(brightness) {
        actWin?.attributes = actWin?.attributes?.apply { screenBrightness = brightness }
    }
    DisposableEffect(Unit) {
        onDispose {
            actWin?.attributes = actWin?.attributes?.apply {
                screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }
    var currentPage by remember { mutableStateOf(0) }
    var toast by remember { mutableStateOf<String?>(null) }
    var settingsTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) settingsTick++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    var readerMode by remember { mutableIntStateOf(store.readerMode) }
    val bg = readerBg(remember(settingsTick) { store.readerBackground })
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val pageCount = images?.urls?.size ?: 0
    val listState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState(
            firstVisibleItemIndex = currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0)),
        )
    }
    val pagerState = rememberPagerState(initialPage = 0) { pageCount.coerceAtLeast(1) }
    var sliderPos by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var seekJob by remember { mutableStateOf<Job?>(null) }
    var dragGen by remember { mutableIntStateOf(0) }

    fun switchToChapter(id: String, name: String) {
        activeChapterId = id
        activeChapterName = name
        chapterSwitchTick++
        currentPage = 0
        sliderPos = 0f
        scale = 1f; offsetX = 0f; offsetY = 0f
        store.saveProgressAsync(albumId, id, name, 0)
    }

    var progressRestored by remember(images?.chapterId) { mutableStateOf(false) }

    // 恢复阅读进度（缓存命中也要走）：必须先恢复完再允许保存，避免 0 覆盖已存进度
    LaunchedEffect(images?.chapterId, activeChapterId) {
        val im = images ?: return@LaunchedEffect
        val saved = store.progress(albumId)
        val target = if (saved != null && saved.first == activeChapterId) {
            saved.third.coerceIn(0, (im.urls.size - 1).coerceAtLeast(0))
        } else 0
        currentPage = target
        sliderPos = target.toFloat()
        if (readerMode == 1) listState.scrollToItem(target) else pagerState.scrollToPage(target)
        progressRestored = true
    }

    // 模式切换时把当前页同步到另一种列表
    LaunchedEffect(readerMode) {
        if (progressRestored) {
            if (readerMode == 1) listState.scrollToItem(currentPage)
            else pagerState.scrollToPage(currentPage)
        }
    }

    // 屏幕常亮
    val activity = ctx as? android.app.Activity
    DisposableEffect(settingsTick, activity) {
        val win = activity?.window
        if (store.keepScreenOn) {
            win?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            win?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { win?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // 预载下一章
    LaunchedEffect(images?.chapterId, settingsTick) {
        if (images == null || !store.preloadNextChapter) return@LaunchedEffect
        runCatching {
            // 通过详情接口找下一章并预取图片到 PageCache
            val detail = repo.album(albumId)
            val curIdx = detail.chapters.indexOfFirst { it.id == activeChapterId }
            val next = detail.chapters.getOrNull(curIdx + 1)
            if (next != null && PageCache.chapterGet(next.id) == null) {
                val ch = repo.chapter(next.id, next.name)
                PageCache.chapterPut(next.id, ch)
            }
        }
    }

    // 列表翻页时同步滑块位置（拖拽中不回写）
    LaunchedEffect(currentPage) {
        if (!dragging) sliderPos = currentPage.toFloat()
    }

    // 左右翻页时同步 currentPage
    LaunchedEffect(readerMode) {
        if (readerMode == 0) {
            snapshotFlow { pagerState.currentPage }.collect { currentPage = it }
        } else {
            snapshotFlow { listState.firstVisibleItemIndex }.collect { currentPage = it }
        }
    }

    // 翻页即存进度
    LaunchedEffect(currentPage, images, progressRestored) {
        if (progressRestored && images != null && images!!.urls.isNotEmpty()) {
            store.saveProgressAsync(albumId, activeChapterId, activeChapterName, currentPage)
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2200)
            toast = null
        }
    }

    fun saveImage(url: String, idx: Int) {
        scope.launch {
            // 关键：落盘前必须还原，否则相册里存的是错乱图
            val ok = io.github.starchaser.jmclient.util.ImageTool.saveToGallery(
                ctx, url, repo.activeMirror.trimEnd('/') + "/",
                "ch${activeChapterId}_p${idx + 1}",
                images?.scrambleId.orEmpty(),
                images?.aid?.ifBlank { albumId } ?: albumId,
            )
            toast = if (ok) "已保存到相册（已还原）" else "保存失败"
        }
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error = error!!, onRetry = { vm.load(force = true) }, onOpenWeb = onOpenWeb)
            images != null -> {
                val im = images!!
                val quality = when (remember(settingsTick) { store.imageQuality }) { 0 -> 720; 1 -> 1080; else -> 1920 }
                if (readerMode == 0) {
                    HorizontalReader(
                        urls = im.urls,
                        scrambleId = im.scrambleId,
                        aid = im.aid.ifBlank { albumId },
                        pagerState = pagerState,
                        onTap = { showBars = !showBars },
                        onSave = { url, idx -> saveImage(url, idx) },
                        maxWidth = quality,
                        zoomScale = scale, zoomX = offsetX, zoomY = offsetY,
                        onZoom = { s, x, y -> scale = s; offsetX = x; offsetY = y },
                    )
                } else {
                    VerticalReader(
                        urls = im.urls,
                        scrambleId = im.scrambleId,
                        aid = im.aid.ifBlank { albumId },
                        listState = listState,
                        onPageChanged = { currentPage = it },
                        onTap = { showBars = !showBars },
                        onSave = { url, idx -> saveImage(url, idx) },
                        maxWidth = quality,
                        nextChapterName = nextChapterInfo?.second,
                        isOfflineMode = isOffline,
                        onNextChapter = nextChapterInfo?.let { (id, name) -> { switchToChapter(id, name) } },
                        onOpenToc = { showTocSheet = true },
                        zoomScale = scale, zoomX = offsetX, zoomY = offsetY,
                        onZoom = { s, x, y -> scale = s; offsetX = x; offsetY = y },
                    )
                }
            }
        }

        // 顶栏
        if (showBars) {
            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding(),
            ) {
                Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            activeChapterName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (readerMode == 1) "上下滑动 · 长按保存" else "左右翻页 · 长按保存",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                    IconButton(onClick = { showTocSheet = true }) {
                        Text("目", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Text("设", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    // 一键切换「上下连续 / 左右翻页」并立即生效
                    IconButton(
                        onClick = {
                            val next = if (readerMode == 1) 0 else 1
                            readerMode = next
                            store.readerMode = next
                        }
                    ) {
                        Text(
                            if (readerMode == 1) "横" else "竖",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    IconButton(
                        onClick = {
                            images?.let { im ->
                                io.github.starchaser.jmclient.data.download.DownloadManager.enqueue(
                                    ctx, store, repo,
                                    albumId,
                                    albumTitle.ifBlank { activeChapterName },
                                    activeChapterId,
                                    activeChapterName,
                                )
                                toast = "已加入下载队列"
                            }
                        }
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "下载本话", tint = Color.White)
                    }
                }
            }
        }

        // 提示
        toast?.let { msg ->
            Surface(
                color = Color.Black.copy(alpha = 0.8f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text(
                    msg,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }

        // 底部进度
        if (showBars && images != null && images!!.urls.isNotEmpty()) {
            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).navigationBarsPadding(),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "${currentPage + 1} / ${images!!.urls.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            activeChapterName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    // 可拖拽进度条：松手后滚动到对应页，页码实时同步
                    if (images!!.urls.size > 1) {
                        Slider(
                            value = sliderPos.coerceIn(0f, (images!!.urls.size - 1).toFloat()),
                            onValueChange = { v ->
                                seekJob?.cancel()
                                dragGen++
                                dragging = true
                                sliderPos = v
                            },
                            onValueChangeFinished = {
                                val last = (images!!.urls.size - 1).coerceAtLeast(0)
                                val target = sliderPos.roundToInt().coerceIn(0, last)
                                val gen = ++dragGen
                                seekJob = scope.launch {
                                    try {
                                        if (readerMode == 1) listState.animateScrollToItem(target)
                                        else pagerState.animateScrollToPage(target)
                                    } finally {
                                        // 只有最新一次拖拽的任务能解除闸门；
                                        // 列表手势打断动画时 dragGen 未变，同样会解除
                                        if (dragGen == gen) dragging = false
                                    }
                                }
                            },
                            valueRange = 0f..(images!!.urls.size - 1).coerceAtLeast(0).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

        if (showSettingsSheet) {
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { showSettingsSheet = false },
                containerColor = Color(0xFF1C1B19),
                contentColor = Color.White,
            ) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
                    Text("阅读设置", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("亮度", color = Color.White, modifier = Modifier.weight(1f))
                        Text("${(brightness * 100).toInt()}%", color = Color(0xFFF7B319))
                    }
                    Slider(
                        value = brightness,
                        onValueChange = { brightness = it.coerceIn(0.08f, 1f) },
                        valueRange = 0.08f..1f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFFF7B319), activeTrackColor = Color(0xFFF7B319)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("翻页方式", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        androidx.compose.material3.FilterChip(
                            selected = readerMode == 1,
                            onClick = { readerMode = 1; store.readerMode = 1 },
                            label = { Text("上下连续长条") },
                        )
                        androidx.compose.material3.FilterChip(
                            selected = readerMode == 0,
                            onClick = { readerMode = 0; store.readerMode = 0 },
                            label = { Text("左右翻页") },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("清晰度", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val qCur = remember(settingsTick) { store.imageQuality }
                        listOf("标清", "高清", "原图").forEachIndexed { i, label ->
                            androidx.compose.material3.FilterChip(
                                selected = qCur == i,
                                onClick = { store.imageQuality = i; settingsTick++ },
                                label = { Text(label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }

        if (showTocSheet) {
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { showTocSheet = false },
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).heightIn(max = 480.dp)) {
                    Text("选择章节", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.foundation.lazy.LazyColumn {
                        items(chaptersList.size) { idx ->
                            val c = chaptersList[idx]
                            val cur = c.id == activeChapterId
                            Surface(
                                onClick = {
                                    showTocSheet = false
                                    if (!cur) switchToChapter(c.id, c.name)
                                },
                                color = if (cur) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            ) {
                                Text(c.name, modifier = Modifier.padding(12.dp), color = if (cur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
}

@Composable
private fun HorizontalReader(
    urls: List<String>,
    scrambleId: String,
    aid: String,
    pagerState: androidx.compose.foundation.pager.PagerState,
    onTap: () -> Unit,
    onSave: (String, Int) -> Unit,
    maxWidth: Int,
    zoomScale: Float = 1f,
    zoomX: Float = 0f,
    zoomY: Float = 0f,
    onZoom: (Float, Float, Float) -> Unit = { _, _, _ -> },
) {
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = zoomScale <= 1.01f,
    ) { idx ->
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(urls[idx]) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onLongPress = { onSave(urls[idx], idx) },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            JmAsyncImage(
                url = urls[idx],
                scrambleId = scrambleId,
                aid = aid,
                contentScale = ContentScale.Fit,
                contentDescription = "第 ${idx + 1} 页",
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoomScale; scaleY = zoomScale
                    translationX = zoomX; translationY = zoomY
                }.pointerInput(urls[idx]) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val ns = (zoomScale * zoom).coerceIn(1f, 4f)
                        if (ns <= 1.02f) onZoom(1f, 0f, 0f)
                        else onZoom(ns, (zoomX + pan.x).coerceIn(-900f, 900f), (zoomY + pan.y).coerceIn(-1200f, 1200f))
                    }
                },
                autoHeight = false,
                maxWidth = maxWidth,
            )
        }
    }
}

@Composable
private fun VerticalReader(
    urls: List<String>,
    scrambleId: String,
    aid: String,
    listState: LazyListState,
    onPageChanged: (Int) -> Unit,
    onTap: () -> Unit,
    onSave: (String, Int) -> Unit,
    maxWidth: Int = 1080,
    nextChapterName: String? = null,
    onNextChapter: (() -> Unit)? = null,
    onOpenToc: (() -> Unit)? = null,
    isOfflineMode: Boolean = false,
    zoomScale: Float = 1f,
    zoomX: Float = 0f,
    zoomY: Float = 0f,
    onZoom: (Float, Float, Float) -> Unit = { _, _, _ -> },
) {
    LazyColumn(
        state = listState,
        userScrollEnabled = zoomScale <= 1.01f,
        modifier = Modifier.fillMaxSize().graphicsLayer {
            scaleX = zoomScale; scaleY = zoomScale
            translationX = zoomX; translationY = zoomY
        }.pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ ->
                val ns = (zoomScale * zoom).coerceIn(1f, 4f)
                if (ns <= 1.02f) onZoom(1f, 0f, 0f)
                else onZoom(ns, (zoomX + pan.x).coerceIn(-900f, 900f), (zoomY + pan.y).coerceIn(-1200f, 1200f))
            }
        },
        contentPadding = PaddingValues(0.dp),
    ) {
        itemsIndexed(urls, key = { _, url -> url }) { idx, url ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .pointerInput(url) {
                        detectTapGestures(
                            onTap = { onTap() },
                            onDoubleTap = {
                                val next = if (zoomScale > 1.05f) 1f else 2.5f
                                onZoom(next, 0f, 0f)
                            },
                            onLongPress = { onSave(url, idx) },
                        )
                    },
            ) {
                JmAsyncImage(
                    url = url,
                    scrambleId = scrambleId,
                    aid = aid,
                    contentScale = ContentScale.FillWidth,
                    contentDescription = "第 ${idx + 1} 页",
                    modifier = Modifier.fillMaxWidth(),
                    // 必须开：外层只给了 fillMaxWidth()，高度约束是 0..Infinity，
                    // 不自撑高度的话 Canvas 高度为 0，长条漫一行都画不出来。
                    autoHeight = true,
                    maxWidth = maxWidth,
                )
            }
        }
        // R3 章末下一话大卡片（最后一张图下方紧接显示，连续阅读不打断）
        item(key = "chapter_end_card") {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "本章完 · 共 ${urls.size} 页",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    if (nextChapterName != null && onNextChapter != null) {
                        androidx.compose.material3.Button(
                            onClick = onNextChapter,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            Text("下一话：$nextChapterName", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    } else {
                        Text(if (isOfflineMode) "已读完所有已下载章节" else "已是最后一话", style = MaterialTheme.typography.bodySmall)
                    }
                    if (onOpenToc != null) {
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.material3.TextButton(onClick = onOpenToc) { Text("查看选集目录") }
                    }
                }
            }
        }
    }
}


private fun loadLocalChapterUrls(context: android.content.Context, albumId: String, chapterId: String): List<String>? {
    val dir = java.io.File(context.getExternalFilesDir(null), "downloads/$chapterId")
    if (!dir.exists()) return null
    val files = (0 until 1200).map { java.io.File(dir, "%04d.webp".format(it)) }.filter { it.exists() }
    return files.map { "file://" + it.absolutePath }.takeIf { it.isNotEmpty() }
}
