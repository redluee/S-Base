package nl.sbase.momenten.core

enum class MediaKind { IMAGE, VIDEO }

/**
 * Which files are photos or videos. The extension lists mirror PHOTO_IMAGE_EXTENSIONS and
 * PHOTO_VIDEO_EXTENSIONS in backend/src/shared/photos.ts, which decides what the server accepts.
 */
object MediaTypes {
    val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "avif", "bmp", "tif", "tiff", "dng")
    val videoExtensions = setOf("mp4", "mov", "m4v", "webm", "mkv", "3gp", "avi")

    private val extensionForMime = mapOf(
        "image/jpeg" to "jpg",
        "image/png" to "png",
        "image/webp" to "webp",
        "image/gif" to "gif",
        "image/heic" to "heic",
        "image/heif" to "heif",
        "image/heic-sequence" to "heic",
        "image/heif-sequence" to "heif",
        "image/avif" to "avif",
        "image/x-adobe-dng" to "dng",
        "video/mp4" to "mp4",
        "video/quicktime" to "mov",
        "video/webm" to "webm",
        "video/x-matroska" to "mkv",
        "video/3gpp" to "3gp",
    )

    fun extension(name: String): String = name.substringAfterLast('.', "").lowercase()

    /** The MIME type decides; when it is missing or says nothing, the extension does. */
    fun kind(mime: String?, name: String): MediaKind? {
        val type = mime?.lowercase().orEmpty()
        if (type.startsWith("image/")) return MediaKind.IMAGE
        if (type.startsWith("video/")) return MediaKind.VIDEO
        return when (extension(name)) {
            in imageExtensions -> MediaKind.IMAGE
            in videoExtensions -> MediaKind.VIDEO
            else -> null
        }
    }

    /** The name the server gets: the original one, with an extension added only when it has no usable one. */
    fun uploadName(name: String, mime: String?): String {
        val current = extension(name)
        if (current in imageExtensions || current in videoExtensions) return name
        val added = extensionForMime[mime?.lowercase()] ?: return name
        return "$name.$added"
    }
}
