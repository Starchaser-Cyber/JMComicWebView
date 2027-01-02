package io.github.starchaser.jmclient.data.net

import android.content.Context
import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Cookie 来源：优先用 WebView 里的 CookieManager。
 * 用户在 App 内置 WebView 完成 Cloudflare 验证或登录后，cf_clearance / 会话 Cookie
 * 会落在这里，之后 OkHttp 的请求直接复用。
 */
class WebViewCookieJar(private val context: Context) : CookieJar {

    private val cm get() = CookieManager.getInstance()

    /**
     * 保存时必须保留 Secure / HttpOnly / Domain / Path / Expires。
     * 只写 name=value;path= 会让会话 Cookie 的保护属性全部失效，
     * 叠加明文流量时可直接被劫持。
     */
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val fmt = java.text.SimpleDateFormat(
            "EEE, dd-MMM-yyyy HH:mm:ss zzz", java.util.Locale.US
        )
        cookies.forEach { c ->
            val sb = StringBuilder("${c.name}=${c.value}")
            sb.append("; Domain=${c.domain}")
            sb.append("; Path=${c.path.ifBlank { "/" }}")
            if (c.secure) sb.append("; Secure")
            if (c.httpOnly) sb.append("; HttpOnly")
            if (c.expiresAt != Long.MAX_VALUE && c.expiresAt > 0) {
                sb.append("; Expires=${fmt.format(java.util.Date(c.expiresAt))}")
            }
            c.sameSite?.let { sb.append("; SameSite=$it") }
            cm.setCookie(url.toString(), sb.toString())
        }
        cm.flush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val raw = cm.getCookie(url.toString()) ?: return emptyList()
        val out = mutableListOf<Cookie>()
        // 同名 Cookie 只保留一份（后出现的 host-only 值优先于旧的 .domain 值），
        // 否则请求同时带匿名 AVS 和登录 AVS，服务端永远读到前面的匿名值。
        val unique = JmSession.parseUniqueCookieString(raw)
        for ((name, value) in unique) {
            val idx = 0
            val b = Cookie.Builder()
                .name(name)
                .value(value)
                .domain(url.host)
                .path("/")
            // https 请求时打 Secure，避免 Cookie 明文外发
            if (url.isHttps) b.secure()
            runCatching { out.add(b.build()) }
        }
        return out
    }

    fun clear() {
        cm.removeAllCookies(null)
        cm.flush()
    }
}

object JmHttp {

    /**
     * 带防盗链 header 的 OkHttpClient，供 Coil 加载封面/头像用。
     * 每次请求前动态读取 imageHeaders，镜像切换后自动跟随。
     */
    fun clientWithHeaders(): okhttp3.OkHttpClient =
        client().newBuilder()
            .addInterceptor { chain ->
                val b = chain.request().newBuilder()
                imageHeaders.forEach { (k, v) ->
                    if (chain.request().header(k) == null) b.header(k, v)
                }
                chain.proceed(b.build())
            }
            .build()

    /** 给 Coil 的图片请求注入 Referer（防盗链） */
    val imageHeaders: Map<String, String> get() = mapOf(
        "Referer" to activeMirror.trimEnd('/') + "/",
        "User-Agent" to UA,
    )

    /** 当前活跃镜像，供图片请求拼 Referer */
    @Volatile
    var activeMirror: String = "https://18comic.vip"

    const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    @Volatile
    var appContext: Context? = null
        private set

    @Volatile
    private var cookieJar: WebViewCookieJar? = null

    @Volatile
    private var client: OkHttpClient? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        if (client == null) {
            synchronized(this) {
                if (client == null) {
                    val jar = WebViewCookieJar(context.applicationContext)
                    cookieJar = jar
                    client = OkHttpClient.Builder()
                        .cookieJar(jar)
                        .connectTimeout(20, TimeUnit.SECONDS)
                        .readTimeout(30, TimeUnit.SECONDS)
                        .writeTimeout(30, TimeUnit.SECONDS)
                        .followRedirects(true)
                        .followSslRedirects(true)
                        .build()
                }
            }
        }
        savedMirror()?.let { saved -> activeMirror = saved }
    }

    fun client(): OkHttpClient = client ?: error("JmHttp 未初始化")

    @Volatile private var htmlClientRef: OkHttpClient? = null

    /** HTML 页面专用客户端：7 秒连接、10 秒读取、14 秒整请求上限，快速失败切镜像，不拖累首屏 */
    fun htmlClient(): OkHttpClient {
        htmlClientRef?.let { return it }
        val c = client().newBuilder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(14, TimeUnit.SECONDS)
            .build()
        htmlClientRef = c
        return c
    }

    fun savedMirror(): String? {
        val ctx = appContext ?: return null
        return runCatching { ctx.getSharedPreferences("jm_net", Context.MODE_PRIVATE).getString("active_mirror", null) }.getOrNull()
            ?.takeIf { it.startsWith("https://") }
    }

    fun persistMirror(base: String) {
        val ctx = appContext ?: return
        activeMirror = base
        runCatching { ctx.getSharedPreferences("jm_net", Context.MODE_PRIVATE).edit().putString("active_mirror", base).apply() }
    }

    fun clearCookies() = cookieJar?.clear()

    fun hasCookie(host: String, key: String): Boolean {
        val raw = CookieManager.getInstance().getCookie("https://$host") ?: return false
        return raw.split(";").any { it.trim().startsWith("$key=") }
    }
}
