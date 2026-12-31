package io.github.starchaser.jmclient.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
) {
    // 章节图片走 ViewModel：返回再进来直接命中缓存
    val vm: ReaderViewModel = viewModel(
        key = "reader_$chapterId",
        factory = VmFactory { ReaderViewModel(repo, chapterId, chapterName) },
    )
    val st by vm.state.collectAsState()
    val images = st.images
    val loading = st.loading
    val error = st.error
    var showBars by remember { mutableStateOf(false) }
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

    var progressRestored by remember(images?.chapterId) { mutableStateOf(false) }

    // 恢复阅读进度（缓存命中也要走）：必须先恢复完再允许保存，避免 0 覆盖已存进度
    LaunchedEffect(images?.chapterId) {
        val im = images ?: return@LaunchedEffect
        val saved = store.progress(albumId)
        val target = if (saved != null && saved.first == chapterId) {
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
            val curIdx = detail.chapters.indexOfFirst { it.id == images!!.chapterId }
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
            store.saveProgressAsync(albumId, chapterId, chapterName, currentPage)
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
                "ch${chapterId}_p${idx + 1}",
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
                            chapterName,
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
                                    // 作品标题：优先用详情页带过来的，其次用章节名兜底
                                    albumTitle.ifBlank { chapterName },
                                    chapterId,
                                    chapterName,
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
                            chapterName,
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
) {
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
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
                modifier = Modifier.fillMaxSize(),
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
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(0.dp),
    ) {
        itemsIndexed(urls, key = { _, url -> url }) { idx, url ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .pointerInput(url) {
                        detectTapGestures(
                            onTap = { onTap() },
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
    }
}
