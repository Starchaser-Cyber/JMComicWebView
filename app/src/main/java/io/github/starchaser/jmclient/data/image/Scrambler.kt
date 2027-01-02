package io.github.starchaser.jmclient.data.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.ContentScale
import io.github.starchaser.jmclient.data.net.JmHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.security.MessageDigest

/**
 * 站点图片分块还原。
 *
 * 站点把正常图片按竖条切块并倒序排列后下发，客户端需要重排回正常顺序。
 * 算法与站点 jquery.photo-0.6.js 的 scramble_image_for_new 一致：
 *
 *   blocks = get_num(md5(scramble_id), md5(aid))
 *   rem    = height % blocks
 *   base   = height / blocks
 *   for g in 0 until blocks:
 *       gh = base
 *       dy = base * g
 *       sy = height - base * (g + 1) - rem
 *       if (g == 0) gh += rem else dy += rem
 *       canvas.drawImage(src, 0, sy, width, gh, 0, dy, width, gh)
 *
 * 已用真实图片验证：aid=1462585 / scramble_id=220980 / 720x3008 → blocks=10，
 * 还原后画面连续（对话框、人物轮廓完整）。
 */
object Scrambler {

    private const val SCRAMBLE_268850 = 268850
    private const val SCRAMBLE_421926 = 421926

    fun md5(s: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(32)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(Character.forDigit(v shr 4, 16))
            sb.append(Character.forDigit(v and 0x0F, 16))
        }
        return sb.toString()
    }

    /**
     * 分块数。算法来自 JMComic-Crawler-Python 的 JmImageTool.get_num，
     * 已用真实图片验证（aid=1462585 / scramble_id=220980：
     * 00001.webp→4、00002.webp→16、00010.webp→4，还原后画面连续）。
     *
     * @param filename 不含扩展名的文件名，如 "00001"
     */
    fun blockCount(scrambleId: String, aid: String, filename: String): Int {
        val sid = scrambleId.toLongOrNull() ?: return 0
        val aidNum = aid.toLongOrNull() ?: return 0

        if (aidNum < sid) return 0                    // 不打乱
        if (aidNum < SCRAMBLE_268850) return 10       // 早期作品固定 10 块

        val x = if (aidNum < SCRAMBLE_421926) 10 else 8
        val digest = md5("$aidNum$filename")
        val num = digest.last().code % x
        return num * 2 + 2
    }

    /** 从图片 URL 取不含扩展名的文件名，如 .../00001.webp?pc=xxx → "00001" */
    fun fileNameOf(url: String): String {
        val path = url.substringBefore('?').substringAfterLast('/')
        val dot = path.lastIndexOf('.')
        return if (dot > 0) path.substring(0, dot) else path
    }

    /** gif 不打乱，其余都要还原 */
    fun needsUnscramble(url: String): Boolean =
        !url.substringBefore('?').endsWith(".gif", ignoreCase = true)

    /** 还原被站点打乱的图片。参数不足或尺寸异常时原样返回。 */
    fun unscramble(src: Bitmap, scrambleId: String, aid: String, filename: String): Bitmap {
        if (scrambleId.isBlank() || aid.isBlank()) return src
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src

        val blocks = blockCount(scrambleId, aid, filename)
        if (blocks <= 1 || blocks > h) return src

        val rem = h % blocks
        val base = h / blocks

        // 用 RGB_565 而非 ARGB_8888：漫画图不透明，省一半内存
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        // 先整图铺底，避免任何一块越界被 continue 掉时留下透明黑带
        val canvas = android.graphics.Canvas(out)
        canvas.drawBitmap(src, 0f, 0f, null)

        for (g in 0 until blocks) {
            var gh = base
            var dy = base * g
            val sy = h - base * (g + 1) - rem
            if (g == 0) gh += rem else dy += rem
            if (sy < 0 || gh <= 0 || sy + gh > h || dy + gh > h) continue
            canvas.drawBitmap(
                src,
                android.graphics.Rect(0, sy, w, sy + gh),
                android.graphics.Rect(0, dy, w, dy + gh),
                null,
            )
        }
        // 绝对不要在这里 recycle(src)：
        // 源图可能仍被 Compose 引用（缓存命中、正在显示），
        // recycle 后会抛 "Canvas: trying to use a recycled bitmap" 直接闪退。
        // 内存交给 GC 回收即可。
        return out
    }
}

/**
 * 站点图片加载：带 Referer 防盗链 + 分块还原 + 降采样防 OOM。
 * 不走 Coil，因为需要在解码后重排像素。
 */
object JmImage {

    /**
     * 图片缓存。
     *
     * 设计要点（安卓 16 容器 / 鸿蒙卓易通环境下内存很紧，必须省）：
     *  1. **绝不 recycle()** —— Bitmap 可能还在 Compose 里显示，
     *     recycle 后会抛 "Canvas: trying to use a recycled bitmap" 闪退。
     *     这是「下滑几下就闪退」的直接原因。
     *  2. **只缓存缩略尺寸**，不缓存原始大图。
     *  3. LinkedHashMap(accessOrder=true) 非线程安全，读写都在 IO 线程，必须加锁。
     *  4. 条目数上限保守（8 张），并且用字节数再兜一层上限。
     */
    private const val CACHE_MAX_ENTRIES = 8
    private const val CACHE_MAX_BYTES = 48L * 1024 * 1024   // 48 MB
    private val cacheLock = Any()
    private val cache = LinkedHashMap<String, Bitmap>(16, 0.75f, true)
    /**
     * 并发解码上限。LazyColumn 预取会同时触发多张图的解码+还原，
     * 每张长图瞬时占用 5–10 MB，不限流会直接把堆打满。
     */
    private val decodeSemaphore = kotlinx.coroutines.sync.Semaphore(4)
    private var cacheBytes = 0L

    private var cacheMaxEntries = CACHE_MAX_ENTRIES
    private var cacheMaxBytes = CACHE_MAX_BYTES

    /**
     * 由 CacheManager 按档位下发预算。
     * 只改阈值，不动已缓存的图；下次 put 时按新阈值淘汰。
     */
    /**
     * 由 CacheManager 下发预算。
     *
     * REQ-08：本次运行期间**永不淘汰**，所以调用方传 Int.MAX_VALUE/2
     * （等于不设条目上限），只用字节上限兜底防 OOM。
     * 这里保留 coerceAtLeast 只是防误传 0，不做运行期裁剪。
     */
    fun configure(maxEntries: Int, maxBytes: Long) {
        synchronized(cacheLock) {
            cacheMaxEntries = maxEntries.coerceAtLeast(4)
            cacheMaxBytes = maxBytes.coerceAtLeast(16L shl 20)
            // 故意不调 evictLocked()：本次运行不淘汰，
            // 滑走再滑回的封面必须还在内存里。
        }
    }

    /** 当前占用，给设置页显示 */
    fun cacheBytes(): Long = synchronized(cacheLock) { cacheBytes }

    private fun evictLocked() {
        val iter = cache.entries.iterator()
        while (iter.hasNext() && (cache.size > cacheMaxEntries || cacheBytes > cacheMaxBytes)) {
            val e = iter.next()
            cacheBytes -= e.value.allocationByteCount.toLong()
            iter.remove()   // 只移除引用，不 recycle
        }
    }

    private fun cacheGet(url: String): Bitmap? = synchronized(cacheLock) {
        val bmp = cache[url]
        if (bmp != null && !bmp.isRecycled) bmp else null
    }

    private fun cachePut(url: String, bmp: Bitmap) = synchronized(cacheLock) {
        val size = bmp.allocationByteCount.toLong()
        // 单张超过 16 MB 不进缓存（长图），避免挤掉其它页
        if (size > 16L * 1024 * 1024) return@synchronized
        if (cache.containsKey(url)) return@synchronized
        cache[url] = bmp
        cacheBytes += size
        // REQ-08：本次运行不淘汰。内存增长由 maxBytes 硬顶兜底，
        // 超过硬顶才淘汰最久未用的（防止 OOM 闪退优先于「永不删」）。
        if (cacheBytes > cacheMaxBytes) evictLocked()
    }

    /**
     * 拉图片字节。
     *
     * 三个坑（实测踩过）：
     *  1. Referer 必须用**当前镜像**而不是硬编码主站，否则 CDN 返回空 body。
     *  2. 站点会对并发图片请求限流，返回 200 但 body 为 0 字节 —— 必须重试。
     *  3. 必须带 Cookie（cf_clearance / 会话），否则 CDN 直接 403。
     */
    private suspend fun fetchBytes(url: String): ByteArray? {
        val referer = JmHttp.activeMirror.trimEnd('/') + "/"
        var lastCode = -1
        // 站点给封面 URL 带 ?u=<时间戳> 签名，过期后 CDN 返回 200 空 body。
        // 前两次按原 URL 试，第三次去掉签名参数再试一次。
        val noEmptyParams = url
            .replace(Regex("""[?&](?:v|u)=$"""), "")
            .replace(Regex("""[?&](?:v|u)=(&)"""), "$1")
            .let { if (it.endsWith("?")) it.dropLast(1) else it }
        val candidates = listOf(noEmptyParams, noEmptyParams, url.substringBefore('?'))
        for (attempt in 0 until 3) {
            val target = candidates[attempt]
            val got = runCatching {
                val req = Request.Builder()
                    .url(target)
                    .header("User-Agent", JmHttp.UA)
                    .header("Referer", referer)
                    .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    .header("Accept-Language", "zh-CN,zh;q=0.9")
                    // 关键：不加这个头 CDN 会返回空 body
                    .header("Sec-Fetch-Dest", "image")
                    .header("Sec-Fetch-Mode", "no-cors")
                    .header("Sec-Fetch-Site", "same-site")
                    .build()
                JmHttp.client().newCall(req).execute().use { resp ->
                    lastCode = resp.code
                    if (!resp.isSuccessful) return@runCatching null
                    val b = resp.body?.bytes() ?: return@runCatching null
                    if (b.isEmpty()) return@runCatching null
                    b
                }
            }.getOrNull()
            if (got != null && got.isNotEmpty()) return got
            // 空 body 或非 2xx：退避后重试
            if (attempt < 2) delay(250L * (attempt + 1))
        }
        android.util.Log.w("JmImage", "fetch failed code=$lastCode url=$url")
        return null
    }

    /**
     * 同 URL 并发去重。
     *
     * 详情页会把同一张封面用两次（头图 + 缩略图），
     * 两个 LaunchedEffect 同时进来，缓存还没写就都去拉，
     * 撞上站点限流就出现「图片加载失败」。
     * 用 Deferred 让第二个调用等第一个的结果。
     */
    private val inFlight = HashMap<String, Deferred<Bitmap?>>()
    private val inFlightLock = Any()
    // 独立 scope：加载任务不挂在调用方的协程上，
    // 否则第一个进入详情页的组件一离开屏幕就把第二个组件正在等的任务取消掉。
    private val loadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun load(
        url: String,
        scrambleId: String,
        aid: String,
        maxWidth: Int = 1080,
    ): Bitmap? {
        // 本地离线文件直接解码，不走网络
        if (url.startsWith("file://")) {
            val f = java.io.File(java.net.URI(url))
            if (!f.exists()) return null
            return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val opts = android.graphics.BitmapFactory.Options().apply {
                        inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                    }
                    android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)
                }.getOrNull()
            }
        }
        cacheGet(url)?.let { return it }
        val deferred = synchronized(inFlightLock) {
            inFlight[url] ?: loadScope.async {
                try { loadInternal(url, scrambleId, aid, maxWidth) }
                finally { synchronized(inFlightLock) { inFlight.remove(url) } }
            }.also { inFlight[url] = it }
        }
        return deferred.await()
    }

    private suspend fun loadInternal(
        url: String,
        scrambleId: String,
        aid: String,
        maxWidth: Int,
    ): Bitmap? = withContext(Dispatchers.IO) {
        cacheGet(url)?.let { return@withContext it }
        readDiskCache(url)?.let { diskBmp ->
            cachePut(url, diskBmp)
            return@withContext diskBmp
        }

        // 限流 + 可取消：滑走时正在解码的任务要能立刻停下
        val bytes = decodeSemaphore.withPermit { fetchBytes(url) } ?: return@withContext null

        android.util.Log.d("JmImage", "bytes=${bytes.size} url=$url")
        val fname = Scrambler.fileNameOf(url)
        val blocks = Scrambler.blockCount(scrambleId, aid, fname)

        // 关键顺序：必须先按原始尺寸解码并还原，再降采样。
        // 还原算法里的 rem = h % blocks 依赖站点原始高度，
        // 先降采样会让余数失配（宽图 > 1080 时触发），接缝处出现错位。
        //
        // 内存：长图（3000+ px 高）用 ARGB_8888 单张就要 8.6 MB，
        // 在安卓 16 容器里滑几页就 OOM。改用 RGB_565 省一半
        //（漫画是 JPEG/WebP 不透明图，不需要 alpha 通道）。
        val full = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
                // 显式关掉 density 缩放，保证拿到的是站点原始尺寸
                inScaled = false
            },
        ) ?: run {
            android.util.Log.w("JmImage", "decode failed url=$url bytes=${bytes.size}")
            return@withContext null
        }

        android.util.Log.d("JmImage", "decoded ${full.width}x${full.height} blocks=$blocks url=$url")
        // 兜底：单张超过 40 MB 直接放弃（极端长图），
        // 宁可显示加载失败也不要 OOM 闪退
        if (full.allocationByteCount > 40 * 1024 * 1024) {
            android.util.Log.w("JmImage", "图片过大，跳过: ${full.width}x${full.height}")
            return@withContext null
        }

        val unscrambled = if (blocks > 0 && Scrambler.needsUnscramble(url)) {
            Scrambler.unscramble(full, scrambleId, aid, fname)
        } else full

        // 还原完成后再按需缩放
        val result = if (unscrambled.width > maxWidth) {
            val ratio = maxWidth.toFloat() / unscrambled.width
            val target = Bitmap.createScaledBitmap(
                unscrambled,
                maxWidth,
                (unscrambled.height * ratio).toInt().coerceAtLeast(1),
                true,
            )
            // 同样不能 recycle：中间图可能仍被引用
            target
        } else unscrambled

        cachePut(url, result)
        writeDiskCache(url, result)
        result
    }

    /**
     * 封面/头像加载：封面图不打乱，但同样需要 Referer 防盗链。
     * 走和正文同一条管线，避免 Coil 的 bitmap 池回收正在显示的图。
     */
    suspend fun loadCover(url: String, maxWidth: Int = 720): Bitmap? =
        load(url, scrambleId = "", aid = "", maxWidth = maxWidth)


    // ── 磁盘缓存持久化（S2）：存已还原的图片（WebP 82%），受设置容量档位约束 ──
    @Volatile var diskCacheDir: java.io.File? = null
    @Volatile private var diskBudgetBytes: Long = 300L * 1024 * 1024

    fun configureDiskCache(context: android.content.Context, budgetBytes: Long) {
        diskCacheDir = java.io.File(context.applicationContext.cacheDir, "jm_images_disk").apply { mkdirs() }
        // -1 表示不限制，这里设一个软上限 4GB 防爆盘
        diskBudgetBytes = if (budgetBytes < 0) 4L * 1024 * 1024 * 1024 else budgetBytes
    }

    fun diskCacheUsedBytes(): Long = runCatching {
        diskCacheDir?.listFiles()?.sumOf { it.length() } ?: 0L
    }.getOrDefault(0L)

    fun clearDiskCache() {
        runCatching { diskCacheDir?.listFiles()?.forEach { it.delete() } }
    }

    private fun diskFileFor(url: String): java.io.File? {
        val dir = diskCacheDir ?: return null
        val h = try {
            java.security.MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        } catch (_: Exception) { url.hashCode().toString() }
        return java.io.File(dir, "$h.webp")
    }

    private fun readDiskCache(url: String): Bitmap? = runCatching {
        val f = diskFileFor(url) ?: return null
        if (!f.isFile) return null
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inScaled = false
        }
        BitmapFactory.decodeFile(f.absolutePath, opts)?.also { f.setLastModified(System.currentTimeMillis()) }
    }.getOrNull()

    private fun writeDiskCache(url: String, bmp: Bitmap) {
        runCatching {
            val f = diskFileFor(url) ?: return
            val tmp = java.io.File(f.parent, f.name + ".tmp")
            java.io.FileOutputStream(tmp).use { out ->
                bmp.compress(Bitmap.CompressFormat.WEBP, 82, out)
                out.flush()
            }
            tmp.renameTo(f)
            trimDiskCacheIfNeeded()
        }
    }

    private fun trimDiskCacheIfNeeded() {
        val dir = diskCacheDir ?: return
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".webp") }?.toMutableList() ?: return
        val total = files.sumOf { it.length() }
        if (total <= diskBudgetBytes) return
        // LRU 按最后修改时间删最旧的
        files.sortBy { it.lastModified() }
        var toFree = total - (diskBudgetBytes * 0.85).toLong()
        for (f in files) {
            if (toFree <= 0) break
            val len = f.length()
            if (f.delete()) toFree -= len
        }
    }

    /** 清空缓存。故意不 recycle：正在显示的 Bitmap 被回收会崩溃。 */
    fun clearCache() {
        synchronized(cacheLock) {
            cache.clear()
            cacheBytes = 0L
        }
        clearDiskCache()
    }
}

/**
 * 画一张已加载好的 Bitmap。
 *
 * 不用 asImageBitmap()：那会复制一份 Bitmap，内存翻倍。
 * 直接用 nativeCanvas 画，零复制。
 *
 * **绝不 recycle**：Bitmap 由 JmImage 缓存持有，
 * 回收后 Compose 重绘会抛 "Canvas: trying to use a recycled bitmap"。
 */
@Composable
private fun BitmapCanvas(
    bmp: android.graphics.Bitmap,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    androidx.compose.foundation.Canvas(modifier) {
        val iw = bmp.width.toFloat()
        val ih = bmp.height.toFloat()
        if (iw <= 0f || ih <= 0f) return@Canvas
        val cw = size.width
        val ch = size.height
        if (cw <= 0f || ch <= 0f) return@Canvas
        val scale = when (contentScale) {
            // 封面/头像：等比放大填满并居中裁切
            ContentScale.Crop -> maxOf(cw / iw, ch / ih)
            // 正文：宽度对齐容器。高度由外层 aspectRatio 决定，
            // 两者比例一致，所以这里取 min 不会留空。
            else -> minOf(cw / iw, ch / ih)
        }
        val dw = iw * scale
        val dh = ih * scale
        val dx = (cw - dw) / 2f
        val dy = (ch - dh) / 2f
        drawIntoCanvas { canvas ->
            val paint = android.graphics.Paint().apply {
                isFilterBitmap = true
                isAntiAlias = true
            }
            canvas.nativeCanvas.drawBitmap(
                bmp,
                android.graphics.Rect(0, 0, bmp.width, bmp.height),
                android.graphics.RectF(dx, dy, dx + dw, dy + dh),
                paint,
            )
        }
    }
}

/**
 * 加载站点图片并显示（正文/封面通用）。
 *
 * 内存要点（安卓 16 容器 / 鸿蒙卓易通环境下尤其重要）：
 *  - 组件离开屏幕时 LaunchedEffect 自动取消，正在解码的任务立刻停下
 *  - 任何异常都兜住，绝不让渲染层崩溃
 *  - bitmap 就绪前占位高度由调用方 modifier 决定，避免布局跳动
 */
@Composable
fun JmAsyncImage(
    url: String,
    scrambleId: String = "",
    aid: String = "",
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.FillWidth,
    contentDescription: String? = null,
    /**
     * 高度由位图比例自撑。
     *
     * 阅读器里调用方只给 fillMaxWidth()，高度约束是 0..Infinity，
     * Canvas 拿到的高度就是 0 —— 图片一行都画不出来。
     * 打开这个开关后按 width / (w/h) 算高度，长条漫才能正常撑开。
     * 封面/头像不要开：它们的外层已经用 aspectRatio 或固定 height 定好尺寸。
     */
    autoHeight: Boolean = false,
    /** autoHeight 时位图未就绪前的占位比例（宽/高），用来避免布局跳动 */
    placeholderAspect: Float = 0.55f,
    /** 解码最大宽度，对应设置页「图片清晰度」 */
    maxWidth: Int = 1080,
    /** 图片加载失败回调，供书架触发详情元数据补全 */
    onError: (() -> Unit)? = null,
) {
    var bitmap by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url, scrambleId, aid, maxWidth) {
        failed = false
        bitmap = null
        try {
            val bmp = JmImage.load(url, scrambleId, aid, maxWidth)
            if (bmp == null) failed = true else bitmap = bmp
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            android.util.Log.w("JmImage", "加载失败: ${e.message}")
            failed = true
        }
    }

    val bmp = bitmap
    when {
        bmp != null && !bmp.isRecycled -> {
            val ratio = if (bmp.height > 0) bmp.width.toFloat() / bmp.height.toFloat() else 1f
            val m = if (autoHeight) modifier.aspectRatio(ratio) else modifier
            BitmapCanvas(bmp, m, contentScale)
        }
        // 下面两个分支是「图还没到」的占位；占位高度用调用方给的比例。
        failed -> {
            if (onError != null) {
                androidx.compose.runtime.LaunchedEffect(url) { onError() }
            }
            val m = if (autoHeight) modifier.aspectRatio(placeholderAspect) else modifier
            androidx.compose.foundation.layout.Box(
                m.background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                androidx.compose.material3.Text(
                    "加载失败 · 点击重试",
                    style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
                )
            }
        }
        else -> {
            val m = if (autoHeight) modifier.aspectRatio(placeholderAspect) else modifier
            androidx.compose.foundation.layout.Box(
                m.background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHighest)
            )
        }
    }
}
