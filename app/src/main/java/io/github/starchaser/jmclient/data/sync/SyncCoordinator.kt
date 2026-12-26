package io.github.starchaser.jmclient.data.sync

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 登录、书架、前台恢复共用一把锁，防止多个同步任务相互覆盖。 */
class SyncCoordinator(private val engine: SyncEngine) {
    private val mutex = Mutex()
    @Volatile var lastSuccessAt: Long = 0L
        private set
    @Volatile var running: Boolean = false
        private set

    suspend fun sync(force: Boolean = false): SyncEngine.Result {
        if (!force && (running || System.currentTimeMillis() - lastSuccessAt < 5 * 60_000)) {
            return SyncEngine.Result(ok = true, message = if (running) "正在同步…" else "已同步")
        }
        return mutex.withLock {
            if (!force && System.currentTimeMillis() - lastSuccessAt < 5 * 60_000) {
                return@withLock SyncEngine.Result(ok = true, message = "已同步")
            }
            running = true
            try {
                val result = engine.syncAll()
                if (result.ok) lastSuccessAt = System.currentTimeMillis()
                result
            } finally {
                running = false
            }
        }
    }
}
