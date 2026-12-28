package nl.sbase.momenten.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.sbase.momenten.core.MediaKind
import nl.sbase.momenten.core.MediaTypes
import nl.sbase.momenten.upload.ManualFiles
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.UUID

/** Hand-picked media is read from MediaStore; shared files from the app's own copy. */
class ManualSource(private val context: Context, private val library: MediaLibrary) : ManualFiles {
    private val directory get() = File(context.filesDir, "shared")

    override fun open(item: ManualEntity, offset: Long): InputStream {
        val path = item.path ?: return library.openMedia(item.mediaId!!, item.video, item.generic, offset)
        val stream = FileInputStream(path)
        if (offset > 0) stream.channel.position(offset)
        return stream
    }

    override fun discard(item: ManualEntity) {
        val path = item.path ?: return
        val file = File(path)
        if (file.parentFile == directory) file.delete()
    }

    fun discardAll() {
        directory.listFiles()?.forEach { it.delete() }
    }

    /**
     * Copies shared files while the sending app's permission is valid. Only content URIs of other apps are read,
     * so a share can never make the app upload its own private files. Returns null for what could not be taken.
     */
    suspend fun import(uris: List<Uri>, now: Long): List<ManualEntity?> = withContext(Dispatchers.IO) {
        directory.mkdirs()
        uris.distinct().map { uri -> runCatching { copy(uri, now) }.getOrNull() }
    }

    private fun copy(uri: Uri, now: Long): ManualEntity? {
        val authority = uri.authority ?: return null
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || authority.startsWith(context.packageName)) return null
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)
        var name = ""
        var modified = 0L
        resolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it).orEmpty() }
                val seconds = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val millis = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                if (seconds >= 0) modified = c.getLong(seconds) else if (millis >= 0) modified = c.getLong(millis) / 1000
            }
        }
        name = name.substringAfterLast('/').ifBlank { "gedeeld_$now" }.takeLast(200)
        val kind = MediaTypes.kind(mime, name) ?: return null
        val id = UUID.randomUUID().toString()
        val target = File(directory, id)
        try {
            val input = original(uri) ?: resolver.openInputStream(uri) ?: return null
            input.use { source -> target.outputStream().use { source.copyTo(it) } }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        if (target.length() == 0L) {
            target.delete()
            return null
        }
        return ManualEntity(
            key = "file:$id",
            mediaId = null,
            path = target.path,
            name = name,
            mime = mime,
            video = kind == MediaKind.VIDEO,
            dateModified = modified,
            addedAt = now,
        )
    }

    /** For MediaStore URIs, ask for the unredacted file so the location survives. */
    private fun original(uri: Uri): InputStream? {
        if (uri.authority != MediaStore.AUTHORITY) return null
        return runCatching { context.contentResolver.openInputStream(MediaStore.setRequireOriginal(uri)) }.getOrNull()
    }
}
