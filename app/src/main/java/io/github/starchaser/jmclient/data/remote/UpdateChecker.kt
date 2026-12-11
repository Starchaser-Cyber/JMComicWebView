package io.github.starchaser.jmclient.data.remote

import io.github.starchaser.jmclient.BuildConfig

/** 更新检查：拉远端配置并和当前版本比较。带 6 小时节流。 */
object UpdateChecker {

    private const val THROTTLE_MS = 6L * 60 * 60 * 1000

    /**
     * @param force true 时忽略节流（用户点「立即检查」）
     * @return 有新版本返回 UpdateInfo，否则 null
     */
    suspend fun check(
        store: io.github.starchaser.jmclient.data.store.LocalStore,
        force: Boolean = false,
    ): UpdateInfo? {
        if (!store.autoCheckUpdate && !force) return null
        val now = System.currentTimeMillis()
        if (!force && now - store.lastUpdateCheck < THROTTLE_MS) return null

        val meta = RemoteMetaRepo.fetch() ?: run {
            // 拉取失败也更新一下时间戳，避免每次启动都重试
            if (!force) store.lastUpdateCheck = now
            return null
        }
        store.lastUpdateCheck = now

        // 首个正式版保护：必须 versionCode 更大 AND apkUrl 非空才提示。
        // 否则 release-meta 里 versionCode 是占位值但没下载地址时，
        // 会误弹「新版本可用」（1.0.0 真机就是这个 bug）。
        val isNew = meta.versionCode > BuildConfig.VERSION_CODE && meta.apkUrl.isNotBlank()
        return if (isNew) UpdateInfo(meta, true) else null
    }
}
