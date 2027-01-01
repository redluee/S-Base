package nl.sbase.cashflow

import androidx.compose.runtime.MutableState
import kotlinx.serialization.Serializable
import nl.sbase.core.store.Store
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

/** The state of the invoice form, small enough to survive when Android takes the app away. */
@Serializable
data class FormData(
    val draft: DraftInvoice,
    /** As it was saved last, to know whether something was typed since. */
    val savedDraft: DraftInvoice = draft,
    val saved: Invoice? = null,
    /** The number that was suggested. Nobody typed it, so it may move up when another device took it. */
    val suggested: String = "",
    /** The id under which it is saved. */
    val id: Long = newRowId(),
    val openLine: String? = null,
    /** Chosen by hand. Any other sender follows the client and the project. */
    val choseSender: Boolean = false,
    val errors: Map<String, String> = emptyMap(),
    /** Made from this form, before the lists have them. */
    val newClient: Client? = null,
    val newTradeName: TradeName? = null,
    /** The refused change that this replaces. */
    val replaces: Long? = null,
)

class FormLists(val clients: List<Client>, val projects: List<Project>, val tradeNames: List<TradeName>, val rows: List<InvoiceRow>, val kor: Kor)

private fun FormData.start() = copy(savedDraft = draft, openLine = draft.lines.firstOrNull()?.takeIf { it.isBlank }?.localId)

/** A new invoice, with what the page that opened the form already knew. */
fun newForm(lists: FormLists, clientId: Long?, projectId: Long?): FormData {
    val project = lists.projects.firstOrNull { it.id == projectId }
    val client = lists.clients.firstOrNull { it.id == (project?.clientId ?: clientId) }
    val number = nextNumber(lists.rows.map { it.invoiceNumber })
    return FormData(
        DraftInvoice(
            client?.id, project?.id, usualSender(lists.tradeNames, client, project), number, dateCreated = Dates.today().toString(),
            isKor = lists.kor.isActive, lines = listOf(newLine(client?.standardRate)),
        ),
        suggested = number,
    ).start()
}

fun editForm(lists: FormLists, invoice: Invoice): FormData {
    val client = lists.clients.firstOrNull { it.id == invoice.clientId }
    val project = lists.projects.firstOrNull { it.id == invoice.projectId }
    val usual = usualSender(lists.tradeNames, client, project)
    return FormData(
        draftOf(invoice, client?.standardRate), saved = invoice, id = invoice.id,
        choseSender = invoice.tradeNameId != null && invoice.tradeNameId != usual,
    ).start()
}

/** What the server refused, to be fixed here. A number that was taken is replaced by the next free one. */
fun restoredForm(lists: FormLists, unsaved: Unsaved, stored: Invoice?): FormData {
    val form = editForm(lists, unsaved.invoice)
    val taken = isNumberTaken(form.draft.invoiceNumber, lists.rows, unsaved.invoice.id)
    val number = if (taken) nextNumber(lists.rows.filter { it.id != unsaved.invoice.id }.map { it.invoiceNumber }) else form.draft.invoiceNumber
    return form.copy(
        draft = form.draft.copy(invoiceNumber = number), saved = if (unsaved.isNew) null else stored ?: unsaved.invoice,
        id = if (unsaved.isNew) newRowId() else unsaved.invoice.id, suggested = if (taken) number else "", replaces = unsaved.seq,
    )
}

/** The rules of the invoice form on top of what was typed. Made anew for every change; [state] always has the latest. */
class InvoiceForm(private val state: MutableState<FormData>, private val lists: FormLists, private val store: Store) {
    val data = state.value
    val draft = data.draft
    private val current get() = state.value
    private fun <T> List<T>.find(id: Long?, idOf: (T) -> Long, extra: T?): T? {
        if (id == null) return null
        val real = store.currentId(id)
        return firstOrNull { idOf(it) == real } ?: extra?.takeIf { store.currentId(idOf(it)) == real }
    }

    private fun clientOf(id: Long?) = lists.clients.find(id, Client::id, current.newClient)
    private fun projectOf(id: Long?) = lists.projects.find(id, Project::id, null)

    val client = clientOf(draft.clientId)
    val clients = lists.clients
    val rate = client?.standardRate
    val tradeName = lists.tradeNames.find(draft.tradeNameId, TradeName::id, data.newTradeName)
    val tradeNames = if (tradeName == null || tradeName in lists.tradeNames) lists.tradeNames else lists.tradeNames + tradeName
    private val created = momentOf(draft.dateCreated)
    private val termDays = client?.paymentTermDays ?: DEFAULT_TERM_DAYS
    private val keepsDueDate = data.saved != null && keepsDueDate(data.saved, client?.id, created)
    val dueDate = if (keepsDueDate) data.saved!!.paymentDueDate else paymentDueDate(created, termDays)
    val dueHint get() = if (keepsDueDate) t("cashflow.paymentDueKept") else t("cashflow.paymentDueHint", "days" to termDays)

    /** An invoice can have a project that the list does not offer, such as one of another client. */
    val projects: List<ProjectChoice> = lists.projects.filter { client == null || it.clientId == client.id }
        .map { ProjectChoice(it.id, it.name, it.location, it.clientName) }.let { offered ->
            val saved = data.saved
            val id = saved?.projectId
            if (id == null || saved.clientId != client?.id || offered.any { it.id == id }) offered
            else offered + ProjectChoice(id, saved.projectName.orEmpty(), saved.projectLocation, saved.clientName)
        }
    val project = draft.projectId?.let { id -> projects.firstOrNull { it.id == store.currentId(id) } }
    val amounts = draft.amounts()

    /** What would be saved now, also to show it before that. */
    val preview = draft.asInvoice(
        data.saved, store.currentId(data.id), client, project, tradeName, dueDate, turnoverBefore(lists.kor, draft.dateCreated, data.saved),
        data.saved?.createdAt ?: nowText(),
    )
    val vat = vatGroups(preview.lines.map { TaxedLine(it.type, it.totalCost, it.vatRate) })

    /** What the client would miss on it as it is now. */
    val gaps = invoiceWarnings(preview).map { it.key }.toSet()
    val dirty = draft.content() != data.savedDraft.content() || data.replaces != null

    private fun update(change: (FormData) -> FormData) {
        state.value = change(state.value)
    }

    fun set(vararg clears: String, change: (DraftInvoice) -> DraftInvoice) = update { it.copy(draft = change(it.draft), errors = it.errors - clears.toSet()) }

    private fun senderFor(client: Client?, project: Project?) =
        if (current.choseSender) current.draft.tradeNameId else usualSender(lists.tradeNames, client, project)

    fun chooseClient(next: Client) {
        val same = store.currentId(next.id) == current.draft.clientId?.let(store::currentId)
        val kept = projectOf(current.draft.projectId)?.takeIf { it.clientId == next.id }
        set("clientId") {
            it.copy(
                clientId = next.id, projectId = if (same || kept != null) it.projectId else null, tradeNameId = senderFor(next, kept),
                lines = it.lines.withClientRate(next.standardRate),
            )
        }
    }

    fun chooseProject(id: Long?) {
        val next = projectOf(id)
        // Only a project that is offered for want of a client brings its own.
        if (next == null || client != null) return set { it.copy(projectId = id, tradeNameId = senderFor(client, next)) }
        val owner = clientOf(next.clientId)
        set("clientId") {
            it.copy(projectId = next.id, clientId = next.clientId, tradeNameId = senderFor(owner, next), lines = it.lines.withClientRate(owner?.standardRate))
        }
    }

    fun chooseSender(id: Long?) = update { it.copy(choseSender = true, draft = it.draft.copy(tradeNameId = id)) }

    /** A new client is chosen at once; of a changed one the rate and the payment term count from now on. */
    fun clientSaved(saved: Client) {
        update { it.copy(newClient = saved) }
        chooseClient(saved)
    }

    fun tradeNameSaved(saved: TradeName) {
        update { it.copy(newTradeName = saved) }
        if (saved.id != current.draft.tradeNameId) chooseSender(saved.id)
    }

    fun openLine(id: String?) = update { it.copy(openLine = id) }

    fun addLine() = update {
        val line = nextLine(it.draft.lines, rate)
        it.copy(draft = it.draft.copy(lines = it.draft.lines + line), openLine = line.localId)
    }

    fun changeLine(id: String, change: (DraftLine) -> DraftLine) =
        set("lines") { draft -> draft.copy(lines = draft.lines.map { if (it.localId == id) change(it) else it }) }

    /** There is always a line to fill in. */
    fun removeLine(id: String) = update {
        val left = it.draft.lines.filterNot { line -> line.localId == id }.ifEmpty { listOf(newLine(rate)) }
        it.copy(draft = it.draft.copy(lines = left), openLine = left.singleOrNull()?.takeIf(DraftLine::isBlank)?.localId)
    }

    /** Saves it on the phone. Null when something is wrong; the reasons are then in the form. */
    suspend fun save(toSend: Boolean = false): Invoice? {
        val wrong = draft.errors(toSend, lists.rows, store.currentId(data.id))
        if (wrong.isNotEmpty()) {
            val badLine = draft.filledLines.firstOrNull { it.errors().isNotEmpty() }?.localId
            update { it.copy(errors = wrong, openLine = badLine ?: it.openLine) }
            return null
        }
        data.replaces?.let { dropUnsaved(store, it) }
        val after = preview.current()
        val isNew = data.saved == null
        store.submit(CashflowChanges.saveInvoice(after, data.saved, after.fields(), autoNumber = isNew && after.invoiceNumber == data.suggested))
        update { it.copy(saved = after, savedDraft = it.draft, id = after.id, errors = emptyMap(), replaces = null) }
        return after
    }
}
