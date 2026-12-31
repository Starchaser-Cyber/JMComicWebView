package io.github.starchaser.jmclient.data.cache

import android.content.Context
import io.github.starchaser.jmclient.data.image.JmImage
import java.io.File
import java.security.MessageDigest

/**
 * 缓存档位。
 *
 * 1.2 起档位只管**磁盘占用预算**与手动清理（REQ-08），
 * 不再决定「运行期是否淘汰」——
 * 淘汰完全交给 session 生命周期（见 [PageCache]）。
 *
 * UNLIMITED = 不按预算裁剪；但下次启动照样清上一次的缓存。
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
 * 页面级磁盘缓存（REQ-08 session 化）。
 *
 * 需求：已加载过的页面滑走再滑回**不再重新加载**；
 * 缓存只在**下次打开 App 时**删掉**上一次运行**留下的，
 * 本次运行期间**永不删**。
 *
 * 1.1 的问题（四处都在删）：
 *  1. `TTL_LIST=10分钟` / `TTL_DETAIL=1小时` 过期判定 → 改：不再过期
 *  2. `sweepExpired()` 启动清理 → 改：只清非当前 session 的
 *  3. `trim()` LRU 预算裁剪 → 改：运行期不裁剪，只在超预算时保留但不删
 *  4. 内存封面 `CACHE_MAX_ENTRIES=8` → 改：不设条目上限（见 JmImage）
 *
 * 文件格式：第一行 `sessionId|写入时间`，第二行起是 HTML 正文。
 * 每个文件属于某个 session；启动时删掉 sessionId != 当前 的全部文件。
 */
class PageCache(context: Context) {

    private val dir = File(context.cacheDir, "jm-pages")
    private val lock = Any()

    /** 关掉后 get 永远返回 null，等于没有缓存 */
    @Volatile
    var enabled: Boolean = true

    /** 磁盘预算；负数表示不限制。只用于设置页显示与手动清理，不触发运行期裁剪。 */
    @Volatile
    var maxBytes: Long = CacheTier.M300.diskBytes

    /** 本次运行的 session 标识，由 [CacheManager.init] 写入 */
    @Volatile
    var sessionId: String = "unknown"

    init {
        runCatching { dir.mkdirs() }
    }

    private fun fileOf(path: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(path.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(dir, name)
    }

    /** 命中即返回正文（本次运行内永不失效） */
    fun get(path: String): String? {
        if (!enabled) return null
        val f = fileOf(path)
        if (!f.isFile) return null
        return runCatching {
            f.bufferedReader().use { br ->
                val head = br.readLine() ?: return null
                // 头部格式：sessionId|写入时间
                val owner = head.substringBefore('|')
                // 关键：只认本次 session 写的内容。
                // 上一次运行的残留即使还没被清理，也不该被读到（保证「下次启动删上一次」语义）。
                if (owner != sessionId) return null
                br.readText()
            }
        }.getOrNull()
    }

    fun put(path: String, html: String) {
        if (!enabled || html.isBlank()) return
        val f = fileOf(path)
        runCatching {
            f.writeText("$sessionId|${System.currentTimeMillis()}\n$html")
        }
    }

    /**
     * 启动时清理：删掉**上一次运行**留下的全部条目。
     *
     * 本次 session 的文件一个都不动。
     * 这是唯一会自动删缓存的地方。
     */
    fun sweepOtherSessions() = synchronized(lock) {
        var removed = 0
        dir.listFiles()?.forEach { f ->
            if (!f.isFile) return@forEach
            val owner = runCatching {
                f.bufferedReader().use { it.readLine()?.substringBefore('|') }
            }.getOrNull()
            if (owner != sessionId) {
                if (f.delete()) removed++
            }
        }
        android.util.Log.d("PageCache", "sweepOtherSessions: 删除 $removed 个上次运行的文件")
    }

    fun usedBytes(): Long =
        dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    /** 用户显式清空（设置页「清除缓存」）：立即删全部，含当前 session */
    fun clear() = synchronized(lock) {
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }
}

/**
 * 缓存门面：设置页和 Application 都只跟它打交道。
 */
object CacheManager {

    /**
     * 「启用缓存」的哨兵值，替代 1.1 的 TTL_* 常量。
     *
     * REQ-08 后缓存不再有过期时间，ttlMs 参数只用来区分
     * 「这个请求要不要走缓存」（登录、签到等有副作用的请求传 0）。
     * 保留参数是为了不改 12 处调用点。
     */
    const val CACHE_ON = 1L

    private const val PREF = "jm_cache"
    private const val KEY_SESSION = "session_id"

    @Volatile
    private var page: PageCache? = null

    @Volatile
    private var appContext: Context? = null

    /**
     * 初始化：生成新的 sessionId，然后清掉上一次运行的缓存。
     *
     * 每次进程启动都会走到这里，所以「下次打开删上一次」自动成立。
     */
    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (page == null) {
            synchronized(this) {
                if (page == null) {
                    page = PageCache(ctx)
                }
            }
        }
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val newSession = java.util.UUID.randomUUID().toString()
        sp.edit().putString(KEY_SESSION, newSession).apply()
        page!!.sessionId = newSession
        // 清掉上一次运行留下的；本次 session 刚开始，所以是清全部
        page!!.sweepOtherSessions()
    }

    fun currentSessionId(): String = page?.sessionId ?: "unknown"

    fun pageCache(): PageCache? = page

    /**
     * 切换档位。
     *
     * 只改磁盘预算（设置页显示用）和图片内存预算，
     * **不触发运行期裁剪**（需求：本次运行永不删）。
     */
    fun applyTier(tier: CacheTier) {
        val heap = Runtime.getRuntime().maxMemory()
        page?.maxBytes = tier.diskBytes

        // 图片内存预算：折算到 1/8，硬顶在堆的一半
        val want = if (tier.diskBytes < 0) heap / 2 else (tier.diskBytes / 8).coerceAtMost(heap / 2)
        // 条目数不设上限（需求：滑走滑回不重载），只用字节兜底防 OOM
        JmImage.configure(maxEntries = Int.MAX_VALUE / 2, maxBytes = want)
        // 同步调整图片磁盘缓存预算
        val ctx = appContext
        if (ctx != null) JmImage.configureDiskCache(ctx, tier.diskBytes)
    }

    fun setEnabled(on: Boolean) {
        page?.enabled = on
    }

    /** 磁盘 + 内存占用合计，给设置页显示 */
    fun usedBytes(): Long = (page?.usedBytes() ?: 0L) + JmImage.cacheBytes()

    /** 用户显式清空：磁盘 + 内存全清（设置页「清除缓存」） */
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
}
