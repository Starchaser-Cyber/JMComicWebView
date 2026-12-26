package io.github.starchaser.jmclient.data.session

import io.github.starchaser.jmclient.data.model.UserProfile
import io.github.starchaser.jmclient.data.net.JmHttp
import io.github.starchaser.jmclient.data.net.SessionStore
import io.github.starchaser.jmclient.data.repo.JmRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 全 App 共享的资料请求，避免账号页、登录回调和书架同时打站点。 */
class ProfileRepository(private val repo: JmRepository) {
    private val mutex = Mutex()
    @Volatile private var lastAttempt = 0L

    suspend fun refresh(force: Boolean = false): UserProfile? {
        if (!force && System.currentTimeMillis() - lastAttempt < 15_000) {
            return SessionStore.state.value.profile
        }
        return mutex.withLock {
            if (!force && System.currentTimeMillis() - lastAttempt < 15_000) {
                return@withLock SessionStore.state.value.profile
            }
            lastAttempt = System.currentTimeMillis()
            val ctx = JmHttp.appContext ?: return@withLock null
            SessionStore.refreshStarted()
            val result = runCatching { repo.profile() }.getOrNull()
            if (result != null) SessionStore.saveProfile(ctx, result)
            else SessionStore.refreshFailed("资料暂未刷新")
            result
        }
    }
}
