package nl.sbase.photos.upload

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Turns what the user picked or shared into items for the queue, and reads their original bytes later on. */
class PhoneFiles(private val context: Context, private val queue: UploadQueue) : UploadSource {
    private val resolver: ContentResolver get() = context.contentResolver

    /**
     * The photo picker hands out files without the place they were taken. With the permission for it, the same photo is
     * read from the phone's library instead, so the upload is byte for byte what the camera made.
     */
    override fun open(item: UploadItem, offset: Long): InputStream {
        if (!item.source.startsWith("content:")) return File(item.source).inputStream().at(offset)
        val uri = Uri.parse(item.source)
        original(uri)?.let { return it.at(offset) }
        return (resolver.openInputStream(uri) ?: throw UnreadableFile()).at(offset)
    }

    private fun InputStream.at(offset: Long): InputStream {
        if (offset <= 0) return this
        if (this is FileInputStream && runCatching { channel.position(channel.position() + offset) }.isSuccess) return this
        var left = offset
        while (left > 0) {
            val skipped = skip(left)
            if (skipped > 0) left -= skipped else if (read() >= 0) left-- else break
        }
        if (left > 0) {
            close()
            throw UnreadableFile()
        }
        return this
    }

    private fun original(uri: Uri): InputStream? {
        if (!hasLocationAccess(context)) return null
        val media = when {
            uri.authority != MediaStore.AUTHORITY -> runCatching { MediaStore.getMediaUri(context, uri) }.getOrNull()
            "picker" in uri.pathSegments || "picker_get_content" in uri.pathSegments ->
                // Only a photo on the phone itself; one from a cloud library has no file here.
                uri.takeIf { LOCAL_PICKER in it.pathSegments }?.lastPathSegment?.toLongOrNull()
                    ?.let { MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL, it) }
            else -> uri
        } ?: return null
        return runCatching { resolver.openInputStream(MediaStore.setRequireOriginal(media)) }.getOrNull()
    }

    /** Null when the server does not take this file or it cannot be read. */
    suspend fun item(uri: Uri, owner: String, eventId: String?, shared: Boolean): UploadItem? = withContext(Dispatchers.IO) {
        runCatching { describe(uri, owner, eventId, shared) }.getOrNull()
    }

    private fun describe(uri: Uri, owner: String, eventId: String?, shared: Boolean): UploadItem? {
        // A share can only offer files of other apps, never the private ones of this app.
        val authority = uri.authority ?: return null
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || authority.startsWith(context.packageName)) return null
        var name = ""
        var size = 0L
        var modified: Long? = null
        resolver.query(uri, null, null, null, null)?.use { row ->
            if (row.moveToFirst()) {
                fun long(column: String) = row.getColumnIndex(column).takeIf { it >= 0 && !row.isNull(it) }?.let(row::getLong)
                name = row.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let(row::getString).orEmpty()
                size = long(OpenableColumns.SIZE) ?: 0
                modified = long(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    ?: long(MediaStore.MediaColumns.DATE_TAKEN) ?: long(MediaStore.MediaColumns.DATE_MODIFIED)?.let { it * 1000 }
            }
        }
        val item = UploadItem(UUID.randomUUID().toString(), owner, uri.toString(), name.ifBlank { "foto" }, size, modified?.takeIf { it > 0 }, eventId)
        val accepted = MediaTypes.uploadName(name, resolver.getType(uri)) ?: run {
            // Without permission Android gives an empty answer, which says nothing about the type.
            resolver.openInputStream(uri)?.close() ?: return null
            return item.copy(state = UploadState.Unsupported)
        }
        if (!shared && runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess) {
            return item.copy(name = accepted)
        }
        val copy = queue.newCopy()
        try {
            val input = original(uri) ?: resolver.openInputStream(uri) ?: return null
            input.use { from -> copy.outputStream().use { from.copyTo(it) } }
        } catch (error: Exception) {
            copy.delete()
            throw error
        }
        return item.copy(name = accepted, source = copy.path, size = copy.length())
    }

    /** Android keeps a limited number of these permissions. */
    fun release(item: UploadItem) {
        if (!item.source.startsWith("content:")) return
        runCatching { resolver.releasePersistableUriPermission(Uri.parse(item.source), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    companion object {
        private const val LOCAL_PICKER = "com.android.providers.media.photopicker"

        val locationPermissions: Array<String> get() = buildList {
            if (Build.VERSION.SDK_INT >= 33) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            add(Manifest.permission.ACCESS_MEDIA_LOCATION)
        }.toTypedArray()

        fun hasLocationAccess(context: Context) = locationPermissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }
}
