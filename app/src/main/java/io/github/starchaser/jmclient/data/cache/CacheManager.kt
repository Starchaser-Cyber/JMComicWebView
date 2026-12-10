package io.github.starchaser.jmclient.data.cache

import android.content.Context
import io.github.starchaser.jmclient.data.image.JmImage
import java.io.File
import java.security.MessageDigest

/**
 * 缓存档位。
 *
 * diskBytes 是**磁盘页面缓存**的预算；图片内存缓存按 1/8 折算，
 * 并且永远不超过 JVM 堆上限的一半（安卓 16 容器里堆很紧）。
 * UNLIMITED 不限条目数，字节仍然压在堆的一半。
 */
enum class CacheTier(val label: String, val diskBytes: Long) {
    M300("300 MB", 300L shl 20),
    M500("500 MB", 500L shl 20),
    G1("1 GB", 1L shl 30),
    G2("2 GB", 2L shl 30),
    UNLIMITED("不限制", -1L);

    companion object {
        fun of(ordinal: Int): CacheTier = entries.getOrElse(ordinal) { M300 }
    }
}

/**
 * 页面级磁盘缓存：把抓回来的 HTML 原样落盘，带过期时间。
 *
 * 为什么需要：分类页/首页切走再切回来会重新发整页请求（500-700 KB），
 * 站点还会限流，表现为「返回上一页要转圈」。命中缓存后直接 Jsoup.parse，
 * 列表瞬间出，用户看不出重新加载。
 *
 * 文件格式：第一行是过期时间戳（毫秒），第二行起是 HTML 正文。
 * LRU 用 lastModified 近似，读取时 touch 一次。
 */
class PageCache(context: Context) {

    private val dir = File(context.cacheDir, "jm-pages")
    private val lock = Any()

    /** 关掉后 get 永远返回 null，等于没有缓存 */
    @Volatile
    var enabled: Boolean = true

    /** 磁盘预算；负数表示不限制 */
    @Volatile
    var maxBytes: Long = CacheTier.M300.diskBytes

    init {
        runCatching { dir.mkdirs() }
    }

    private fun fileOf(path: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(path.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(dir, name)
    }

    /** 命中且未过期才返回正文 */
    fun get(path: String): String? {
        if (!enabled) return null
        val f = fileOf(path)
        if (!f.isFile) {
            android.util.Log.d("PageCache", "MISS(no file) $path")
            return null
        }
        return runCatching {
            f.bufferedReader().use { br ->
                val head = br.readLine() ?: return null
                val expireAt = head.toLongOrNull() ?: return null
                if (System.currentTimeMillis() > expireAt) {
                    android.util.Log.d("PageCache", "MISS(expired) $path")
                    f.delete()
                    return null
                }
                val body = br.readText()
                // touch：让 LRU 排序把它挪到最新
                f.setLastModified(System.currentTimeMillis())
                android.util.Log.d("PageCache", "HIT ${body.length}B $path")
                body
            }
        }.getOrNull()
    }

    fun put(path: String, html: String, ttlMs: Long) {
        if (!enabled || html.isBlank()) return
        val f = fileOf(path)
        runCatching {
            f.writeText("${System.currentTimeMillis() + ttlMs}\n$html")
            android.util.Log.d("PageCache", "PUT ${html.length}B ttl=$ttlMs $path")
        }
        trim()
    }

    /** 超预算时按最久未访问删到预算以内 */
    fun trim() = synchronized(lock) {
        if (maxBytes < 0) return@synchronized
        val files = dir.listFiles()?.filter { it.isFile } ?: return@synchronized
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return@synchronized
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total <= maxBytes) return@forEach
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    /** 删掉已经过期的条目。启动时跑一次，避免陈旧文件白占空间。 */
    fun sweepExpired() = synchronized(lock) {
        val now = System.currentTimeMillis()
        dir.listFiles()?.forEach { f ->
            if (!f.isFile) return@forEach
            val expireAt = runCatching {
                f.bufferedReader().use { it.readLine()?.toLongOrNull() }
            }.getOrNull()
            if (expireAt == null || now > expireAt) f.delete()
        }
    }

    fun usedBytes(): Long =
        dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    fun clear() = synchronized(lock) {
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }
}

/**
 * 缓存门面：设置页和 Application 都只跟它打交道。
 *
 * 负责把一个档位翻译成「磁盘预算 + 图片内存预算」，
 * 以及汇总占用、一键清空。
 */
object CacheManager {

    @Volatile
    private var page: PageCache? = null

    fun init(context: Context) {
        if (page != null) return
        synchronized(this) {
            if (page == null) {
                page = PageCache(context.applicationContext).also { it.sweepExpired() }
            }
        }
    }

    fun pageCache(): PageCache? = page

    /** 切换档位：同时改磁盘预算和图片内存预算，并立刻裁剪 */
    fun applyTier(tier: CacheTier) {
        val heap = Runtime.getRuntime().maxMemory()
        page?.maxBytes = tier.diskBytes

        // 图片走内存，不能按磁盘预算给。
        // 折算到 1/8，并且硬顶在堆的一半。
        val want = if (tier.diskBytes < 0) heap / 2 else (tier.diskBytes / 8).coerceAtMost(heap / 2)
        // 单张缩略图按 2 MB 估，条目数跟着字节预算走
        val entries = if (tier == CacheTier.UNLIMITED) {
            Int.MAX_VALUE / 2
        } else {
            (want / (2L shl 20)).toInt().coerceAtLeast(8)
        }
        JmImage.configure(maxEntries = entries, maxBytes = want)
        page?.trim()
    }

    fun setEnabled(on: Boolean) {
        page?.enabled = on
    }

    /** 磁盘 + 内存占用合计，给设置页显示 */
    fun usedBytes(): Long = (page?.usedBytes() ?: 0L) + JmImage.cacheBytes()

    fun clearAll() {
        page?.clear()
        JmImage.clearCache()
    }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0L -> "0 MB"
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024 -> "${bytes / 1024} KB"
        bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
        else -> "%.2f GB".format(bytes / 1024.0 / 1024.0 / 1024.0)
    }

    /** 列表页缓存 10 分钟：够挡住来回切页，不至于展示过期榜单 */
    const val TTL_LIST = 10L * 60 * 1000

    /** 详情页 1 小时：封面/章节表很少变 */
    const val TTL_DETAIL = 60L * 60 * 1000

    /** 章节图片 24 小时：图片地址带签名，本来就会过期，缓存只为了断网回看 */
    const val TTL_CHAPTER = 24L * 60 * 60 * 1000
}
