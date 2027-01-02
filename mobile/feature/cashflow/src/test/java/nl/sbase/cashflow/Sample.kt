package nl.sbase.cashflow

import java.time.LocalDate
import mockwebserver3.RecordedRequest
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Doc
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json

/** A made-up business as the server would answer it. */
internal class Sample(today: LocalDate = LocalDate.now(), nearLimit: Boolean = false, overLimit: Boolean = false) {
    private val year = today.year
    val names = listOf(
        TradeName(1, "Studio Voorbeeld", "Dorpsstraat 1, 1000 AA Teststad", "NL00 BANK 0000 0000 00", "00000000", null, invoiceCount = 9),
        TradeName(2, "Voorbeeld Fotografie", "Dorpsstraat 1, 1000 AA Teststad", invoiceCount = 2),
    )
    private val people = listOf("Bakkerij De Korenbloem", "Gemeente Teststad", "Fietsen Jansen & Zonen", "Stichting Het Lange Woordenboek van Nederland")
    private val about = listOf("Nieuwe website", "Huisstijl en drukwerk", null, "Onderhoud webshop")

    val invoices: List<Invoice> = (0 until 24).map { index ->
        val client = index % people.size
        val created = today.minusDays(index * 17L + 2)
        val status = when (index) { 0, 3 -> Status.DRAFT; 1, 2, 4 -> Status.SENT; 5 -> Status.OVERDUE; else -> Status.PAID }
        val lines = listOf(
            LineInput("Ontwerp van de startpagina en het menu", momentOf(created.minusDays(9)), LineType.HOURS, 6.5, 82.5, null, null, null),
            LineInput("", momentOf(created.minusDays(4)), LineType.TRAVEL, 48.0, 0.23, null, null, null),
            LineInput("Lettertype, licentie voor een jaar", momentOf(created.minusDays(3)), LineType.SERVICE, 1.0, 120.0 + index * 35, null, null, null),
            LineInput("", null, LineType.DISCOUNT, null, null, PERCENTAGE, 10.0, null),
        )
        val totals = lineTotals(lines)
        Invoice(
            id = 100L - index, invoiceNumber = "${created.year}-${(40 - index).toString().padStart(3, '0')}", name = about[client], status = status,
            dateCreated = momentOf(created), paymentDueDate = momentOf(if (index == 5) created.plusDays(30) else maxOf(created.plusDays(14), today)),
            datePaid = if (status == Status.PAID) momentOf(created.plusDays(8L + index % 5)) else null, createdAt = "$created 10:00:00",
            mailedAt = if (status == Status.DRAFT) null else momentOf(created) + 36_000_000, turnoverBefore = 4000.0,
            projectId = about[client]?.let { client + 1L }, projectName = about[client], clientId = client + 1L, clientName = people[client],
            clientAddress = if (client == 3) null else "Marktplein ${client + 4}, 1000 AB Teststad", clientEmail = "administratie@voorbeeld.test",
            tradeNameId = 1, tradeNameDisplay = names[0].displayName, tradeNameAddress = names[0].address, tradeNameIban = names[0].iban, tradeNameKvk = names[0].kvkNumber,
            lines = lines.mapIndexed { at, line ->
                Line(index * 10L + at, 100L - index, line.date, line.taskDescription, line.quantity ?: 1.0, line.unitPrice ?: 0.0, totals[at], line.type, line.discountType, line.discountValue)
            },
            total = sumAmounts(totals),
        )
    }
    private fun of(client: Long) = invoices.filter { it.clientId == client }
    private fun open(rows: List<Invoice>) = rows.filter { it.status == Status.SENT || it.status == Status.OVERDUE }

    val clients = people.mapIndexed { index, name ->
        val own = of(index + 1L)
        Client(
            index + 1L, name, "Marktplein ${index + 4}, 1000 AB Teststad", "administratie@voorbeeld.test", "0000000$index", 82.5, 14 + index * 8, createdAt = "$year-01-01 10:00:00",
            invoiceCount = own.size, projectCount = 1, totalOpen = sumAmounts(open(own).map { it.total }), totalOverdue = sumAmounts(own.filter { it.status == Status.OVERDUE }.map { it.total }),
            lastTradeNameId = 1,
            stats = ClientStats(
                sumAmounts(own.filter { it.status == Status.PAID }.map { it.total }), own.size, own.count { it.status == Status.PAID }, 850.0, 9 + index, own.first().dateCreated,
                listOf(ClientYear(year - 1, 3200.0 + index * 700, 300.0), ClientYear(year, 900.0 * (index + 1), 450.0, 200.0)),
            ),
        )
    }
    val projects = about.mapIndexedNotNull { index, name ->
        name?.let { Project(index + 1L, it, "Een rustige site waar bezoekers snel vinden wat ze zoeken.", "Teststad", "$year-01-01 10:00:00", index + 1L, people[index], tradeNameId = 1, tradeNameDisplay = names[0].displayName, invoiceCount = of(index + 1L).size, totalBilled = 4300.0, totalOpen = 820.0) }
    }
    /** All of them are in one year, or the list, which shows one year, would depend on the day the test runs. */
    private val spentUntil = if (today.dayOfYear > 150) today else LocalDate.of(year - 1, 12, 20)
    val expenses = (0 until 14).map { index ->
        Expense(
            index + 1L, listOf("Treinkaartje Teststad", "Laptopstandaard", "Hosting", "Boek over typografie")[index % 4], 12.5 + index * 23.17,
            listOf("Reiskosten", "Hardware", "Software", null)[index % 4], momentOf(spentUntil.minusDays(index * 11L + 1)), 1, names[0].displayName,
            if (index % 3 == 0) "/uploads/cashflow/bon.pdf" else null, if (index % 3 == 0) "bon.pdf" else null, if (index == 0) "Retour, tweede klas" else null, "$year-01-01 10:00:00",
        )
    }
    val kor = if (overLimit) Kor(
        isChosen = true, years = listOf(KorYear(year, 20_475.24)), notice = KorNotice("over", year, 20_475.24, listOf(KorInvoice(99, "$year-014"))), differentDrafts = 2,
    ) else if (nearLimit) Kor(isChosen = true, years = listOf(KorYear(year, 17_800.0)), notice = KorNotice("near", year, 17_800.0), differentDrafts = 2) else Kor(isChosen = true, years = listOf(KorYear(year, 6_420.5)))

    fun stats(year: Int) = YearStats(
        monthlyIncome = (1..12).map { month ->
            IncomeMonth("$year-${month.toString().padStart(2, '0')}", if (month < 10) 600.0 + month * 173 % 900 else 0.0, if (month in 8..10) 480.0 else 0.0, if (month == 11) 350.0 else 0.0)
        },
        statusTotals = listOf(StatusTotal(Status.PAID, 18, 14_300.0)), open = OpenTotal(2590.0, 4, 1), totalPaid12m = 9_320.0, totalPlanned = 350.0, plannedCount = 1,
        monthlyExpenses = (1..12).map { ExpenseMonth("$year-${it.toString().padStart(2, '0')}", 40.0 + it * 31 % 160, 2) }, totalExpenses12m = 1_204.5, netProfit12m = 8_115.5,
        firstRecordYear = year - 1, lastRecordYear = year,
    )

    fun serve(server: FakeServer) {
        fun <T : Any> Doc<T>.text(value: T) = AppJson.encodeToString(serializer, value)
        val answers = mapOf(
            CashflowDocs.invoices.path to CashflowDocs.invoices.text(invoices.map { it.row() }), CashflowDocs.clients.path to CashflowDocs.clients.text(clients),
            CashflowDocs.projects.path to CashflowDocs.projects.text(projects), CashflowDocs.tradeNames.path to CashflowDocs.tradeNames.text(names),
            CashflowDocs.expenses.path to CashflowDocs.expenses.text(expenses), CashflowDocs.kor.path to CashflowDocs.kor.text(kor),
        )
        server.answer = { request: RecordedRequest ->
            val path = request.url.encodedPath.removePrefix("/api")
            val id = path.removePrefix("/cashflow/invoices/").toLongOrNull()
            when {
                // Away whenever something is sent, so every change waits on the phone.
                request.method != "GET" -> json("""{"error":"common.serverError"}""", 503)
                path == "/cashflow/dashboard" -> request.url.queryParameter("year")!!.toInt().let { json(CashflowDocs.dashboard(it).text(stats(it))) }
                id != null -> json(CashflowDocs.invoice(id).text(invoices.first { it.id == id }))
                else -> answers.entries.firstOrNull { it.key.substringBefore('?') == path }?.let { json(it.value) } ?: json("""{"error":"common.notFound"}""", 404)
            }
        }
    }
}
