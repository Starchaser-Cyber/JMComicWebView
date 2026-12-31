package io.github.starchaser.jmclient

import android.app.Application
import io.github.starchaser.jmclient.data.cache.CacheManager
import io.github.starchaser.jmclient.data.cache.CacheTier
import io.github.starchaser.jmclient.data.net.JmHttp
import io.github.starchaser.jmclient.data.store.LocalStore

/**
 * 不再初始化 Coil。
 *
 * 原因（实测复现）：Coil 3 的 bitmap 池会回收已经交给 Compose 节点的 Bitmap。
 * 详情页封面还在显示时进阅读器，详情页重绘命中已回收的图，
 * 抛 "Canvas: trying to use a recycled bitmap" 直接闪退。
 * 现在封面和正文统一走 data/image/Scrambler.kt 的 JmImage 管线：
 * 同一条带 Referer 的 OkHttp + 一套永不 recycle 的自管缓存。
 */
class JmApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        JmHttp.init(this)

        // 缓存（REQ-08）：
        //  init 内部生成新的 sessionId，并删掉上一次运行留下的缓存；
        //  本次运行期间不再有任何自动淘汰。
        CacheManager.init(this)
        val store = LocalStore(this)
        CacheManager.applyTier(CacheTier.of(store.cacheTier))
        CacheManager.setEnabled(store.cacheEnabled)
        val budget = io.github.starchaser.jmclient.data.cache.CacheTier.of(store.cacheTier).diskBytes
        io.github.starchaser.jmclient.data.image.JmImage.configureDiskCache(this, budget)
    }
}
