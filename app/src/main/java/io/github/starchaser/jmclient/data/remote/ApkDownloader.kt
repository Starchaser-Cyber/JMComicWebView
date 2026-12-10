package io.github.starchaser.jmclient.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import io.github.starchaser.jmclient.data.net.JmHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

/**
 * APK 下载 + 校验 + 安装。
 *
 * 流程：下载到 cache/apk → 算 SHA-256 和远端比对 → 一致才弹出安装界面。
 * 校验这一步很关键：避免下载被劫持后装进假包。
 */
object ApkDownloader {

    private val client by lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /** 下载结果 */
    sealed interface Result {
        data class Ok(val file: File) : Result
        data class Failed(val reason: String) : Result
    }

    suspend fun download(
        context: Context,
        meta: RemoteMeta,
        onProgress: (DownloadProgress) -> Unit,
    ): Result = withContext(Dispatchers.IO) {
        if (meta.apkUrl.isBlank()) return@withContext Result.Failed("下载地址为空")

        val dir = File(context.cacheDir, "apk").also { it.mkdirs() }
        val file = File(dir, "update-${meta.versionCode}.apk")

        try {
            val req = Request.Builder()
                .url(meta.apkUrl)
                .header("User-Agent", JmHttp.UA)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext Result.Failed("下载失败：HTTP ${resp.code}")

                val body = resp.body ?: return@withContext Result.Failed("下载失败：空响应")
                val total = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            downloaded += n
                            val pct = if (total > 0) (downloaded * 100 / total).toInt() else 0
                            onProgress(DownloadProgress(downloaded, total, pct))
                        }
                    }
                }
            }

            // 校验 SHA-256
            if (meta.sha256.isNotBlank()) {
                val actual = sha256(file)
                if (!actual.equals(meta.sha256, ignoreCase = true)) {
                    file.delete()
                    return@withContext Result.Failed("校验失败：文件可能已损坏")
                }
            }

            Result.Ok(file)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            file.delete()
            Result.Failed("下载失败：${e.message ?: "未知错误"}")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** 弹出系统安装界面。Android 8+ 需要「安装未知应用」授权，系统会自动引导。 */
    fun installIntent(context: Context, file: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
