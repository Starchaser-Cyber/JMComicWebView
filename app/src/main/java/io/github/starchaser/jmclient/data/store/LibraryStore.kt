package io.github.starchaser.jmclient.data.store

import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.DownloadTask
import io.github.starchaser.jmclient.data.model.SyncState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 收藏/历史/下载的进程内单一数据源。所有 LocalStore 写入都会发布新快照。 */
data class LibraryState(
    val favorites: List<Album> = emptyList(),
    val history: List<Album> = emptyList(),
    val downloads: List<DownloadTask> = emptyList(),
    val revision: Long = 0,
)

object LibraryStore {
    private val mutable = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = mutable.asStateFlow()
    @Volatile private var store: LocalStore? = null
    private val initLock = Any()
    @Volatile private var initialized = false

    suspend fun initializeAsync(localStore: LocalStore) {
        val already = synchronized(initLock) {
            if (initialized && store === localStore) true
            else { store = localStore; false }
        }
        if (already) return
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            publishNow()
            synchronized(initLock) { initialized = true }
        }
    }

    fun publish() {
        // 首次数据加载未完成时不发布空列表覆盖；就绪后才开始发布
        if (!initialized && store != null) return
        publishNow()
    }

    private fun publishNow() {
        val s = store ?: return
        mutable.value = LibraryState(
            favorites = s.favorites().filterNot { it.syncState == SyncState.PENDING_REMOVE },
            history = s.history(),
            downloads = s.downloads(),
            revision = mutable.value.revision + 1,
        )
    }
}
