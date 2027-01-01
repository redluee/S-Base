package nl.sbase.finance

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import nl.sbase.core.net.ApiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val today = LocalDate.of(2027, 1, 1)
    private fun day(text: String) = LocalDate.parse(text)

    @Test fun amountsAreExactToTheCent() {
        assertEquals("€\u00a01.234.567,05", Money.exact(123_456_705))
        assertEquals("−€\u00a00,01", Money.exact(-1))
        assertEquals("—", Money.exact(null))
        assertEquals("+€\u00a012,00", Money.signed(1200))
        assertEquals("€\u00a00,00", Money.signed(0))
        assertEquals("+€\u00a00,00", Money.signed(0, plusZero = true))
        assertEquals("−€\u00a03,50", Money.outgoing(350))
        assertEquals("€\u00a00,00", Money.outgoing(0))
        assertEquals(listOf("€1,5k", "€12k", "−€2k", "€150", "€0"), listOf(150_000L, 1_200_000L, -200_000L, 15_000L, 0L).map(Money::axis))
    }

    @Test fun inputIsReadWithoutRounding() {
        assertEquals(1205L, Money.parse("€ 12,05"))
        assertEquals(1210L, Money.parse("12.1"))
        assertEquals(-300_000L, Money.parse("-3000"))
        assertEquals(1_000_000_000_000L, Money.parse("10000000000"))
        for (wrong in listOf("", "1.234,56", "12,345", "abc", "10000000000,01", "--1")) assertNull(wrong, Money.parse(wrong))
        assertEquals("3000", Money.input(300_000, short = true))
        assertEquals("-12,05", Money.input(-1205))
        assertEquals(5000L, stepBudget(null, 1))
        assertNull(stepBudget(null, -1))
        assertEquals(0L, stepBudget(3000, -1))
    }

    @Test fun datesAreShownWithoutDots() {
        assertEquals("vr 1 jan 2027", Days.label(today))
        assertEquals("3 – 9 okt 2026", Days.range(day("2026-10-03"), day("2026-10-09")))
        assertEquals("28 sep – 9 okt 2026", Days.range(day("2026-09-28"), day("2026-10-09")))
        assertEquals("28 dec 2025 – 9 jan 2026", Days.range(day("2025-12-28"), day("2026-01-09")))
    }

    @Test fun periodsStepWithinWhatIsKnown() {
        val first = day("2026-11-20")
        val month = Period.initial(today)
        assertEquals(today, month.end(today))
        assertFalse(month.canStep(1, today, first))
        assertTrue(month.step(-1).canStep(-1, today, first))
        assertFalse(month.step(-2).canStep(-1, today, first))
        assertEquals(day("2026-12-31"), month.step(-1).end(today))
        assertEquals(day("2026-01-01"), month.copy(mode = PeriodMode.Year).step(-1).start(first))
        assertEquals("finance.customPeriodTooShort", customRangeError(day("2026-12-01"), day("2026-12-06"), today))
        assertNull(customRangeError(day("2026-12-01"), day("2026-12-07"), today))
        assertEquals("finance.range.future", customRangeError(day("2026-12-01"), day("2027-01-02"), today))
        assertEquals("finance.range.reversed", customRangeError(day("2026-12-09"), day("2026-12-01"), today))
    }

    @Test fun upcomingPaymentsKeepTheDayOfTheMonth() {
        val entry = Subscription("a", cadence = "monthly", lastDate = "2026-10-31")
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31"), upcomingPayments(entry, today).map { it.toString() })
        assertEquals(listOf("2027-01-06", "2027-01-20", "2027-02-03"), upcomingPayments(entry.copy(cadence = "fortnightly", lastDate = "2026-12-23"), today).map { it.toString() })
        assertTrue(upcomingPayments(entry.copy(cadence = "irregular"), today).isEmpty())
    }

    @Test fun lapsedSubscriptionsStopCounting() {
        assertTrue(isCurrent("monthly", "2026-11-20", "2027-01-01"))
        assertFalse(isCurrent("monthly", "2026-11-18", "2027-01-01"))
        assertTrue(isCurrent("irregular", "2001-01-01", "2027-01-01"))
        assertEquals(1000L, monthlyAverage(3000, "2026-10-31", "2026-12-01"))
    }

    @Test fun payeesAreRecognised() {
        assertEquals("sample club", payeeName("Sample Club via Rabo Zakelijk Betaalverzoek"))
        assertEquals("sample stream", payeeName("Sample Stream by Collector"))
        assertEquals("sample lab", payeeName("  Sample  Lab B.V. "))
        val clusters = payeeClusters(listOf("sample club", "club sample noord", "andere winkel"))
        assertEquals(clusters["sample club"], clusters["club sample noord"])
        assertFalse(clusters["andere winkel"] == clusters["sample club"])
        val rows = listOf(
            Transaction(1, 1, "2026-12-01", -100, "Sample Lab BV", "IBAN: NL00DEMO0000000011"),
            Transaction(2, 1, "2026-12-02", -300, "SAMPLE LAB", ""),
            Transaction(3, 1, "2026-12-02", -500, "Winkel", ""),
            Transaction(4, 1, "2026-12-02", -900, "Sparen", "", internalTransfer = true),
        )
        val items = breakdownItems(localBreakdown(rows, income = false))
        assertEquals(listOf("Winkel" to 500L, "Sample Lab BV" to 400L), items.map { it.name to it.totalCents })
        assertEquals("NL00 DEMO 0000 0000 11", items[1].iban)
        assertEquals(1, filterBreakdown(items, "demo0000").size)
        assertEquals("<1%", sharePercent(1, 1000))
    }

    @Test fun axisHasAFewRoundSteps() {
        val scale = scaleOf(listOf(123_456, 410_000))
        assertEquals(123_456L, scale.base)
        assertTrue(scale.ticks.size in 2..5)
        assertTrue(scale.top >= 410_000)
        val flat = scaleOf(listOf(100_000, 100_000))
        assertEquals(0.5f, flat.place(100_000.0), 0.35f)
        assertEquals(listOf(5L, 5L, 7L, 7L), filled(listOf(null, 5L, 7L, null)))
        assertEquals(SAMPLES, sampled(listOf(1, 2, 3), Scale(0, 4, 1)).size)
    }

    @Test fun statementsAreReadAsText() {
        val csv = "Datum;Rekening;Naam\n20270101;DEMO;Café"
        assertEquals(csv, readStatement("export.csv", "", csv.toByteArray()).content)
        assertEquals(csv, readStatement("content-17", "application/octet-stream", csv.toByteArray(charset("windows-1252"))).content)
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use {
                it.putNextEntry(ZipEntry("map/afschrift.xml"))
                it.write("<Document/>".toByteArray())
            }
        }.toByteArray()
        assertEquals(Statement("afschrift.xml", "<Document/>"), readStatement("x.zip", "", zip))
        fun failure(name: String, bytes: ByteArray) = assertThrows(ApiException::class.java) { readStatement(name, "", bytes) }.key
        assertEquals("finance.import.fileType", failure("a.pdf", "%PDF-1.7 ...".toByteArray()))
        assertEquals("finance.import.fileType", failure("foto", byteArrayOf(1, 0, 3)))
        assertEquals("finance.import.xml", failure("a.xml", "<a>é</a>".toByteArray(charset("windows-1252"))))
        assertEquals("finance.import.size", failure("a.csv", ByteArray(IMPORT_MAX_BYTES + 1) { 'a'.code.toByte() }))
    }

    @Test fun importNeedsConsentAndDifferentAccounts() {
        val data = FinanceData(
            accounts = listOf(Account(7, "Bestaand", openingDate = "2026-12-30")),
            observations = listOf(Observation(7, "2026-12-30", 100), Observation(7, "2026-12-31", 200)),
        )
        val source = ImportSource("s", matchedAccountId = 7, balances = listOf(ImportBalance("2026-12-29", 50), ImportBalance("2026-12-30", 100), ImportBalance("2026-12-31", 999)))
        val choices = initialChoices(listOf(source), data) { "Naam" }
        assertEquals(setOf("2026-12-29", "2026-12-30"), choices.getValue("s").dates)
        val review = reviewImport(listOf(source), choices, data)
        assertTrue(review.missingConsent)
        assertEquals(2, review.count)
        val agreed = choices.getValue("s").copy(extendOpening = true)
        assertTrue(reviewImport(listOf(source), mapOf("s" to agreed), data).isReady)
        assertTrue(reviewImport(listOf(source, source.copy(sourceKey = "t")), mapOf("s" to agreed, "t" to agreed), data).duplicates)
        assertEquals(Target.Skip, initialChoices(listOf(source.copy(matchedAccountId = null)), data) { "Naam" }.getValue("s").target)
    }
}
