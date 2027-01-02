package io.github.starchaser.jmclient.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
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
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.filled.Check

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
    // 整块漫画画布共享缩放（只放大漫画内容；顶栏/底栏等 UI 在外层不受影响）；zoomResetTick 为「复位缩放」信号
    var zoomResetTick by remember { mutableIntStateOf(0) }
    var canvasZoomed by remember { mutableStateOf(false) }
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
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                settingsTick++
                zoomResetTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    var readerMode by remember { mutableIntStateOf(store.readerMode) }
    val bg = readerBg(remember(settingsTick) { store.readerBackground })
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val pageCount = images?.urls?.size ?: 0
    val listState = remember { LazyListState(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0) }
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
        zoomResetTick++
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

    androidx.activity.compose.BackHandler(enabled = true) {
        when {
            showSettingsSheet -> showSettingsSheet = false
            showTocSheet -> showTocSheet = false
            else -> onBack()
        }
    }

    // 阅读器顶部是深色悬浮栏：强制状态栏用白色图标（否则黑字叠深灰底看不清）
    val actWindow = ctx as? android.app.Activity
    DisposableEffect(actWindow) {
        val win = actWindow?.window
        if (win != null) {
            val controller = androidx.core.view.WindowInsetsControllerCompat(win, win.decorView)
            val prev = controller.isAppearanceLightStatusBars
            controller.isAppearanceLightStatusBars = false
            onDispose { controller.isAppearanceLightStatusBars = prev }
        } else {
            onDispose { }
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

    // 当前“看到”的页：左右模式=当前页；连续长条=视口中心所在页（给长按保存、双指点击保存用）
    fun visiblePageForSave(): Int {
        val total = images?.urls?.size ?: return 0
        if (total <= 0) return 0
        if (readerMode == 0) return pagerState.currentPage.coerceIn(0, total - 1)
        val info = listState.layoutInfo
        val vpCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
        val item = info.visibleItemsInfo
            .filter { it.index < total }
            .minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - vpCenter) }
        return (item?.index ?: currentPage).coerceIn(0, total - 1)
    }

    fun saveCurrentPage() {
        val im = images ?: return
        if (im.urls.isEmpty()) return
        val idx = visiblePageForSave()
        saveImage(im.urls[idx], idx)
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        when {
            loading -> LoadingBox()
            error != null -> ErrorBox(error = error!!, onRetry = { vm.load(force = true) }, onOpenWeb = onOpenWeb)
            images != null -> {
                val im = images!!
                val quality = when (remember(settingsTick) { store.imageQuality }) { 0 -> 720; 1 -> 1080; else -> 1920 }
                ZoomableCanvasBox(
                    resetSignal = zoomResetTick,
                    onTap = { showBars = !showBars },
                    onLongPress = { saveCurrentPage() },
                    onTwoFingerTap = {
                        if (store.twoFingerSaveEnabled) saveCurrentPage()
                    },
                    onZoomChanged = { canvasZoomed = it },
                    modifier = Modifier.fillMaxSize(),
                ) { graphicsModifier ->
                    if (readerMode == 0) {
                        HorizontalReader(
                            urls = im.urls,
                            scrambleId = im.scrambleId,
                            aid = im.aid.ifBlank { albumId },
                            pagerState = pagerState,
                            maxWidth = quality,
                            userScrollEnabled = !canvasZoomed,
                            modifier = graphicsModifier.fillMaxSize(),
                        )
                    } else {
                        VerticalReader(
                            urls = im.urls,
                            scrambleId = im.scrambleId,
                            aid = im.aid.ifBlank { albumId },
                            listState = listState,
                            onPageChanged = { currentPage = it },
                            maxWidth = quality,
                            nextChapterName = nextChapterInfo?.second,
                            isOfflineMode = isOffline,
                            onNextChapter = nextChapterInfo?.let { (id, name) -> { switchToChapter(id, name) } },
                            onOpenToc = { showTocSheet = true },
                            userScrollEnabled = !canvasZoomed,
                            modifier = graphicsModifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // 顶栏：纯图标按钮（返回 / 目录 / 设置 / 下载），不显示文字按钮与模式切换按钮
        if (showBars) {
            Surface(
                color = Color(0xFF19191C),
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
            ) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            activeChapterName,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (images != null && images!!.urls.isNotEmpty()) {
                            Text(
                                "${currentPage + 1} / ${images!!.urls.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                        }
                    }
                    IconButton(onClick = { showTocSheet = true }) {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = "目录", tint = Color.White)
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "阅读设置", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            images?.let {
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

        // 底部进度条：自绘细轨 + 圆钮 + 拖动悬浮页码，避免 Material 默认粗竖条样式
        if (showBars && images != null && images!!.urls.isNotEmpty()) {
            val pageTotal = images!!.urls.size
            val lastPage = (pageTotal - 1).coerceAtLeast(0)
            Surface(
                color = Color(0xF2161618),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${(sliderPos.roundToInt().coerceIn(0, lastPage) + 1)} / $pageTotal",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1B1300),
                            modifier = Modifier
                                .background(Color(0xFFF7B319), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${((currentPage.toFloat() / lastPage.coerceAtLeast(1)) * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.65f),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    if (pageTotal > 1) {
                        ReaderSeekBar(
                            position = sliderPos.coerceIn(0f, lastPage.toFloat()),
                            maxValue = lastPage.toFloat(),
                            onDragPosition = { v ->
                                seekJob?.cancel()
                                dragGen++
                                dragging = true
                                sliderPos = v
                            },
                            onCommit = {
                                val target = sliderPos.roundToInt().coerceIn(0, lastPage)
                                val gen = ++dragGen
                                zoomResetTick++
                                seekJob = scope.launch {
                                    try {
                                        val delta = kotlin.math.abs(target - currentPage)
                                        if (readerMode == 1) {
                                            if (delta <= 8) listState.animateScrollToItem(target) else listState.scrollToItem(target)
                                        } else {
                                            if (delta <= 2) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target)
                                        }
                                    } finally {
                                        if (dragGen == gen) dragging = false
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        io.github.starchaser.jmclient.ui.theme.ReaderTheme {
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { showSettingsSheet = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp),
                ) {
                    Text("阅读设置", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.WbSunny,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.size(10.dp))
                        Text("亮度", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        Text("${(brightness * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    ReaderBrightnessSlider(
                        value = brightness,
                        onValueChange = { brightness = it.coerceIn(0.08f, 1f) },
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("翻页方式", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = readerMode == 1,
                            onClick = { readerMode = 1; store.readerMode = 1; zoomResetTick++ },
                            label = { Text("上下连续长条") },
                            leadingIcon = if (readerMode == 1) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                        )
                        FilterChip(
                            selected = readerMode == 0,
                            onClick = { readerMode = 0; store.readerMode = 0; zoomResetTick++ },
                            label = { Text("左右翻页") },
                            leadingIcon = if (readerMode == 0) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("清晰度", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val qCur = remember(settingsTick) { store.imageQuality }
                        listOf("标清", "高清", "原图").forEachIndexed { i, label ->
                            FilterChip(
                                selected = qCur == i,
                                onClick = { store.imageQuality = i; settingsTick++ },
                                label = { Text(label) },
                                leadingIcon = if (qCur == i) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    var twoFingerSave by remember { mutableStateOf(store.twoFingerSaveEnabled) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("双指点击保存当前页", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "两指同时轻点屏幕，把当前页还原后保存到相册（默认关闭）",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = twoFingerSave,
                            onCheckedChange = {
                                twoFingerSave = it
                                store.twoFingerSaveEnabled = it
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    if (showTocSheet) {
        io.github.starchaser.jmclient.ui.theme.ReaderTheme {
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { showTocSheet = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .heightIn(max = 480.dp),
                ) {
                    Text("选择章节", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(chaptersList.size) { idx ->
                            val c = chaptersList[idx]
                            val cur = c.id == activeChapterId
                            Surface(
                                onClick = {
                                    showTocSheet = false
                                    if (!cur) switchToChapter(c.id, c.name)
                                },
                                color = if (cur) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    c.name,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    color = if (cur) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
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
    maxWidth: Int,
    userScrollEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        userScrollEnabled = userScrollEnabled,
    ) { page ->
        val url = urls[page]
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            JmAsyncImage(
                url = url, scrambleId = scrambleId, aid = aid,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                autoHeight = false,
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
    maxWidth: Int,
    nextChapterName: String? = null,
    onNextChapter: (() -> Unit)? = null,
    onOpenToc: (() -> Unit)? = null,
    isOfflineMode: Boolean = false,
    userScrollEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(listState, urls) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .collect { idx ->
                // 章末卡片也算在 item 列表里，但页码最多报最后一页图
                onPageChanged(idx.coerceAtMost((urls.size - 1).coerceAtLeast(0)))
            }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        userScrollEnabled = userScrollEnabled,
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        itemsIndexed(urls, key = { _, u -> u }) { idx, url ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                JmAsyncImage(
                    url = url, scrambleId = scrambleId, aid = aid,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth(),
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
                color = Color(0xFF1C1C1F),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "本章完 · 共 ${urls.size} 页",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFFCFD4DC),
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
                        Text(if (isOfflineMode) "已读完所有已下载章节" else "已是最后一话", style = MaterialTheme.typography.bodySmall, color = Color(0xFFCFD4DC))
                    }
                    if (onOpenToc != null) {
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.material3.TextButton(onClick = onOpenToc) { Text("查看选集目录", color = Color(0xFF8EC5FF)) }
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

/**
 * 整块漫画画布缩放容器（替代旧版逐页 ZoomablePageBox）：
 * 缩放/平移作用于整个阅读内容层（HorizontalPager 或连续长条 LazyColumn），
 * 顶栏、底栏进度条、设置/目录面板都是外层兄弟节点，不会被一起放大。
 *
 * 手势约定：
 * - 双指捏合：围绕双指中心缩放（1x..5x），双指期间消费全部事件，阻止 Pager/列表抢走手势；
 * - 放大后单指拖动：平移画布（边界钳制），不触发翻页/滚动；
 * - 双击：1x <-> 2.5x 切换（双击点为锚点，220ms 动画）；
 * - 单指点击：由调用方切换工具栏；单指长按：保存当前页；
 * - 双指同时轻点（两指按下间隔 <= 250ms、总时长 <= 350ms、无位移/缩放、且未处于放大态）：
 *   触发 onTwoFingerTap，是否保存由调用方按设置开关决定；
 * - 缩回 1x 后同步解除翻页/滚动锁定。
 */
@Composable
private fun ZoomableCanvasBox(
    resetSignal: Int,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onTwoFingerTap: () -> Unit,
    onZoomChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offX by remember { mutableFloatStateOf(0f) }
    var offY by remember { mutableFloatStateOf(0f) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val scope = rememberCoroutineScope()
    val animJob = remember { arrayOfNulls<Job>(1) }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnTwoFingerTap by rememberUpdatedState(onTwoFingerTap)
    val currentOnZoomChanged by rememberUpdatedState(onZoomChanged)

    fun maxTrans(s: Float, sz: IntSize): Pair<Float, Float> {
        val mx = (sz.width * (s - 1f) / 2f).coerceAtLeast(0f)
        val my = (sz.height * (s - 1f) / 2f).coerceAtLeast(0f)
        return mx to my
    }

    fun applyZoomAround(nsRaw: Float, focusFromCenter: Offset, pan: Offset) {
        val sz = boxSize
        if (sz.width == 0 || sz.height == 0) return
        val ns = nsRaw.coerceIn(1f, 5f)
        if (ns <= 1.01f) {
            scale = 1f; offX = 0f; offY = 0f
            currentOnZoomChanged(false)
            return
        }
        val k = ns / scale
        val (mx, my) = maxTrans(ns, sz)
        val nx = (offX * k + pan.x + focusFromCenter.x * (1f - k)).coerceIn(-mx, mx)
        val ny = (offY * k + pan.y + focusFromCenter.y * (1f - k)).coerceIn(-my, my)
        scale = ns
        offX = nx
        offY = ny
        currentOnZoomChanged(true)
    }

    fun resetZoom() {
        animJob[0]?.cancel()
        scale = 1f; offX = 0f; offY = 0f
        currentOnZoomChanged(false)
    }

    // 外部复位（切章 / 拖动进度条跳页 / 模式切换 / 锁屏回来）
    LaunchedEffect(resetSignal) {
        if (resetSignal != 0) resetZoom()
    }

    val graphicsModifier = Modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
        translationX = offX
        translationY = offY
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                // 单指点击/双击/长按；双指事件在 Initial pass 被消费后会取消这里
                detectTapGestures(
                    onTap = { currentOnTap() },
                    onDoubleTap = { tapOffset ->
                        animJob[0]?.cancel()
                        val sz = boxSize
                        if (sz.width > 0 && sz.height > 0) {
                            val focus = Offset(tapOffset.x - sz.width / 2f, tapOffset.y - sz.height / 2f)
                            val s0 = scale
                            val ox0 = offX
                            val oy0 = offY
                            val ns = if (s0 > 1.05f) 1f else 2.5f
                            val k = ns / s0
                            val (mx, my) = maxTrans(ns, sz)
                            val nx = if (ns <= 1.01f) 0f else (ox0 * k + focus.x * (1f - k)).coerceIn(-mx, mx)
                            val ny = if (ns <= 1.01f) 0f else (oy0 * k + focus.y * (1f - k)).coerceIn(-my, my)
                            currentOnZoomChanged(ns > 1.01f)
                            animJob[0] = scope.launch {
                                androidx.compose.animation.core.animate(
                                    initialValue = 0f,
                                    targetValue = 1f,
                                    animationSpec = androidx.compose.animation.core.tween(220),
                                ) { t, _ ->
                                    scale = s0 + (ns - s0) * t
                                    offX = ox0 + (nx - ox0) * t
                                    offY = oy0 + (ny - oy0) * t
                                }
                            }
                        }
                    },
                    onLongPress = { currentOnLongPress() },
                )
            }
            .pointerInput(Unit) {
                // Initial pass（父先于子）+ 直接读写快照变量 scale/offX/offY。
                // 不用 rememberUpdatedState 读手势状态（要等下一帧 SideEffect 才更新，连续手势会读到旧值）。
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val firstDown = awaitFirstDown(pass = PointerEventPass.Initial, requireUnconsumed = false)
                    val downTime = firstDown.uptimeMillis
                    animJob[0]?.cancel()
                    val startScale = scale
                    var prevZoomed = startScale > 1.01f
                    var lastUpTime = downTime
                    var maxPressed = 1
                    var secondDownGap = -1L
                    var moved = false
                    var moveDist = 0f
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val pressedCount = e.changes.count { it.pressed }
                        if (pressedCount == 0) {
                            lastUpTime = e.changes.maxOfOrNull { it.uptimeMillis } ?: lastUpTime
                            break
                        }
                        val pan = e.calculatePan()
                        if (pan != Offset.Zero) {
                            moveDist += pan.getDistance()
                            if (moveDist > touchSlop) moved = true
                        }
                        if (pressedCount >= 2) {
                            if (maxPressed < pressedCount) maxPressed = pressedCount
                            if (secondDownGap < 0) {
                                var nd = Long.MIN_VALUE
                                e.changes.forEach { if (it.pressed && !it.previousPressed) nd = maxOf(nd, it.uptimeMillis) }
                                if (nd != Long.MIN_VALUE) secondDownGap = nd - downTime
                            }
                            val zf = e.calculateZoom()
                            if (kotlin.math.abs(zf - 1f) > 0.01f) moved = true
                            val centroid = e.calculateCentroid(useCurrent = false)
                            val sz = boxSize
                            val focus = if (centroid != Offset.Unspecified && sz.width > 0) {
                                Offset(centroid.x - sz.width / 2f, centroid.y - sz.height / 2f)
                            } else Offset.Zero
                            val ns = (scale * zf).coerceIn(1f, 5f)
                            if (ns <= 1.01f) {
                                scale = 1f; offX = 0f; offY = 0f
                                currentOnZoomChanged(false)
                                prevZoomed = false
                            } else {
                                applyZoomAround(ns, focus, pan)
                                prevZoomed = scale > 1.01f
                            }
                            // 双指期间消费全部事件：阻止 Pager/列表滚动，也让点击检测器作废
                            e.changes.forEach { it.consume() }
                        } else if (scale > 1.01f || prevZoomed) {
                            // 放大后的单指拖动 = 平移画布（不翻页、不滚动）
                            val centroid = e.calculateCentroid(useCurrent = false)
                            val sz = boxSize
                            val focus = if (centroid != Offset.Unspecified && sz.width > 0) {
                                Offset(centroid.x - sz.width / 2f, centroid.y - sz.height / 2f)
                            } else Offset.Zero
                            applyZoomAround(scale, focus, pan)
                            e.changes.forEach { ch -> if (ch.positionChanged()) ch.consume() }
                        }
                    }
                    // 收尾：接近 1x 吸回 1x，同步父级滚动锁
                    if (scale <= 1.06f) {
                        scale = 1f; offX = 0f; offY = 0f
                    }
                    currentOnZoomChanged(scale > 1.01f)
                    // 双指轻点判定：恰好两指、按下间隔 <=250ms、总时长 <=350ms、无位移/缩放、未放大
                    val duration = lastUpTime - downTime
                    if (maxPressed == 2 && secondDownGap in 0..250 && !moved && duration <= 350 && startScale <= 1.01f) {
                        currentOnTwoFingerTap()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content(graphicsModifier)
    }
}

/**
 * 阅读器底部跳转滑条（自绘，替代 Material3 默认 Slider）。
 *
 * - 4dp 细轨道 + 琥珀色进度 + 白边琥珀圆钮；
 * - 拖动时上方浮出黑底圆角数字气泡显示目标页码；
 * - 支持点按直接跳页与横向拖动，拖动区高 44dp 好按。
 */
@Composable
private fun ReaderBrightnessSlider(value: Float, onValueChange: (Float) -> Unit) {
    val amber = Color(0xFFF7B319)
    var dragging by remember { mutableStateOf(false) }
    val posFrac: (Float, Int, Float) -> Float = { x, w, inset ->
        val inner = (w - 2 * inset).coerceAtLeast(1f)
        ((x - inset) / inner).coerceIn(0f, 1f)
    }
    Box(
        Modifier.fillMaxWidth().height(36.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { start -> dragging = true; onValueChange(0.08f + posFrac(start.x, size.width, 14.dp.toPx()) * 0.92f) },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                    ) { change, _ ->
                        change.consume()
                        val f = posFrac(change.position.x, size.width, 14.dp.toPx())
                        onValueChange(0.08f + f * 0.92f)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { off ->
                        val f = posFrac(off.x, size.width, 14.dp.toPx())
                        onValueChange(0.08f + f * 0.92f)
                    }
                }
        ) {
            val inset = 14.dp.toPx()
            val cy = size.height * 0.62f
            val w = (size.width - 2 * inset).coerceAtLeast(1f)
            val h = if (dragging) 6.dp.toPx() else 5.dp.toPx()
            drawRoundRect(Color(0xFF3A352B), topLeft = Offset(inset, cy - h / 2f), size = Size(w, h), cornerRadius = CornerRadius(h, h))
            val thumbX = inset + ((value - 0.08f) / 0.92f).coerceIn(0f, 1f) * w
            drawRoundRect(amber, topLeft = Offset(inset, cy - h / 2f), size = Size((thumbX - inset).coerceAtLeast(h), h), cornerRadius = CornerRadius(h, h))
            drawCircle(Color(0xFFFFFFFF), radius = if (dragging) 10.dp.toPx() else 8.5.dp.toPx(), center = Offset(thumbX, cy))
            drawCircle(amber, radius = if (dragging) 6.dp.toPx() else 5.dp.toPx(), center = Offset(thumbX, cy))
        }
    }
}

@Composable
private fun ReaderSeekBar(
    position: Float,
    maxValue: Float,
    onDragPosition: (Float) -> Unit,
    onCommit: () -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    val densityRef = LocalDensity.current
    val currentPos by rememberUpdatedState(position)
    val currentMax by rememberUpdatedState(maxValue)
    val currentOnDrag by rememberUpdatedState(onDragPosition)
    val currentOnCommit by rememberUpdatedState(onCommit)
    val amber = Color(0xFFF7B319)

    fun posToPage(x: Float, width: Float, insetPx: Float): Float {
        val inner = width - 2 * insetPx
        if (inner <= 0f) return 0f
        return (((x - insetPx).coerceIn(0f, inner) / inner) * currentMax).coerceIn(0f, currentMax)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics { contentDescription = "阅读进度跳转条" }
            .pointerInput(maxValue) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        dragging = true
                        currentOnDrag(posToPage(startOffset.x, size.width.toFloat(), with(densityRef) { 14.dp.toPx() }))
                    },
                    onDragEnd = {
                        dragging = false
                        currentOnCommit()
                    },
                    onDragCancel = {
                        dragging = false
                        currentOnCommit()
                    },
                ) { change, _ ->
                    change.consume()
                    currentOnDrag(posToPage(change.position.x, size.width.toFloat(), with(densityRef) { 14.dp.toPx() }))
                }
            }
            .pointerInput(maxValue) {
                detectTapGestures { offset ->
                    onDragPosition(posToPage(offset.x, size.width.toFloat(), with(densityRef) { 14.dp.toPx() }))
                    onCommit()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val thumbRadius = with(density) { (if (dragging) 10.dp else 8.5.dp).toPx() }
        val trackHeight = with(density) { (if (dragging) 5.dp else 4.dp).toPx() }
        val bubbleTextSize = with(density) { 13.dp.toPx() }
        val bubbleH = with(density) { 24.dp.toPx() }
        val bubblePadX = with(density) { 10.dp.toPx() }
        val bubbleGap = with(density) { 8.dp.toPx() }
        val cornerPx = with(density) { 8.dp.toPx() }

        Canvas(Modifier.fillMaxWidth().height(44.dp)) {
            val w = size.width
            val h = size.height
            val cy = if (dragging) h * 0.68f else h / 2f
            val maxV = maxValue.coerceAtLeast(1f)
            val frac = (position / maxV).coerceIn(0f, 1f)
            val insetPx = 14.dp.toPx()
            val innerW = (w - 2 * insetPx).coerceAtLeast(1f)
            val thumbX = insetPx + frac * innerW

            // 轨道底色
            drawRoundRect(
                color = Color.White.copy(alpha = 0.22f),
                topLeft = Offset(insetPx, cy - trackHeight / 2f),
                size = Size(innerW, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
            )
            // 已读部分
            if (thumbX > 0.5f) {
                drawRoundRect(
                    color = amber,
                    topLeft = Offset(insetPx, cy - trackHeight / 2f),
                    size = Size((thumbX - insetPx).coerceAtLeast(0f), trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
                )
            }
            // 圆钮：白底 + 琥珀内芯，对比清晰不糊
            drawCircle(color = Color.White, radius = thumbRadius, center = Offset(thumbX, cy))
            drawCircle(color = amber, radius = thumbRadius * 0.55f, center = Offset(thumbX, cy))

            if (dragging) {
                val pageText = "${(position.roundToInt() + 1)}"
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE
                    textSize = bubbleTextSize
                    textAlign = android.graphics.Paint.Align.CENTER
                    isFakeBoldText = true
                }
                val textW = paint.measureText(pageText)
                val bubbleW = textW + bubblePadX * 2
                val bx = (thumbX - bubbleW / 2f).coerceIn(0f, (w - bubbleW).coerceAtLeast(0f))
                val by = (cy - thumbRadius - bubbleGap - bubbleH).coerceAtLeast(0f)
                drawRoundRect(
                    color = Color(0xFF2A2A2E),
                    topLeft = Offset(bx, by),
                    size = Size(bubbleW, bubbleH),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
                drawContext.canvas.nativeCanvas.drawText(
                    pageText,
                    bx + bubbleW / 2f,
                    by + bubbleH / 2f + bubbleTextSize * 0.36f,
                    paint,
                )
            }
        }
    }
}
