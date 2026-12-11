package com.zlc.apkmanager.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 导出 / 分享安装包。
 * 普通应用导出为 .apk；分包应用（base + 多个 split）打包成 .apks。
 */
object ApkExporter {

    private const val FOLDER = "去广告管家"

    fun fileName(app: AppInfo): String {
        val base = "${app.label}_v${app.versionName}"
            .replace(Regex("""[\\/:*?"<>|\s]+"""), "_")
            .take(80)
        return if (app.isSplit) "$base.apks" else "$base.apk"
    }

    /** 保存到 下载/去广告管家 文件夹，返回给用户看的路径 */
    suspend fun exportToDownloads(
        context: Context,
        app: AppInfo,
        onProgress: (Float) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val name = fileName(app)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(
                MediaStore.Downloads.MIME_TYPE,
                if (app.isSplit) "application/octet-stream" else "application/vnd.android.package-archive"
            )
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("无法创建文件")
        try {
            val out = resolver.openOutputStream(uri) ?: error("无法写入文件")
            out.use { write(it, app, onProgress) }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        "下载/$FOLDER/$name"
    }

    /** 复制到缓存目录，返回可以分享给其它 App 的地址 */
    suspend fun prepareShare(
        context: Context,
        app: AppInfo,
        onProgress: (Float) -> Unit,
    ): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share")
        dir.deleteRecursively()
        dir.mkdirs()
        val file = File(dir, fileName(app))
        file.outputStream().use { write(it, app, onProgress) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun write(out: OutputStream, app: AppInfo, onProgress: (Float) -> Unit) {
        val files = app.allApkPaths.map { File(it) }
        val total = files.sumOf { it.length() }.coerceAtLeast(1L)
        val buffer = ByteArray(256 * 1024)
        var done = 0L
        var lastReported = 0f

        fun copy(input: InputStream, dst: OutputStream) {
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                dst.write(buffer, 0, n)
                done += n
                val p = (done.toFloat() / total).coerceAtMost(1f)
                if (p - lastReported >= 0.01f || p >= 1f) {
                    lastReported = p
                    onProgress(p)
                }
            }
        }

        if (!app.isSplit) {
            files.first().inputStream().use { copy(it, out) }
        } else {
            val zip = ZipOutputStream(BufferedOutputStream(out))
            files.forEach { f ->
                zip.putNextEntry(ZipEntry(f.name))
                f.inputStream().use { copy(it, zip) }
                zip.closeEntry()
            }
            zip.finish()
            zip.flush()
        }
    }
}
