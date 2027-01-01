package nl.sbase.cashflow

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Outbox
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Every document and every kind of change against a real backend; cleans up after itself. No mail is ever sent: that backend can not. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveTest {
    private val core by lazy { liveCore() }
    private val store get() = core.store
    private val today = LocalDate.now()
    private val docs = listOf<Doc<*>>(
        CashflowDocs.invoices, CashflowDocs.clients, CashflowDocs.projects, CashflowDocs.tradeNames, CashflowDocs.expenses, CashflowDocs.kor,
        CashflowDocs.dashboard(today.year), CashflowDocs.dashboard(today.year - 1),
    )
    private val invoices = mutableSetOf<Long>()
    private val differences = mutableListOf<String>()

    /** What both sides must agree on: not the moment of saving, and not the ids of lines. */
    private fun comparable(value: Any?): Any? = when (value) {
        is List<*> -> value.map(::comparable).sortedBy { it.toString() }
        is InvoiceRow -> value.copy(createdAt = "", changedAt = null)
        is Invoice -> value.copy(createdAt = "", changedAt = null, lines = value.lines.map { it.copy(id = 0, invoiceId = 0) })
        // The days to pay are a rounded average, which cannot be taken apart exactly. Neither is known which invoice was the last but one.
        is Client -> value.copy(createdAt = "", stats = value.stats.copy(daysToPay = value.stats.daysToPay?.let { 0 }, lastInvoiceAt = null))
        is Project -> value.copy(createdAt = "")
        is TradeName -> value.copy(createdAt = "")
        is YearStats -> value.copy(
            // Without the other invoices of that year nobody knows whether one with btw is left.
            hasVat = false, statusTotals = value.statusTotals.sortedBy { it.status }.map { it.copy(total = roundToCents(it.total)) },
        )
        is Expense -> value.copy(createdAt = "")
        else -> value
    }

    private suspend fun watched() = docs + invoices.map { CashflowDocs.invoice(store.currentId(it)) }

    /** [only] is for what the phone cannot work out by itself: it then only has to take over the answer of the server. */
    private suspend fun agree(what: String, only: (Doc<*>) -> Boolean = { true }) {
        Outbox(core.api, store).flush()
        assertTrue("$what: " + store.pending.value.map { it.row.error to it.change }, store.pending.value.isEmpty())
        val all = watched()
        val shown = all.map { comparable(store.peek(it)) }
        for (doc in all) assertNull("$what: ${doc.path}", store.refresh(doc))
        for ((index, doc) in all.withIndex()) if (shown[index] != null && only(doc)) {
            val real = comparable(store.peek(doc)).pretty().lines()
            val seen = shown[index].pretty().lines()
            if (real != seen) differences += "$what: ${doc.path} should be ${real - seen.toSet()} but was ${seen - real.toSet()}"
        }
    }

    private fun Any?.pretty() = toString().replace("), ", "),\n").replace(", ", ",\n  ")

    private suspend fun lists() = FormLists(
        store.peek(CashflowDocs.clients)!!, store.peek(CashflowDocs.projects)!!, store.peek(CashflowDocs.tradeNames)!!, store.peek(CashflowDocs.invoices)!!,
        store.peek(CashflowDocs.kor)!!,
    )

    private suspend fun make(data: FormData, change: (DraftInvoice) -> DraftInvoice): Long {
        val state = androidx.compose.runtime.mutableStateOf(data.copy(draft = change(data.draft)))
        val saved = InvoiceForm(state, lists(), store).save()
        assertEquals(emptyMap<String, String>(), state.value.errors)
        invoices += saved!!.id
        return saved.id
    }

    private suspend fun full(id: Long) = CashflowDocs.invoice(store.currentId(id)).let { doc ->
        store.peek(doc) ?: run {
            assertNull(store.refresh(doc))
            store.peek(doc)!!
        }
    }

    private fun hours(text: String, count: String, price: String, day: LocalDate, rate: Int? = 21) =
        DraftLine(description = text, quantity = count, unitPrice = price, typedPrice = true, date = day.toString(), vatRate = rate)

    private suspend fun file(name: String): nl.sbase.core.store.LocalFile {
        val source = File(core.context.cacheDir, name).apply { writeBytes("%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF".toByteArray()) }
        return core.files.take(Uri.fromFile(source), null)
    }

    @Test fun `everything works against the real backend`() = runBlocking {
        org.robolectric.shadows.ShadowLog.stream = System.out
        for (doc in docs) assertNull(doc.path, store.refresh(doc))
        val korBefore = store.peek(CashflowDocs.kor)!!
        var name = TradeName(newRowId(), "Live Studio", "Dorpsstraat 1", "NL00 BANK 0000 0000 00", createdAt = nowText())
        var client = Client(newRowId(), "Live Klant", "Marktplein 5", "klant@voorbeeld.test", standardRate = 80.0, paymentTermDays = 30, createdAt = nowText())
        try {
            store.submit(CashflowChanges.chooseKor(true, store.peek(CashflowDocs.invoices)!!.count { it.status == Status.DRAFT }))
            agree("kor chosen")
            // All of this is made without a connection, each on top of the one before.
            store.submit(CashflowChanges.saveTradeName(name, null))
            store.submit(CashflowChanges.saveClient(client, null))
            val second = Client(newRowId(), "Live Tweede", createdAt = nowText())
            store.submit(CashflowChanges.saveClient(second, null))
            val project = Project(newRowId(), "Live Project", "Uitleg", "Teststad", nowText(), client.id, client.name, client.email, name.id, name.displayName)
            store.submit(CashflowChanges.saveProject(project, null))
            val first = make(newForm(lists(), null, project.id)) {
                it.copy(lines = listOf(hours("Ontwerp", "2,5", "80", today), hours("Extra", "1", "19,95", today.minusDays(3)), DraftLine(type = LineType.DISCOUNT, discountValue = "10")))
            }
            val sent = make(newForm(lists(), client.id, null)) {
                it.copy(name = "Advies", status = Status.SENT, dateCreated = today.minusDays(60).toString(), lines = listOf(hours("Advies", "3", "100", today.minusDays(61))))
            }
            val paid = make(newForm(lists(), client.id, null)) {
                it.copy(
                    isKor = false, status = Status.PAID, dateCreated = today.minusDays(20).toString(), datePaid = today.minusDays(2).toString(),
                    lines = listOf(hours("Bouwen", "4", "75", today.minusDays(22)), hours("Boek", "1", "20", today.minusDays(21), 9)),
                )
            }
            assertEquals(3, store.peek(CashflowDocs.invoices)!!.map { it.invoiceNumber }.toSet().size)
            agree("made offline")
            assertEquals(Status.OVERDUE, full(sent).status)
            agree("read in full")

            store.submit(CashflowChanges.markPaid(full(sent), today))
            agree("paid")
            val before = full(sent)
            store.submit(CashflowChanges.markUnpaid(before))
            agree("unpaid")
            val row = store.peek(CashflowDocs.invoices)!!.first { it.id == store.currentId(sent) }
            store.submit(CashflowChanges.markPaid(row.asInvoice(), today.minusDays(1), partial = true))
            agree("paid from the list")
            store.submit(CashflowChanges.restoreStatus(row.asInvoice().copy(status = Status.PAID, datePaid = momentOf(today.minusDays(1))), row.asInvoice(), partial = true))
            agree("paid undone")
            val draft = full(first)
            store.submit(CashflowChanges.markSent(draft, 30))
            agree("marked as sent")
            store.submit(CashflowChanges.restoreStatus(full(first), draft))
            agree("back to a draft")

            make(editForm(lists(), full(first))) { it.copy(name = "Aangepast", projectId = null, lines = it.lines.dropLast(1) + hours("Later", "1", "50", today)) }
            make(editForm(lists(), full(paid))) { it.copy(datePaid = today.toString(), isKor = true) }
            agree("changed")

            client = store.peek(CashflowDocs.clients)!!.first { it.name == client.name }
            val contract = file("contract.pdf")
            store.submit(CashflowChanges.upload(contract))
            val newClient = client.copy(name = "Live Klant Nieuw", address = "Plein 9", contractPdfPath = contract.url, contractPdfName = contract.name, paymentTermDays = 10)
            store.submit(CashflowChanges.saveClient(newClient, client))
            name = store.peek(CashflowDocs.tradeNames)!!.first { it.displayName == name.displayName }
            store.submit(CashflowChanges.saveTradeName(name.copy(displayName = "Live Studio 2", vatNumber = "NL000000000B00"), name))
            val storedProject = store.peek(CashflowDocs.projects)!!.first { it.name == project.name }
            store.submit(CashflowChanges.saveProject(storedProject.copy(name = "Live Project 2", location = null), storedProject))
            agree("client, name and project changed")

            val receipt = file("bon.pdf")
            store.submit(CashflowChanges.upload(receipt))
            val expense = Expense(newRowId(), "Live Trein", 23.45, "Reiskosten", momentOf(today), name.id, "Live Studio 2", receipt.url, receipt.name, null, nowText())
            store.submit(CashflowChanges.saveExpense(expense, null))
            store.submit(CashflowChanges.saveExpense(Expense(newRowId(), "Live Oud", 10.0, "Eigen soort", momentOf(today.minusYears(1)), createdAt = nowText()), null))
            agree("expenses")
            val stored = store.peek(CashflowDocs.expenses)!!.first { it.description == "Live Trein" }
            assertTrue(attachment(core, stored.receiptPdfPath!!, "bon.pdf").readText().startsWith("%PDF"))
            store.submit(CashflowChanges.saveExpense(stored.copy(amount = 50.0, date = momentOf(today.minusYears(1)), notes = "Terug"), stored))
            agree("expense changed")

            val drafts = store.peek(CashflowDocs.invoices)!!.count { it.status == Status.DRAFT }
            store.submit(CashflowChanges.chooseKor(false, drafts))
            agree("kor")
            store.submit(CashflowChanges.korToDrafts(store.peek(CashflowDocs.kor)!!.isActive))
            agree("kor on drafts") { it !in setOf(CashflowDocs.invoices, CashflowDocs.dashboard(today.year), CashflowDocs.clients, CashflowDocs.projects) }

            sendingWithoutMail(full(sent))
            takenNumber(client)
            agree("renumbered") { "/invoices" in it.path }

            val last = store.peek(CashflowDocs.projects)!!.first { it.name == "Live Project 2" }
            make(newForm(lists(), null, last.id)) { it.copy(lines = listOf(hours("Weg", "1", "10", today))) }
            agree("one in the project")
            val filled = store.peek(CashflowDocs.projects)!!.first { it.id == last.id }
            val own = store.peek(CashflowDocs.invoices)!!.filter { it.projectId == last.id }
            val inFull = own.map { full(it.id) }
            invoices.removeAll { id -> own.any { it.id == store.currentId(id) } }
            store.submit(CashflowChanges.deleteProject(filled, true, inFull))
            agree("project deleted with its invoices")
            val one = full(paid)
            invoices.removeAll { store.currentId(it) == one.id }
            store.submit(CashflowChanges.deleteInvoice(one))
            agree("invoice deleted")
            assertEquals("", differences.joinToString("\n"))
        } finally {
            cleanUp(korBefore)
        }
    }

    /** The mail route answers as the app expects, without anything going out. */
    private suspend fun sendingWithoutMail(invoice: Invoice) {
        // The test machine has no PdfDocument; PdfTest covers the pages.
        val pdf = File(core.context.cacheDir, "mail.pdf").apply { writeText("%PDF-1.4\n%%EOF") }
        val failure = runCatching { sendMail(core, invoice, MailText("Onderwerp", "Bericht"), "niemand@voorbeeld.test", false) { pdf } }.exceptionOrNull()
        assertTrue("$failure", failure is ApiException && failure.key in setOf("mail.notConfigured", "cashflow.emailSendFailed", "cashflow.emailNotConfigured"))
        assertNull(full(invoice.id).mailedAt)
    }

    /** Another device takes the number while this phone is offline: the invoice moves on to the next one. */
    private suspend fun takenNumber(client: Client) {
        val id = make(newForm(lists(), client.id, null)) { it.copy(lines = listOf(hours("Offline", "1", "60", today))) }
        val edited = full(id)
        val number = edited.invoiceNumber
        make(editForm(lists(), edited)) { it.copy(name = "Nog gewijzigd") }
        val other = body(number, client.id)
        val elsewhere = core.api.call<Invoice>("POST", "/cashflow/invoices", other)
        invoices += elsewhere.id
        Outbox(core.api, store).flush()
        assertTrue(store.pending.value.isNotEmpty() && store.pending.value.all { it.isRefused })
        assertEquals(1, unsavedInvoices(store.pending.value).size)
        val renamed = renumber(store, store.pending.value).single()
        assertEquals(number, renamed.first)
        assertTrue(renamed.second > number)
        invoices -= id
        assertTrue(store.pending.value.none { it.isRefused })
        assertEquals("Nog gewijzigd", store.pending.value.single().change.invoice()!!.name)
    }

    private fun body(number: String, clientId: Long) = nl.sbase.core.net.body("clientId" to clientId, "invoiceNumber" to number, "status" to Status.DRAFT)

    private suspend fun cleanUp(kor: Kor) {
        for (item in store.pending.value) store.discard(item.row.seq)
        for (doc in docs) store.refresh(doc)
        suspend fun delete(path: String) = runCatching { core.api.request("DELETE", path) }
        store.peek(CashflowDocs.invoices)!!.filter { it.clientName.startsWith("Live ") }.forEach { delete("/cashflow/invoices/${it.id}") }
        store.peek(CashflowDocs.projects)!!.filter { it.name.startsWith("Live ") }.forEach { delete("/cashflow/projects/${it.id}") }
        store.peek(CashflowDocs.clients)!!.filter { it.name.startsWith("Live ") }.forEach { delete("/cashflow/clients/${it.id}") }
        store.peek(CashflowDocs.expenses)!!.filter { it.description.startsWith("Live ") }.forEach { delete("/cashflow/expenses/${it.id}") }
        store.peek(CashflowDocs.tradeNames)!!.filter { it.displayName.startsWith("Live ") }.forEach { delete("/cashflow/trade-names/${it.id}") }
        core.api.request("PUT", "/cashflow/kor", nl.sbase.core.net.body("usesKor" to kor.usesKor))
    }
}
