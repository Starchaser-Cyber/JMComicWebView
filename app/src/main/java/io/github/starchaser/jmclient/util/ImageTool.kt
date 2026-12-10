package io.github.starchaser.jmclient.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.github.starchaser.jmclient.data.net.JmHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * 图片下载与保存。
 * 站点对图片有防盗链，所有请求必须带 Referer + UA，否则 403。
 */
object ImageTool {

    /** 下载图片到字节数组 */
    suspend fun fetch(url: String, referer: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", JmHttp.UA)
                .header("Referer", referer)
                .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                .build()
            JmHttp.client().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.bytes()
            }
        }.getOrNull()
    }

    /**
     * 下载并还原图片。
     * 站点下发的是分块打乱图，落盘前必须还原，否则存下来的是错乱图。
     */
    suspend fun fetchAndUnscramble(
        url: String,
        referer: String,
        scrambleId: String,
        aid: String,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val bytes = fetch(url, referer) ?: return@withContext null
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
        // 关键：必须先按原始尺寸还原，再做任何缩放。
        // 还原算法里的 rem = h % blocks 依赖站点原始高度，
        // 降采样后再还原会让余数失配，接缝处出现错位。
        io.github.starchaser.jmclient.data.image.Scrambler.unscramble(
            raw, scrambleId, aid, io.github.starchaser.jmclient.data.image.Scrambler.fileNameOf(url)
        )
    }

    /** 保存图片到相册，返回是否成功 */
    suspend fun saveToGallery(
        context: Context,
        url: String,
        referer: String,
        name: String,
        scrambleId: String = "",
        aid: String = "",
    ): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = fetchAndUnscramble(url, referer, scrambleId, aid)
                    ?: return@withContext false
                val fileName = "JM_${name}_${System.currentTimeMillis()}.png"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/JMClient")
                    }
                    val uri: Uri? = context.contentResolver.insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
                    )
                    uri?.let {
                        context.contentResolver.openOutputStream(it)?.use { os ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, os)
                        }
                        true
                    } ?: false
                } else {
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "JMClient"
                    )
                    if (!dir.exists()) dir.mkdirs()
                    val f = File(dir, fileName)
                    FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    true
                }
            }.getOrDefault(false)
        }

    /**
     * 保存到 app 私有目录（下载离线用）。
     * 存的是**已还原**的图，扩展名用 .webp 便于识别。
     */
    suspend fun saveToAppDir(
        context: Context,
        url: String,
        referer: String,
        dirName: String,
        index: Int,
        scrambleId: String = "",
        aid: String = "",
    ): File? = withContext(Dispatchers.IO) {
        val bitmap = fetchAndUnscramble(url, referer, scrambleId, aid)
            ?: return@withContext null
        runCatching {
            val base = File(context.getExternalFilesDir(null), "downloads/$dirName")
            if (!base.exists()) base.mkdirs()
            val f = File(base, "%04d.webp".format(index))
            FileOutputStream(f).use {
                bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 92, it)
            }
            f
        }.getOrNull()
    }
}
