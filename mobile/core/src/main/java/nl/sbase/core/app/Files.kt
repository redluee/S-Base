package nl.sbase.core.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.LocalFile

/** Files on their way in (picked, photographed) and out (opened, shared). */
class Files(private val core: Core) {
    private val context: Context get() = core.context
    private val shared get() = File(context.cacheDir, "shared").apply { mkdirs() }
    private val cameraFolder get() = File(context.cacheDir, "camera").apply { mkdirs() }

    /**
     * Copies what was picked into the app, so it can be sent later. Photos are turned upright and made smaller
     * (longest side [maxSide]) unless [maxSide] is null.
     */
    suspend fun take(
        uri: Uri,
        maxSide: Int? = 2048,
        field: String = "file",
        fields: Map<String, String> = emptyMap(),
    ): LocalFile = withContext(Dispatchers.IO) {
        val token = UUID.randomUUID().toString()
        val target = File(core.store.uploads, token)
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val name = nameOf(uri) ?: "bestand"
        try {
            if (maxSide != null && mime.startsWith("image/") && mime != "image/gif" && mime != "image/svg+xml") {
                val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > maxSide) {
                        val scale = maxSide.toFloat() / longest
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1),
                        )
                    }
                }
                val format = if (bitmap.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                target.outputStream().use { bitmap.compress(format, 88, it) }
                bitmap.recycle()
                val extension = if (format == Bitmap.CompressFormat.PNG) "png" else "jpg"
                LocalFile(token, name.substringBeforeLast('.') + "." + extension, "image/" + if (extension == "jpg") "jpeg" else extension, field, fields)
            } else {
                context.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
                LocalFile(token, name, mime, field, fields)
            }
        } catch (_: Exception) {
            target.delete()
            throw ApiException("app.fileUnreadable", 400)
        }
    }

    fun nameOf(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

    /** A place for the camera app to put a photo. */
    fun cameraTarget(): Uri = provide(File(cameraFolder, "${UUID.randomUUID()}.jpg"))

    fun provide(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    /** A file to fill and then [open] or [share]. */
    fun output(name: String): File = File(shared, name.replace(Regex("[/\\\\:*?\"<>|]"), "_"))

    /** Gets a file of the server; a copy stays so it also opens without a connection. */
    suspend fun fetch(path: String, name: String): File {
        val folder = File(context.filesDir, "opened").apply { mkdirs() }
        val kept = File(folder, UUID.nameUUIDFromBytes("${core.session.owner}$path".toByteArray()).toString())
        try {
            core.api.download(path, kept)
        } catch (error: ApiException) {
            if (!kept.isFile || !error.mayPassLater) throw error
        }
        return withContext(Dispatchers.IO) { kept.copyTo(output(name), overwrite = true) }
    }

    /** Shows a file in an app of the user's choice. False when there is none. */
    fun open(context: Context, file: File, mime: String): Boolean = try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(provide(file), mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    fun share(context: Context, file: File, mime: String, title: String = file.name) {
        val intent = Intent(Intent.ACTION_SEND).setType(mime)
            .putExtra(Intent.EXTRA_STREAM, provide(file))
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens a web address in the browser. Only http(s), because addresses come from data. */
    fun browse(context: Context, url: String) {
        val uri = Uri.parse(url)
        if (uri.scheme != "https" && uri.scheme != "http") return
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Removes copies that nobody needs anymore. Files that still wait to be sent stay. */
    suspend fun sweep() {
        core.ready()
        val waiting = core.store.allWaitingFiles()
        val old = System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000
        for (folder in listOf(core.store.uploads, shared, cameraFolder)) {
            for (file in folder.listFiles().orEmpty()) {
                if (file.name !in waiting && file.lastModified() < old) file.delete()
            }
        }
    }
}
