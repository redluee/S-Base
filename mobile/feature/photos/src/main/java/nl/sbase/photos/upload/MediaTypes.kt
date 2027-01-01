package nl.sbase.photos.upload

import android.webkit.MimeTypeMap

/** Mirrors `PHOTO_IMAGE_EXTENSIONS` and `PHOTO_VIDEO_EXTENSIONS` in `backend/src/shared/photos.ts`. */
object MediaTypes {
    private val images = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "avif", "bmp", "tif", "tiff", "dng")
    private val videos = setOf("mp4", "mov", "m4v", "webm", "mkv", "3gp", "avi")
    private val byMime = mapOf(
        "image/jpeg" to "jpg", "image/png" to "png", "image/webp" to "webp", "image/gif" to "gif", "image/heic" to "heic",
        "image/heif" to "heif", "image/avif" to "avif", "image/bmp" to "bmp", "image/tiff" to "tif", "image/x-adobe-dng" to "dng",
        "video/mp4" to "mp4", "video/quicktime" to "mov", "video/x-m4v" to "m4v", "video/webm" to "webm",
        "video/x-matroska" to "mkv", "video/3gpp" to "3gp", "video/x-msvideo" to "avi", "video/avi" to "avi",
    )

    private fun known(name: String) = name.substringAfterLast('.', "").lowercase().takeIf { it in images || it in videos }

    /** The name to send, with an extension the server knows, or null when it does not take this kind of file. */
    fun uploadName(name: String, mime: String?): String? {
        val plain = name.substringAfterLast('/').ifBlank { "foto" }.takeLast(200)
        if (known(plain) != null) return plain
        val extension = mime?.lowercase()?.let { type ->
            byMime[type] ?: runCatching { MimeTypeMap.getSingleton().getExtensionFromMimeType(type) }.getOrNull()?.takeIf { it in images || it in videos }
        }
        return extension?.let { "$plain.$it" }
    }
}
