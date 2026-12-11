package io.github.starchaser.jmclient.ui.webview

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 内置浏览器：过 Cloudflare 人机验证、登录。
 *
 * 登录成功后站点会重定向回首页，页面里出现用户名链接。
 * 这里在每次页面加载完成时检测登录态，一旦成功就回调 [onLoginSuccess]，
 * 上层据此刷新账号数据；用户也可以手动点「完成」返回。
 */
/** 允许在 App 内 WebView 打开的域名白名单 */
private val ALLOWED_HOSTS = listOf(
    "18comic.vip", "18comic.org", "18comic.art", "18comic-god.club",
    "jmcomic1.me", "jmcomic.me", "jmcomic-zzz.one",
    "hanime1.me", "18comic.net",
    "cdn-msp.18comic.org", "cdn-msp3.18comic.vip",
)

private fun isAllowedHost(url: String): Boolean {
    val host = runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull()
        ?: return false
    if (host.isBlank()) return false
    return ALLOWED_HOSTS.any { host == it || host.endsWith(".$it") }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewScreen(
    url: String,
    title: String,
    onBack: () -> Unit,
    onLoginSuccess: (() -> Unit)? = null,
) {
    var progress by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loggedIn by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current

    // 检测是否已登录。
    //
    // 判定必须同时满足：
    //  1. 页面不是 Cloudflare 挑战页（否则会把「Just a moment...」当登录成功）
    //  2. 页面没有「會員登錄/註冊」入口（站点未登录时的导航文案）
    //  3. Cookie 里有会话标识 AVS 或 ipb_member_id
    //
    // Cookie 必须按「实际登录的那个域」取：登录页 URL 用的是 repo.activeMirror，
    // 可能是 jmcomic-zzz.one 而不是 18comic.vip。原来写死查 18comic.vip，
    // 用户在别的镜像登录成功后这里查不到 Cookie，永远判未登录（实测）。
    fun checkLogin(view: WebView?, onDone: ((loggedIn: Boolean) -> Unit)? = null) {
        val v = view ?: run { onDone?.invoke(false); return }
        val hosts = buildList {
            runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull()
                ?.takeIf { it.isNotBlank() }?.let { add(it) }
            addAll(ALLOWED_HOSTS)
        }.distinct()
        val cookie = hosts
            .mapNotNull { CookieManager.getInstance().getCookie("https://$it") }
            .joinToString(";")
        val hasSession = cookie.contains("AVS=") || cookie.contains("ipb_member_id")

        v.evaluateJavascript(
            """
            (function(){
              var html = document.documentElement.outerHTML;
              var title = document.title || '';
              // Cloudflare 挑战页特征
              if (title.indexOf('Just a moment') >= 0) return 'CF';
              if (html.indexOf('cf-challenge') >= 0) return 'CF';
              if (html.indexOf('Performing security verification') >= 0) return 'CF';
              if (html.indexOf('challenge-platform') >= 0) return 'CF';
              // 站点登录页特征
              if (html.indexOf('會員登錄/註冊') >= 0) return 'NO';
              if (html.indexOf('login_password') >= 0) return 'NO';
              return 'MAYBE';
            })()
            """.trimIndent(),
        ) { result ->
            val state = result?.trim('"') ?: ""
            // 只有「页面没挑战、没登录入口」且「有会话 Cookie」才认定已登录
            if (state == "MAYBE" && hasSession && !loggedIn) {
                CookieManager.getInstance().flush()
                loggedIn = true
                v.evaluateJavascript(
                    """
                    (function(){
                      // 站点登录后的用户名节点，按实测优先级依次尝试
                      var a = document.querySelector('.user-name')
                           || document.querySelector('.user-text')
                           || document.querySelector('a[href*="/user/"]:not([href*="/favorite/"])')
                           || document.querySelector('#user-menu a')
                           || document.querySelector('.navbar a[href*="/user/"]');
                      if (!a) return '';
                      var t = (a.textContent || '').trim().replace(/^@/, '');
                      return (t && t.length < 30) ? t : '';
                    })()
                    """.trimIndent(),
                ) { name ->
                    val n = name?.trim('"')?.takeIf { it.isNotBlank() && it != "null" }
                        ?: "已登录用户"
                    io.github.starchaser.jmclient.data.net.JmSession.saveProfile(ctx, n, null)
                    onLoginSuccess?.invoke()
                    onDone?.invoke(true)
                }
            } else {
                onDone?.invoke(state == "MAYBE" && hasSession)
            }
        }
    }

    // 定时轮询登录态：站点可能是 AJAX 提交登录（页面不跳转），
    // 这时 onPageFinished 不会触发，必须靠轮询 Cookie 才能发现登录成功。
    // 只在未完成登录时轮询，成功后自动停止，不浪费资源。
    LaunchedEffect(url) {
        while (!loggedIn) {
            delay(1500L)
            checkLogin(webView) { ok ->
                if (ok) {
                    CookieManager.getInstance().flush()
                    onLoginSuccess?.invoke()
                }
            }
        }
    }

    // WebView 版本过低提示：真机 WebView 114 过不了 Cloudflare，
    // 需要 120+。检测到这里给用户明确提示，别让验证无限转圈。
    val webViewVersion = remember {
        try {
            @Suppress("DEPRECATION")
            android.webkit.WebView.getCurrentWebViewPackage()?.versionName ?: ""
        } catch (_: Throwable) { "" }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(title, maxLines = 1)
                        if (loggedIn) {
                            Text(
                                "已登录",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else if (webViewVersion.isNotBlank()) {
                            val major = webViewVersion.substringBefore('.').toIntOrNull() ?: 0
                            if (major in 1..119) {
                                Text(
                                    "WebView $webViewVersion 版本偏低，验证可能失败",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { webView?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                    TextButton(onClick = {
                        // 原来这里 checkLogin 后立刻 onBack()，但 checkLogin 是异步的
                        // （evaluateJavascript 回调），页面 pop 后 WebView 已 destroy，
                        // onLoginSuccess 不会触发，用户回到登录页看不到登录态。
                        // 改成先等检测结果，再决定退一层还是两层。
                        CookieManager.getInstance().flush()
                        if (loggedIn) {
                            onBack()
                        } else {
                            checkLogin(webView) { ok ->
                                if (ok) onLoginSuccess?.invoke()
                                onBack()
                            }
                        }
                    }) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Text("完成")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            loadsImagesAutomatically = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            // Cloudflare 会把带 "; wv" 的 WebView UA 判成自动化，
                            // 换成正常 Chrome UA 才能通过人机验证
                            userAgentString = io.github.starchaser.jmclient.data.net.JmHttp.UA

                            // ---- 安全加固 ----
                            // minSdk 29 上 allowFileAccess 默认是 true，
                            // 不关掉的话站点页面能读 file:// 资源
                            allowFileAccess = false
                            allowContentAccess = false
                            allowFileAccessFromFileURLs = false
                            allowUniversalAccessFromFileURLs = false
                            // 禁止 https 页面加载 http 资源
                            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            // 安全浏览（targetSdk 37 下系统默认可能关闭）
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                safeBrowsingEnabled = true
                            }
                            // 不保存表单密码
                            saveFormData = false
                        }
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                loading = true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                loading = false
                                CookieManager.getInstance().flush()
                                checkLogin(view)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val target = request?.url?.toString() ?: return false
                                // 白名单：只允许站点自身域名。
                                // 论坛帖链接来自站点 HTML，可能是任意外域，
                                // 在无地址栏的 WebView 里用户无法识别钓鱼页，
                                // 所以非白名单一律交给系统浏览器处理。
                                if (isAllowedHost(target)) return false
                                runCatching {
                                    ctx.startActivity(
                                        android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(target),
                                        )
                                    )
                                }
                                return true
                            }
                        }

                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                                if (newProgress >= 100) loading = false
                            }
                        }

                        loadUrl(url)
                        webView = this
                    }
                },
                // WebView 持有 Activity Context，退出页面必须 destroy，否则泄漏
                onRelease = { view ->
                    view.stopLoading()
                    view.destroy()
                    webView = null
                },
            )

            if (loading) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
