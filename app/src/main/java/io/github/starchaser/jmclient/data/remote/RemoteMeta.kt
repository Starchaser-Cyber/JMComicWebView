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
    /** 后台可下发的最低用户协议版本；默认 1，日常发版不触发重签 */
    @SerialName("minAgreementVersion") val minAgreementVersion: Int = 1,
)

@Serializable
data class Announcement(
    /** 后台生成的唯一不可变 ID（UUID）；为空时用内容指纹兼容旧公告 */
    @SerialName("id") val id: String = "",
    @SerialName("title") val title: String = "",
    @SerialName("content") val content: String = "",
    @SerialName("link") val link: String = "",
    /** info=仅进通知中心不弹窗；important=弹一次窗；urgent=重要提醒 */
    @SerialName("level") val level: String = "important",
    @SerialName("minVersionCode") val minVersionCode: Int = 0,
)

@Serializable
data class Promo(
    @SerialName("id") val id: String = "",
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
