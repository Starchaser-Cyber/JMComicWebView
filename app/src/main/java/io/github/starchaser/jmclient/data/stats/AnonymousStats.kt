package io.github.starchaser.jmclient.data.stats

import android.content.Context
import android.os.Build
import io.github.starchaser.jmclient.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * 纯匿名启动次数统计客户端（隐私最小化白名单设计）。
 *
 * 只发送 4 个字段：launches（累计汇总次数）、vc（versionCode）、sdk（Android API 级别）、iid（随机 UUID）。
 * 绝不发送账号、Cookie、浏览历史、收藏、关键词、设备 IMEI/Android ID、IP 或任何其它字段。
 * 完全自托管（用户自己的公告后台），不用任何第三方统计 SDK。失败静默攒下次，绝不弹窗。
 */
object AnonymousStats {

    private const val PREF = "jm_anon_stats"
    private const val KEY_IID = "iid"
    private const val KEY_PENDING = "pending_launches"
    private const val KEY_LAST_REPORT = "last_report_ts"

    // 与协议闸门独立：只允许在用户同意协议且开关开启后调用 reportIfNeeded
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun ensureIid(ctx: Context): String {
        val s = sp(ctx)
        val old = s.getString(KEY_IID, null)
        if (!old.isNullOrBlank()) return old
        val fresh = UUID.randomUUID().toString()
        s.edit().putString(KEY_IID, fresh).apply()
        return fresh
    }

    /** App 每次冷启动且已同意协议时调用：本地启动计数 +1 */
    fun recordLaunchOnBoot(ctx: Context) {
        val s = sp(ctx)
        val cur = s.getInt(KEY_PENDING, 0)
        s.edit().putInt(KEY_PENDING, (cur + 1).coerceAtMost(1000)).apply()
    }

    /**
     * 启动后延迟 8 秒尝试上报。
     * 条件：用户同意协议、匿名统计开关开启、距上次成功上报 >= 12 小时（或累计 >= 10 次）。
     */
    fun reportIfNeeded(context: Context, enabled: Boolean, agreementAccepted: Boolean) {
        if (!enabled || !agreementAccepted) return
        val ctx = context.applicationContext
        val s = sp(ctx)
        val pending = s.getInt(KEY_PENDING, 0)
        val now = System.currentTimeMillis()
        val last = s.getLong(KEY_LAST_REPORT, 0L)
        val intervalOk = now - last >= 12L * 60 * 60 * 1000
        val countOk = pending >= 10
        if (pending <= 0 || !(intervalOk || countOk)) return

        scope.launch {
            delay(8000L)
            sendOnce(ctx, pending)
        }
    }

    private suspend fun sendOnce(ctx: Context, snapshotPending: Int) {
        val s = sp(ctx)
        try {
            val iid = ensureIid(ctx)
            // 严格白名单 4 字段，多一个都不传
            val json = JSONObject()
                .put("launches", snapshotPending.coerceIn(1, 100))
                .put("vc", BuildConfig.VERSION_CODE)
                .put("sdk", Build.VERSION.SDK_INT)
                .put("iid", iid)
                .toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())

            // 测试支持：仅 debug 包可通过系统属性覆盖上报地址；正式包恒用线上 HTTPS
            val endpoint = if (io.github.starchaser.jmclient.BuildConfig.DEBUG) {
                runCatching {
                    Class.forName("android.os.SystemProperties")
                        .getMethod("get", String::class.java)
                        .invoke(null, "debug.jm.stats.endpoint") as? String
                }.getOrNull().orEmpty().ifBlank { "https://notice.kiana.dpdns.org" }
            } else "https://notice.kiana.dpdns.org"
            val url = endpoint.trimEnd('/') + "/api/stats/report"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "JMComic+/stats")
                .post(json)
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    // 只减去本次上报的快照，期间新产生的启动计数不丢
                    val nowPending = s.getInt(KEY_PENDING, 0)
                    val left = (nowPending - snapshotPending).coerceAtLeast(0)
                    s.edit().putInt(KEY_PENDING, left)
                        .putLong(KEY_LAST_REPORT, System.currentTimeMillis()).apply()
                }
            }
        } catch (_: Throwable) {
            // 网络失败静默忽略，保留 pending 下次再发
        }
    }
}
