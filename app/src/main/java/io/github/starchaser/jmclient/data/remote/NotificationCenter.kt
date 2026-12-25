package io.github.starchaser.jmclient.data.remote

import android.content.Context
import io.github.starchaser.jmclient.data.store.LocalStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 通知中心。
 *
 * 通知从两个来源进：
 *  1. 启动检查更新时，如果远端有新版本，插一条「新版本可用」通知
 *  2. 远端公告，插一条公告通知
 * 通知存 LocalStore，最多 100 条，读取按时间倒序。
 */
@Serializable
data class AppNotification(
    val id: String,
    val title: String,
    val content: String,
    val link: String = "",
    val timestamp: Long,
    var read: Boolean = false,
    /** announcement / update / promo / web，决定点击行为 */
    val type: String = "announcement",
    /** 更新通知对应的版本号，用于清理失效项 */
    val versionCode: Int = 0,
)

class NotificationCenter(private val store: LocalStore) {

    private val json = Json { ignoreUnknownKeys = true }

    fun notifications(): List<AppNotification> {
        val raw = store.notificationsJson
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<AppNotification>>(raw)
        }.getOrDefault(emptyList()).sortedByDescending { it.timestamp }
    }

    fun unreadCount(): Int = notifications().count { !it.read }

    fun add(
        title: String,
        content: String,
        link: String = "",
        id: String = System.currentTimeMillis().toString(),
        type: String = "announcement",
        versionCode: Int = 0,
    ) {
        val list = notifications().toMutableList()
        // 同 id 去重（比如同一版本不重复插）
        list.removeAll { it.id == id }
        list.add(
            0,
            AppNotification(id, title, content, link, System.currentTimeMillis(), false, type, versionCode),
        )
        if (list.size > 100) list.subList(100, list.size).clear()
        store.notificationsJson = json.encodeToString(list)
    }

    /**
     * 清理失效的旧更新通知。
     * 1.0.0 开发期残留的「新版本可用 · 2.2.0」就是这类：
     * type=update 且 versionCode <= 当前版本，或 id 带 update- 但版本不新。
     */
    fun pruneStaleUpdates(currentVersion: Int) {
        // 只清理已安装或比当前版本还旧的更新通知；dismissedVersion 对应的新版本通知保留
        val keepVersion = store.dismissedVersion
        val list = notifications().filterNot { n ->
            (n.type == "update" || n.id.startsWith("update-")) &&
                n.versionCode <= currentVersion &&
                n.versionCode < keepVersion
        }
        if (list.size != notifications().size) {
            store.notificationsJson = json.encodeToString(list)
        }
    }

    fun markRead(id: String) {
        val list = notifications().map { if (it.id == id) it.copy(read = true) else it }
        store.notificationsJson = json.encodeToString(list)
    }

    fun markAllRead() {
        val list = notifications().map { it.copy(read = true) }
        store.notificationsJson = json.encodeToString(list)
    }

    fun clear() {
        store.notificationsJson = ""
    }
}
