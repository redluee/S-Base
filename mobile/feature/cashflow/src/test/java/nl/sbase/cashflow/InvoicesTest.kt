package nl.sbase.cashflow

import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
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

/** The list, the texts and the form of invoices, with the cases of the website. */
@RunWith(RobolectricTestRunner::class)
class InvoicesTest {
    @Before fun words() = Lang.load(ApplicationProvider.getApplicationContext())

    private fun on(month: Int, date: Int, year: Int = 2026) = momentOf(LocalDate.of(year, month, date))
    private fun row(id: Long, client: String = "Café Het Hoekje", created: Long? = on(1, id.toInt())) = InvoiceRow(
        id, "2026-${id.toString().padStart(3, '0')}", status = Status.SENT, dateCreated = created, paymentDueDate = on(2, id.toInt()), clientId = 1,
        clientName = client, createdAt = "2026-06-01 10:00:00", bookedAt = created ?: on(6, 1), total = id * 100.0,
    )

    private fun List<InvoiceRow>.find(query: String = "", clientId: Long? = null, projectId: Long? = null, year: String = "") =
        filterInvoices(this, InvoiceFilters(query, clientId, projectId, year)).map { it.id.toInt() }

    @Test fun searching() {
        val list = listOf(
            row(1).copy(projectId = 4, projectName = "Nieuwe website", total = 742.5), row(2, "Fietsen Jansen").copy(clientId = 2),
            row(3).copy(status = Status.PAID, datePaid = on(1, 3, 2027), bookedAt = on(1, 3, 2027)),
        )
        assertEquals(listOf(2), list.find("2026-002"))
        assertEquals(listOf(1), list.find("cafe website"))
        assertEquals(listOf(1), list.find("742,50"))
        assertEquals(emptyList<Int>(), list.find("bestaat niet"))
        assertEquals(listOf(1, 3), list.find(clientId = 1))
        assertEquals(listOf(1), list.find(clientId = 1, projectId = 4))
        assertEquals(listOf(1, 2, 3), list.find(year = "2026"))
        assertEquals(listOf(3), list.find(year = paidIn(2027)))
        assertEquals(emptyList<Int>(), list.find(year = paidIn(2026)))
        assertEquals(YearOptions(listOf(2026), listOf(2027, 2024)), yearOptions(list, paidIn(2024)))
        assertEquals(YearOptions(listOf(2026, 2023), listOf(2027)), yearOptions(list, "2023"))
    }

    @Test fun searchingOnDates() {
        val list = listOf(
            row(1, created = on(12, 20)), row(2, "Bakkerij Voorbeeld", on(12, 2)), row(3, created = on(3, 20)),
            row(4, created = on(12, 20, 2025)).copy(invoiceNumber = "2025-004"), row(5, created = null).copy(createdAt = "2026-12-20 10:00:00"),
        )
        for (query in listOf("20 dec", "20 dec.", "20 December", "20-12")) assertEquals(query, listOf(1, 4), list.find(query))
        for (query in listOf("20-12-2026", "20/12/2026", "20-12-26")) assertEquals(query, listOf(1), list.find(query))
        assertEquals(listOf(4), list.find("20 dec 2025"))
        assertEquals(emptyList<Int>(), list.find("20-13-2026"))
        assertEquals(listOf(1, 2, 5), list.find("december 2026"))
        assertEquals(listOf(1, 2, 4, 5), list.find("dec"))
        assertEquals(listOf(2), list.find("bakkerij december 2026"))
        assertEquals(emptyList<Int>(), list.find("bakkerij 20 dec"))
        val lines = listOf(row(1).copy(lineText = "Onderhoud december 2025", invoiceNumber = "2026-020"))
        assertEquals(listOf(1, 1, 0, 0), listOf("december 2025", "onderhoud dec", "20 dec", "december 2026").map { lines.find(it).size })
        assertEquals(listOf(1), listOf(row(1, "Mei & Zonen", on(6, 1)), row(2, created = on(6, 2))).find("mei zonen"))
    }

    @Test fun groupsAndOrder() {
        val list = listOf(
            row(1, created = on(12, 20)).copy(total = 0.1), row(2, created = null).copy(createdAt = "2026-12-01 10:00:00", total = 0.2),
            row(3, created = on(11, 5)).copy(total = 40.0), row(4, created = on(11, 1)).copy(total = 2.0),
        )
        val draft = row(6, created = on(11, 20)).copy(status = Status.DRAFT, total = 990.0)
        fun summary(rows: List<InvoiceRow>, shown: Int) = invoiceGroups(rows, shown).map { Triple(it.month, it.total, it.rows.map(InvoiceRow::id)) }
        assertEquals(
            listOf(Triple(null, 990.0, listOf(6L)), Triple("2026-12", 0.3, listOf(1L, 2L)), Triple("2026-11", 42.0, listOf(3L, 4L))), summary(list + draft, 50),
        )
        assertEquals(listOf(Triple("2026-12", 0.3, listOf(1L, 2L)), Triple("2026-11", 42.0, listOf(3L))), summary(list, 3))
        val due = listOf(row(1).copy(paymentDueDate = null), row(2), row(3))
        assertEquals(listOf(2L, 3L, 1L), sortInvoices(due, Sort.DueFirst).map { it.id })
        assertEquals(listOf(3L, 2L, 1L), sortInvoices(due, Sort.DueLast).map { it.id })
        val two = listOf(row(1, "B").copy(invoiceNumber = "2026-10", total = 5.0), row(2, "A").copy(invoiceNumber = "2026-9", total = 9.0))
        for (sort in listOf(Sort.NumberUp, Sort.ClientUp, Sort.Highest)) assertEquals(sort.name, listOf(2L, 1L), sortInvoices(two, sort).map { it.id })
        val open = listOf(row(1).copy(paymentDueDate = null), row(2).copy(paymentDueDate = on(3, 1)), row(3).copy(status = Status.OVERDUE, paymentDueDate = on(1, 1)), row(4).copy(status = Status.PAID))
        assertEquals(listOf(3L, 2L, 1L), openInvoices(open).map { it.id })
        assertTrue(matchesStatus(Status.OVERDUE, FILTER_OPEN) && !matchesStatus(Status.SENT, Status.OVERDUE))
    }

    @Test fun rowTexts() {
        val one = row(22, created = on(12, 20)).copy(paymentDueDate = on(12, 30))
        assertEquals("2026-022 · 20 dec", invoiceLine(one, RowDate.InMonth))
        assertEquals("2026-022 · 20 dec 2026", invoiceLine(one, RowDate.Invoice, day("2027-01-02")))
        assertEquals("2026-022 · uiterlijk 30 dec", invoiceLine(one, RowDate.Due, day("2026-12-28")))
        assertEquals("2026-024 · zonder datum", invoiceLine(row(24, created = null), RowDate.InMonth))
        val now = day("2026-02-10")
        assertEquals("17 dagen te laat", statusNote(Status.OVERDUE, on(1, 24), now))
        assertEquals("1 dag te laat", statusNote(Status.OVERDUE, on(2, 9), now))
        assertEquals(listOf("vandaag betalen", "nog tot morgen", "nog 8 dagen", "5 dagen"), listOf(10, 11, 18, 5).map { statusDetail(Status.SENT, on(2, it), null, now) })
        assertTrue(earlyPaymentHint(day("2026-01-09"), on(1, 10))!!.contains("10 januari 2026"))
        assertNull(earlyPaymentHint(day("2026-01-10"), on(1, 10)))
    }

    private val line = Line(1, 1, on(11, 3), "Ontwerp", 4.0, 75.0, 300.0, LineType.HOURS)
    private val invoice = Invoice(
        1, "2026-014", status = Status.SENT, dateCreated = on(11, 5), paymentDueDate = on(11, 19), projectId = 1, projectName = "Nieuwe website", clientId = 1,
        clientName = "Voorbeeld BV", clientAddress = "Marktplein 5, 1000 AA Teststad", tradeNameId = 1, tradeNameDisplay = "Voorbeeldstudio",
        tradeNameAddress = "Dorpsstraat 1", tradeNameIban = "NL00 BANK 0000 0000 00", lines = listOf(line), total = 300.0, createdAt = "2026-11-05 10:00:00",
    )

    @Test fun lineTexts() {
        assertEquals("4 uur × € 75,00", plain(describeLine(line)))
        assertEquals("40 km × € 0,23", plain(describeLine(line.copy(type = LineType.TRAVEL, quantity = 40.0, unitPrice = 0.23))))
        assertEquals("Korting 12,5%", plain(describeLine(line.copy(type = LineType.DISCOUNT, discountType = PERCENTAGE, discountValue = 12.5))))
        assertEquals("Korting € 50,00", plain(describeLine(line.copy(type = LineType.DISCOUNT, discountType = AMOUNT, discountValue = 50.0))))
    }

    @Test fun mails() {
        val now = day("2026-11-10")
        val later = day("2026-12-10")
        val first = emailText(invoice, today = now)
        assertEquals("Factuur 2026-014", first.subject)
        assertTrue("Hierbij ontvangt u factuur 2026-014 voor Nieuwe website" in first.message && "uiterlijk 19 november 2026" in first.message && first.message.endsWith("Voorbeeldstudio"))
        val late = invoice.copy(status = Status.OVERDUE, mailedAt = on(11, 5))
        val reminder = emailText(late, true, later)
        assertEquals("Herinnering: factuur 2026-014", reminder.subject)
        assertTrue("De uiterste betaaldatum was 19 november 2026" in reminder.message && "vervangt" !in reminder.message)
        val changed = invoice.copy(mailedAt = on(11, 5), changedAt = on(11, 6))
        assertTrue("vervangt" in emailText(changed, today = now).message)
        assertFalse("vervangt" in emailText(changed.copy(mailedAt = on(11, 7)), today = now).message)
        val credit = emailText(invoice.copy(total = -250.0), today = now).message
        assertTrue("€ 250,00" in plain(credit)!! && "uiterlijk" !in credit)
        assertFalse("uiterlijk" in emailText(invoice.copy(status = Status.PAID), today = now).message)
    }

    private fun gaps(invoice: Invoice) = invoiceWarnings(invoice).map { it.text }

    @Test fun whatIsMissing() {
        assertEquals(emptyList<String>(), gaps(invoice))
        assertEquals(1, gaps(invoice.copy(tradeNameDisplay = null, tradeNameIban = null, tradeNameAddress = null)).size)
        assertEquals(
            listOf(Where.Sender, Where.Client, Where.Invoice), invoiceWarnings(invoice.copy(tradeNameAddress = null, clientAddress = " ", dateCreated = null)).map { it.where },
        )
        assertEquals(listOf("Adres en e-mailadres van de klant ontbreken"), gaps(invoice.copy(clientAddress = null)))
        assertEquals(3, gaps(invoice.copy(lines = listOf(line, line.copy(date = null, taskDescription = " ", quantity = 0.0)))).count { "Regel 2" in it })
        assertEquals(emptyList<String>(), gaps(invoice.copy(dateService = on(11, 1), lines = listOf(line.copy(date = null)))))
        assertEquals(1, gaps(invoice.copy(isKor = false)).size)
        assertEquals(emptyList<String>(), gaps(invoice.copy(isKor = false, lines = listOf(line.copy(taskDescription = "Ontwerp, btw verlegd")))))
        val charged = invoice.copy(isKor = false, lines = listOf(line.copy(vatRate = 21)), vatTotal = 63.0, total = 363.0)
        assertEquals(listOf("Btw-nummer van je handelsnaam ontbreekt"), gaps(charged))
        assertEquals(listOf(0, 1), listOf(19_700.0, 19_700.01).map { gaps(invoice.copy(turnoverBefore = it)).size })
    }

    private fun typed(rate: Double? = 75.0) = newLine(rate).copy(description = "Werk")
    private val draft = DraftInvoice(3, null, 1, "2026-014", dateCreated = "2026-11-05")

    @Test fun formLines() {
        assertTrue(newLine(75.0).isBlank && newLine(null).copy(date = "2026-11-01").isBlank)
        assertFalse(newLine(75.0).copy(unitPrice = "100", typedPrice = true).isBlank)
        assertFalse(newLine(null).copy(type = LineType.DISCOUNT, discountValue = "10").isBlank)
        val lines = listOf(typed().copy(quantity = "2"), newLine(75.0), typed().copy(type = LineType.DISCOUNT, discountValue = "10"))
        val withLines = draft.copy(lines = lines)
        assertEquals(listOf(150.0, -15.0), withLines.amounts().values.toList())
        assertEquals(135.0, withLines.asInvoice(null, 0, null, null, null, null, 0.0).total, 0.0)
        val next = nextLine(listOf(typed().copy(date = "2026-11-03", vatRate = 9)), 80.0)
        assertEquals(listOf("2026-11-03", "80", "", "9"), listOf(next.date, next.unitPrice, next.description, next.vatRate.toString()))
        val rates = listOf(typed().copy(unitPrice = "120", typedPrice = true), typed(null), typed(), typed().copy(type = LineType.TRAVEL, unitPrice = ""))
        assertEquals(listOf("120", "90", "90", ""), rates.withClientRate(90.0).map { it.unitPrice })
        assertEquals("", typed().withType(LineType.TRAVEL, 75.0).unitPrice)
        assertEquals("75", typed().withType(LineType.TRAVEL, 75.0).withType(LineType.HOURS, 75.0).unitPrice)
        val vat = draft.copy(isKor = false, lines = listOf(typed().copy(quantity = "2"), typed().copy(quantity = "1", vatRate = 9)))
        val made = vat.asInvoice(null, 0, null, null, null, null, 0.0)
        assertEquals(listOf(38.25, 263.25), listOf(made.vatTotal, made.total))
        assertEquals(listOf(null, null), vat.copy(isKor = true).asInvoice(null, 0, null, null, null, null, 0.0).lines.map { it.vatRate })
        val free = draftOf(invoice.copy(lines = listOf(line.copy(unitPrice = 0.0))), 75.0).lines.withClientRate(90.0)
        assertEquals("", free.single().unitPrice)
        assertEquals(draft.copy(lines = listOf(lines[0])).content(), draft.copy(lines = lines.take(2), datePaid = "2026-11-25").content())
    }

    @Test fun formSummaries() {
        fun summary(line: DraftLine, isKor: Boolean = true) = line.summary(isKor).let { it.title to plain(it.meta) }
        assertEquals("Werk" to "1 uur × € 75,00", summary(typed()))
        assertEquals("Werk" to "1 uur × € 75,00 · 9% btw", summary(typed().copy(vatRate = 9), false))
        assertEquals("Korting 10%" to "", summary(typed().copy(description = "", type = LineType.DISCOUNT, discountValue = "10")))
        assertEquals(t("cashflow.newLine") to "", summary(newLine(75.0)))
        val none = emptySet<String>()
        assertEquals("2026-014 · 5 nov", draft.numberSummary(on(11, 19), none, day("2026-11-19")).value)
        assertEquals(t("cashflow.termPassed"), draft.numberSummary(on(11, 19), none, day("2026-11-20")).attention)
        val dated = typed().copy(date = "2026-11-01")
        assertEquals("1 nov 2026 – 18 nov 2026", draft.copy(lines = listOf(dated, typed().copy(date = "2026-11-18"), newLine(75.0))).periodSummary(null).value)
        val undated = typed()
        assertEquals("Regel 2 zonder datum", draft.copy(lines = listOf(dated, undated)).periodSummary(null).attention)
        assertNull(draft.copy(lines = listOf(dated, undated)).periodSummary(undated.localId).attention)
        assertEquals("Betaald · 20 nov 2026", draft.copy(status = Status.PAID, datePaid = "2026-11-20").statusSummary(null).value)
        assertEquals("Openstaand · verstuurd 5 nov", draft.copy(status = Status.SENT).statusSummary(invoice.copy(mailedAt = on(11, 5))).value)
        assertEquals(t("cashflow.emailMissing"), clientGap(Client(1, "A"), none, Status.DRAFT))
        assertNull(clientGap(Client(1, "A"), none, Status.SENT))
        assertEquals(t("cashflow.noIban"), draft.senderGap(setOf("cashflow.missing.iban", "cashflow.missing.senderAddress")))
        assertNull(draft.copy(clientId = null).senderGap(setOf("cashflow.missing.sender")))
    }

    @Test fun formRules() {
        val names = listOf(TradeName(7, "A"), TradeName(8, "B"))
        assertEquals(8L, usualSender(names, Client(1, "K", lastTradeNameId = 7), Project(1, "P", clientId = 1, tradeNameId = 8)))
        assertEquals(7L, usualSender(names, Client(1, "K", lastTradeNameId = 7), Project(1, "P", clientId = 1)))
        assertEquals(7L, usualSender(names.take(1), null, null))
        assertNull(usualSender(names, Client(1, "K"), null))
        val kor = Kor(years = listOf(KorYear(2025, 500.0), KorYear(2026, 12_000.0)))
        val saved = invoice.copy(total = 2000.0, turnoverBefore = 9000.0)
        fun before(date: String, saved: Invoice?) = turnoverBefore(kor, date, saved)
        assertEquals(listOf(12_000.0, 500.0, 0.0), listOf("2026-11-05", "2025-11-05", "2027-01-05").map { before(it, null) })
        assertEquals(listOf(9000.0, 10_000.0, 500.0), listOf("2026-11-05", "2026-11-20", "2025-11-05").map { before(it, saved) })
        val rows = listOf(row(14))
        assertEquals(setOf("invoiceNumber", "lines"), draft.errors(true, rows, null).keys)
        assertEquals(emptySet<String>(), draft.errors(false, rows, 14).keys)
        assertEquals(setOf("lines"), draft.copy(lines = listOf(typed().copy(quantity = "x"))).errors(false, rows, 14).keys)
        assertEquals(setOf("datePaid", "lines"), draft.copy(status = Status.PAID).errors(false, rows, 14).keys)
    }
}
