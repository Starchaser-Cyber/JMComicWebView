package io.github.starchaser.jmclient.ui.popup

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import io.github.starchaser.jmclient.BuildConfig
import io.github.starchaser.jmclient.data.remote.*
import io.github.starchaser.jmclient.data.store.LocalStore
import kotlinx.coroutines.*

/**
 * 弹窗管理器：把「检查更新 → 弹窗 → 下载 → 校验 → 安装」串成一条状态机。
 *
 * 状态：
 *  Idle          无弹窗
 *  UpdatePrompt  发现新版本，等用户确认
 *  Downloading   下载中，带进度
 *  InstallReady  下载校验通过，等用户确认安装
 *  Promo         运营弹窗
 */
class PopupManager(
    private val context: Context,
    private val store: LocalStore,
    private val notify: io.github.starchaser.jmclient.data.remote.NotificationCenter,
    private val onNotifyChanged: () -> Unit,
    private val onOpenAnnouncement: (Announcement) -> Unit,
    private val onOpenLink: (String) -> Unit,
) {
    sealed interface State {
        data object Idle : State
        data class UpdatePrompt(val info: UpdateInfo) : State
        data class Downloading(val meta: RemoteMeta, val progress: DownloadProgress) : State
        data class InstallReady(val meta: RemoteMeta, val file: java.io.File) : State
        data class PromoPopup(val promo: Promo) : State
        /** 启动时自动弹的公告：窗口化，不当成全屏页面 */
        data class AnnouncementPopup(val announcement: Announcement) : State
    }

    var state by mutableStateOf<State>(State.Idle)
        private set

    var downloadError by mutableStateOf<String?>(null)
        private set

    private var meta: RemoteMeta? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** App 启动时调用：检查更新 + 公告 */
    fun onAppStart() {
        scope.launch {
            // 先清掉历史遗留的失效更新通知（1.0.0 误报的那条）
            notify.pruneStaleUpdates(BuildConfig.VERSION_CODE)
            onNotifyChanged()

            val info = UpdateChecker.check(store, force = false)
            if (info != null && info.meta.versionCode != store.dismissedVersion) {
                meta = info.meta
                notify.add(
                    id = "update-${info.meta.versionCode}",
                    title = "新版本可用",
                    content = "${info.meta.versionName} 已发布，点击下载安装",
                    type = "update",
                    versionCode = info.meta.versionCode,
                )
                onNotifyChanged()
                state = State.UpdatePrompt(info)
                return@launch
            }
            // 没有更新时，看看有没有公告/推广
            val remote = meta ?: RemoteMetaRepo.fetch()
            if (remote != null) {
                meta = remote
                val ann: Announcement? = remote.announcement
                val p: Promo? = remote.promo
                when {
                    ann != null && ann.title.isNotBlank() -> {
                        val annKey = "${ann.title}|${ann.content.take(80)}"
                        notify.add(id = "announcement-${annKey.hashCode()}", title = ann.title,
                            content = ann.content, link = ann.link,
                            type = "announcement")
                        onNotifyChanged()
                        // 同一条公告只弹一次窗，通知中心仍然保留记录
                        if (store.lastAnnouncementKey != annKey) {
                            store.lastAnnouncementKey = annKey
                            state = State.AnnouncementPopup(ann)
                        }
                    }
                    p != null && p.enabled -> state = State.PromoPopup(p)
                }
            }
        }
    }

    /**
     * 定时轮询公告（每 5 分钟）。
     *
     * 1.1 只在启动时读一次 release-meta.json，后台改了公告要重启 App 才看到。
     * 现在每 5 分钟拉一次；发现新公告（按标题 hash 去重）就写入通知中心，
     * **不主动弹窗**——正在看内容的用户不该被打断，公告进通知列表即可。
     *
     * @return 协程 Job，调用方负责在不需要时取消
     */
    fun startAnnouncementPolling(intervalMs: Long = POLL_INTERVAL_MS): kotlinx.coroutines.Job =
        scope.launch {
            while (isActive) {
                delay(intervalMs)
                val remote = RemoteMetaRepo.fetch() ?: continue
                meta = remote
                val ann = remote.announcement ?: continue
                if (ann.title.isBlank()) continue
                val id = "announcement-${ann.title.hashCode()}"
                // 已存在就不重复写（通知中心按 id 去重）
                if (notify.notifications().any { it.id == id }) continue
                notify.add(
                    id = id,
                    title = ann.title,
                    content = ann.content,
                    link = ann.link,
                    type = "announcement",
                )
                onNotifyChanged()
            }
        }

    /** 用户点「立即检查」（设置页） */
    fun checkNow() {
        scope.launch {
            val info = UpdateChecker.check(store, force = true)
            if (info != null) {
                meta = info.meta
                state = State.UpdatePrompt(info)
            } else {
                // 没新版本时给个轻量提示，这里简化为无操作
            }
        }
    }

    fun confirmDownload() {
        val m = meta ?: return
        downloadError = null
        state = State.Downloading(m, DownloadProgress(0, 0, 0))
        scope.launch {
            val result = ApkDownloader.download(context, m) { p ->
                state = State.Downloading(m, p)
            }
            when (result) {
                is ApkDownloader.Result.Ok -> state = State.InstallReady(m, result.file)
                is ApkDownloader.Result.Failed -> {
                    downloadError = result.reason
                    state = State.UpdatePrompt(UpdateInfo(m, true))
                }
            }
        }
    }

    fun install(file: java.io.File) {
        context.startActivity(ApkDownloader.installIntent(context, file))
    }

    fun dismissUpdate() {
        meta?.let { store.dismissedVersion = it.versionCode }
        state = State.Idle
    }

    companion object {
        /** 公告轮询间隔：5 分钟 */
        const val POLL_INTERVAL_MS = 5L * 60 * 1000
    }

    fun dismissPromo() { state = State.Idle }

    fun dismissAnnouncement() { state = State.Idle }

    fun dismissInstall() { state = State.Idle }

    fun promoAction() {
        val link = meta?.promo?.link
        if (!link.isNullOrBlank()) onOpenLink(link)
        state = State.Idle
    }
}

@Composable
fun rememberPopupManager(
    store: LocalStore,
    notify: io.github.starchaser.jmclient.data.remote.NotificationCenter,
    onNotifyChanged: () -> Unit,
    onOpenAnnouncement: (Announcement) -> Unit,
    onOpenLink: (String) -> Unit,
): PopupManager {
    val context = LocalContext.current
    return remember { PopupManager(context, store, notify, onNotifyChanged, onOpenAnnouncement, onOpenLink) }
}
