package nl.sbase.minor

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.serialization.builtins.ListSerializer
import nl.sbase.core.net.encode
import nl.sbase.minor.export.ExportFormat
import nl.sbase.minor.export.PAGE_HEIGHT
import nl.sbase.minor.export.PAGE_WIDTH
import nl.sbase.minor.export.Pages
import nl.sbase.minor.export.argumentationOf
import nl.sbase.minor.export.drawLogbook
import nl.sbase.minor.export.exportFileName
import nl.sbase.minor.export.levelOf
import nl.sbase.minor.export.logbookName
import nl.sbase.minor.export.sprintWithNumber
import nl.sbase.minor.export.writeExcelLogbook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ExportTest {
    private val sprints = Sample.details.values.toList()
    private val folder = File("build/exports").apply { mkdirs() }

    @Test fun `the workbook is a zip of readable parts`() {
        val out = ByteArrayOutputStream()
        writeExcelLogbook(sprints, "https://portfolio.example.com/?a=1&b=2", out)
        File(folder, "logbook.xlsx").writeBytes(out.toByteArray())
        File(folder, "sprints.json").writeText(pretty(ListSerializer(SprintFull.serializer()).encode(sprints)))
        val parts = mutableMapOf<String, String>()
        ZipInputStream(out.toByteArray().inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.forEach { parts[it.name] = zip.readBytes().decodeToString() }
        }
        for ((name, xml) in parts) runCatching { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream()) }.onFailure { throw AssertionError(name, it) }
        val dashboard = parts.getValue("xl/worksheets/sheet1.xml")
        assertTrue(dashboard.contains("<f>COUNTIF(D2:K2, &quot;V&quot;)</f><v>2</v>"))
        assertTrue(dashboard.contains("?a=1&amp;b=2"))
        val log = parts.getValue("xl/worksheets/sheet2.xml")
        assertTrue(log.contains("SPRINT 8"))
        assertTrue(log.contains("<brk id=\"196\""))
        assertTrue(parts.getValue("xl/workbook.xml").contains("name=\"Lijsten\" sheetId=\"3\" state=\"hidden\""))
    }

    @Test fun `the pages of the logbook`() {
        val long = Sample.chat.copy(id = 99, criteria = List(160) { Criterion(it.toLong(), ACCEPTANCE, it, 0, "Criterium nummer $it dat over meer dan een regel gaat als het lang genoeg is") })
        fun draw(data: List<SprintFull>, name: String): Int {
            val pages = mutableListOf<Bitmap>()
            drawLogbook(data, Sample.settings.portfolioUrl, object : Pages {
                override fun next() = Canvas(Bitmap.createBitmap(PAGE_WIDTH * 2, PAGE_HEIGHT * 2, Bitmap.Config.ARGB_8888).also { pages += it }).apply { scale(2f, 2f) }
                override fun finish() = Unit
            })
            pages.take(5).forEachIndexed { index, page -> File(folder, "$name-${index + 1}.png").outputStream().use { page.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            return pages.size
        }
        assertEquals(9, draw(sprints, "page"))
        assertTrue(draw(listOf(Sample.details.getValue(1).copy(stories = listOf(long, Sample.chat))), "long") > 9)
    }

    @Test fun `places and levels`() {
        assertEquals(2L, sprintWithNumber(sprints, 2)?.id)
        assertNull(sprintWithNumber(sprints, 8))
        assertEquals(7L, sprintWithNumber(listOf(SprintFull(7, "x", "Sprint 4")), 4)?.id)
        assertEquals(listOf("V", "O", "-"), listOf(1, 2, 3).map { levelOf(sprints[0], it) })
        assertTrue(argumentationOf(sprints[1], 3).startsWith("In uitvoering:"))
        assertEquals("", argumentationOf(null, 1))
    }

    @Test fun names() {
        assertEquals("Integraal_Sprint_Logboek_admin_Voorbeeld", logbookName("admin", " Voorbeeld"))
        assertEquals("logboek.xlsx", exportFileName(ExportFormat.Excel, "logboek.PDF", "x"))
        assertEquals("x.pdf", exportFileName(ExportFormat.Pdf, " ", "x"))
        assertEquals("mijn_sprints.json", exportFileName(ExportFormat.Json, "Mijn sprints", "x"))
    }
}
