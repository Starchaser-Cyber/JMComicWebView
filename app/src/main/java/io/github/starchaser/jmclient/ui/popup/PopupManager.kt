package io.github.starchaser.jmclient.ui.popup

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import io.github.starchaser.jmclient.BuildConfig
import io.github.starchaser.jmclient.data.remote.*
import io.github.starchaser.jmclient.data.store.LocalStore
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 弹窗管理器（27.1 重构：公告/推广严格按唯一 ID 去重，绝不每次开 App 重复弹）。
 *
 * 修复的 4 个根因：
 *  1. 不再调用会重插未读的 add()，改用 NotificationCenter.addOrUpdate 保留原已读和位置。
 *  2. 纯版本号发布说明公告（版本 <= 当前已装版本）只进通知中心，不弹窗。
 *  3. Promo 推广位带唯一 ID 去重（dismissedPromoIds）。
 *  4. 轮询 Job 单例，支持 dispose() 清理 scope，旋转/重建不叠加定时器。
 */
class PopupManager(
    private val context: Context,
    private val store: LocalStore,
    private val notify: NotificationCenter,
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
        data class AnnouncementPopup(val announcement: Announcement) : State
    }

    var state by mutableStateOf<State>(State.Idle)
        private set

    var downloadError by mutableStateOf<String?>(null)
        private set

    private var meta: RemoteMeta? = null
    private var lastUpdatePromptVersion: Int = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollingJob: Job? = null
    private var disposed = false

    /** 生命周期销毁时调用（例如 Activity isFinishing），防止协程泄漏叠加 */
    fun dispose() {
        if (!disposed) {
            disposed = true
            pollingJob?.cancel()
            pollingJob = null
            scope.cancel()
        }
    }

    /** App 启动时调用：必须在用户已同意协议之后由 MainActivity 调用 */
    fun onAppStart() {
        if (disposed) return
        scope.launch {
            notify.pruneStaleUpdates(BuildConfig.VERSION_CODE)
            onNotifyChanged()

            // 1. 检查更新：仅当 versionCode 更大才提示，且同一版本本次运行只弹一次
            val info = UpdateChecker.check(store, force = false)
            if (info != null && info.meta.versionCode != store.dismissedVersion) {
                meta = info.meta
                val added = notify.addOrUpdate(
                    id = "update-${info.meta.versionCode}",
                    title = "新版本可用：${info.meta.versionName}",
                    content = "${info.meta.versionName} 已发布，点击下载安装",
                    type = "update",
                    versionCode = info.meta.versionCode,
                    level = "info",
                )
                onNotifyChanged()
                if (lastUpdatePromptVersion != info.meta.versionCode) {
                    lastUpdatePromptVersion = info.meta.versionCode
                    state = State.UpdatePrompt(info)
                    return@launch
                }
            }

            // 2. 拉取公告（只展示当前版本适用的公告）
            val remote = RemoteMetaRepo.fetch() ?: meta
            if (remote != null) {
                meta = remote
                store.minAgreementVersionRemote = remote.minAgreementVersion.coerceAtLeast(1)
                ingestAnnouncement(remote, showPopupIfNeeded = true)
                ingestPromo(remote, showPopupIfNeeded = (state == State.Idle))
            }
        }
    }

    /** 统一处理一条公告：写入通知中心（保留原已读），仅新 ID 且满足弹窗条件时弹一次窗 */
    private fun ingestAnnouncement(remote: RemoteMeta, showPopupIfNeeded: Boolean) {
        val ann = remote.announcement ?: return
        if (ann.title.isBlank() && ann.content.isBlank()) return
        val id = NotificationCenter.stableAnnouncementId(ann)
        val level = ann.level.lowercase()

        notify.addOrUpdate(
            id = id,
            title = ann.title.ifBlank { "公告" },
            content = ann.content,
            link = ann.link,
            type = "announcement",
            versionCode = remote.versionCode,
            level = level,
        )
        onNotifyChanged()

        // 弹窗判定：
        //  - info 级：永不弹窗，只进通知中心
        //  - 已经弹过该 ID（dismissedAnnouncementIds）：永不重弹
        //  - 纯版本发布公告且其版本 <= 当前已装版本：只进通知中心，不弹「当前版本已发布」的废话窗
        if (level == "info" || !showPopupIfNeeded) return
        if (id in store.dismissedAnnouncementIds()) return
        val titleLooksLikeReleaseNote = ann.title.contains("已发布") &&
            !ann.title.contains("规则") && !ann.title.contains("说明") &&
            ann.title.contains(Regex("""\d+\.\d+"""))
        if (titleLooksLikeReleaseNote && remote.versionCode <= BuildConfig.VERSION_CODE) return

        store.markAnnouncementDismissed(id) // 标记后立即弹：用户关闭或重进均不会再弹
        state = State.AnnouncementPopup(ann)
    }

    private fun ingestPromo(remote: RemoteMeta, showPopupIfNeeded: Boolean) {
        val p = remote.promo ?: return
        if (!p.enabled || !showPopupIfNeeded) return
        val id = NotificationCenter.stablePromoId(p)
        if (id in store.dismissedPromoIds()) return
        store.markPromoDismissed(id)
        state = State.PromoPopup(p)
    }

    fun startAnnouncementPolling(intervalMs: Long = POLL_INTERVAL_MS): Job? {
        if (disposed) return null
        // 单例 Job：先 cancel 旧轮询，保证任意时刻只有一个定时器在跑
        pollingJob?.cancel()
        pollingJob = scope.launch {
            while (isActive) {
                delay(intervalMs)
                val remote = RemoteMetaRepo.fetch() ?: continue
                meta = remote
                store.minAgreementVersionRemote = remote.minAgreementVersion.coerceAtLeast(1)
                ingestAnnouncement(remote, showPopupIfNeeded = false) // 轮询新公告只进通知中心，绝不打断阅读强弹
            }
        }
        return pollingJob
    }

    /** 标记已弹记录（弹窗关闭按钮统一走这里，确保用户即使点「知道了」也不会因状态未写而重弹） */
    fun markCurrentAnnouncementDismissed() {
        (state as? State.AnnouncementPopup)?.announcement?.let {
            store.markAnnouncementDismissed(NotificationCenter.stableAnnouncementId(it))
        }
    }

    fun checkNow() {
        if (disposed) return
        scope.launch {
            val info = UpdateChecker.check(store, force = true)
            if (info != null) {
                meta = info.meta
                state = State.UpdatePrompt(info)
            }
        }
    }

    fun confirmDownload() {
        val m = meta ?: return
        downloadError = null
        state = State.Downloading(m, DownloadProgress(0, 0, 0))
        scope.launch {
            val result = ApkDownloader.download(context, m) { p ->
                if (!disposed) state = State.Downloading(m, p)
            }
            if (disposed) return@launch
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
        const val POLL_INTERVAL_MS = 5L * 60 * 1000
    }

    fun dismissPromo() {
        (state as? State.PromoPopup)?.promo?.let {
            store.markPromoDismissed(NotificationCenter.stablePromoId(it))
        }
        state = State.Idle
    }

    fun dismissAnnouncement() {
        markCurrentAnnouncementDismissed()
        state = State.Idle
    }

    fun dismissInstall() { state = State.Idle }

    fun promoAction() {
        val link = (state as? State.PromoPopup)?.promo?.link ?: meta?.promo?.link
        dismissPromo()
        if (!link.isNullOrBlank()) onOpenLink(link)
    }
}

@Composable
fun rememberPopupManager(
    store: LocalStore,
    notify: NotificationCenter,
    onNotifyChanged: () -> Unit,
    onOpenAnnouncement: (Announcement) -> Unit,
    onOpenLink: (String) -> Unit,
): PopupManager {
    val context = LocalContext.current
    val pm = remember { PopupManager(context, store, notify, onNotifyChanged, onOpenAnnouncement, onOpenLink) }
    // 生命周期跟随 AppRoot：离开组合（如退出首启协议页后重建根）自动释放协程
    DisposableEffect(pm) {
        onDispose { pm.dispose() }
    }
    return pm
}
