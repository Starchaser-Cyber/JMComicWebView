package io.github.starchaser.jmclient.ui.webview

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/**
 * 内置浏览器：过 Cloudflare 人机验证、登录（REQ-06 全屏沉浸版）。
 *
 * 1.1 的问题：外层套了 `Scaffold` + `TopAppBar`，多一层琥珀色顶栏和「完成/刷新」按钮，
 * 与参考图（站点页面自带返回箭头 + 标题直接顶到状态栏下）不一致。
 *
 * 现在的形态：
 *  - WebView 铺满全屏，状态栏透明，无 App 标题栏；
 *  - 左上角一个半透明悬浮圆形返回键（防止站点页没有返回入口时困住用户）；
 *  - 顶部 2dp 细进度条，加载完自动消失；
 *  - 验证卡住 15 秒后才浮出提示条（WebView 版本过低 / 可换域名），不常驻。
 *
 * 登录态检测逻辑（Cookie 轮询 + checkLogin）与 1.1 保持一致，只改外层容器。
 */
private val ALLOWED_HOSTS = listOf(
    "18comic.vip", "18comic.org", "18comic.art", "18comic-god.club",
    "jmcomic1.me", "jmcomic.me", "jmcomic-zzz.one",
    "hanime1.me", "18comic.net", "comic18j-fufi.com",
    "cdn-msp.18comic.org", "cdn-msp3.18comic.vip", "cdn-msp2.comic18j-fufi.com",
)

private fun isAllowedHost(url: String): Boolean {
    val host = runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull()
        ?: return false
    if (host.isBlank()) return false
    return ALLOWED_HOSTS.any { host == it || host.endsWith(".$it") }
}

/** 验证卡住多久后浮出提示（毫秒） */
private const val STUCK_HINT_MS = 15_000L

@SuppressLint("SetJavaScriptEnabled")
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
    val loginTriggered = remember { java.util.concurrent.atomic.AtomicBoolean(false) }

    fun fireLoginSuccessOnce(pageUrl: String?) {
        if (loginTriggered.compareAndSet(false, true)) {
            loggedIn = true
            CookieManager.getInstance().flush()
            io.github.starchaser.jmclient.data.net.JmSession.consolidateSessionCookies(
                pageUrl ?: webView?.url ?: url,
                io.github.starchaser.jmclient.data.net.JmHttp.activeMirror,
            )
            onLoginSuccess?.invoke()
        }
    }
    var stuck by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current

    // 状态栏透明 + 图标跟随页面（参考图是浅底深色图标）
    val activity = ctx as? android.app.Activity
    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let {
            androidx.core.view.WindowCompat.getInsetsController(it, it.decorView)
        }
        val oldStatusBarColor = window?.statusBarColor
        window?.statusBarColor = android.graphics.Color.TRANSPARENT
        window?.let {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(it, false)
        }
        controller?.isAppearanceLightStatusBars = true
        onDispose {
            if (oldStatusBarColor != null) window.statusBarColor = oldStatusBarColor
        }
    }

    fun checkLogin(view: WebView?, onDone: ((loggedIn: Boolean) -> Unit)? = null) {
        val v = view ?: run { onDone?.invoke(false); return }
        if (loginTriggered.get()) { onDone?.invoke(true); return }
        val hosts = buildList {
            runCatching { android.net.Uri.parse(v.url ?: url).host?.lowercase() }.getOrNull()
                ?.takeIf { it.isNotBlank() }?.let { add(it) }
            runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull()
                ?.takeIf { it.isNotBlank() }?.let { add(it) }
            addAll(ALLOWED_HOSTS)
        }.distinct()
        val cookie = hosts
            .mapNotNull { CookieManager.getInstance().getCookie("https://$it") }
            .joinToString(";")
        val hasSession = io.github.starchaser.jmclient.data.net.JmSession.hasSessionCookieString(cookie)

        v.evaluateJavascript(
            """
            (function(){
              var html = document.documentElement.outerHTML;
              var title = document.title || '';
              if (title.indexOf('Just a moment') >= 0 || html.indexOf('cf-challenge') >= 0 ||
                  html.indexOf('challenge-platform') >= 0 || html.indexOf('Sorry, you have been blocked') >= 0) return 'CF';
              // 只看「可见」的密码输入框；隐藏弹窗或登录成功但留在 /login 页面时不误判
              var visPwd = Array.prototype.filter.call(
                  document.querySelectorAll('input[type="password"]'),
                  function(el){ return el.offsetParent !== null; }
              ).length;
              // 登录表单页未登录时导航栏有「會員登錄/註冊」；登录成功后会出现「退出」链接
              var hasLogout = document.querySelectorAll('a[href*="logout"], a[href*="signout"]').length > 0 ||
                              html.indexOf('>退出<') >= 0 || html.indexOf('>退出登录<') >= 0 || html.indexOf('>登出<') >= 0;
              if (visPwd > 0 || (!hasLogout && html.indexOf('會員登錄/註冊') >= 0)) return 'NO';
              return 'MAYBE';
            })()
            """.trimIndent(),
        ) { result ->
            val state = result?.trim('"') ?: ""
            val isLoggedIn = state == "MAYBE" && hasSession
            onDone?.invoke(isLoggedIn)
            if (!isLoggedIn || loginTriggered.get()) return@evaluateJavascript

            CookieManager.getInstance().flush()
            v.evaluateJavascript(
                """
                (function(){
                  var userLink = Array.from(document.querySelectorAll('a[href*="/user/"]')).find(function(x){
                      var h = x.getAttribute('href') || '';
                      return /^\/user\/[^/?#]+\/(notice|info|profile)$/.test(h) || /^\/user\/[^/?#]+$/.test(h);
                  });
                  var a = document.querySelector('.user-name');
                  var t = '';
                  var pageUrl = '';
                  if (a) {
                      t = (a.textContent || '').trim().replace(/^@/, '');
                      pageUrl = a.href || '';
                  } else if (userLink) {
                      var h = (userLink.getAttribute('href') || '').replace(/\/$/, '');
                      var seg = h.split('/').pop() || '';
                      var txt = (userLink.textContent || '').trim();
                      var bad = ['我的','個人資料','个人资料','通知','登錄','登出'];
                      t = (txt && bad.indexOf(txt) < 0) ? txt : seg;
                      pageUrl = userLink.href || '';
                  }
                  var img = document.querySelector('img.header-personal-avatar') || (userLink ? userLink.querySelector('img') : null);
                  var av = img ? (img.getAttribute('data-src') || img.getAttribute('data-original') || img.src || '') : '';
                  return btoa(unescape(encodeURIComponent(JSON.stringify({name:t, avatar:av, url:pageUrl || ''}))));
                })()
                """.trimIndent(),
            ) { raw ->
                val encoded = raw?.trim()?.trim('"').orEmpty()
                val jsonText = runCatching {
                    String(android.util.Base64.decode(encoded, android.util.Base64.DEFAULT), Charsets.UTF_8)
                }.getOrDefault("")
                val obj = runCatching { org.json.JSONObject(jsonText) }.getOrNull()
                val n = obj?.optString("name")?.trim().orEmpty()
                val avatar = obj?.optString("avatar")?.trim().orEmpty().ifBlank { null }
                val uid = obj?.optString("url")?.let {
                    Regex("""/user/([^/?#]+)""").find(it)?.groupValues?.get(1)
                }
                val nameToUse = n.ifBlank { uid.orEmpty() }
                val host = runCatching { android.net.Uri.parse(v.url).host }.getOrNull()
                io.github.starchaser.jmclient.data.net.SessionStore.markSessionCandidate(ctx, host)
                if (nameToUse.isNotBlank() && nameToUse !in listOf("我的", "登录", "會員登錄", "已登录用户", "個人資料")) {
                    io.github.starchaser.jmclient.data.net.SessionStore.saveProfile(
                        ctx, io.github.starchaser.jmclient.data.model.UserProfile(nameToUse, avatar, uid = uid),
                    )
                }
                fireLoginSuccessOnce(v.url)
            }
        }
    }

    // 定时轮询登录态（AJAX 登录不跳页时靠它发现成功）
    LaunchedEffect(url) {
        while (!loginTriggered.get()) {
            delay(1500L)
            checkLogin(webView) { }
        }
    }

    // 验证卡住提示：一直 loading 超过 15 秒才浮出，不常驻占位
    LaunchedEffect(loading) {
        if (!loading) {
            stuck = false
            return@LaunchedEffect
        }
        delay(STUCK_HINT_MS)
        if (loading) stuck = true
    }

    val webViewVersion = remember {
        try {
            @Suppress("DEPRECATION")
            android.webkit.WebView.getCurrentWebViewPackage()?.versionName ?: ""
        } catch (_: Throwable) { "" }
    }
    val webViewMajor = remember(webViewVersion) {
        webViewVersion.substringBefore('.').toIntOrNull() ?: 0
    }

    // 系统返回键：WebView 有历史就后退，否则退出页面
    BackHandler {
        val v = webView
        if (v != null && v.canGoBack()) v.goBack() else onBack()
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                WebView(c).apply {
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        loadsImagesAutomatically = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        userAgentString = io.github.starchaser.jmclient.data.net.JmHttp.UA

                        // ---- 安全加固 ----
                        allowFileAccess = false
                        allowContentAccess = false
                        allowFileAccessFromFileURLs = false
                        allowUniversalAccessFromFileURLs = false
                        mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                            safeBrowsingEnabled = true
                        }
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
                            checkLogin(view) { }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val target = request?.url?.toString() ?: return false
                            if (isAllowedHost(target)) return false
                            runCatching {
                                c.startActivity(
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
            onRelease = { view ->
                view.stopLoading()
                view.destroy()
                webView = null
            },
        )

        // 顶部 2dp 细进度条（加载完自动消失）
        if (loading) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.Transparent,
            )
        }

        // 左上角悬浮返回键（半透明圆形，参考图样式）
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 12.dp, top = 8.dp)
                .size(40.dp),
        ) {
            IconButton(onClick = {
                val v = webView
                if (v != null && v.canGoBack()) v.goBack() else onBack()
            }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        // 右上角悬浮刷新
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(end = 12.dp, top = 8.dp)
                .size(40.dp),
        ) {
            IconButton(onClick = { webView?.reload() }) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "刷新",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        // 验证卡住提示（15 秒后才出现，不常驻）
        if (stuck) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "请完成 Cloudflare 验证，并等待页面主动关闭。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    if (webViewVersion.isNotBlank()) {
                        Text(
                            "当前 WebView 版本：$webViewVersion" +
                                if (webViewMajor in 1..119) "（版本过低，验证可能失败，建议 120 以上）" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    Text(
                        "如一直循环失败，可到「设置 → 镜像」更换其他备用域名。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}
