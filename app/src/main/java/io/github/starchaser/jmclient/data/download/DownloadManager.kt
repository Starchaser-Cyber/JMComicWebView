package io.github.starchaser.jmclient.data.download

import android.content.Context
import io.github.starchaser.jmclient.data.model.DownloadTask
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LocalStore
import io.github.starchaser.jmclient.util.ImageTool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File

/**
 * 离线下载：逐话下载**已还原**的图片到 app 私有目录，记录进度。
 *
 * 实现说明：
 *  - 进程内协程队列 + 信号量限流（同时最多 2 话），不引入 WorkManager。
 *  - 支持续传：已存在的 %04d.webp 会跳过。
 *  - 启动时把上次被杀遗留的「下载中」任务重置为等待并续传，
 *    避免任务永久卡死。
 *  - 同一 chapterId 重复入队会先移除旧任务，避免并发写同一批文件。
 */
object DownloadManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val paused = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val gateLock = Object()
    @Volatile private var activePermits = 0

    private suspend fun <T> withDynamicPermit(limit: Int, block: suspend () -> T): T {
        while (true) {
            val got = synchronized(gateLock) {
                if (activePermits < limit.coerceIn(1, 4)) { activePermits++; true } else false
            }
            if (got) break
            kotlinx.coroutines.delay(400)
        }
        try {
            return block()
        } finally {
            synchronized(gateLock) { activePermits-- }
        }
    }

    fun enqueue(
        context: Context,
        store: LocalStore,
        repo: JmRepository,
        albumId: String,
        albumTitle: String,
        chapterId: String,
        chapterName: String,
    ) {
        // 去重：同一话已在跑就忽略，避免两个协程写同一批文件
        if (!running.add(chapterId)) return
        // 重试时清除暂停标记
        paused.remove(chapterId)

        store.addDownload(
            DownloadTask(
                chapterId = chapterId,
                albumId = albumId,
                albumTitle = albumTitle,
                chapterName = chapterName,
                status = 1,
                createdAt = System.currentTimeMillis(),
            )
        )

        scope.launch {
            try {
                // 动态读取并发上限，支持设置页修改后生效
                withDynamicPermit(store.downloadParallel) {
                    runTask(context, store, repo, albumId, chapterId, chapterName, store)
                }
            } finally {
                running.remove(chapterId)
            }
        }
    }

    private suspend fun runTask(
        context: Context,
        store: LocalStore,
        repo: JmRepository,
        albumId: String,
        chapterId: String,
        chapterName: String,
        storeParam: LocalStore = store,
    ) {
        try {
            val images = repo.chapter(chapterId, chapterName)
            val total = images.urls.size
            store.updateDownload(chapterId) { it.copy(totalPages = total, status = 1) }

            val dir = File(context.getExternalFilesDir(null), "downloads/$chapterId")
            val referer = repo.activeMirror.trimEnd('/') + "/"

            var done = 0
            for ((idx, url) in images.urls.withIndex()) {
                // 仅 Wi-Fi 下载检查：非 Wi-Fi 且开关打开时暂停本话
                if (store.wifiOnlyDownload && !isOnWifi(context)) {
                    store.updateDownload(chapterId) { it.copy(status = 0) }
                    paused.add(chapterId)
                    return
                }
                // 任务可能已被删除
                if (store.downloads().none { it.chapterId == chapterId }) return

                // 续传：已存在就跳过
                if (File(dir, "%04d.webp".format(idx)).exists()) {
                    done++
                    store.updateDownload(chapterId) { it.copy(donePages = done) }
                    continue
                }

                val f = ImageTool.saveToAppDir(
                    context, url, referer, chapterId, idx,
                    images.scrambleId, images.aid.ifBlank { albumId },
                )
                if (f != null) {
                    done++
                    store.updateDownload(chapterId) { it.copy(donePages = done) }
                }
            }

            store.updateDownload(chapterId) {
                it.copy(donePages = done, status = if (done == total && total > 0) 2 else 3)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            store.updateDownload(chapterId) { it.copy(status = 3) }
        }
    }

    private fun isOnWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    /** 删除任务（可选删文件） */
    fun remove(store: LocalStore, chapterId: String, deleteFiles: Boolean, context: Context) {
        if (deleteFiles) {
            runCatching {
                val dir = File(context.getExternalFilesDir(null), "downloads/$chapterId")
                if (dir.exists()) dir.deleteRecursively()
            }
        }
        store.removeDownload(chapterId)
    }

    /**
     * 启动恢复：把上次被杀遗留的「下载中」任务重新跑起来。
     * 不做这一步的话，这些任务会永远卡在「下载中 0/0」。
     */
    fun resumePending(context: Context, store: LocalStore, repo: JmRepository) {
        store.downloads()
            .filter { it.status == 1 || it.status == 0 }
            .forEach { task ->
                if (running.contains(task.chapterId)) return@forEach
                running.add(task.chapterId)
                scope.launch {
                    try {
                        withDynamicPermit(store.downloadParallel) {
                            runTask(context, store, repo, task.albumId, task.chapterId, task.chapterName, store)
                        }
                    } finally {
                        running.remove(task.chapterId)
                    }
                }
            }
    }
}
