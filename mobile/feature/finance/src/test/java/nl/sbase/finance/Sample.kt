package nl.sbase.finance

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.RecordedRequest
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Doc
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json

/** Made-up accounts and payments over [months] months, as a bank file and as answers of the server. */
class Sample(private val today: LocalDate = LocalDate.of(2027, 1, 1), months: Long = 14) {
    data class Payment(val account: Int, val date: LocalDate, val cents: Long, val name: String, val description: String, val other: Int? = null, val method: String)

    private val start = today.minusMonths(months).withDayOfMonth(1)
    val payments: List<Payment> = buildList {
        add(Payment(1, start, 250_000, "Startsaldo", "Beginstand", method = "GT"))
        add(Payment(2, start, 800_000, "Startsaldo", "Beginstand", method = "GT"))
        var day = start.plusDays(1)
        while (day <= today) {
            fun pay(cents: Long, name: String, text: String, method: String = "IC") = add(Payment(1, day, cents, name, text, method = method))
            when (day.dayOfMonth) {
                1 -> pay(-98_500, "Woonstichting Voorbeeld", "Huur ${Days.monthName(day)} IBAN: NL00DEMO0000000011")
                3 -> pay(-1_299, "Filmdienst", "Maandabonnement IBAN: NL00DEMO0000000012")
                5 -> pay(-2_250, "Sportclub Noord", "Contributie")
                12 -> pay(-13_875, "Energie Voorbeeld BV", "Termijnbedrag IBAN: NL00DEMO0000000013")
                24 -> pay(312_450, "Werkgever Voorbeeld BV", "Salaris ${Days.monthName(day)}", "OV")
                26 -> {
                    add(Payment(1, day, -35_000, "Eigen spaarrekening", "Sparen", 2, "GT"))
                    add(Payment(2, day, 35_000, "Eigen betaalrekening", "Sparen", 1, "GT"))
                }
            }
            val seed = day.toEpochDay()
            if (seed % 3 == 0L) pay(-(1_250 + seed * 137 % 6_900), "Supermarkt De Hoek ${seed % 2 + 1}", "Pasnummer 001 Kassa ${seed % 7}", "BA")
            if (seed % 11 == 0L) pay(-(900 + seed * 71 % 4_200), "Café Het Plein", "Pasnummer 001", "BA")
            if (seed % 17 == 0L) pay(-(1_500 + seed * 53 % 9_000), "Boekhandel Letters", "Bestelling ${seed % 1000}", "GT")
            day = day.plusDays(1)
        }
    }
    private val end get() = payments.maxOf { it.date }

    /** As the bank gives it: newest first, with the balance after each payment. */
    fun csv(): String {
        val balances = LongArray(3)
        val lines = payments.map { row ->
            balances[row.account] += row.cents
            fun money(cents: Long) = "${if (cents < 0) "-" else ""}${kotlin.math.abs(cents) / 100},${(kotlin.math.abs(cents) % 100).toString().padStart(2, '0')}"
            listOf(
                row.date.toString().replace("-", ""), row.name, IBAN + row.account, row.other?.let { IBAN + it }.orEmpty(), row.method,
                if (row.cents < 0) "Af" else "Bij", money(kotlin.math.abs(row.cents)), "", row.description, money(balances[row.account]),
            ).joinToString(";") { "\"$it\"" }
        }
        return "\"Datum\";\"Naam / Omschrijving\";\"Rekening\";\"Tegenrekening\";\"Code\";\"Af Bij\";\"Bedrag (EUR)\";\"Mutatiesoort\";\"Mededelingen\";\"Saldo na mutatie\"\n" +
            lines.reversed().joinToString("\n")
    }

    val accounts = listOf(
        Account(1, "Betaalrekening", "Betaalrekening", null, null, "ING", "current", start.toString()),
        Account(2, "Vakantie en buffer", "Spaarrekening", "case", "orange", "ING", "savings", start.toString()),
    )
    val rows: List<Transaction> = payments.mapIndexed { index, row ->
        Transaction(index + 1L, row.account.toLong(), row.date.toString(), row.cents, row.name, row.description, row.other != null, row.other?.toLong(), if (row.method == "BA") "terminal" else if (row.method == "IC") "directDebit" else "transfer")
    }.sortedWith(Book.newestFirst)
    val history: History = run {
        val days = ChronoUnit.DAYS.between(start, today).toInt() + 1
        History(start, days, accounts.map { account ->
            val own = payments.filter { it.account.toLong() == account.id }.groupBy { it.date }
            val balances = LongArray(days)
            val seen = IntArray(days)
            var total = 0L
            var last = 0
            repeat(days) { index ->
                val day = start.plusDays(index.toLong())
                own[day]?.let { list ->
                    total += list.sumOf { it.cents }
                    last = day.toEpochDay().toInt()
                }
                balances[index] = total
                seen[index] = last
            }
            Track(account, balances, seen)
        })
    }
    val data = FinanceData(
        90_000, accounts,
        history.tracks.flatMap { track -> (0 until history.days).filter { track.lastDateAt(it) == history.start.plusDays(it.toLong()) }.map { Observation(track.account.id, history.start.plusDays(it.toLong()).toString(), track.balanceAt(it)!!) } },
        today.toString(),
    )
    val book = Book(rows, history)
    val subscriptions: Subscriptions = run {
        val found = listOf("Woonstichting Voorbeeld", "Filmdienst", "Sportclub Noord", "Energie Voorbeeld BV", "Café Het Plein").mapIndexed { index, name ->
            subscriptionFrom(rows.filter { it.name == name }, if (index == 4) Cadence.Irregular else Cadence.Monthly, end.toString(), end.toString())!!
        }.map { if (it.name == "Sportclub Noord") it.copy(active = false, inactive = true) else it }
        Subscriptions(asOf = end.toString(), lastImportedDate = end.toString()).withEntries(found)
    }

    /** Answers every document the module asks for. */
    fun serve(server: FakeServer, data: FinanceData = this.data) {
        fun <T : Any> Doc<T>.text(value: T) = AppJson.encodeToString(serializer, value)
        val pages = rows.chunked(PAGE_SIZE)
        server.answer = { request: RecordedRequest ->
            val path = request.url.encodedPath.removePrefix("/api") + (request.url.encodedQuery?.let { "?$it" } ?: "")
            when {
                path == FinanceDocs.data.path -> json(FinanceDocs.data.text(data))
                path == FinanceDocs.subscriptions.path -> json(FinanceDocs.subscriptions.text(subscriptions))
                path == FinanceDocs.history.path -> json(FinanceDocs.history.text(history))
                path.startsWith("/finance/transactions?page=") -> {
                    val page = request.url.queryParameter("page")!!.toInt()
                    json(FinanceDocs.transactions(page).text(TransactionPage(pages[page - 1], rows.size, page, PAGE_SIZE)))
                }
                path.startsWith("/finance/transactions") -> json(FinanceDocs.transactions(1).text(TransactionPage(rows.take(1), rows.size, 1, 1)))
                path.startsWith("/finance/dashboard?period=month") -> json("""{"budget":{"month":"2026-12-01","limitCents":90000,"spendingCents":66355}}""")
                path == "/finance/import/preview" -> json(AppJson.encodeToString(ImportPreview.serializer(), PREVIEW))
                else -> json(JsonObject(mapOf("error" to JsonPrimitive("common.notFound"))).toString(), 404)
            }
        }
    }

    companion object {
        const val IBAN = "NL00DEMO000000000"
        val PREVIEW = ImportPreview(
            FORMAT_CSV,
            listOf(
                ImportSource("a", "…0001", "ING", "current", "Betaalrekening", 0, 1, false, "2026-12-01", "2027-01-01", 41, listOf(ImportBalance("2026-12-30", 412_340), ImportBalance("2027-01-01", 303_840))),
                ImportSource("b", "…0009", "ING", "savings", null, 0, null, true, "2026-12-01", "2026-12-31", 4),
            ),
            45,
        )

        fun camt(today: LocalDate): String {
            val first = today.minusDays(9)
            fun balance(code: String, amount: String, day: LocalDate) =
                "<Bal><Tp><CdOrPrtry><Cd>$code</Cd></CdOrPrtry></Tp><Amt Ccy=\"EUR\">$amount</Amt><CdtDbtInd>CRDT</CdtDbtInd><Dt><Dt>$day</Dt></Dt></Bal>"
            return "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:camt.053.001.02\"><BkToCstmrStmt><GrpHdr><MsgId>DEMO</MsgId></GrpHdr><Stmt><Id>DEMO</Id>" +
                "<Acct><Id><IBAN>NL00ASNB0000000077</IBAN></Id><Ccy>EUR</Ccy><Nm>Voorbeeld derde</Nm><Svcr><FinInstnId><BIC>ASNBNL2A</BIC></FinInstnId></Svcr></Acct>" +
                balance("OPBD", "100.00", first) + balance("CLBD", "80.00", first.plusDays(1)) +
                "<Ntry><Amt Ccy=\"EUR\">20.00</Amt><CdtDbtInd>DBIT</CdtDbtInd><Sts>BOOK</Sts><BookgDt><Dt>${first.plusDays(1)}</Dt></BookgDt><NtryDtls><TxDtls><RltdPties><Cdtr><Nm>Voorbeeldwinkel</Nm></Cdtr></RltdPties>" +
                "<RmtInf><Ustrd>Voorbeeld &amp; proef</Ustrd></RmtInf></TxDtls></NtryDtls></Ntry></Stmt></BkToCstmrStmt></Document>"
        }
    }
}
