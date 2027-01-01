package nl.sbase.photos

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Change
import nl.sbase.core.text.t
import nl.sbase.core.ui.Actions
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Notices
import nl.sbase.core.ui.rememberActions

/** What can be done with photos anywhere in the module. */
@Stable
class PhotoActions(private val core: Core, private val context: Context, private val notices: Notices, val actions: Actions) {
    private fun withUndo(changes: List<Change>, text: String, inverse: () -> List<Change>) {
        core.scope.launch {
            val saved = changes.map { core.store.submit(it) }
            notices.undo(text) {
                val sent = saved.filterNot { core.store.withdraw(it.key) }
                if (sent.isNotEmpty()) inverse().forEach { core.store.submit(it) }
            }
        }
    }

    fun favorite(assets: List<Asset>, on: Boolean) = actions.submit(*PhotoChanges.favorite(assets, on).toTypedArray())

    fun trash(assets: List<Asset>) = withUndo(
        PhotoChanges.trash(assets), if (assets.size == 1) t("photos.trashedOne") else t("photos.trashedMany", "count" to assets.size),
    ) { PhotoChanges.restore(assets) }

    fun restore(assets: List<Asset>) = actions.submit(*PhotoChanges.restore(assets).toTypedArray())

    fun move(assets: List<Asset>, eventId: String?) = withUndo(PhotoChanges.move(assets, eventId), t("photos.moved")) {
        assets.groupBy { it.eventId }.flatMap { (before, photos) -> PhotoChanges.move(photos, before) }
    }

    fun moveToNew(assets: List<Asset>, title: String) {
        actions.submit(*PhotoChanges.createEvent(title, assets).toTypedArray())
        notices.say(t("photos.moved"))
    }

    fun place(assets: List<Asset>, place: Place?) {
        if (place == null) return withUndo(PhotoChanges.place(assets, null), t("photos.placeSaved")) { placesBack(assets) }
        if (place.id != null) return withUndo(PhotoChanges.place(assets, PlaceRef(place.id, place.name)), t("photos.placeSaved")) { placesBack(assets) }
        val key = PhotoChanges.newKey()
        actions.submit(PhotoChanges.createPlace(place, key), *PhotoChanges.place(assets, PlaceRef(key, place.name)).toTypedArray())
        notices.say(t("photos.placeSaved"))
    }

    private fun placesBack(assets: List<Asset>) = assets.groupBy { it.place }.flatMap { (before, photos) -> PhotoChanges.place(photos, before) }

    private suspend fun fetch(asset: Asset): File {
        val folder = File(context.cacheDir, "shared/photo-${asset.id}").apply { mkdirs() }
        val file = File(folder, asset.name.substringAfterLast('/').ifBlank { "foto.jpg" })
        if (!file.exists()) core.api.download("/photos/assets/${asset.id}/file/original?download=1", file)
        return file
    }

    /** Saves the originals in the gallery of the phone. */
    fun download(assets: List<Asset>) {
        notices.say(t("app.photos.downloading", "count" to assets.size))
        actions.live {
            for (asset in assets) {
                val file = fetch(asset)
                withContext(Dispatchers.IO) {
                    save(asset, file)
                    file.delete()
                }
            }
            notices.say(if (assets.size == 1) t("app.photos.downloadedOne") else t("app.photos.downloaded", "count" to assets.size))
        }
    }

    private fun save(asset: Asset, file: File) {
        val collection = if (asset.isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(asset, file))
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (asset.isVideo) "Movies/Momenten" else "Pictures/Momenten")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: return
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    }

    private fun mimeOf(asset: Asset, file: File) =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: if (asset.isVideo) "video/mp4" else "image/jpeg"

    /** Hands the originals to another app. */
    fun send(assets: List<Asset>) {
        notices.say(t("app.photos.downloading", "count" to assets.size))
        actions.live {
            val uris = ArrayList(assets.map { core.files.provide(fetch(it)) })
            val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
                .setType(if (assets.all { it.isVideo }) "video/*" else if (assets.none { it.isVideo }) "image/*" else "*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (uris.size == 1) intent.putExtra(Intent.EXTRA_STREAM, uris.first()) else intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            intent.clipData = android.content.ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
            withContext(Dispatchers.Main) { context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

@Composable
fun rememberPhotoActions(): PhotoActions {
    val core = LocalCore.current
    val context = LocalContext.current
    val notices = LocalNotices.current
    val actions = rememberActions()
    return remember(core, context, notices, actions) { PhotoActions(core, context, notices, actions) }
}
