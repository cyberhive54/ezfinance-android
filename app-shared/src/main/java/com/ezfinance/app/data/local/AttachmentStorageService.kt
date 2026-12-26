package com.ezfinance.app.data.local

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.LocalAttachmentStateRow
import com.ezfinance.app.platform.PlatformRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Local-only attachment storage for EZfinance Open.
 *
 * Saves PickVisualMedia content URIs into app-private `filesDir/attachments_cache/`
 * so attachments work 100% offline with no storage/network permissions. Cloud upload
 * and signed remote URLs are a paid/online feature and are intentionally absent here.
 */
object AttachmentStorageService {

    fun cacheDir(context: Context): File =
        File(context.applicationContext.filesDir, "attachments_cache").apply { mkdirs() }

    /**
     * Copies a user-selected PickVisualMedia URI into private app storage so it works 100% offline
     * and survives temporary picker URI permission expiry.
     */
    suspend fun saveLocalPickerUri(
        context: Context,
        uri: Uri,
        prefix: String = "att",
    ): Result<SavedLocalMedia> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: "image/jpeg"
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
            val file = File(cacheDir(context), "${prefix}_${UUID.randomUUID()}.$ext")
            resolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Could not read selected image")
            SavedLocalMedia(
                localPath = file.absolutePath,
                mimeType = mime,
                bytes = file.length(),
            )
        }
    }

    suspend fun saveBytesLocally(
        context: Context,
        bytes: ByteArray,
        mime: String = "image/jpeg",
        prefix: String = "att",
    ): Result<SavedLocalMedia> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
            val file = File(cacheDir(context), "${prefix}_${UUID.randomUUID()}.$ext")
            file.writeBytes(bytes)
            SavedLocalMedia(
                localPath = file.absolutePath,
                mimeType = mime,
                bytes = file.length(),
            )
        }
    }

    suspend fun uploadPendingMedia(
        engine: LocalFinanceEngine,
        userId: String,
    ): Int = PlatformRuntime.backendOrNull()?.cloud?.uploadPendingAttachments(engine, userId) ?: 0

    suspend fun resolveDisplayPathOrUrl(
        attachment: AttachmentRow,
        localState: LocalAttachmentStateRow?,
    ): String? = withContext(Dispatchers.IO) {
        val localFile = localState?.localFilePath?.removePrefix("file://")?.let { File(it) }
        if (localFile != null && localFile.exists()) return@withContext localFile.absolutePath
        attachment.objectPath?.takeIf { it.isNotBlank() }?.let { path ->
            val candidate = File(path.removePrefix("file://"))
            if (candidate.exists()) return@withContext candidate.absolutePath
        }
        val cloud = PlatformRuntime.backendOrNull()?.cloud
        if (cloud != null && attachment.objectPath?.isNotBlank() == true) {
            cloud.resolveCloudAttachment(attachment)?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        }
        attachment.url?.takeIf { it.startsWith("https://") }
    }
}

data class SavedLocalMedia(
    val localPath: String,
    val mimeType: String,
    val bytes: Long,
)
