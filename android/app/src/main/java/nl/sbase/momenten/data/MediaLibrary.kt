package nl.sbase.momenten.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import nl.sbase.momenten.core.Bucket
import nl.sbase.momenten.core.FolderRules
import nl.sbase.momenten.core.MediaKind
import nl.sbase.momenten.core.MediaTypes
import nl.sbase.momenten.upload.FileSource
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.InputStream

enum class MediaAccess { FULL, PARTIAL, NONE }

fun Context.granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

fun Context.mediaAccess(): MediaAccess {
    if (Build.VERSION.SDK_INT < 33) {
        return if (granted(Manifest.permission.READ_EXTERNAL_STORAGE)) MediaAccess.FULL else MediaAccess.NONE
    }
    val images = granted(Manifest.permission.READ_MEDIA_IMAGES)
    val videos = granted(Manifest.permission.READ_MEDIA_VIDEO)
    return when {
        images && videos -> MediaAccess.FULL
        images || videos -> MediaAccess.PARTIAL
        Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ->
            MediaAccess.PARTIAL
        else -> MediaAccess.NONE
    }
}

fun mediaUri(id: Long, video: Boolean, generic: Boolean): Uri = ContentUris.withAppendedId(
    when {
        generic -> MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        video -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    },
    id,
)

fun mediaUri(item: UploadEntity): Uri = mediaUri(item.mediaId, item.video, item.generic)

/** What is on the phone right now. */
data class Snapshot(val buckets: List<Bucket> = emptyList(), val items: List<PhoneItem> = emptyList())

data class PhoneItem(val entity: UploadEntity, val folder: String)

/** Reads MediaStore. It only ever reads: nothing on the phone is changed or removed. */
class MediaLibrary(private val context: Context, private val dao: UploadDao) : FileSource {
    private data class Row(val bucketName: String, val path: String, val item: UploadEntity)

    private val lock = Mutex()

    /** Brings the database in line with the phone and returns the folders that are there now. */
    suspend fun sync(): Snapshot = withContext(Dispatchers.IO) {
        lock.withLock {
            if (context.mediaAccess() == MediaAccess.NONE) return@withLock Snapshot()
            val rows = query()
            val buckets = rows.groupBy { it.item.bucketId }.map { (id, list) ->
                val newest = list.maxBy { it.item.takenAt }
                Bucket(
                    id = id,
                    name = newest.bucketName,
                    relativePath = newest.path,
                    count = list.size,
                    bytes = list.sumOf { it.item.size },
                    coverUri = mediaUri(newest.item).toString(),
                )
            }.sortedWith(compareByDescending<Bucket> { FolderRules.isCamera(it.relativePath) }.thenByDescending { it.count })
            val found = FolderRules.discover(buckets, dao.folderList())
            if (found.isNotEmpty()) dao.putFolders(found)
            merge(rows.map { it.item })
            val items = rows.map { PhoneItem(it.item, it.bucketName) }.sortedByDescending { it.entity.takenAt }
            Snapshot(buckets, items)
        }
    }

    private suspend fun merge(current: List<UploadEntity>) {
        val known = dao.all().associateBy { it.mediaId }
        val changed = current.mapNotNull { item ->
            val old = known[item.mediaId] ?: return@mapNotNull item
            val same = old.size == item.size && old.dateModified == item.dateModified && old.generation == item.generation
            when {
                !same -> item
                old.bucketId != item.bucketId || old.name != item.name ->
                    old.copy(bucketId = item.bucketId, name = item.name)
                else -> null
            }
        }
        changed.chunked(500).forEach { dao.put(it) }
        // Files that are safe stay counted after they leave the phone; unfinished ones are forgotten.
        if (context.mediaAccess() == MediaAccess.FULL) {
            val present = current.mapTo(HashSet()) { it.mediaId }
            val gone = known.values.filter {
                it.mediaId !in present && (it.state == UploadState.PENDING || it.state == UploadState.FAILED)
            }
            gone.map { it.mediaId }.chunked(500).forEach { dao.removeAll(it) }
        }
    }

    private fun query(): List<Row> {
        val columns = arrayOf(
            FileColumns._ID,
            FileColumns.MEDIA_TYPE,
            FileColumns.BUCKET_ID,
            FileColumns.BUCKET_DISPLAY_NAME,
            FileColumns.RELATIVE_PATH,
            FileColumns.DISPLAY_NAME,
            FileColumns.SIZE,
            FileColumns.DATE_MODIFIED,
            FileColumns.GENERATION_MODIFIED,
            FileColumns.DATE_ADDED,
            FileColumns.DATE_TAKEN,
            FileColumns.MIME_TYPE,
        )
        // Images and videos, plus files with a photo or video extension that arrived without a usable MIME type.
        val extensions = (MediaTypes.imageExtensions + MediaTypes.videoExtensions).toList()
        val selection = "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO}) OR " +
            "((${FileColumns.MIME_TYPE} IS NULL OR ${FileColumns.MIME_TYPE} = 'application/octet-stream') AND (" +
            extensions.joinToString(" OR ") { "${FileColumns.DISPLAY_NAME} LIKE ?" } + "))"
        val arguments = extensions.map { "%.$it" }.toTypedArray()
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val rows = ArrayList<Row>()
        context.contentResolver.query(collection, columns, selection, arguments, null)?.use { c ->
            while (c.moveToNext()) {
                val size = c.getLong(6)
                val name = c.getString(5) ?: continue
                if (size <= 0) continue
                val mediaType = c.getInt(1)
                val mime = c.getString(11)
                val video = when (mediaType) {
                    FileColumns.MEDIA_TYPE_IMAGE -> false
                    FileColumns.MEDIA_TYPE_VIDEO -> true
                    else -> (MediaTypes.kind(mime, name) ?: continue) == MediaKind.VIDEO
                }
                val path = c.getString(4).orEmpty()
                val added = c.getLong(9)
                val taken = c.getLong(10).takeIf { it > 0 } ?: (added * 1000)
                rows += Row(
                    bucketName = c.getString(3) ?: path.trim('/').substringAfterLast('/').ifEmpty { "Telefoon" },
                    path = path,
                    item = UploadEntity(
                        mediaId = c.getLong(0),
                        video = video,
                        bucketId = c.getLong(2),
                        name = name,
                        size = size,
                        dateModified = c.getLong(7),
                        generation = c.getLong(8),
                        dateAdded = added,
                        takenAt = taken,
                        mime = mime,
                        generic = mediaType != FileColumns.MEDIA_TYPE_IMAGE && mediaType != FileColumns.MEDIA_TYPE_VIDEO,
                    ),
                )
            }
        }
        return rows
    }

    /** The original bytes, GPS included when the location permission was given. */
    override fun open(item: UploadEntity, offset: Long): InputStream =
        openMedia(item.mediaId, item.video, item.generic, offset)

    fun openMedia(id: Long, video: Boolean, generic: Boolean, offset: Long): InputStream {
        val uri = mediaUri(id, video, generic)
        val original = if (context.granted(Manifest.permission.ACCESS_MEDIA_LOCATION)) {
            MediaStore.setRequireOriginal(uri)
        } else {
            uri
        }
        val resolver = context.contentResolver
        val descriptor = try {
            resolver.openAssetFileDescriptor(original, "r")
        } catch (e: UnsupportedOperationException) {
            // Files that MediaStore does not see as photo or video may have no "original" variant.
            resolver.openAssetFileDescriptor(uri, "r")
        } ?: throw FileNotFoundException()
        val stream: FileInputStream = descriptor.createInputStream()
        if (offset > 0) stream.channel.position(stream.channel.position() + offset)
        return stream
    }
}
