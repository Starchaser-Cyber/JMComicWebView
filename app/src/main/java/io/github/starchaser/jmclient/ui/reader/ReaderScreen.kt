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
    // 默认零工具栏：看图时屏幕上只有图。点一下才浮出顶栏/底栏。
    var showBars by remember { mutableStateOf(false) }
    var currentPage by remember { mutableStateOf(0) }
    var toast by remember { mutableStateOf<String?>(null) }
    val bg = readerBg(store.readerBackground)
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val pageCount = images?.urls?.size ?: 0
    // 列表状态提升到这里：底部进度条拖拽时直接驱动 LazyColumn 滚动
    val listState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState(
            firstVisibleItemIndex = currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0)),
        )
    }
    // 进度条拖拽状态：拖拽期间禁止列表滚动回写滑块，否则会和手指打架
    var sliderPos by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var seekJob by remember { mutableStateOf<Job?>(null) }
    // 拖拽代数：只有最新一次拖拽的滚动任务才能解除闸门，避免被取消的旧任务回写
    var dragGen by remember { mutableIntStateOf(0) }

    // 恢复阅读进度（缓存命中也要走）；列表已在别处则滚到恢复页
    LaunchedEffect(images?.chapterId) {
        if (images == null) return@LaunchedEffect
        val saved = store.progress(albumId)
        if (saved != null && saved.first == chapterId) {
            currentPage = saved.third
            val target = saved.third.coerceIn(0, (images!!.urls.size - 1).coerceAtLeast(0))
            if (listState.firstVisibleItemIndex != target) listState.scrollToItem(target)
        }
    }

    // 列表翻页时同步滑块位置（拖拽中不回写）
    LaunchedEffect(currentPage) {
        if (!dragging) sliderPos = currentPage.toFloat()
    }

    // 翻页即存进度
    LaunchedEffect(currentPage, images) {
        if (images != null && images!!.urls.isNotEmpty()) {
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
            images != null -> VerticalReader(
                urls = images!!.urls,
                scrambleId = images!!.scrambleId,
                // 关键：分块数算法里的 aid 必须是章节(photo) id，不是作品(album) id。
                // 多话作品只有第 1 话的 photo id 恰好等于 album id，
                // 用 albumId 会让 60% 章节、88% 页面的块数算错，图片显示为错乱竖条。
                aid = images!!.aid.ifBlank { albumId },
                listState = listState,
                onPageChanged = { currentPage = it },
                onTap = { showBars = !showBars },
                onSave = { url, idx -> saveImage(url, idx) },
            )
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
                            "上下滑动 · 长按保存",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f),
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
                            modifier = Modifier.weight(1f),
                        )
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
                                        listState.animateScrollToItem(target)
                                    } finally {
                                        // 只有最新一次拖拽的任务能解除闸门；
                                        // 列表手势打断动画时 dragGen 未变，同样会解除
                                        if (dragGen == gen) dragging = false
                                    }
                                }
                            },
                            valueRange = 0f..(images!!.urls.size - 1).coerceAtLeast(0).toFloat(),
                            steps = (images!!.urls.size - 2).coerceAtLeast(0),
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
private fun VerticalReader(
    urls: List<String>,
    scrambleId: String,
    aid: String,
    listState: LazyListState,
    onPageChanged: (Int) -> Unit,
    onTap: () -> Unit,
    onSave: (String, Int) -> Unit,
) {
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { onPageChanged(it) }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 2.dp),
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
                )
            }
        }
    }
}
