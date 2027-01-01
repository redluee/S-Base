package nl.sbase.resume

import androidx.test.core.app.ApplicationProvider
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import java.io.File
import kotlinx.coroutines.runBlocking
import nl.sbase.core.text.Lang
import nl.sbase.resume.pdf.CvLayout
import nl.sbase.resume.pdf.CvPdf
import nl.sbase.resume.pdf.Mark
import nl.sbase.resume.pdf.PdfPatch
import nl.sbase.resume.pdf.Word
import nl.sbase.resume.pdf.draw
import nl.sbase.resume.pdf.lineStarts
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.testCore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CvPdfTest {
    private val server = FakeServer()
    private val core = testCore(server).also { Lang.load(ApplicationProvider.getApplicationContext()) }
    private val pdf = CvPdf.of(core)

    private fun pages(cv: CvContent): List<List<Mark>> = runBlocking {
        CvLayout(cv, pdf.fonts.get(cv.resume.titleFont), pdf.fonts.get(cv.resume.textFont), true).pages()
    }

    private fun picture(marks: List<Mark>, name: String) {
        val photo = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF88AACC.toInt()) }
        val bitmap = Bitmap.createBitmap(1190, 1684, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
        Canvas(bitmap).apply { scale(2f, 2f) }.draw(marks, photo)
        File("build/screenshots").mkdirs()
        File("build/screenshots/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `one page holds everything inside its edges`() {
        val page = pages(Samples.content).single()
        picture(page, "cv")
        val texts = page.filterIsInstance<Mark.Text>()
        assertTrue(texts.any { it.text == "ERVARING" })
        assertTrue(texts.all { it.x >= 40 && it.x + it.width < 590 && it.baseline < 802 })
        assertEquals(listOf("https://example.com/robin", "https://example.com/(code)"), page.filterIsInstance<Mark.Link>().map { it.url })
    }

    @Test
    fun `a long cv continues on the next page without cutting an entry`() {
        val many = (1L..14).map { Samples.experiences[0].copy(id = it) }
        val cv = cvContent(
            Samples.full.copy(
                resume = Samples.resume.copy(swapColumns = true, titleFont = "space-grotesk", textFont = "merriweather", leftWidthPct = 60, accentColor = "#a32a4f"),
                selected = many.map { Selected(Kind.Experience, it.id) },
            ),
            Samples.profile, many, emptyList(),
        )
        val pages = pages(cv)
        pages.forEachIndexed { index, page -> picture(page, "cv-long-$index") }
        assertTrue(pages.size > 1)
        assertTrue(pages.all { page -> page.filterIsInstance<Mark.Text>().all { it.baseline < 802 } })
        assertEquals(14, pages.sumOf { page -> page.count { it is Mark.Text && it.text == "Softwareontwikkelaar" } })
        assertTrue(pages[1].filterIsInstance<Mark.Text>().minBy { it.baseline }.text == "Softwareontwikkelaar")
    }

    @Test
    fun `lines break so that the paragraph is even`() {
        val words = List(6) { Word(30f, 6f) }
        assertEquals(listOf(0, 3), lineStarts(words, 105f))
        assertEquals(listOf(0), lineStarts(words, 300f))
        assertEquals(listOf(0, 1, 2), lineStarts(listOf(Word(30f, 6f), Word(200f, 6f), Word(20f, 0f)), 100f))
    }

    /** Robolectric cannot write a PDF, so this uses one from the same drawing library. */
    @Test
    fun `links and a title are added to a finished pdf`() {
        val source = javaClass.classLoader!!.getResourceAsStream("two-pages.pdf")!!.readBytes()
        val link = Mark.Link(RectF(40f, 50f, 90f, 62f), "https://example.com/(code)")
        val done = PdfPatch.apply(source, listOf(emptyList(), listOf(link)), 842, "Mijn CV", "Zoë")
        File("build/screenshots").mkdirs()
        File("build/screenshots/patched.pdf").writeBytes(done)
        val text = String(done, Charsets.ISO_8859_1)
        assertTrue(text.startsWith(String(source, Charsets.ISO_8859_1)))
        assertTrue("/Rect [40.00 780.00 90.00 792.00]" in text)
        assertTrue("/URI (https://example.com/%28code%29)" in text)
        assertArrayEquals(byteArrayOf(1, 2), PdfPatch.apply(byteArrayOf(1, 2), emptyList(), 842, "", ""))
    }
}
