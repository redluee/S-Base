package nl.sbase.cashflow

import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import nl.sbase.core.text.Lang
import nl.sbase.core.text.t
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

internal fun day(text: String): LocalDate = LocalDate.parse(text)
internal fun at(text: String): Long = if (text.length == 10) momentOf(day(text)) else Instant.parse(text).toEpochMilli()
internal fun plain(text: String?) = text?.replace(Regex("[\\s\u00a0\u202f]"), " ")

/** The cases of the tests of the website, so both keep to the same rules. */
@RunWith(RobolectricTestRunner::class)
class RulesTest {
    @Before fun words() = Lang.load(ApplicationProvider.getApplicationContext())

    private fun input(type: String, price: Double? = null, discount: Double? = null, quantity: Double? = null, kind: String? = null) =
        LineInput("", null, type, quantity, price, kind, discount)

    @Test fun amounts() {
        assertEquals(at("2026-03-15"), paymentDueDate(at("2026-03-01"), DEFAULT_TERM_DAYS))
        assertEquals(at("2026-04-03"), paymentDueDate(at("2026-03-20"), 14))
        assertNull(paymentDueDate(null, 14))
        val totals = lineTotals(listOf(83.2, 270.76, 155.1).map { input("service", it) } + input("discount", discount = 100.0, kind = PERCENTAGE))
        assertEquals("0.0", sumAmounts(totals).toString())
        assertEquals(listOf("ok", "ok", "near", "near", "over"), listOf(0.0, 15_999.99, 16_000.0, KOR_LIMIT, KOR_LIMIT + 0.01).map { korLevel(it).name.lowercase() })
    }

    @Test fun status() {
        fun on(today: String) = computeStatus(Status.SENT, at("2026-01-15"), at("2026-01-01"), day(today))
        assertEquals(listOf("sent", "overdue"), listOf(on("2026-01-15"), on("2026-01-16")))
        assertEquals("draft", computeStatus("draft", at("2026-01-15"), null, day("2026-02-01")))
        assertEquals("paid", computeStatus("paid", at("2026-01-15"), null, day("2026-02-01")))
        assertTrue(hasNewerVersion(10, null, 20))
        assertTrue(hasNewerVersion(null, 10, 20))
        assertFalse(hasNewerVersion(null, null, 20))
        assertFalse(hasNewerVersion(10, null, null))
        assertFalse(hasNewerVersion(10, 30, 20))
    }

    private fun taxed(total: Double, rate: Int?, type: String = "service") = TaxedLine(type, total, rate)

    @Test fun vat() {
        assertEquals(
            listOf(VatGroup(21, 0.3, 0.06), VatGroup(9, 100.0, 9.0), VatGroup(0, 50.0, 0.0)),
            vatGroups(listOf(taxed(0.1, 21), taxed(0.1, 21), taxed(0.1, 21), taxed(100.0, 9), taxed(50.0, 0))),
        )
        assertEquals(listOf(VatGroup(9, 100.0, 9.0)), vatGroups(listOf(taxed(0.0, 21), taxed(100.0, 9))))
        assertEquals(21.0, vatTotal(listOf(taxed(1000.0, null), taxed(100.0, 21))), 0.0)
        assertEquals(
            listOf(VatGroup(21, 270.0, 56.7), VatGroup(9, 90.0, 8.1)), vatGroups(listOf(taxed(300.0, 21), taxed(100.0, 9), taxed(-40.0, 21, "discount"))),
        )
        assertEquals(listOf(VatGroup(21, 75.0, 15.75)), vatGroups(listOf(taxed(100.0, 21), taxed(100.0, null), taxed(-50.0, 21, "discount"))))
        assertEquals(20.0, sumAmounts(vatGroups(listOf(taxed(10.0, 21), taxed(10.0, 9), taxed(10.0, 0), taxed(-10.0, 21, "discount"))).map { it.net }), 0.0)
        assertEquals(listOf(VatGroup(21, -100.0, -21.0)), vatGroups(listOf(taxed(-100.0, 21, "discount"))))
        assertEquals(emptyList<VatGroup>(), vatGroups(listOf(taxed(-100.0, null, "discount"))))
        assertEquals(listOf(23.63, -23.63), listOf(112.5, -112.5).map { vatTotal(listOf(taxed(it, 21))) })
    }

    @Test fun typedAmounts() {
        val read = mapOf(
            "24,20" to 24.2, "24.20" to 24.2, "0,125" to 0.125, "0.125" to 0.125, ",5" to 0.5, "1.234,56" to 1234.56, "1,234.56" to 1234.56,
            "1.250" to 1250.0, "€ 1.250.000" to 1250000.0, "24," to 24.0, "7" to 7.0, "-50" to -50.0, "− 1.250,50" to -1250.5,
        )
        for ((text, value) in read) assertEquals(text, value, parseAmount(text))
        for (text in listOf("", " ", "abc", "12a", "5-", "--5", "-", ",", "1,2,3", "1.2.3", "1,234,567", "1.234.56", "1,234,56")) assertNull(text, parseAmount(text))
        assertEquals(listOf("82,50", "75", ""), listOf(82.5, 75.0, null).map { amountText(it) })
        assertEquals("7,5", quantityText(7.5))
        for (value in listOf(0.23, 0.225, 82.5, 1234.56, 1234.567, 19.0, -50.0, -0.5)) assertEquals(value, parseAmount(amountText(value)))
        assertEquals(listOf("€ 75,00", "€ 0,23", "€ 0,225"), listOf(75.0, 0.23, 0.225).map { plain(price(it)) })
        assertEquals(listOf("5 dec 2026", "5 december 2026"), listOf(DateStyle.Short, DateStyle.Long).map { dateText(at("2026-12-05"), it) })
        assertEquals("december 2026", monthText("2026-12"))
        assertEquals("—", dateText(null as Long?))
    }

    @Test fun recipients() {
        assertEquals("Voorbeeld BV <a@voorbeeld.nl>, b@voorbeeld.nl", readRecipients("Voorbeeld BV <a@voorbeeld.nl>, b@voorbeeld.nl"))
        assertEquals("a@voorbeeld.nl, b@voorbeeld.nl", readRecipients("a@voorbeeld.nl; b@voorbeeld.nl"))
        for (text in listOf("", " , ", "a@voorbeeld", "a@voorbeeld.nl, b", "Voorbeeld a@voorbeeld.nl", "<a@voorbeeld.nl")) assertNull(text, readRecipients(text))
    }

    @Test fun numbers() {
        assertEquals("2026-001", nextNumber(emptyList(), 2026))
        assertEquals("2026-011", nextNumber(listOf("2026-002", "2026-010", "2025-099", "iets"), 2026))
        assertEquals(listOf("2026-002", "2026-004"), missingNumbers(listOf("2026-001", "2026-003", "2026-005", "2025-001"), 2026))
        assertEquals(emptyList<String>(), missingNumbers(listOf("los"), 2026))
    }

    @Test fun chart() {
        assertEquals(listOf(0.0, 1000.0, 2000.0, 3000.0, 4000.0), axisTicks(3712.0))
        assertEquals(listOf(0.0, 50.0, 100.0, 150.0, 200.0), axisTicks(180.0))
        for (highest in listOf(0.4, 1.0, 3.0, 7.0, 9.0, 11.0, 99.0, 101.0, 2500.0, 12_345.0, 987_654.0)) {
            val ticks = axisTicks(highest)
            assertTrue("$highest", ticks.last() >= highest && ticks.size <= 6 && ticks.all { it % 1 == 0.0 })
        }
        val stats = YearStats(listOf(IncomeMonth("2026-03", 1200.0, 300.0, 100.0)), monthlyExpenses = listOf(ExpenseMonth("2026-05", 80.0, 2)), firstRecordYear = 2026, lastRecordYear = 2026)
        val months = monthFigures(2026, stats)
        assertEquals(MonthFigures("2026-03", 1200.0, 300.0, 100.0), months[2])
        assertEquals(listOf(10, 4, 0), listOf(monthToShow(months, "2026-11"), monthToShow(months, "2027-01"), monthToShow(monthFigures(2024, stats), "2027-01")))
        assertEquals(2025..2027, yearRange(stats, 2025, 2027))
    }

    @Test fun looks() {
        assertEquals(listOf("BK", "V", "JT", "?"), listOf("Bakkerij De Korenbloem", "voorbeeld", "Jan van der Test", "").map(::initials))
        assertEquals(clientHue(3), clientHue(-3L + 6))
        val look = categoryLooks(listOf("Reiskosten", "Eigen", "Ander"))
        assertEquals(3, listOf("Reiskosten", "Eigen", "Ander").map { look(it).hue }.toSet().size)
    }

    @Test fun clientFigures() {
        val client = Client(1, "A", address = "Straat 1", totalOpen = 300.0, totalOverdue = 100.0, invoiceCount = 2, stats = ClientStats(75.0, paidCount = 1, daysToPay = 10))
        assertTrue(clientSummary(client).danger)
        assertEquals("€ 100,00 te laat", plain(clientSummary(client).text))
        assertEquals(Owed(euro(100.0), null), owed(100.0, 100.0))
        assertEquals(Owed(null, euro(-20.0)), owed(-20.0, 0.0))
        val other = Client(2, "B", stats = ClientStats(25.0, paidCount = 3, daysToPay = 2))
        assertEquals(75, shareOf(client, listOf(client, other)))
        assertEquals(4, averageDaysToPay(listOf(client, other)))
    }

    @Test fun expenseLists() {
        fun expense(id: Long, amount: Double, date: String, category: String? = null, receipt: String? = null) = Expense(id, "Uitgave $id", amount, category, at(date), receiptPdfPath = receipt)
        val all = listOf(expense(1, 10.0, "2026-01-02", "Reiskosten"), expense(2, 20.0, "2026-01-05"), expense(3, 5.0, "2025-12-01", "Reiskosten", "/x"))
        assertEquals("2026", defaultYear(all, "2027"))
        assertEquals(listOf(1L, 2L), filterExpenses(all, ExpenseFilters(), "2026").map { it.id })
        assertEquals(listOf(3L), filterExpenses(all, ExpenseFilters(receipt = WITH_RECEIPT), ALL_YEARS).map { it.id })
        assertEquals(listOf("2026-01" to 30.0, "2025-12" to 5.0), byMonth(all).map { it.key to it.total })
        assertEquals(listOf(DEFAULT_CATEGORY, "Reiskosten"), byCategory(all).map { it.key })
        assertEquals("In ${2026} uitgegeven".length > 0, totalLabel(ExpenseFilters(), "2026").contains("2026"))
        assertEquals(t("cashflow.spentInAll"), totalLabel(ExpenseFilters(), ALL_YEARS))
    }

    @Test fun korLimit() {
        val kor = Kor(years = listOf(KorYear(2026, 16_500.0)))
        assertEquals(KorState.On, korState(kor))
        assertEquals(KorMeter(2026, 16_500.0, KorLevel.Near, Hue.Yellow, 3_500.0, 0.825f), korMeter(kor, 2026))
        assertEquals(0f, korMeter(kor, 2027).share)
        assertEquals(KorState.Ended, korState(kor.copy(isActive = false)))
    }

    @Test fun momentsInTheNetherlands() {
        assertEquals(day("2027-01-01"), dayOf(at("2026-12-31T23:30:00Z")))
        assertEquals(day("2026-07-02"), dayOf(at("2026-07-01T22:15:00Z")))
        assertEquals(day("2026-03-29").atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), at("2026-03-29"))
    }
}
