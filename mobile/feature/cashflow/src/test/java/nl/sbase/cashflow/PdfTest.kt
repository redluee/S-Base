package nl.sbase.cashflow

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import java.io.File
import nl.sbase.core.text.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

private const val LONG = "Overleg over de opbouw van het menu, de zoekfunctie en de plek van de contactgegevens op alle pagina's van de site"

/** The demands of `cashflow-pdf-builder.test.ts`, on the pages as they are drawn here. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PdfTest {
    @Before fun words() = Lang.load(ApplicationProvider.getApplicationContext())

    private class Piece(val text: String, val x: Float, val top: Float, val size: Float, val width: Float)

    /** Keeps what is written on a page, and where. */
    private class Recorder(bitmap: Bitmap) : Canvas(bitmap) {
        val pieces = mutableListOf<Piece>()
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
            if (text.isNotBlank()) pieces += Piece(text, x, y, paint.textSize, paint.measureText(text))
            super.drawText(text, x, y, paint)
        }
    }

    private fun invoiceWith(count: Int): Invoice {
        val inputs = (0 until count).map { index ->
            LineInput(
                "#${index + 1} ${if (index % 4 == 1) LONG else "Ontwerp"}", momentOf(day("2026-01-01").plusDays(index.toLong())),
                if (index % 7 == 3) LineType.TRAVEL else LineType.HOURS, 2.0, 80.0, null, null,
            )
        }
        val totals = lineTotals(inputs)
        return Invoice(
            1, "2026-099", status = Status.SENT, dateCreated = at("2026-12-01"), paymentDueDate = at("2026-12-15"), clientId = 1, clientName = "Voorbeeldklant",
            clientAddress = "Voorbeeldstraat 1", clientEmail = "naam@voorbeeld.test", tradeNameId = 1, tradeNameDisplay = "Voorbeeldstudio",
            tradeNameAddress = "Voorbeeldlaan 1", tradeNameIban = "NL00 BANK 0000 0000 00", total = sumAmounts(totals),
            lines = inputs.mapIndexed { index, line -> Line(index.toLong(), 1, line.date, line.taskDescription, 2.0, 80.0, totals[index], line.type) },
        )
    }

    private fun taxed(invoice: Invoice): Invoice {
        val lines = invoice.lines.mapIndexed { index, line -> line.copy(vatRate = if (index % 5 == 4) null else if (index % 3 == 2) 9 else 21) }
        val vat = vatTotal(lines.map { TaxedLine(it.type, it.totalCost, it.vatRate) })
        return invoice.copy(isKor = false, lines = lines, vatTotal = vat, total = sumAmounts(invoice.total, vat), tradeNameVat = "NL000000000B00")
    }

    private fun pagesOf(invoice: Invoice, save: String? = null): List<List<Piece>> {
        val pdf = InvoicePdf(invoice)
        return (0 until pdf.pageCount).map { page ->
            val scale = if (save == null) 1 else 2
            val bitmap = Bitmap.createBitmap(595 * scale, 842 * scale, Bitmap.Config.ARGB_8888)
            val canvas = Recorder(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.scale(scale.toFloat(), scale.toFloat())
            pdf.draw(canvas, page)
            if (save != null) File("build/screenshots").apply { mkdirs() }.resolve("$save-${page + 1}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            canvas.pieces
        }
    }

    private fun textOf(page: List<Piece>) = plain(page.joinToString(" ") { it.text })!!

    private fun faultsOf(invoice: Invoice, closing: List<String>): List<String> {
        val pages = pagesOf(invoice)
        val faults = mutableListOf<String>()
        pages.forEachIndexed { index, page ->
            val text = textOf(page)
            val name = "${invoice.lines.size} lines, page ${index + 1}:"
            val footer = page.firstOrNull { "Bedankt" in it.text }
            if (footer == null || footer.top != pages[0].first { "Bedankt" in it.text }.top) faults += "$name footer not in its place"
            for (part in listOf("2026-099", "${index + 1} van ${pages.size}", "OMSCHRIJVING")) if (part !in text) faults += "$name no $part"
            if (!Regex("#\\d+").containsMatchIn(text)) faults += "$name no lines"
            if (footer != null && page.filter { it.top < footer.top - 1 }.maxOf { it.top } > footer.top - 14) faults += "$name runs into the footer"
            for (piece in page) if (piece.x < 0 || piece.x + piece.width > 595) faults += "$name '${piece.text}' is off the page"
        }
        for ((index, line) in invoice.lines.withIndex()) {
            val start = Regex("^#${index + 1}(?!\\d).*")
            val page = pages.firstOrNull { pieces -> pieces.any { start.matches(it.text) } }
            val from = page?.indexOfFirst { start.matches(it.text) } ?: -1
            val at = page?.withIndex()?.indexOfFirst { (place, piece) -> place > from && piece.text.startsWith(dateText(line.date, DateStyle.Long)) } ?: -1
            if (at == -1) faults += "line ${index + 1} is not in one piece on a page"
        }
        val last = textOf(pages.last())
        for (part in listOf("Totaal te betalen", "Factuurdatum", "Uiterste betaaldatum") + closing) if (part !in last) faults += "'$part' is not on the last page"
        return faults
    }

    @Test fun `pages break between lines`() {
        assertEquals(1, pagesOf(invoiceWith(5)).size)
        val counts = listOf(1, 7, 8, 9, 10, 11, 12, 13, 14, 15, 28, 29, 30, 31, 32, 60)
        assertEquals(emptyList<String>(), counts.flatMap { faultsOf(invoiceWith(it), listOf("kleineondernemersregeling")) })
        assertEquals(emptyList<String>(), listOf(3, 9, 10, 11, 12, 13, 30, 31).flatMap { faultsOf(taxed(invoiceWith(it)), listOf("Totaal zonder btw", "21% btw", "9% btw")) })
    }

    @Test fun `btw per rate`() {
        val invoice = taxed(invoiceWith(5))
        val text = textOf(pagesOf(invoice, "invoice-vat")[0])
        for (part in listOf("BTW", "Btw-nummer", "21% btw over € 480,00", "€ 100,80", "9% btw over € 160,00", "€ 14,40", "€ 800,00", "€ 915,20")) assertTrue(part, part in text)
        assertFalse("kleineondernemersregeling" in text)
        val kor = textOf(pagesOf(invoiceWith(5), "invoice-kor")[0])
        assertFalse(Regex("21%|Totaal zonder").containsMatchIn(kor))
        pagesOf(invoiceWith(14), "invoice-long")
    }

    @Test fun `texts are whole`() {
        val line = invoiceWith(1).lines.single()
        val bare = invoiceWith(1).copy(
            lines = listOf(
                line.copy(taskDescription = "", type = LineType.TRAVEL),
                line.copy(id = 2, taskDescription = "", type = LineType.DISCOUNT, discountType = PERCENTAGE, discountValue = 10.0, date = null),
            ),
        )
        val text = textOf(pagesOf(bare)[0])
        assertEquals(1, Regex("Reiskosten").findAll(text).count())
        assertTrue("Korting 10%" in text)
        val words = (0 until 1200).map { "woord$it" }
        val long = invoiceWith(2).let { it.copy(lines = listOf(it.lines[0].copy(taskDescription = words.joinToString(" ")), it.lines[1])) }
        val all = pagesOf(long).joinToString(" ", transform = ::textOf)
        assertEquals(emptyList<String>(), words.filter { it !in all })
        assertTrue("Totaal te betalen" in all)
    }
}
