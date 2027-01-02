package io.github.starchaser.jmclient.data.store

import android.content.Context
import android.content.SharedPreferences
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.SyncState
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** 收藏、历史、搜索记录、阅读进度的本地存储。用 SharedPreferences + JSON，避免引入数据库层。 */
class LocalStore(context: Context) {

    private val contextRef = context.applicationContext

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("jm_local", Context.MODE_PRIVATE)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val CURRENT_AGREEMENT_VERSION: Int = 1

    init {
        // 主线程只做轻量布尔写入，不触发全表 JSON 反序列化（避免启动 ANR）
        if (!sp.getBoolean(KEY_MIGRATED_27_1, false)) {
            sp.edit().putInt(KEY_READER_MODE, 1).putBoolean(KEY_MIGRATED_27_1, true).apply()
        }
        io.github.starchaser.jmclient.data.net.SessionStore.initialize(context)
        // LibraryStore 由 AppRoot 启动后在后台 IO 协程异步初始化，绝不在主线程同步反序列化全表
    }

    // ---------- 收藏 ----------
    fun favorites(): List<Album> = readAlbums(KEY_FAV).map(::sanitizeLegacyRecord)

    private fun sanitizeLegacyRecord(a: Album): Album {
        val cleanedCover = a.cover?.let { c ->
            var out = c
                .replace("https://18comic.vipmedia/", "https://cdn-msp.18comic.vip/media/")
                .replace("https://18comic.vip/media/", "https://cdn-msp.18comic.vip/media/")
                .replace("http://18comic.vip/media/", "https://cdn-msp.18comic.vip/media/")
            out = out.replace(Regex("""[?&](?:v|u)=$"""), "")
            if (out.endsWith("?")) out = out.dropLast(1)
            out
        }
        val once = org.jsoup.parser.Parser.unescapeEntities(a.title, true)
        val cleanedTitle = org.jsoup.parser.Parser.unescapeEntities(once, true)
        return if (cleanedCover != a.cover || cleanedTitle != a.title) a.copy(cover = cleanedCover, title = cleanedTitle) else a
    }


    fun isFavorite(id: String): Boolean = favorites().any { it.id == id }

    /**
     * 切换收藏。
     *
     * 1.2 起带同步状态（REQ-05）：
     *  - 未登录：新增记 LOCAL_ONLY，取消直接删（云端本来就没有）；
     *  - 已登录：新增记 PENDING_UPLOAD，取消记 PENDING_REMOVE（保留条目等推送删除），
     *    由 SyncEngine 推送后改成 SYNCED 或移除。
     *
     * @param loggedIn 当前是否已登录站点账号
     * @return true = 已收藏，false = 已取消
     */
    fun toggleFavorite(album: Album, loggedIn: Boolean = false): Boolean {
        val list = favorites().toMutableList()
        val idx = list.indexOfFirst { it.id == album.id }
        return if (idx >= 0) {
            val old = list[idx]
            if (loggedIn && old.syncState != SyncState.LOCAL_ONLY) {
                // 云端有这条：不能直接删，标记待删，等同步时推 removeFavorite
                list[idx] = old.copy(syncState = SyncState.PENDING_REMOVE)
            } else {
                // 云端没有：直接本地删
                list.removeAt(idx)
            }
            writeAlbums(KEY_FAV, list)
            false
        } else {
            list.add(
                0,
                album.copy(
                    syncState = if (loggedIn) SyncState.PENDING_UPLOAD else SyncState.LOCAL_ONLY,
                ),
            )
            writeAlbums(KEY_FAV, list)
            true
        }
    }

    /**
     * 用户可见的收藏（排除「待删除」的）。
     * 待删除条目仍留在存储里，等同步时推送 removeFavorite。
     */
    fun visibleFavorites(): List<Album> =
        favorites().filter { it.syncState != SyncState.PENDING_REMOVE }

    fun visibleFavoriteCount(): Int = visibleFavorites().size

    /** 待同步的条目（上传 + 删除），给书架页显示「N 条待同步」 */
    fun pendingSyncCount(): Int {
        val all = favorites()
        return all.count { it.syncState == SyncState.PENDING_UPLOAD } +
            if (customFoldersLoggedIn()) all.count { it.syncState == SyncState.PENDING_REMOVE } else 0
    }

    private fun customFoldersLoggedIn(): Boolean =
        io.github.starchaser.jmclient.data.net.JmSession.savedName(
            contextRef.applicationContext
        )?.isNotBlank() == true

    /** 整体替换收藏列表（同步完成后调用） */
    fun replaceFavorites(list: List<Album>) = writeAlbums(KEY_FAV, list)

    /** 改单条收藏的同步状态；id 不存在时静默忽略 */
    fun updateSyncState(albumId: String, state: SyncState) {
        val list = favorites()
        val idx = list.indexOfFirst { it.id == albumId }
        if (idx < 0) return
        val mutable = list.toMutableList()
        mutable[idx] = mutable[idx].copy(syncState = state)
        writeAlbums(KEY_FAV, mutable)
    }

    /** 同步时移除某条（云端已删 / 待删推送成功） */
    fun removeFavorite(albumId: String) {
        writeAlbums(KEY_FAV, favorites().filterNot { it.id == albumId })
    }

    // ---------- 历史 ----------
    fun history(): List<Album> = readAlbums(KEY_HIS)
        .filterNot { it.title.trim().startsWith("?") } // 过滤曾误入库的排序链接
        .map(::sanitizeLegacyRecord)

    fun recordHistory(album: Album) {
        upsertHistory(album, moveToFront = true)
        val now = System.currentTimeMillis()
        val spMap = sp.all.filterKeys { it.startsWith("hist_ts_") }.mapNotNull { (k, v) -> (v as? Long)?.let { k.removePrefix("hist_ts_") to it } }.toMap().toMutableMap()
        spMap[album.id] = now
        // 清理已不在历史列表的孤儿时间戳
        val validIds = history().map { it.id }.toSet()
        val e = sp.edit()
        spMap.filterKeys { it !in validIds }.keys.forEach { e.remove("hist_ts_$it") }
        e.putLong("hist_ts_${album.id}", now).apply()
    }

    fun historyTimestamp(albumId: String): Long = sp.getLong("hist_ts_$albumId", 0L)

    // ---------- 标签屏蔽（D1）：用户自己添加，默认空列表 ----------

    fun blockedTags(): Set<String> = sp.getStringSet(KEY_BLOCKED_TAGS, emptySet()) ?: emptySet()

    fun addBlockedTag(tag: String) {
        val clean = tag.trim().removePrefix("#")
        if (clean.isBlank()) return
        val set = blockedTags().toMutableSet().apply { add(clean) }
        sp.edit().putStringSet(KEY_BLOCKED_TAGS, set).apply()
    }

    fun removeBlockedTag(tag: String) {
        val set = blockedTags().toMutableSet().apply { remove(tag) }
        sp.edit().putStringSet(KEY_BLOCKED_TAGS, set).apply()
    }

    fun isBlockedAlbum(album: Album): Boolean {
        val blocked = blockedTags()
        if (blocked.isEmpty()) return false
        val text = album.tags.joinToString(" ") + " " + album.title + " " + (album.author ?: "")
        return blocked.any { b -> b.isNotBlank() && text.contains(b, ignoreCase = true) }
    }

    fun filterBlocked(list: List<Album>): List<Album> = list.filterNot { isBlockedAlbum(it) }

    // ---------- 首页模块自定义（D4） ----------

    /** 返回启用的分组 key 顺序，例如 ["latest","mv-t","mv-w","mv-m","tf-a","mv-a"] */
    fun homeSectionOrder(): List<String> {
        val default = listOf("latest", "mv-t", "mv-w", "mv-m", "tf-a", "mv-a")
        val raw = sp.getString(KEY_HOME_ORDER, "") ?: ""
        if (raw.isBlank()) return default
        val parts = raw.split(",").filter { it in default }
        return (parts + default.filter { it !in parts })
    }

    fun homeHiddenSections(): Set<String> =
        sp.getStringSet(KEY_HOME_HIDDEN, emptySet()) ?: emptySet()

    fun setHomeHiddenSections(hidden: Set<String>) {
        sp.edit().putStringSet(KEY_HOME_HIDDEN, hidden).apply()
    }

    fun moveHomeSection(key: String, up: Boolean) {
        val order = homeSectionOrder().toMutableList()
        val idx = order.indexOf(key)
        if (idx < 0) return
        val target = if (up) idx - 1 else idx + 1
        if (target !in order.indices) return
        order[idx] = order[target]; order[target] = key
        sp.edit().putString(KEY_HOME_ORDER, order.joinToString(",")).apply()
    }

    fun upsertHistory(album: Album, moveToFront: Boolean = false) {
        val existing = history().firstOrNull { it.id == album.id }
        val merged = if (existing == null) album else album.copy(
            title = if (isPlaceholderTitle(album.title)) existing.title else album.title,
            author = album.author ?: existing.author,
            cover = if (!album.cover.isNullOrBlank()) album.cover else existing.cover,
            tags = album.tags.ifEmpty { existing.tags },
            tagItems = album.tagItems.ifEmpty { existing.tagItems },
            description = album.description ?: existing.description,
            chapterCount = if (album.chapterCount > 0) album.chapterCount else existing.chapterCount,
            updateText = album.updateText ?: existing.updateText,
            category = album.category ?: existing.category,
            categoryColor = album.categoryColor ?: existing.categoryColor,
        )
        if (existing == merged && !moveToFront) return
        val list = history().filterNot { it.id == album.id }.toMutableList()
        if (moveToFront || existing == null) list.add(0, merged) else {
            val originalIndex = history().indexOfFirst { it.id == album.id }.coerceAtLeast(0)
            list.add(originalIndex.coerceAtMost(list.size), merged)
        }
        if (list.size > 200) list.subList(200, list.size).clear()
        writeAlbums(KEY_HIS, list)
    }

    fun isPlaceholderTitle(title: String): Boolean {
        val t = title.trim()
        return t.isBlank() || t.startsWith("?") || t == "未命名" || t == "暂无标题" ||
            t.startsWith("敘述：") || t.startsWith("叙述：") ||
            t.matches(Regex("""^\d{2,8}$""")) || t.matches(Regex("""^JM\d+$""", RegexOption.IGNORE_CASE))
    }

    /** 用云端/本地合并结果覆盖历史顺序，不改动其它键 */
    fun replaceHistoryPreservingOrder(list: List<Album>) {
        val dedup = list.distinctBy { it.id }.take(200)
        writeAlbums(KEY_HIS, dedup)
    }

    fun clearHistory() {
        val e = sp.edit().remove(KEY_HIS)
        sp.all.keys.filter { it.startsWith("hist_ts_") }.forEach { e.remove(it) }
        e.apply()
        LibraryStore.publish()
    }

    // ---------- 阅读进度 ----------
    /**
     * 异步保存进度。
     * 原来每次翻页都在主线程做 JSON 序列化，会掉帧；
     * 这里丢到 IO 线程。
     */
    fun saveProgressAsync(albumId: String, chapterId: String, chapterName: String, page: Int) {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            saveProgress(albumId, chapterId, chapterName, page)
        }
    }

    fun saveProgress(albumId: String, chapterId: String, chapterName: String, page: Int) {
        sp.edit()
            .putString("$P_PROGRESS$albumId", "$chapterId\u0001$chapterName\u0001$page")
            .apply()
    }

    fun progress(albumId: String): Triple<String, String, Int>? {
        val raw = sp.getString("$P_PROGRESS$albumId", null) ?: return null
        val parts = raw.split('\u0001')
        if (parts.size < 3) return null
        return Triple(parts[0], parts[1], parts[2].toIntOrNull() ?: 0)
    }

    fun allProgress(): Map<String, Triple<String, String, Int>> {
        return sp.all.entries
            .filter { it.key.startsWith(P_PROGRESS) && it.value is String }
            .mapNotNull { e ->
                val parts = (e.value as String).split('\u0001')
                if (parts.size < 3) null
                else e.key.removePrefix(P_PROGRESS) to
                    Triple(parts[0], parts[1], parts[2].toIntOrNull() ?: 0)
            }
            .toMap()
    }

    // ---------- 搜索历史 ----------
    fun searchHistory(): List<String> {
        val raw = sp.getString(KEY_SEARCH, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    fun addSearch(keyword: String) {
        if (keyword.isBlank()) return
        val list = searchHistory().filterNot { it.equals(keyword, ignoreCase = true) }.toMutableList()
        list.add(0, keyword)
        if (list.size > 20) list.subList(20, list.size).clear()
        sp.edit().putString(KEY_SEARCH, json.encodeToString(list)).apply()
    }

    fun clearSearch() = sp.edit().remove(KEY_SEARCH).apply()

    /** 删除单条搜索记录（官方 App 搜索页每行右侧的删除按钮） */
    fun removeSearch(keyword: String) {
        val list = searchHistory().filterNot { it.equals(keyword, ignoreCase = true) }
        if (list.isEmpty()) {
            sp.edit().remove(KEY_SEARCH).apply()
        } else {
            sp.edit().putString(KEY_SEARCH, json.encodeToString(list)).apply()
        }
    }

    var lastAnnouncementKey: String
        get() = sp.getString(KEY_LAST_ANNOUNCEMENT, "") ?: ""
        set(v) = sp.edit().putString(KEY_LAST_ANNOUNCEMENT, v).apply()

    // ---------- 用户协议与隐私统计 ----------

    var agreementAcceptedVersion: Int
        get() = sp.getInt(KEY_AGREEMENT_VER, 0)
        set(v) = sp.edit().putInt(KEY_AGREEMENT_VER, v).apply()

    var agreementAcceptedAt: Long
        get() = sp.getLong(KEY_AGREEMENT_TS, 0L)
        set(v) = sp.edit().putLong(KEY_AGREEMENT_TS, v).apply()

    /** 匿名启动统计默认开启；用户关闭后立即停止发送 */
    var anonymousStatsEnabled: Boolean
        get() = sp.getBoolean(KEY_ANON_STATS, true)
        set(v) = sp.edit().putBoolean(KEY_ANON_STATS, v).apply()

    var minAgreementVersionRemote: Int
        get() = sp.getInt(KEY_MIN_AGREEMENT_REMOTE, 1)
        set(v) = sp.edit().putInt(KEY_MIN_AGREEMENT_REMOTE, v.coerceAtLeast(1)).apply()

    val effectiveAgreementVersion: Int
        get() = maxOf(CURRENT_AGREEMENT_VERSION, minAgreementVersionRemote)

    fun agreementRequired(): Boolean = agreementAcceptedVersion < effectiveAgreementVersion

    fun likedCommentIds(): Set<String> = sp.getStringSet(KEY_LIKED_COMMENTS, emptySet()) ?: emptySet()
    fun setCommentLiked(commentId: String, liked: Boolean) {
        val cur = likedCommentIds().toMutableSet()
        if (liked) cur.add(commentId) else cur.remove(commentId)
        sp.edit().putStringSet(KEY_LIKED_COMMENTS, cur).apply()
    }

    /** 已弹过窗的公告/推广 ID 集合（持久化 Set） */
    fun dismissedAnnouncementIds(): Set<String> =
        sp.getStringSet(KEY_DISMISSED_ANN, emptySet()) ?: emptySet()

    fun markAnnouncementDismissed(id: String) {
        val cur = dismissedAnnouncementIds().toMutableSet()
        cur.add(id)
        // 上限 200 防无限膨胀
        val trimmed = if (cur.size > 200) cur.toList().takeLast(150).toSet() else cur
        sp.edit().putStringSet(KEY_DISMISSED_ANN, trimmed).apply()
    }

    fun dismissedPromoIds(): Set<String> =
        sp.getStringSet(KEY_DISMISSED_PROMO, emptySet()) ?: emptySet()

    fun markPromoDismissed(id: String) {
        val cur = dismissedPromoIds().toMutableSet()
        cur.add(id)
        sp.edit().putStringSet(KEY_DISMISSED_PROMO, cur).apply()
    }

    // ---------- 设置 ----------
    var themeMode: Int
        get() = sp.getInt(KEY_THEME, 0)
        set(v) = sp.edit().putInt(KEY_THEME, v).apply()

    /** 分类页筛选区是否收起（收起后只留类型/排序/时间三行，内容区更大） */
    var categoryFiltersCollapsed: Boolean
        get() = sp.getBoolean(KEY_CAT_COLLAPSED, false)
        set(v) = sp.edit().putBoolean(KEY_CAT_COLLAPSED, v).apply()

    /** 固定品牌琥珀主题，不随壁纸动态取色（避免偏蓝/偏绿丢失品牌识别） */
    var dynamicColor: Boolean
        get() = false
        @Suppress("UNUSED_PARAMETER")
        set(v) {}

    var readerMode: Int // 0=左右翻页 1=上下连续长条（27.1 起默认）
        get() = sp.getInt(KEY_READER_MODE, 1)
        set(v) = sp.edit().putInt(KEY_READER_MODE, v).apply()

    /** 减少动画：开启后共享元素转场、弹簧缩放全部降级为短淡入 */
    var reduceMotion: Boolean
        get() = sp.getBoolean(KEY_REDUCE_MOTION, false)
        set(v) = sp.edit().putBoolean(KEY_REDUCE_MOTION, v).apply()

    /**
     * 27.1 一次性阅读模式迁移：按方案定稿，老用户升级统一默认上下长条（只执行一次，之后用户手动改左右不会被覆盖）。
     */
    fun applyMigration27_1() { /* 已在 init 轻量执行 */ }

    var readerBackground: Int // 0=纸白 1=米黄 2=深灰 3=纯黑
        get() = sp.getInt(KEY_READER_BG, 2)
        set(v) = sp.edit().putInt(KEY_READER_BG, v).apply()

    var mirror: String
        get() = sp.getString(KEY_MIRROR, "") ?: ""
        set(v) = sp.edit().putString(KEY_MIRROR, v).apply()

    // ---------- 缓存 ----------

    /** 缓存档位序号，对应 CacheTier.ordinal */
    var cacheTier: Int
        get() = sp.getInt(KEY_CACHE_TIER, 0)
        set(v) = sp.edit().putInt(KEY_CACHE_TIER, v).apply()

    /** 页面磁盘缓存总开关 */
    var cacheEnabled: Boolean
        get() = sp.getBoolean(KEY_CACHE_ON, true)
        set(v) = sp.edit().putBoolean(KEY_CACHE_ON, v).apply()

    // ---------- 阅读 ----------

    /** 分类/列表网格列数 2..4，默认 3 */
    var gridColumns: Int
        get() = sp.getInt(KEY_GRID_COLUMNS, 3).coerceIn(2, 4)
        set(v) = sp.edit().putInt(KEY_GRID_COLUMNS, v.coerceIn(2, 4)).apply()

    /** 0=标清 1=高清 2=原图。默认标清，长图省内存 */
    var imageQuality: Int
        get() = sp.getInt(KEY_IMG_QUALITY, 0)
        set(v) = sp.edit().putInt(KEY_IMG_QUALITY, v).apply()

    /** 提前预载下一章。默认开 */
    var preloadNextChapter: Boolean
        get() = sp.getBoolean(KEY_PRELOAD, true)
        set(v) = sp.edit().putBoolean(KEY_PRELOAD, v).apply()

    /** 阅读时保持屏幕常亮。默认开 */
    var keepScreenOn: Boolean
        get() = sp.getBoolean(KEY_KEEP_ON, true)
        set(v) = sp.edit().putBoolean(KEY_KEEP_ON, v).apply()

    /** 双指点击保存当前页到相册。默认关（防误触），可在阅读设置里打开 */
    var twoFingerSaveEnabled: Boolean
        get() = sp.getBoolean(KEY_TWO_FINGER_SAVE, false)
        set(v) = sp.edit().putBoolean(KEY_TWO_FINGER_SAVE, v).apply()

    // ---------- 下载 ----------

    /** 只在 Wi-Fi 下载。默认开，避免走流量 */
    var wifiOnlyDownload: Boolean
        get() = sp.getBoolean(KEY_WIFI_ONLY, true)
        set(v) = sp.edit().putBoolean(KEY_WIFI_ONLY, v).apply()

    /** 同时下载的章节数 1..4 */
    var downloadParallel: Int
        get() = sp.getInt(KEY_DL_PARALLEL, 2).coerceIn(1, 4)
        set(v) = sp.edit().putInt(KEY_DL_PARALLEL, v.coerceIn(1, 4)).apply()

    // ---------- 首页模块 ----------

    /** 首页要显示的分组标题，逗号分隔。空串表示全部 */
    var homeSections: String
        get() = sp.getString(KEY_HOME_SECTIONS, "") ?: ""
        set(v) = sp.edit().putString(KEY_HOME_SECTIONS, v).apply()

    // ---------- 更新 ----------

    /** 启动时自动检查更新。默认开 */
    var autoCheckUpdate: Boolean
        get() = sp.getBoolean(KEY_AUTO_UPDATE, true)
        set(v) = sp.edit().putBoolean(KEY_AUTO_UPDATE, v).apply()

    /** 上次检查更新的时间戳，毫秒。用来做 6 小时节流 */
    var lastUpdateCheck: Long
        get() = sp.getLong(KEY_LAST_CHECK, 0L)
        set(v) = sp.edit().putLong(KEY_LAST_CHECK, v).apply()

    /** 已经提示过、用户选择「稍后」的版本号，避免每次启动都弹 */
    var dismissedVersion: Int
        get() = sp.getInt(KEY_DISMISSED_VER, 0)
        set(v) = sp.edit().putInt(KEY_DISMISSED_VER, v).apply()

    /** 通知列表 JSON，最多 100 条 */
    var notificationsJson: String
        get() = sp.getString(KEY_NOTIFICATIONS, "") ?: ""
        set(v) = sp.edit().putString(KEY_NOTIFICATIONS, v).apply()

    // ---------- 下载 ----------
    fun downloads(): List<io.github.starchaser.jmclient.data.model.DownloadTask> {
        val raw = sp.getString(KEY_DOWNLOAD, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<io.github.starchaser.jmclient.data.model.DownloadTask>>(raw)
        }.getOrDefault(emptyList())
    }

    fun addDownload(task: io.github.starchaser.jmclient.data.model.DownloadTask) {
        val list = downloads().filterNot { it.chapterId == task.chapterId }.toMutableList()
        list.add(0, task)
        writeDownloads(list)
    }

    fun updateDownload(chapterId: String, transform: (io.github.starchaser.jmclient.data.model.DownloadTask) -> io.github.starchaser.jmclient.data.model.DownloadTask) {
        val list = downloads().map { if (it.chapterId == chapterId) transform(it) else it }
        writeDownloads(list)
    }

    fun removeDownload(chapterId: String) {
        writeDownloads(downloads().filterNot { it.chapterId == chapterId })
    }

    private fun writeDownloads(list: List<io.github.starchaser.jmclient.data.model.DownloadTask>) {
        val encoded = json.encodeToString(list)
        if (sp.getString(KEY_DOWNLOAD, null) == encoded) return
        sp.edit().putString(KEY_DOWNLOAD, encoded).apply()
        LibraryStore.publish()
    }

    // ---------- 评论草稿 ----------
    fun commentDraft(albumId: String): String = sp.getString("$P_DRAFT$albumId", "") ?: ""

    fun saveCommentDraft(albumId: String, text: String) {
        sp.edit().putString("$P_DRAFT$albumId", text).apply()
    }

    fun clearCommentDraft(albumId: String) {
        sp.edit().remove("$P_DRAFT$albumId").apply()
    }

    // ---------- 收藏分组 ----------
    fun setFavoriteFolder(albumId: String, folderId: String) {
        val list = favorites().map { if (it.id == albumId) it.copy(folderId = folderId) else it }
        writeAlbums(KEY_FAV, list)
    }

    fun favoritesIn(folderId: String): List<Album> {
        val visible = visibleFavorites()
        return when (folderId) {
            "0" -> visible
            "default" -> visible.filter { it.folderId.isNullOrBlank() }
            else -> visible.filter { it.folderId == folderId }
        }
    }

    // ---------- 收藏分组管理（FEAT-01） ----------

    /** 全部分组名（不含「默认分组」，默认分组恒存在 id="0"） */
    fun customFolders(): List<String> {
        val raw = sp.getString(KEY_CUSTOM_FOLDERS, "") ?: ""
        val local = if (raw.isBlank()) emptyList() else runCatching {
            json.decodeFromString<List<String>>(raw).filter { it.isNotBlank() }.distinct()
        }.getOrDefault(emptyList())
        // 合并云端同步下来的分组标签
        val cloudLabels = visibleFavorites().mapNotNull { it.folderId }.filter { it.startsWith("云端·") }.distinct()
        return (local + cloudLabels).distinct()
    }

    fun createFolder(name: String) {
        val clean = name.trim().take(20)
        if (clean.isBlank() || clean == "默认分组") return
        val list = customFolders().toMutableList()
        if (clean !in list) {
            list.add(clean)
            saveFolders(list)
        }
    }

    fun renameFolder(oldName: String, newName: String) {
        val clean = newName.trim().take(20)
        if (oldName.isBlank() || clean.isBlank()) return
        val list = customFolders().toMutableList()
        val idx = list.indexOf(oldName)
        if (idx >= 0 && clean !in list) {
            list[idx] = clean
            saveFolders(list)
            // 迁移该分组下所有收藏的 folderId
            val updated = favorites().map {
                if (it.folderId == oldName) it.copy(folderId = clean) else it
            }
            writeAlbums(KEY_FAV, updated)
        }
    }

    fun deleteFolder(name: String) {
        if (name.isBlank()) return
        saveFolders(customFolders().filterNot { it == name })
        // 删除分组时，该分组内的收藏回到默认分组（不删除收藏本身）
        val updated = favorites().map {
            if (it.folderId == name) it.copy(folderId = null) else it
        }
        writeAlbums(KEY_FAV, updated)
    }

    /** 设置收藏所在分组：folderId 为 null 表示默认分组 */
    fun assignFavoriteToFolder(albumId: String, folderName: String?) {
        val updated = favorites().map {
            if (it.id == albumId) it.copy(folderId = folderName) else it
        }
        writeAlbums(KEY_FAV, updated)
    }

    private fun saveFolders(list: List<String>) {
        sp.edit().putString(KEY_CUSTOM_FOLDERS, json.encodeToString(list)).apply()
    }

    // ---------- 内部 ----------
    // 内存缓存：相同 SharedPreferences 原始字符串不重复反序列化（冷启动与列表重组提速）
    @Volatile private var favCacheRaw: String? = null
    @Volatile private var favCacheVal: List<Album> = emptyList()
    @Volatile private var hisCacheRaw: String? = null
    @Volatile private var hisCacheVal: List<Album> = emptyList()

    private fun readAlbums(key: String): List<Album> {
        val raw = sp.getString(key, null)
        if (raw.isNullOrEmpty()) return emptyList()
        if (key == KEY_FAV) {
            if (raw == favCacheRaw) return favCacheVal
            val v = runCatching { json.decodeFromString<List<Album>>(raw) }.getOrDefault(emptyList())
            favCacheRaw = raw; favCacheVal = v
            return v
        }
        if (key == KEY_HIS) {
            if (raw == hisCacheRaw) return hisCacheVal
            val v = runCatching { json.decodeFromString<List<Album>>(raw) }.getOrDefault(emptyList())
            hisCacheRaw = raw; hisCacheVal = v
            return v
        }
        return runCatching { json.decodeFromString<List<Album>>(raw) }.getOrDefault(emptyList())
    }

    private fun writeAlbums(key: String, list: List<Album>) {
        val encoded = json.encodeToString(list)
        if (sp.getString(key, null) == encoded) return
        sp.edit().putString(key, encoded).apply()
        LibraryStore.publish()
    }

    companion object {
        private const val KEY_FAV = "favorites"
        private const val KEY_HIS = "history"
        private const val KEY_SEARCH = "search_history"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_DYNAMIC = "dynamic_color"
        private const val KEY_READER_MODE = "reader_mode"
        private const val KEY_READER_BG = "reader_bg"
        private const val KEY_MIRROR = "mirror"
        private const val P_PROGRESS = "progress_"
        private const val P_DRAFT = "draft_"
        private const val KEY_DOWNLOAD = "downloads"
        private const val KEY_CAT_COLLAPSED = "category_filters_collapsed"
        private const val KEY_CACHE_TIER = "cache_tier"
        private const val KEY_CACHE_ON = "cache_enabled"
        private const val KEY_GRID_COLUMNS = "grid_columns"
        private const val KEY_IMG_QUALITY = "image_quality"
        private const val KEY_PRELOAD = "preload_next_chapter"
        private const val KEY_KEEP_ON = "keep_screen_on"
        private const val KEY_TWO_FINGER_SAVE = "reader_two_finger_save"
        private const val KEY_WIFI_ONLY = "wifi_only_download"
        private const val KEY_DL_PARALLEL = "download_parallel"
        private const val KEY_HOME_SECTIONS = "home_sections"
        private const val KEY_AUTO_UPDATE = "auto_check_update"
        private const val KEY_LAST_CHECK = "last_update_check"
        private const val KEY_DISMISSED_VER = "dismissed_version"
        private const val KEY_NOTIFICATIONS = "notifications"
        private const val KEY_CUSTOM_FOLDERS = "custom_folders"
        private const val KEY_LAST_ANNOUNCEMENT = "last_announcement_key"
        private const val KEY_AGREEMENT_VER = "agreement_accepted_version"
        private const val KEY_AGREEMENT_TS = "agreement_accepted_at"
        private const val KEY_ANON_STATS = "anonymous_stats_enabled"
        private const val KEY_MIN_AGREEMENT_REMOTE = "min_agreement_version_remote"
        private const val KEY_DISMISSED_ANN = "dismissed_announcement_ids"
        private const val KEY_DISMISSED_PROMO = "dismissed_promo_ids"
        private const val KEY_REDUCE_MOTION = "reduce_motion"
        private const val KEY_MIGRATED_27_1 = "reader_mode_migrated_27_1"
        private const val KEY_LIKED_COMMENTS = "liked_comment_ids"
        private const val KEY_BLOCKED_TAGS = "blocked_tags"
        private const val KEY_HOME_ORDER = "home_section_order"
        private const val KEY_HOME_HIDDEN = "home_hidden_sections"
    }
}
