package io.github.starchaser.jmclient.data.remote

import io.github.starchaser.jmclient.data.net.JmHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Request

/**
 * 拉远端 release-meta.json。
 *
 * 用独立的 OkHttp client（不复用站点 client）：
 * 站点 client 带 CookieJar 和镜像 Referer，拉 GitHub raw 时会把站点 Cookie
 * 发到第三方域，既无意义又会泄露会话。
 */
object RemoteMetaRepo {

    const val META_URL =
        "https://raw.githubusercontent.com/Starchaser-Cyber/JMComicWebView/main/release-meta.json"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // 独立 client：不带 Cookie，短超时，只拉配置和小文件
    private val client by lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun fetch(): RemoteMeta? = withContext(Dispatchers.IO) {
        val metaUrl = if (io.github.starchaser.jmclient.BuildConfig.DEBUG) {
            runCatching {
                Class.forName("android.os.SystemProperties")
                    .getMethod("get", String::class.java)
                    .invoke(null, "debug.jm.meta.url") as? String
            }.getOrNull().orEmpty().ifBlank { META_URL }
        } else META_URL
        val req = Request.Builder()
            .url(metaUrl)
            .header("User-Agent", JmHttp.UA)
            .header("Accept", "application/json")
            // 绕开 CDN 缓存，保证改了 release-meta.json 后立刻生效
            .header("Cache-Control", "no-cache")
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching null
                json.decodeFromString<RemoteMeta>(body)
            }
        }.getOrNull()
    }
}
