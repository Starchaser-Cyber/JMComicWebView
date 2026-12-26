package io.github.starchaser.jmclient.data.library

import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.store.LibraryStore
import io.github.starchaser.jmclient.data.store.LocalStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Collections

/** 自动补齐历史/收藏的标题、作者和封面；一次进入最多 20 本，不重复请求。 */
class AlbumMetadataHydrator(
    private val repo: JmRepository,
    private val store: LocalStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(2)
    private val queued = Collections.synchronizedSet(mutableSetOf<String>())
    private val attempted = Collections.synchronizedSet(mutableSetOf<String>())

    fun needsMetadata(album: Album): Boolean {
        if (store.isPlaceholderTitle(album.title) || album.cover.isNullOrBlank()) return true
        // 旧记录里存的封面可能挂在已下线或跨域拒绝的旧 CDN 上，自动重取详情拿最新封面地址
        val c = album.cover.orEmpty()
        return LEGACY_COVER_HOSTS.any { c.contains(it) }
    }

    private val LEGACY_COVER_HOSTS = listOf(
        "cdn-msp2.comic18j-fufi.com",
        "cdn-msp.18comic.org",
    )

    fun enqueue(albums: List<Album>) {
        albums.filter(::needsMetadata).take(20).forEach { album ->
            if (attempted.contains(album.id)) return@forEach
            if (!queued.add(album.id)) return@forEach
            scope.launch {
                try {
                    gate.withPermit {
                        val detail = runCatching { repo.album(album.id) }.getOrNull() ?: return@withPermit
                        val full = detail.album
                        store.upsertHistory(full)
                        val favorite = store.favorites().firstOrNull { it.id == album.id }
                        if (favorite != null) {
                            val merged = store.favorites().map {
                                if (it.id == album.id) full.copy(
                                    folderId = favorite.folderId,
                                    syncState = favorite.syncState,
                                ) else it
                            }
                            store.replaceFavorites(merged)
                        }
                        LibraryStore.publish()
                    }
                } finally {
                    queued.remove(album.id)
                    attempted.add(album.id)
                }
            }
        }
    }

    fun onCoverFailed(album: Album) {
        if (attempted.contains(album.id)) return
        enqueue(listOf(album))
    }
}
