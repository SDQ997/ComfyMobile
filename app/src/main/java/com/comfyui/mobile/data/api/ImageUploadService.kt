package com.comfyui.mobile.data.api

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.comfyui.mobile.data.local.PreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * 原生 ComfyUI 媒体上传辅助类 (通过 /upload/image 上传图片或视频到 input 目录)
 * 支持按文件内容 SHA-256 去重：已上传且服务端仍存在的文件直接复用，避免重复上传。
 */
class ImageUploadService(private val context: Context) {

    data class UploadResult(
        val filename: String,
        val reused: Boolean,
        val durationSec: Double? = null
    )

    suspend fun uploadUri(
        uri: Uri,
        api: ComfyUIApi,
        prefs: PreferencesManager? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadResult> =
        withContext(Dispatchers.IO) {
            val tempFile = createTempFileFromUri(uri)
                ?: return@withContext Result.failure(Exception("无法读取所选媒体文件"))

            try {
                val mimeType = context.contentResolver.getType(uri) ?: guessMimeType(tempFile.name)
                val localDurationSec = if (mimeType.startsWith("video/")) {
                    runCatching {
                        val mmr = android.media.MediaMetadataRetriever()
                        try {
                            mmr.setDataSource(tempFile.absolutePath)
                            val ms = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                            if (ms > 0L) ms / 1000.0 else null
                        } finally {
                            mmr.release()
                        }
                    }.getOrNull()
                } else null
                api.uploadMediaFile(tempFile, mimeType, onProgress).map { uploadedName ->
                    UploadResult(uploadedName, reused = false, durationSec = localDurationSec)
                }
            } finally {
                tempFile.delete()
            }
        }

    private fun computeSha256(file: File): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(8192)
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    digest.update(buf, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            null
        }
    }

    private fun createTempFileFromUri(uri: Uri): File? {
        return try {
            val filename = getFileName(uri) ?: "upload_${System.currentTimeMillis()}.png"
            val safeName = filename.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val tempFile = File(context.cacheDir, "up_${System.currentTimeMillis()}_$safeName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (tempFile.exists() && tempFile.length() > 0) tempFile else null
        } catch (e: Exception) {
            null
        }
    }

    private fun getFileName(uri: Uri): String? {
        var name: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = cursor.getString(idx)
                }
            }
        }
        return name ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun guessMimeType(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".mp4") -> "video/mp4"
            lower.endsWith(".mov") -> "video/quicktime"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".mkv") -> "video/x-matroska"
            lower.endsWith(".gif") -> "image/gif"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            else -> "image/png"
        }
    }
}
