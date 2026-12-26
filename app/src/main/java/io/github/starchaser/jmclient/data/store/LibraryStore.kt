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

    @Synchronized
    fun initialize(localStore: LocalStore) {
        if (store === localStore) return
        store = localStore
        publish()
    }

    fun publish() {
        val s = store ?: return
        mutable.value = LibraryState(
            favorites = s.favorites().filterNot { it.syncState == SyncState.PENDING_REMOVE },
            history = s.history(),
            downloads = s.downloads(),
            revision = mutable.value.revision + 1,
        )
    }
}
