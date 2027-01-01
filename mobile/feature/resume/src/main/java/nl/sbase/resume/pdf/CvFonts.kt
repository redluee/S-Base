package nl.sbase.resume.pdf

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import nl.sbase.core.app.Core
import nl.sbase.core.net.ApiException
import nl.sbase.resume.GOOGLE_PREFIX

/** A regular and a bold face. */
class CvFont(val regular: Typeface, private val bold: Typeface) {
    fun applyTo(paint: Paint, isBold: Boolean) {
        paint.typeface = if (isBold) bold else regular
    }

    companion object {
        /** Takes both weights out of one variable font. */
        fun variable(font: Typeface): CvFont {
            fun weight(value: Int) = Paint().apply {
                typeface = font
                fontVariationSettings = "'wght' $value"
            }.typeface
            return CvFont(weight(400), weight(700))
        }
    }
}

@Serializable
private data class GoogleFont(val family: String, val regularUrl: String, val boldUrl: String)

/** The fonts of a CV: most are in the app, those of Google come from the server once and then stay on the phone. */
class CvFonts(private val core: Core) {
    private val loaded = ConcurrentHashMap<String, CvFont>()
    private val loading = Mutex()
    private val folder get() = File(core.context.filesDir, "fonts").apply { mkdirs() }

    val fallback = CvFont(Typeface.SANS_SERIF, Typeface.DEFAULT_BOLD)

    /** Throws an [ApiException] when a Google font is not on the phone and cannot be downloaded. */
    suspend fun get(value: String): CvFont = loaded[value] ?: loading.withLock {
        loaded[value] ?: withContext(Dispatchers.IO) {
            if (value.startsWith(GOOGLE_PREFIX)) google(value.removePrefix(GOOGLE_PREFIX)) else inApp(core.context, value)
        }.also { loaded[value] = it }
    }

    private fun inApp(context: Context, id: String): CvFont = when (id) {
        "space-grotesk" -> context.resources.getFont(nl.sbase.core.R.font.space_grotesk).let(CvFont::variable)
        "epilogue" -> context.resources.getFont(nl.sbase.core.R.font.epilogue).let(CvFont::variable)
        else -> runCatching {
            CvFont(
                Typeface.createFromAsset(context.assets, "fonts/resume/$id-400.ttf"),
                Typeface.createFromAsset(context.assets, "fonts/resume/$id-700.ttf"),
            )
        }.getOrDefault(fallback)
    }

    private suspend fun google(family: String): CvFont {
        val slug = family.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val regular = File(folder, "$slug-400.ttf")
        val bold = File(folder, "$slug-700.ttf")
        if (!regular.isFile || !bold.isFile) {
            val font = core.api.call<GoogleFont>("GET", "/resume/fonts/google?family=" + android.net.Uri.encode(family), readTimeoutSeconds = 60)
            core.api.download(font.regularUrl.removePrefix("/api"), regular)
            core.api.download(font.boldUrl.removePrefix("/api"), bold)
        }
        return try {
            CvFont(Typeface.createFromFile(regular), Typeface.createFromFile(bold))
        } catch (_: RuntimeException) {
            regular.delete()
            bold.delete()
            throw ApiException("resume.fontNotAvailable", 400)
        }
    }
}
