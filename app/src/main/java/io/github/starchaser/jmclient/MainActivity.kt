package io.github.starchaser.jmclient

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import io.github.starchaser.jmclient.ui.announcement.AnnouncementScreen
import io.github.starchaser.jmclient.ui.popup.InstallReadyDialog
import io.github.starchaser.jmclient.ui.popup.AnnouncementDialog
import io.github.starchaser.jmclient.ui.popup.PopupManager
import io.github.starchaser.jmclient.ui.popup.PromoDialog
import io.github.starchaser.jmclient.ui.popup.UpdateDialog
import io.github.starchaser.jmclient.ui.popup.rememberPopupManager
import io.github.starchaser.jmclient.ui.category.CategoryScreen
import io.github.starchaser.jmclient.ui.theme.LocalStatusColors
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.ui.account.AccountScreen
import io.github.starchaser.jmclient.ui.checkin.CheckInScreen
import io.github.starchaser.jmclient.ui.comments.CommentsScreen
import io.github.starchaser.jmclient.ui.detail.DetailScreen
import io.github.starchaser.jmclient.ui.home.HomeScreen
import io.github.starchaser.jmclient.ui.library.LibraryScreen
import io.github.starchaser.jmclient.ui.misc.ForumScreen
import io.github.starchaser.jmclient.ui.misc.RankingScreen
import io.github.starchaser.jmclient.ui.nav.MainTab
import io.github.starchaser.jmclient.ui.nav.NavController
import io.github.starchaser.jmclient.ui.nav.Route
import io.github.starchaser.jmclient.ui.nav.rememberNavController
import io.github.starchaser.jmclient.ui.notification.NotificationScreen
import io.github.starchaser.jmclient.data.remote.NotificationCenter
import io.github.starchaser.jmclient.ui.reader.ReaderScreen
import io.github.starchaser.jmclient.ui.search.SearchScreen
import io.github.starchaser.jmclient.ui.settings.SettingsScreen
import io.github.starchaser.jmclient.ui.theme.JmTheme
import io.github.starchaser.jmclient.ui.theme.ThemeMode
import io.github.starchaser.jmclient.ui.webview.WebViewScreen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Person

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val store = LocalStore(this)
        val repo = JmRepository()

        setContent {
            var themeTick by remember { mutableIntStateOf(0) }
            val mode = remember(themeTick) {
                when (store.themeMode) {
                    1 -> ThemeMode.Light
                    2 -> ThemeMode.Dark
                    else -> ThemeMode.System
                }
            }
            var reduceMotionTick by remember { mutableIntStateOf(0) }
            val dynamic = remember(themeTick) { store.dynamicColor }
            val reduceMotion = remember(themeTick, reduceMotionTick) { store.reduceMotion }

            androidx.compose.runtime.CompositionLocalProvider(
                io.github.starchaser.jmclient.ui.theme.LocalReduceMotion provides reduceMotion,
            ) {
            JmTheme(mode = mode, dynamicColor = dynamic) {
                // 协议闸门：在 AppRoot 挂载前判断。未同意时连 PopupManager 都不创建，物理上保证零联网。
                var acceptedVer by remember { mutableIntStateOf(store.agreementAcceptedVersion) }
                var showDeclineDialog by remember { mutableStateOf(false) }
                val needGate = acceptedVer < store.effectiveAgreementVersion
                if (needGate) {
                    val agreementText = remember {
                        runCatching {
                            assets.open("agreement_v1.txt").bufferedReader().use { it.readText() }
                        }.getOrDefault("用户协议加载失败，请稍后再试。")
                    }
                    io.github.starchaser.jmclient.ui.agreement.AgreementScreen(
                        gateMode = true,
                        initialText = agreementText,
                        onAccept = {
                            store.agreementAcceptedVersion = store.effectiveAgreementVersion
                            store.agreementAcceptedAt = System.currentTimeMillis()
                            acceptedVer = store.agreementAcceptedVersion
                        },
                        onDecline = {
                            showDeclineDialog = true
                        },
                    )
                } else {
                    AppRoot(repo = repo, store = store, onThemeChanged = { themeTick++ })
                }
                if (showDeclineDialog) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showDeclineDialog = false },
                        title = { Text("需要同意协议") },
                        text = { Text("使用本软件需要同意《用户协议与隐私说明》（含禁止公开宣传约定）。若不同意，将退出软件。") },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                showDeclineDialog = false
                                this@MainActivity.finishAffinity()
                            }) { Text("退出软件", color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { showDeclineDialog = false }) { Text("再看一下") }
                        },
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun AppRoot(
    repo: JmRepository,
    store: LocalStore,
    onThemeChanged: () -> Unit,
) {
    val nav = rememberNavController()
    val current = nav.current
    val loginUrl = "${repo.activeMirror}/login"
    // WebView 登录成功后自增，触发账号页重新拉取
    var accountRefresh by remember { mutableIntStateOf(0) }

    // 收藏同步引擎（REQ-04 / REQ-05）：登录后拉云端 + 推本地待同步项
    val syncEngine = remember {
        io.github.starchaser.jmclient.data.sync.SyncEngine(repo.account, store)
    }
    val profileRepository = remember { io.github.starchaser.jmclient.data.session.ProfileRepository(repo) }
    val syncCoordinator = remember { io.github.starchaser.jmclient.data.sync.SyncCoordinator(syncEngine) }
    // 同步结果提示
    val appCtx = androidx.compose.ui.platform.LocalContext.current
    var syncToast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(syncToast) {
        val msg = syncToast
        if (msg != null) {
            android.widget.Toast
                .makeText(appCtx, msg, android.widget.Toast.LENGTH_SHORT)
                .show()
            syncToast = null
        }
    }
    val syncScope = rememberCoroutineScope()
    /** 登录成功后调用：跑一次完整同步 */
    val runSyncAfterLogin: () -> Unit = {
        syncScope.launch {
            profileRepository.refresh(force = true)
            val r = syncCoordinator.sync(force = true)
            syncToast = r.message
            accountRefresh++
        }
    }

    // 通知中心：更新和公告会往这里写
    val notificationCenter = remember { NotificationCenter(store) }
    val notifItems by notificationCenter.items.collectAsState()
    var notifRefresh by remember(notifItems) { mutableIntStateOf(notifItems.hashCode()) }

    // 更新/公告/推广弹窗管理器
    val popup = rememberPopupManager(
        store = store,
        notify = notificationCenter,
        onNotifyChanged = { notifRefresh++ },
        onOpenAnnouncement = { a ->
            nav.push(Route.Announcement(a.title, a.content, a.link))
        },
        onOpenLink = { url -> nav.push(Route.Web(url, "活动")) },
    )
    LaunchedEffect(Unit) {
        // 首帧渲染后再初始化 LibraryStore（后台线程，不阻塞主线程启动）
        io.github.starchaser.jmclient.data.store.LibraryStore.initializeAsync(store)
        popup.onAppStart()
    }
    // 公告每 5 分钟轮询一次（REQ-09）：后台改了公告不用重启 App 也能收到通知
    LaunchedEffect(Unit) { popup.startAnnouncementPolling() }
    // 匿名统计：用户已同意协议且开关打开才调用（上报有 8 秒延迟与 12 小时节流）
    LaunchedEffect(Unit) {
        val ctx = appCtx.applicationContext
        if (store.anonymousStatsEnabled && !store.agreementRequired()) {
            io.github.starchaser.jmclient.data.stats.AnonymousStats.recordLaunchOnBoot(ctx)
            io.github.starchaser.jmclient.data.stats.AnonymousStats.reportIfNeeded(
                ctx, enabled = true, agreementAccepted = true,
            )
        }
    }

    // 返回键：有页面栈先出栈，否则在非首页 tab 时回到首页 tab
    BackHandler(enabled = nav.canGoBack) { nav.pop() }

    // 每个页面/每个 tab 各自保存可恢复状态（滚动位置、搜索关键词等）。
    // 切走再回来时先按保存的状态一次性铺回去，不经过空列表，不闪。
    val stateHolder = rememberSaveableStateHolder()
    nav.onEntryRemoved = { key ->
        stateHolder.removeState(key)
        io.github.starchaser.jmclient.ui.component.PageStateCache.clearEntry(key)
    }

    val reduceMotion = io.github.starchaser.jmclient.ui.theme.LocalReduceMotion.current ||
        io.github.starchaser.jmclient.ui.theme.isSystemReduceMotion(appCtx)


    Box(Modifier.fillMaxSize()) {
        androidx.compose.animation.AnimatedContent(
            targetState = current,
            // 五个底部 tab 共用同一个内容 key：tab 之间切换不重建 MainScaffold、不跑淡出淡入，
            // 只切换可见 tab，避免整页销毁重建造成的闪屏。
            contentKey = { route -> if (isMainTabRoute(route)) "main_tabs" else nav.keyForRoute(route) },
            transitionSpec = {
                val initialTab = initialState is Route.Home || initialState is Route.Category || initialState is Route.Search || initialState is Route.Shelf || initialState is Route.Me
                val targetTab = targetState is Route.Home || targetState is Route.Category || targetState is Route.Search || targetState is Route.Shelf || targetState is Route.Me
                when {
                    // 开启减少动画（应用内或系统动画缩放为 0）：仅极短淡入淡出，无位移
                    reduceMotion ->
                        fadeIn(animationSpec = tween(90, easing = io.github.starchaser.jmclient.ui.theme.MotionTokens.EasingDecelerate)) togetherWith
                            fadeOut(animationSpec = tween(80, easing = io.github.starchaser.jmclient.ui.theme.MotionTokens.EasingStandard))

                    // Tab 切换：先淡出后淡入（fade-through），避免两页半透明文字叠出重影
                    initialTab && targetTab ->
                        fadeIn(animationSpec = tween(150, delayMillis = 70, easing = io.github.starchaser.jmclient.ui.theme.MotionTokens.EasingDecelerate)) togetherWith
                            fadeOut(animationSpec = tween(70, easing = io.github.starchaser.jmclient.ui.theme.MotionTokens.EasingAccelerate))

                    // 进入子页：新页自右侧 1/3 屏宽滑入 + 淡入，旧页轻退；pop 自动反向（M3 前进/后退同向可预期）
                    else ->
                        (fadeIn(animationSpec = io.github.starchaser.jmclient.ui.theme.MotionTokens.enterTween(200)) +
                            slideInHorizontally(
                                animationSpec = io.github.starchaser.jmclient.ui.theme.MotionTokens.enterTween(200),
                                initialOffsetX = { it / 3 },
                            )) togetherWith
                            (fadeOut(animationSpec = io.github.starchaser.jmclient.ui.theme.MotionTokens.exitTween(130)) +
                                slideOutHorizontally(
                                    animationSpec = io.github.starchaser.jmclient.ui.theme.MotionTokens.exitTween(130),
                                    targetOffsetX = { -it / 4 },
                                ))
                }
            },
            label = "routeTransition",
        ) { targetRoute ->
            val branchKey = if (isMainTabRoute(targetRoute)) "main_tabs" else nav.keyForRoute(targetRoute)
            stateHolder.SaveableStateProvider(branchKey) {
                androidx.compose.runtime.CompositionLocalProvider(
                    io.github.starchaser.jmclient.ui.component.LocalPageEntryKey provides branchKey,
                ) {
                        when (val r = targetRoute) {
            is Route.Detail -> DetailScreen(
                albumId = r.albumId,
                fallbackTitle = r.title,
                repo = repo,
                store = store,
                onBack = { nav.pop() },
                onRead = { c -> nav.push(Route.Reader(c.id, c.name, r.albumId, r.title.orEmpty())) },
                onOpenAlbum = { id, t -> nav.push(Route.Detail(id, t)) },
                onOpenWeb = { nav.push(Route.Web(repo.activeMirror, "验证")) },
                onOpenComments = { nav.push(Route.Comments(r.albumId, r.title ?: "评论")) },
                onOpenTag = { kw, scope ->
                    when (scope) {
                        "author" -> nav.push(Route.AuthorPage(kw))
                        "tag" -> nav.push(Route.TagPage(kw))
                        else -> nav.push(Route.SearchWithKeyword(kw, scope))
                    }
                },
                onOpenAuthor = { name -> nav.push(Route.AuthorPage(name)) },
                syncEngine = syncEngine,
            )

            is Route.Reader -> ReaderScreen(
                chapterId = r.chapterId,
                chapterName = r.chapterName,
                albumId = r.albumId,
                repo = repo,
                store = store,
                onBack = { nav.pop() },
                onOpenWeb = { nav.push(Route.Web(repo.activeMirror, "验证")) },
                albumTitle = r.albumTitle,
                offlineUrls = if (r.localOffline) emptyList() else null,
            )

            is Route.Settings -> SettingsScreen(
                store = store,
                repo = repo,
                onBack = { nav.pop() },
                onOpenWeb = { url -> nav.push(Route.Web(url, "站点")) },
                onThemeChanged = onThemeChanged,
                onCheckUpdate = { popup.checkNow() },
            )

            is Route.Announcement -> AnnouncementScreen(
                announcement = io.github.starchaser.jmclient.data.remote.Announcement(
                    title = r.title, content = r.content, link = r.link,
                ),
                onBack = { nav.pop() },
                onOpenLink = { url -> nav.push(Route.Web(url, "详情")) },
            )

            Route.Notifications -> {
                NotificationScreen(
                    notifications = notifItems,
                    onBack = { nav.pop() },
                    onClick = { n ->
                        notificationCenter.markRead(n.id)
                        notifRefresh++
                        when {
                            n.type.startsWith("album_") -> {
                                val aid = n.type.removePrefix("album_")
                                nav.push(Route.Detail(aid, n.title.removePrefix("追更提醒：《").substringBeforeLast("》")))
                            }
                            n.type == "update" -> popup.checkNow()
                            n.type == "web" -> if (n.link.isNotBlank()) nav.push(Route.Web(n.link, n.title))
                            else -> {
                                // 公告类：有内容就打开公告详情，否则退回链接
                                if (n.content.isNotBlank()) {
                                    nav.push(Route.Announcement(n.title, n.content, n.link))
                                } else if (n.link.isNotBlank()) {
                                    nav.push(Route.Web(n.link, n.title))
                                }
                            }
                        }
                    },
                    onMarkAllRead = {
                        notificationCenter.markAllRead()
                        notifRefresh++
                    },
                    onClear = {
                        notificationCenter.clear()
                        notifRefresh++
                    },
                    onDeleteOne = { id ->
                        notificationCenter.remove(id)
                    },
                )
            }

            is Route.SearchWithKeyword -> io.github.starchaser.jmclient.ui.search.SearchScreen(
                repo = repo,
                store = store,
                initialKeyword = r.keyword,
                initialScope = r.scope,
                standalone = true,
                onBack = { nav.pop() },
                onOpenAlbum = { a -> nav.push(Route.Detail(a.id, a.title)) },
                onOpenWeb = { nav.push(Route.Web(repo.activeMirror, "验证")) },
                onAlbumNotFound = { id -> nav.push(Route.AlbumNotFound(id)) },
            )

            is Route.AlbumNotFound -> io.github.starchaser.jmclient.ui.detail.AlbumNotFoundScreen(
                albumId = r.albumId,
                onBack = { nav.pop() },
                onSearchByKeyword = { kw -> nav.push(Route.SearchWithKeyword(kw)) },
            )

            is Route.Web -> WebViewScreen(
                url = r.url,
                title = r.title,
                onBack = { nav.pop() },
                onLoginSuccess = {
                    accountRefresh++
                    if (r.isLogin) {
                        // 只退出登录相关的两层，绝不误弹其它页面
                        nav.popLoginFlow()
                        // 登录成功后自动同步：推本地待同步项 + 拉云端收藏
                        runSyncAfterLogin()
                    }
                },
            )

            is Route.AuthorPage -> io.github.starchaser.jmclient.ui.aggregation.AggregationScreen(
                kind = io.github.starchaser.jmclient.ui.aggregation.AggregationKind.Author,
                name = r.name,
                repo = repo,
                onBack = { nav.pop() },
                onOpenAlbum = { a -> nav.push(Route.Detail(a.id, a.title)) },
                onOpenWeb = { nav.push(Route.Web(repo.activeMirror, "验证")) },
            )

            is Route.TagPage -> io.github.starchaser.jmclient.ui.aggregation.AggregationScreen(
                kind = io.github.starchaser.jmclient.ui.aggregation.AggregationKind.Tag,
                name = r.name,
                repo = repo,
                onBack = { nav.pop() },
                onOpenAlbum = { a -> nav.push(Route.Detail(a.id, a.title)) },
                onOpenWeb = { nav.push(Route.Web(repo.activeMirror, "验证")) },
            )

            is Route.Section -> io.github.starchaser.jmclient.ui.section.SectionScreen(
                section = r.section,
                repo = repo,
                onBack = { nav.pop() },
                onOpenAlbum = { a -> nav.push(Route.Detail(a.id, a.title)) },
                onOpenWeb = { nav.push(Route.Web(repo.activeMirror, "验证")) },
            )

            is Route.Login -> io.github.starchaser.jmclient.ui.login.LoginScreen(
                repo = repo,
                onBack = { nav.pop() },
                onSuccess = {
                    accountRefresh++
                    nav.popLoginFlow()
                    // 账密登录成功同样跑一次同步
                    runSyncAfterLogin()
                },
                // 网页登录成功后要连退两层（WebView + Login），回到账号页
                onOpenWebLogin = { nav.push(Route.Web(loginUrl, "网页登录", isLogin = true)) },
            )

            is Route.Account -> AccountScreen(
                repo = repo,
                store = store,
                refreshKey = accountRefresh,
                onBack = { nav.pop() },
                onLogin = { nav.push(Route.Login) },
                onLogout = { nav.pop() },
                onOpenFavorites = { nav.push(Route.Favorites()) },
                onOpenHistory = { nav.push(Route.History) },
                onOpenDownloads = { nav.push(Route.Downloads) },
                onOpenCheckIn = { nav.push(Route.CheckIn) },
                onOpenForum = { nav.push(Route.Forum) },
                onOpenRanking = { nav.push(Route.Ranking) },
                onOpenSettings = { nav.push(Route.Settings) },
            )

            is Route.CheckIn -> CheckInScreen(
                repo = repo,
                onBack = { nav.pop() },
                onLoginRequired = { nav.push(Route.Login) },
            )

            is Route.Forum -> ForumScreen(
                repo = repo,
                onBack = { nav.pop() },
                onOpenThread = { t ->
                    if (t.url.isNotBlank()) nav.push(Route.Web(t.url, t.title))
                },
            )

            is Route.Ranking -> RankingScreen(
                repo = repo,
                onBack = { nav.pop() },
                onOpenAlbum = { a -> nav.push(Route.Detail(a.id, a.title)) },
            )

            is Route.Comments -> CommentsScreen(
                albumId = r.albumId,
                title = r.title,
                repo = repo,
                store = store,
                onBack = { nav.pop() },
                onLoginRequired = { nav.push(Route.Login) },
            )

            is Route.Favorites, is Route.History, is Route.Downloads -> {
                // 复用书架页的三个分段
                LibraryScreen(
                    store = store,
                    repo = repo,
                    initialTab = when (r) {
                        Route.History -> 1
                        Route.Downloads -> 2
                        else -> 0
                    },
                    onBack = { nav.pop() },
                    onOpenAlbum = { a -> nav.push(Route.Detail(a.id, a.title)) },
                    onOpenLocalChapter = { cid, cname, aid, atitle ->
                        nav.push(Route.Reader(cid, cname, aid, atitle, localOffline = true))
                    },
                    syncEngine = syncEngine,
                    syncCoordinator = syncCoordinator,
                )
            }

            Route.Home, Route.Category, Route.Search, Route.Shelf, Route.Me -> {
                // notifRefresh 作为 key，写入通知后重组时重新读未读数
                val unread = notifItems.count { !it.read }
                MainScaffold(
                    nav, repo, store, loginUrl, accountRefresh,
                    syncCoordinator = syncCoordinator,
                    unreadCount = unread,
                    stateHolder = stateHolder,
                )
            }
        }

                }
            }
        }
        // 更新/推广弹窗浮在主内容之上
        when (val s = popup.state) {
            is PopupManager.State.UpdatePrompt -> UpdateDialog(
                meta = s.info.meta,
                progress = null,
                error = popup.downloadError,
                onDismiss = { popup.dismissUpdate() },
                onConfirm = { popup.confirmDownload() },
                onInstall = {},
            )
            is PopupManager.State.Downloading -> UpdateDialog(
                meta = s.meta,
                progress = s.progress,
                error = null,
                onDismiss = { popup.dismissUpdate() },
                onConfirm = {},
                onInstall = {},
            )
            is PopupManager.State.InstallReady -> InstallReadyDialog(
                meta = s.meta,
                onDismiss = { popup.dismissInstall() },
                onInstall = { popup.install(s.file) },
            )
            is PopupManager.State.PromoPopup -> PromoDialog(
                promo = s.promo,
                onDismiss = { popup.dismissPromo() },
                onAction = { popup.promoAction() },
            )
            is PopupManager.State.AnnouncementPopup -> AnnouncementDialog(
                announcement = s.announcement,
                onDismiss = { popup.dismissAnnouncement() },
                onOpenLink = {
                    val link = s.announcement.link
                    popup.dismissAnnouncement()
                    if (link.isNotBlank()) nav.push(Route.Web(link, s.announcement.title))
                },
            )
            PopupManager.State.Idle -> {}
        }
    }
}

@Composable
private fun MainScaffold(
    nav: NavController,
    repo: JmRepository,
    store: LocalStore,
    loginUrl: String,
    accountRefresh: Int,
    syncCoordinator: io.github.starchaser.jmclient.data.sync.SyncCoordinator,
    unreadCount: Int = 0,
    stateHolder: SaveableStateHolder,
) {
    // 收藏同步与登录回调共享同一个协调器，避免重复任务
    val syncEngine = remember {
        io.github.starchaser.jmclient.data.sync.SyncEngine(repo.account, store)
    }
    // 返回键：在非首页 tab 时先回到首页，而不是直接退出应用
    BackHandler(enabled = nav.tab != MainTab.Home) { nav.selectTab(MainTab.Home) }
    // 切 tab 时收起键盘并清除焦点，避免保活页面里的输入框继续占焦点
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(nav.tab) {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
            ) {
                data class Tab(val tab: MainTab, val icon: ImageVector, val activeIcon: ImageVector)
                val tabs = listOf(
                    Tab(MainTab.Home, Icons.Outlined.Home, Icons.Filled.Home),
                    Tab(MainTab.Category, Icons.Outlined.GridView, Icons.Filled.GridView),
                    Tab(MainTab.Search, Icons.Outlined.Search, Icons.Filled.Search),
                    Tab(MainTab.Shelf, Icons.Outlined.BookmarkBorder, Icons.Filled.Bookmarks),
                    Tab(MainTab.Me, Icons.Outlined.Person, Icons.Filled.Person),
                )
                tabs.forEach { t ->
                    val selected = nav.tab == t.tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { nav.selectTab(t.tab) },
                        icon = {
                            Icon(
                                if (selected) t.activeIcon else t.icon,
                                contentDescription = t.tab.label,
                            )
                        },
                        label = { Text(t.tab.label, style = MaterialTheme.typography.labelMedium) },
                        alwaysShowLabel = true,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            // 五个 tab 首次访问后保持组合、只显示当前选中项：
            // 切回时不重建页面树，避免图片/列表重新加载闪一下。
            KeepAliveTabHost(selected = nav.tab, stateHolder = stateHolder) { tab ->
            when (tab) {
                MainTab.Home -> HomeScreen(
                    repo = repo,
                    store = store,
                    onOpenAlbum = { a -> nav.push(Route.Detail(a.id, a.title)) },
                    onOpenSearch = { nav.selectTab(MainTab.Search) },
                    onOpenSettings = { nav.push(Route.Settings) },
                    onOpenAccount = { nav.selectTab(MainTab.Me) },
                    onOpenWeb = { nav.push(Route.Web(repo.activeMirror, "验证")) },
                    onOpenSection = { sec -> nav.push(Route.Section(sec)) },
                    onOpenNotifications = { nav.push(Route.Notifications) },
                    unreadCount = unreadCount,
                    onRead = { cid, cname, aid, atitle ->
                        nav.push(Route.Reader(cid, cname, aid, atitle))
                    },
                )

                MainTab.Category -> CategoryScreen(
                    repo = repo,
                    store = store,
                    onOpenAlbum = { a -> nav.push(Route.Detail(a.id, a.title)) },
                    onOpenWeb = { nav.push(Route.Web(repo.activeMirror, "验证")) },
                )

                MainTab.Search -> SearchScreen(
                    repo = repo,
                    store = store,
                    onOpenAlbum = { a -> nav.push(Route.Detail(a.id, a.title)) },
                    onOpenWeb = { nav.push(Route.Web(repo.activeMirror, "验证")) },
                    onAlbumNotFound = { id -> nav.push(Route.AlbumNotFound(id)) },
                )

                // 书架：本机数据（收藏/历史/下载），未登录也可用
                MainTab.Shelf -> LibraryScreen(
                    store = store,
                    repo = repo,
                    initialTab = 0,
                    onBack = null,
                    onOpenAlbum = { a -> nav.push(Route.Detail(a.id, a.title)) },
                    onOpenLocalChapter = { cid, cname, aid, atitle ->
                        nav.push(Route.Reader(cid, cname, aid, atitle, localOffline = true))
                    },
                    syncEngine = syncEngine,
                    syncCoordinator = syncCoordinator,
                )

                MainTab.Me -> AccountScreen(
                    repo = repo,
                    store = store,
                    refreshKey = accountRefresh,
                    onBack = { nav.selectTab(MainTab.Home) },
                    showBack = false,
                    onLogin = { nav.push(Route.Login) },
                    onLogout = { nav.selectTab(MainTab.Me) },
                    onOpenFavorites = { nav.selectTab(MainTab.Shelf) },
                    onOpenHistory = { nav.push(Route.History) },
                    onOpenDownloads = { nav.push(Route.Downloads) },
                    onOpenCheckIn = { nav.push(Route.CheckIn) },
                    onOpenForum = { nav.push(Route.Forum) },
                    onOpenRanking = { nav.push(Route.Ranking) },
                    onOpenSettings = { nav.push(Route.Settings) },
                    onOpenNotifications = { nav.push(Route.Notifications) },
                )
            }
            }
        }
    }
}

private fun isMainTabRoute(route: Route): Boolean =
    route is Route.Home || route is Route.Category || route is Route.Search ||
        route is Route.Shelf || route is Route.Me

/**
 * 底部 tab 保活宿主：
 * - 已访问过的 tab 首次之后一直留在组合里，切走只取消放置（不绘制、不响应触摸、不进无障碍树）；
 * - 切回来直接重新放置，不重建 Composable、不重跑 remember/LaunchedEffect，不闪屏；
 * - 每个 tab 用独立的 SaveableStateProvider，推入详情页再返回仍能还原状态。
 */
@Composable
private fun KeepAliveTabHost(
    selected: MainTab,
    stateHolder: SaveableStateHolder,
    content: @Composable (MainTab) -> Unit,
) {
    val visited = remember { mutableStateListOf(MainTab.Home) }
    SideEffect { if (selected !in visited) visited.add(selected) }
    val shown: List<MainTab> = if (selected in visited) visited else visited + selected
    Layout(
        content = {
            shown.forEach { t ->
                key(t) {
                    stateHolder.SaveableStateProvider("tab_${t.name}") {
                        CompositionLocalProvider(
                            io.github.starchaser.jmclient.ui.component.LocalPageEntryKey provides "tab_${t.name}",
                        ) { content(t) }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints) }
        val selIndex = shown.indexOf(selected).coerceAtLeast(0)
        val sel = placeables.getOrNull(selIndex)
        val w = constraints.constrainWidth(sel?.width ?: 0)
        val h = constraints.constrainHeight(sel?.height ?: 0)
        layout(w, h) {
            if (sel != null) sel.place(0, 0)
        }
    }
}
