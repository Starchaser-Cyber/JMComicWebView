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
                        notify.add(id = "announcement-${ann.title.hashCode()}", title = ann.title,
                            content = ann.content, link = ann.link,
                            type = "announcement")
                        onNotifyChanged()
                        // 启动公告改窗口化，不再 push 全屏页
                        state = State.AnnouncementPopup(ann)
                    }
                    p != null && p.enabled -> state = State.PromoPopup(p)
                }
            }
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
