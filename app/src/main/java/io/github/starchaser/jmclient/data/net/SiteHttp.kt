package io.github.starchaser.jmclient.data.net

import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.parser.JmParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException

/**
 * 站点 HTTP 客户端：镜像轮换、请求构造、响应校验。
 *
 * 从原 JmRepository 拆出。这里只管「怎么拿到响应」，
 * 不管「响应是什么内容」——业务解析在 CatalogRepo / AccountRepo。
 */
class SiteHttp {

    var mirrors: List<String> = DEFAULT_MIRRORS.toList()
        private set

    /** 当前可用镜像。切换后 JmHttp.activeMirror 同步更新，图片 Referer 跟着走。 */
    var activeMirror: String = DEFAULT_MIRRORS.first()
        private set

    fun setMirrors(list: List<String>) {
        mirrors = list
    }

    /** 手动切换活跃镜像（同步更新图片防盗链 Referer） */
    fun switchMirrorTo(target: String) {
        if (target.isNotBlank()) switchMirror(target)
    }

    // ---------- 信号异常 ----------

    class CloudflareSignal : IOException("cloudflare")
    class HttpSignal(val code: Int) : IOException("http $code")

    // ---------- 请求构造 ----------

    private fun buildGet(url: String, base: String): Request =
        Request.Builder()
            .url(url)
            .header("User-Agent", JmHttp.UA)
            .header("Referer", base)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .build()

    // ---------- HTML ----------

    /**
     * 拉取 HTML 页面，失败时自动换镜像。
     *
     * 站点对普通 UA 直连返回 403（Cloudflare），所以 403 一律当作
     * 「需要人机验证」而不是普通 HTTP 错误。
     *
     * @param ttlMs 大于 0 时先查磁盘缓存，命中就不发请求。
     *              传 0 表示不要缓存（登录、签到这类有副作用的路径）。
     */
    suspend fun fetchDoc(
        path: String,
        onlyHost: String? = null,
        ttlMs: Long = 0L,
    ): Document = withContext(Dispatchers.IO) {
        // REQ-08：缓存不再有过期时间，本次运行内命中即用。
        // ttlMs 保留在签名里是为了不改动 12 处调用点，实际已不参与判定。
        @Suppress("UNUSED_VARIABLE")
        val unusedTtl = ttlMs
        val pageCache = if (ttlMs > 0) io.github.starchaser.jmclient.data.cache.CacheManager.pageCache() else null
        if (pageCache != null) {
            pageCache.get(path)?.let { cached ->
                return@withContext Jsoup.parse(cached, activeMirror.trimEnd('/') + path)
            }
        }

        var lastError: Throwable? = null
        val candidates = if (onlyHost != null) listOf(onlyHost)
                         else listOf(activeMirror) + mirrors.filter { it != activeMirror }

        // path 允许是相对路径或完整 https URL；完整 URL 不拼接，只对非 onlyHost 走镜像候选
        val isAbsolute = path.startsWith("http://") || path.startsWith("https://")
        val effectiveCandidates = if (isAbsolute && onlyHost == null) listOf(activeMirror) else candidates
        for (base in effectiveCandidates) {
            val url = if (isAbsolute) path else base.trimEnd('/') + path
            try {
                var resp: okhttp3.Response? = null
                var attemptErr: Throwable? = null
                for (attempt in 1..3) {
                    try {
                        resp = JmHttp.client().newCall(buildGet(url, base)).execute()
                        break
                    } catch (io: IOException) {
                        attemptErr = io
                        if (attempt < 3) kotlinx.coroutines.delay(600L * attempt)
                    }
                }
                if (resp == null) throw (attemptErr ?: IOException("no response"))
                resp.use { resp ->
                    if (resp.code == 403) throw CloudflareSignal()
                    if (!resp.isSuccessful) throw HttpSignal(resp.code)
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) throw HttpSignal(resp.code)
                    val doc = Jsoup.parse(body, url)
                    if (JmParser.isCloudflareChallenge(doc)) throw CloudflareSignal()
                    switchMirror(base)
                    if (DEBUG_DUMP) dumpHtml(url, body, "dump")
                    if (pageCache != null) pageCache.put(path, body)
                    return@withContext doc
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
                if (e is CloudflareSignal && (isAbsolute || base == effectiveCandidates.last())) throw e
                continue
            }
        }
        throw lastError ?: IOException("no mirror available")
    }

    /** POST 表单，返回 HTML（站点部分接口返回 HTML 片段） */
    suspend fun postDoc(path: String, form: Map<String, String>): Document =
        withContext(Dispatchers.IO) {
            val base = activeMirror
            val url = base.trimEnd('/') + path
            val builder = FormBody.Builder()
            form.forEach { (k, v) -> builder.add(k, v) }
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", JmHttp.UA)
                .header("Referer", base)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .post(builder.build())
                .build()
            JmHttp.client().newCall(req).execute().use { resp ->
                if (resp.code == 403) throw CloudflareSignal()
                if (!resp.isSuccessful) throw HttpSignal(resp.code)
                val body = resp.body?.string().orEmpty()
                if (DEBUG_DUMP) dumpHtml(url, body, "post")
                Jsoup.parse(body, url)
            }
        }

    // ---------- JSON ----------

    suspend fun getJson(path: String): String = withContext(Dispatchers.IO) {
        val base = activeMirror
        val req = Request.Builder()
            .url(base.trimEnd('/') + path)
            .header("User-Agent", JmHttp.UA)
            .header("Referer", base)
            .header("X-Requested-With", "XMLHttpRequest")
            .build()
        JmHttp.client().newCall(req).execute().use { resp ->
            if (resp.code == 403) throw CloudflareSignal()
            if (!resp.isSuccessful) throw HttpSignal(resp.code)
            resp.body?.string().orEmpty()
        }
    }

    suspend fun postJson(path: String, form: Map<String, String>): String =
        withContext(Dispatchers.IO) {
            val base = activeMirror
            val builder = FormBody.Builder()
            form.forEach { (k, v) -> builder.add(k, v) }
            val req = Request.Builder()
                .url(base.trimEnd('/') + path)
                .header("User-Agent", JmHttp.UA)
                .header("Referer", base)
                .header("X-Requested-With", "XMLHttpRequest")
                .post(builder.build())
                .build()
            JmHttp.client().newCall(req).execute().use { resp ->
                if (resp.code == 403) throw CloudflareSignal()
                if (!resp.isSuccessful) throw HttpSignal(resp.code)
                resp.body?.string().orEmpty()
            }
        }

    // ---------- 内部 ----------

    private fun switchMirror(base: String) {
        activeMirror = base
        // 图片请求的 Referer 要跟着走，否则换镜像后封面会 403
        JmHttp.activeMirror = base
    }

    /** 调试用：把响应落到 app 外部目录。发布前 DEBUG_DUMP 必须为 false。 */
    private fun dumpHtml(url: String, body: String, tag: String) {
        runCatching {
            val ctx = JmHttp.appContext ?: return
            val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
            java.io.File(dir, "jm-$tag.html").writeText(body)
        }
    }

    companion object {
        /** 调试开关：开启后每次请求都写文件。发布前必须置 false。 */
        const val DEBUG_DUMP = false

        /**
         * 镜像表。2026-12-09 实测：
         *   18comic.vip        OK
         *   jmcomic1.me        OK
         *   jmcomic-zzz.one    OK
         *   18comic.org        证书链不合规，已移除
         *   18comic.art        Cloudflare 拦截，已移除
         *   jm-uu.cc           404，已移除
         *   18comic-god.club   明文 HTTP 被系统拦，已移除
         */
        val DEFAULT_MIRRORS = listOf(
            "https://18comic.vip",
            "https://jmcomic-zzz.one",
            "https://jmcomic1.me",
        )
    }
}
