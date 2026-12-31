package io.github.starchaser.jmclient.data.sync

import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.SyncState
import io.github.starchaser.jmclient.data.net.JmSession
import io.github.starchaser.jmclient.data.repo.AccountRepo
import io.github.starchaser.jmclient.data.store.LocalStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 收藏同步引擎（REQ-04 / REQ-05）。
 *
 * 解决的问题：1.1 之前登录成功后只存了用户名，收藏/历史全留本地，
 * 账号里的收藏一条都没拉下来；未登录时收藏也没法在登录后补传。
 *
 * 合并策略（本地 + 云端，以 albumId 为键）：
 *
 * | 本地状态          | 云端有 | 云端无 | 动作                          |
 * |-------------------|--------|--------|-------------------------------|
 * | LOCAL_ONLY        | 有     | -      | 云端为准，标 SYNCED            |
 * | LOCAL_ONLY        | -      | 无     | 推送到云端，成功后标 SYNCED    |
 * | PENDING_UPLOAD    | 有     | -      | 已一致，标 SYNCED              |
 * | PENDING_UPLOAD    | -      | 无     | 推送到云端                     |
 * | PENDING_REMOVE    | 有     | -      | 调 removeFavorite，成功后删本地 |
 * | PENDING_REMOVE    | -      | 无     | 云端本就没有，直接删本地        |
 * | SYNCED            | 有     | -      | 云端为准，刷新元数据            |
 * | SYNCED            | -      | 无     | 云端已删，同步本地删除          |
 * | 本地无            | 有     | -      | 补进本地，标 SYNCED            |
 *
 * 任何一步失败都**不丢本地数据**：失败的条目保留 PENDING_* 状态，
 * 下次进入书架或手动点同步时重试。
 */
class SyncEngine(
    private val account: AccountRepo,
    private val store: LocalStore,
) {

    /** 同步结果，给 UI 展示 */
    data class Result(
        val ok: Boolean,
        val uploaded: Int = 0,
        val removed: Int = 0,
        val downloaded: Int = 0,
        val failed: Int = 0,
        val message: String = "",
    ) {
        val changed: Boolean get() = uploaded + removed + downloaded > 0
    }

    /** 登录态判定：本地存了用户名且站点还有会话 Cookie */
    fun isLoggedIn(): Boolean {
        val ctx = io.github.starchaser.jmclient.data.net.JmHttp.appContext ?: return false
        val hasCookies = JmSession.hasSessionCookie(io.github.starchaser.jmclient.data.net.JmHttp.activeMirror)
        if (!hasCookies) return false
        // 用户名不是登录凭证；WebView 可能先确认 Cookie，再异步补全资料
        return io.github.starchaser.jmclient.data.net.SessionStore.state.value.loggedIn || hasCookies
    }

    /**
     * 登录成功后的完整同步。
     *
     * 顺序：先推本地待同步项 → 再拉云端做合并。
     * 先推后拉是为了让「未登录时收藏的」能进云端，
     * 避免拉云端时被误判成「云端已删」。
     */
    suspend fun syncAll(): Result = withContext(Dispatchers.IO) {
        if (!isLoggedIn()) {
            return@withContext Result(ok = false, message = "未登录，收藏仅保存在本机")
        }

        var uploaded = 0
        var removed = 0
        var downloaded = 0
        var failed = 0

        // ── 第一步：推送本地待同步项 ──
        val local = store.favorites()
        for (item in local) {
            when (item.syncState) {
                SyncState.PENDING_UPLOAD, SyncState.LOCAL_ONLY -> {
                    val ok = runCatching { account.addFavorite(item.id) }.getOrDefault(false)
                    if (ok) {
                        store.updateSyncState(item.id, SyncState.SYNCED)
                        uploaded++
                    } else {
                        // 推送失败保留原状态，下次重试；LOCAL_ONLY 升级成 PENDING_UPLOAD 以便重试
                        if (item.syncState == SyncState.LOCAL_ONLY) {
                            store.updateSyncState(item.id, SyncState.PENDING_UPLOAD)
                        }
                        failed++
                    }
                }

                SyncState.PENDING_REMOVE -> {
                    val ok = runCatching { account.removeFavorite(item.id) }.getOrDefault(false)
                    if (ok) {
                        store.removeFavorite(item.id)
                        removed++
                    } else {
                        failed++
                    }
                }

                SyncState.SYNCED -> Unit
            }
        }

        // ── 第二步：拉云端收藏 ──
        val remoteResult = runCatching { fetchAllRemoteFavorites() }
        val remote = remoteResult.getOrNull()
        if (remote == null) {
            val err = remoteResult.exceptionOrNull()
            val reason = when (err) {
                is io.github.starchaser.jmclient.data.repo.RepoException -> err.error.message
                is io.github.starchaser.jmclient.data.net.SiteHttp.HttpSignal -> "HTTP ${err.code}"
                null -> "未知"
                else -> err.javaClass.simpleName
            }
            android.util.Log.w("SyncErr", "remote favorites failed: $reason", err)
            return@withContext Result(
                ok = false,
                uploaded = uploaded,
                removed = removed,
                failed = failed,
                message = "云端收藏拉取失败（$reason），本地未改动",
            )
        }

        // 本地存在已同步收藏而云端突然为空，必须视为可疑结果，避免错误页/旧会话造成误删。
        val localBeforeMerge = store.favorites()
        if (remote.isEmpty() && localBeforeMerge.any { it.syncState == SyncState.SYNCED }) {
            return@withContext Result(
                ok = false,
                uploaded = uploaded,
                removed = removed,
                failed = failed + 1,
                message = "云端收藏返回空列表，已保留本地数据，请重试",
            )
        }

        // ── 第三步：合并 ──
        val remoteById = remote.associateBy { it.id }
        val current = store.favorites()
        val merged = mutableListOf<Album>()
        val seen = mutableSetOf<String>()

        // 先按本地顺序保留（用户看到的顺序不乱）
        for (item in current) {
            seen += item.id
            val cloud = remoteById[item.id]
            when {
                // 待删且云端已没有 → 删本地
                item.syncState == SyncState.PENDING_REMOVE && cloud == null -> {
                    removed++
                }
                // 待删但云端还在 → 保留待删状态，下次重试
                item.syncState == SyncState.PENDING_REMOVE -> {
                    merged += item
                }
                // 云端有 → 云端为准，标 SYNCED
                cloud != null -> {
                    merged += cloud.copy(
                        // 本地分组信息优先保留（folderId 是本机概念）
                        folderId = item.folderId ?: cloud.folderId,
                        syncState = SyncState.SYNCED,
                    )
                }
                // 云端没有，但本地刚推送成功 → 保留
                item.syncState == SyncState.SYNCED -> {
                    // 云端已删：同步本地删除
                }
                // 云端没有，本地待上传/未登录收藏（推送失败的）→ 保留等重试
                else -> {
                    merged += item
                }
            }
        }

        // 云端有、本地无 → 补进来
        for (cloud in remote) {
            if (cloud.id in seen) continue
            merged += cloud.copy(syncState = SyncState.SYNCED)
            downloaded++
        }

        // B3 云端文件夹只读映射（只读拉取非默认文件夹，把云端分组名写到本地分组字段）
        runCatching {
            val (_, cloudFolders) = account.favorites(folderId = "0", page = 1)
            val folderLabels = mutableMapOf<String, String>()
            cloudFolders.filter { it.id != "0" && it.name.isNotBlank() }.take(8).forEach { folder ->
                val label = "云端·" + folder.name.trim().take(12)
                folderLabels[folder.id] = label
                val (inFolder, _) = account.favorites(folderId = folder.id, page = 1)
                val idsIn = inFolder.map { it.id }.toSet()
                for (i in merged.indices) {
                    if (merged[i].id in idsIn) merged[i] = merged[i].copy(folderId = label)
                }
            }
        }

        store.replaceFavorites(merged)

        val msg = buildString {
            append("同步完成")
            if (uploaded > 0) append("，上传 $uploaded 条")
            if (downloaded > 0) append("，下载 $downloaded 条")
            if (removed > 0) append("，移除 $removed 条")
            if (failed > 0) append("，$failed 条失败待重试")
        }
        Result(
            ok = failed == 0,
            uploaded = uploaded,
            removed = removed,
            downloaded = downloaded,
            failed = failed,
            message = msg,
        )
    }

    /**
     * 拉全量云端收藏（翻页）。
     *
     * 站点每页条数不定，翻到空页为止；上限 20 页防止死循环。
     */
    private suspend fun fetchAllRemoteFavorites(): List<Album> {
        val all = mutableListOf<Album>()
        val seen = mutableSetOf<String>()
        var page = 1
        while (page <= MAX_FAVORITE_PAGES) {
            val (albums, _) = account.favorites(folderId = "0", page = page)
            val fresh = albums.filter { it.id !in seen }
            if (albums.isEmpty()) break
            fresh.forEach { seen += it.id }
            all += fresh
            // 本页没有新条目说明已经翻到底
            if (fresh.isEmpty()) break
            page++
        }
        return all
    }

    /** B4 追更检测：对比收藏作品上次记录的话数，返回有更新的作品列表（只读拉取，不改网站数据） */
    suspend fun checkNewChapters(): List<Pair<Album, Int>> = withContext(Dispatchers.IO) {
        val ctx = io.github.starchaser.jmclient.data.net.JmHttp.appContext ?: return@withContext emptyList()
        val prefs = ctx.getSharedPreferences("jm_track_new", android.content.Context.MODE_PRIVATE)
        val favs = store.visibleFavorites().take(30)
        val updates = mutableListOf<Pair<Album, Int>>()
        for (alb in favs) {
            val d = runCatching { account.chapterCountById(alb.id) }.getOrNull() ?: continue
            val key = "cnt_${alb.id}"
            val prev = prefs.getInt(key, -1)
            val nowCount = d.album.chapterCount
            prefs.edit().putInt(key, nowCount).apply()
            if (prev in 1 until nowCount) {
                updates.add(alb.copy(chapterCount = nowCount) to (nowCount - prev))
            }
        }
        updates
    }

    companion object {
        private const val MAX_FAVORITE_PAGES = 20
    }
}
