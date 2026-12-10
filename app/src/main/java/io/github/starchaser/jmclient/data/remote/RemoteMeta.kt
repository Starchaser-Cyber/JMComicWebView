package io.github.starchaser.jmclient.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 远端发布配置。
 *
 * 托管在 GitHub raw 的 release-meta.json，纯公开信息：
 * 版本号、APK 地址、SHA-256、更新日志、公告。
 * 里面绝不放任何 token、内网 IP、私钥。
 *
 * 所有字段都给默认值，缺字段的旧配置也能反序列化成功。
 */
@Serializable
data class RemoteMeta(
    @SerialName("versionCode") val versionCode: Int = 0,
    @SerialName("versionName") val versionName: String = "",
    @SerialName("apkUrl") val apkUrl: String = "",
    @SerialName("sha256") val sha256: String = "",
    @SerialName("changelog") val changelog: List<String> = emptyList(),
    @SerialName("announcement") val announcement: Announcement? = null,
    @SerialName("promo") val promo: Promo? = null,
)

@Serializable
data class Announcement(
    @SerialName("title") val title: String = "",
    @SerialName("content") val content: String = "",
    @SerialName("link") val link: String = "",
)

@Serializable
data class Promo(
    @SerialName("enabled") val enabled: Boolean = false,
    @SerialName("title") val title: String = "",
    @SerialName("content") val content: String = "",
    @SerialName("link") val link: String = "",
)

/** 更新检查结果 */
data class UpdateInfo(
    val meta: RemoteMeta,
    val isNew: Boolean,
)

/** 下载进度：0..100 */
data class DownloadProgress(
    val downloaded: Long,
    val total: Long,
    val percent: Int,
)
