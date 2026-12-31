package io.github.starchaser.jmclient.data.remote

import io.github.starchaser.jmclient.data.store.LocalStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * 通知中心（StateFlow 实时驱动）。
 *
 * 去重铁律：同 id 已存在时只做 upsert 内容合并，**保留原 read 状态、原时间戳和原列表位置**，
 * 绝不删除后重插到第 0 位（这是旧版每次开 App 小红点反复出现、旧公告顶到最上面的根因）。
 */
@Serializable
data class AppNotification(
    val id: String,
    val title: String,
    val content: String,
    val link: String = "",
    val timestamp: Long,
    val read: Boolean = false,
    /** announcement / update / promo / web */
    val type: String = "announcement",
    val versionCode: Int = 0,
    /** info / important / urgent */
    val level: String = "info",
)

class NotificationCenter(private val store: LocalStore) {

    private val json = Json { ignoreUnknownKeys = true }

    private val _items = MutableStateFlow(readFromDisk())
    val items: StateFlow<List<AppNotification>> = _items.asStateFlow()

    val unreadCount: Int get() = _items.value.count { !it.read }

    private fun readFromDisk(): List<AppNotification> {
        val raw = store.notificationsJson
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<AppNotification>>(raw)
        }.getOrDefault(emptyList()).sortedByDescending { it.timestamp }
    }

    private fun persist(list: List<AppNotification>) {
        store.notificationsJson = json.encodeToString(list)
        _items.value = list.sortedByDescending { it.timestamp }
    }

    fun notifications(): List<AppNotification> = _items.value

    /**
     * Upsert 写入：同 id 已存在 → 保留 read 与原始 timestamp，原地更新内容与未读以外的字段，不置顶；
     * 不存在 → 作为新未读通知插到最上方。
     */
    fun addOrUpdate(
        title: String,
        content: String,
        link: String = "",
        id: String = java.util.UUID.randomUUID().toString(),
        type: String = "announcement",
        versionCode: Int = 0,
        level: String = "info",
    ): Boolean {
        val list = _items.value.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val old = list[idx]
            val updated = old.copy(title = title, content = content, link = link, level = level)
            if (updated == old) return false
            list[idx] = updated
            persist(list)
            return true
        }
        list.add(
            0,
            AppNotification(id, title, content, link, System.currentTimeMillis(), false, type, versionCode, level),
        )
        if (list.size > 100) list.subList(100, list.size).clear()
        persist(list)
        return true
    }

    fun add(
        title: String,
        content: String,
        link: String = "",
        id: String = System.currentTimeMillis().toString(),
        type: String = "announcement",
        versionCode: Int = 0,
    ) {
        addOrUpdate(title, content, link, id, type, versionCode, "info")
    }

    fun pruneStaleUpdates(currentVersion: Int) {
        val keepVersion = store.dismissedVersion
        val list = notifications().filterNot { n ->
            (n.type == "update" || n.id.startsWith("update-")) &&
                n.versionCode <= currentVersion &&
                n.versionCode < keepVersion
        }
        if (list.size != notifications().size) persist(list)
    }

    fun markRead(id: String) {
        persist(notifications().map { if (it.id == id) it.copy(read = true) else it })
    }

    fun markAllRead() {
        persist(notifications().map { it.copy(read = true) })
    }

    fun remove(id: String) {
        persist(notifications().filterNot { it.id == id })
    }

    fun clear() {
        store.notificationsJson = ""
        _items.value = emptyList()
    }

    companion object {
        /** 为没有 id 的旧版公告生成稳定指纹 ID（同样内容只产生同一 ID） */
        fun stableAnnouncementId(a: Announcement): String {
            if (a.id.isNotBlank()) return "ann_" + a.id
            val raw = "${a.title}|${a.content}"
            val md = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return "ann_" + md.take(8).joinToString("") { "%02x".format(it) }
        }

        fun stablePromoId(p: Promo): String {
            if (p.id.isNotBlank()) return "promo_" + p.id
            val raw = "${p.title}|${p.content}"
            val md = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return "promo_" + md.take(8).joinToString("") { "%02x".format(it) }
        }
    }
}
