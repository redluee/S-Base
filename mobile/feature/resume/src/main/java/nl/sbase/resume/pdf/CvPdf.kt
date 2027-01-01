package nl.sbase.resume.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import nl.sbase.core.app.Core
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.LocalFile
import nl.sbase.resume.CvContent

/** A finished PDF, and what could not be used for it. */
class CvFile(val file: File, val missingFonts: List<String>, val missesPhoto: Boolean)

/** Makes the PDF on the phone. One per process, so fonts and the photo are only read once. */
class CvPdf private constructor(private val core: Core) {
    val fonts = CvFonts(core)
    private val drawing = Mutex()
    private var photo: Pair<String, Bitmap>? = null

    /** Writes the CV to [target]. Works without a connection when the font and the photo were used before. */
    suspend fun write(cv: CvContent, target: File): CvFile = withContext(Dispatchers.Default) {
        val missing = mutableListOf<String>()
        suspend fun font(value: String) = try {
            fonts.get(value)
        } catch (_: ApiException) {
            missing += value
            fonts.fallback
        }
        val title = font(cv.resume.titleFont)
        val text = font(cv.resume.textFont)
        val picture = photo(cv.profile.photoPath)
        val pages = CvLayout(cv, title, text, picture != null).pages()
        coroutineContext.ensureActive()
        val bytes = drawing.withLock { draw(pages, picture) }
        val links = pages.map { marks -> marks.filterIsInstance<Mark.Link>() }
        val done = PdfPatch.apply(bytes, links, CvLayout.HEIGHT.roundToInt(), cv.resume.name, cv.profile.fullName)
        withContext(Dispatchers.IO) { target.writeBytes(done) }
        CvFile(target, missing.distinct(), picture == null && cv.profile.photoPath != null)
    }

    /** Gets the photo of the profile, so it is there when there is no connection. */
    suspend fun photo(path: String?): Bitmap? {
        if (path == null) return null
        photo?.let { if (it.first == path) return it.second }
        return withContext(Dispatchers.IO) {
            runCatching {
                val file = if (path.startsWith(LocalFile.PREFIX)) File(core.store.uploads, path.removePrefix(LocalFile.PREFIX))
                else core.files.fetch(path.removePrefix("/api"), path.substringAfterLast('/'))
                decode(file)?.also { photo = path to it }
            }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else null }
        }
    }

    private fun decode(file: File): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = PHOTO_SIDE.toFloat() / minOf(info.size.width, info.size.height)
            if (scale < 1) decoder.setTargetSize((info.size.width * scale).roundToInt(), (info.size.height * scale).roundToInt())
        }
    }.getOrNull() ?: BitmapFactory.decodeFile(file.path)

    private fun draw(pages: List<List<Mark>>, photo: Bitmap?): ByteArray {
        val document = PdfDocument()
        pages.forEachIndexed { index, marks ->
            val info = PdfDocument.PageInfo.Builder(CvLayout.WIDTH.roundToInt(), CvLayout.HEIGHT.roundToInt(), index + 1).create()
            val page = document.startPage(info)
            page.canvas.draw(marks, photo)
            document.finishPage(page)
        }
        return ByteArrayOutputStream().also {
            document.writeTo(it)
            document.close()
        }.toByteArray()
    }

    companion object {
        /** 150 points wide at most, at about 300 dots per inch. */
        private const val PHOTO_SIDE = 640

        @Volatile
        private var shared: CvPdf? = null

        fun of(core: Core): CvPdf = shared?.takeIf { it.core === core } ?: synchronized(this) {
            shared?.takeIf { it.core === core } ?: CvPdf(core).also { shared = it }
        }

        fun previewFile(core: Core) = File(core.context.cacheDir, "cv-${UUID.randomUUID()}.pdf")
    }
}

fun Canvas.draw(marks: List<Mark>, photo: Bitmap?) {
    val paint = CvLayout.newPaint()
    val shape = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    for (mark in marks) when (mark) {
        is Mark.Text -> {
            mark.look.applyTo(paint)
            paint.wordSpacing = mark.wordSpacing
            drawText(mark.text, mark.x, mark.baseline, paint)
            if (mark.look.underline) {
                shape.color = mark.look.color
                shape.strokeWidth = mark.look.size / 12
                val y = mark.baseline + mark.look.size * 0.12f
                drawLine(mark.x, y, mark.x + mark.width, y, shape)
            }
        }
        is Mark.Rule -> {
            shape.color = mark.color
            shape.strokeWidth = CvLayout.LINE
            drawLine(mark.x, mark.top, mark.x, mark.bottom, shape)
        }
        is Mark.Photo -> if (photo != null) {
            val side = mark.box.width()
            val scale = maxOf(side / photo.width, side / photo.height)
            val place = Matrix().apply {
                setScale(scale, scale)
                postTranslate(mark.box.left + (side - photo.width * scale) / 2, mark.box.top + (side - photo.height * scale) / 2)
            }
            val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(place) }
            drawRoundRect(RectF(mark.box), mark.radius, mark.radius, Paint(shape).apply { this.shader = shader })
        }
        is Mark.Link -> Unit
    }
}

/** The pages of a PDF as pictures of [width] pixels wide. */
suspend fun renderPages(file: File, width: Int): List<Bitmap> = withContext(Dispatchers.IO) {
    PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
        (0 until renderer.pageCount).map { index ->
            ensureActive()
            renderer.openPage(index).use { page ->
                val bitmap = Bitmap.createBitmap(width, width * page.height / page.width, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    }
}
