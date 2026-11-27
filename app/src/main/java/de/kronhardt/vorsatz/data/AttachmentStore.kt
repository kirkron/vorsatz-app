package de.kronhardt.vorsatz.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * App-private copies of shared images (D-52). Shared content URIs are only readable while the share
 * lasts, so images are copied into filesDir/attachments immediately. Files no task references are
 * removed by [cleanupOrphans] (e.g. after a discarded capture or a deleted task whose Undo expired).
 */
class AttachmentStore(private val context: Context) {
    private val dir: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    fun file(name: String) = File(dir, name)

    /** Copies one shared image; returns the new file name, or null if it can't be read or isn't an image. */
    suspend fun copyIn(uri: Uri, mimeHint: String?): Pair<String, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val mime = (context.contentResolver.getType(uri) ?: mimeHint)?.takeIf { it.startsWith("image/") } ?: return@runCatching null
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "img"
            val name = "${UUID.randomUUID()}.$ext"
            context.contentResolver.openInputStream(uri)?.use { input ->
                File(dir, name).outputStream().use { input.copyTo(it) }
            } ?: return@runCatching null
            name to mime
        }.getOrNull()
    }

    fun delete(names: Collection<String>) = names.forEach { File(dir, it).delete() }

    /** Removes files not referenced by any task and older than [minAgeMs] (in-progress captures are younger). */
    suspend fun cleanupOrphans(referenced: Set<String>, minAgeMs: Long = 60 * 60 * 1000L) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dir.listFiles()?.filter { it.name !in referenced && now - it.lastModified() > minAgeMs }?.forEach { it.delete() }
    }

    /** content:// URI for viewing in another app, via the FileProvider declared in the manifest. */
    fun shareUri(name: String): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file(name))

    /** Downsampled bitmap for thumbnails (no image library needed for a few small previews). */
    suspend fun thumbnail(name: String, maxPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val f = file(name)
        if (!f.exists()) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    companion object { const val DIR = "attachments" }
}
