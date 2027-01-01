package nl.sbase.cashflow

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Change
import nl.sbase.core.store.Pending
import nl.sbase.core.store.Store
import nl.sbase.core.store.bool
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNotices

private val repairing = Mutex()

/** The invoice as this change would leave it. */
fun Change.invoice(): Invoice? = (args?.get("after") as? JsonObject)?.let { AppJson.decodeFromJsonElement(Invoice.serializer(), it) }

private fun Change.concerns(id: Long) = newId == id || id("invoices") == id

/** An invoice that the server did not take, as it was last saved here, with the reason. */
data class Unsaved(val seq: Long, val invoice: Invoice, val isNew: Boolean, val error: String)

/** The invoices of which saving was refused. Fixing one in the form replaces the refused change. */
fun unsavedInvoices(pending: List<Pending>): List<Unsaved> {
    val refused = pending.filter { it.isRefused && it.change.kind == Kind.INVOICE_SAVE }
    return refused.distinctBy { it.change.newId ?: it.change.id("invoices") }.mapNotNull { first ->
        val id = first.change.newId ?: first.change.id("invoices") ?: return@mapNotNull null
        val last = refused.last { it.change.concerns(id) }
        Unsaved(first.row.seq, last.change.invoice() ?: return@mapNotNull null, first.change.newId != null, first.row.error.orEmpty())
    }
}

/** Takes the refused changes of an invoice out of the queue. */
suspend fun dropUnsaved(store: Store, seq: Long) {
    val item = store.pending.value.firstOrNull { it.row.seq == seq } ?: return
    val id = item.change.newId ?: item.change.id("invoices")
    val all = store.pending.value.filter { it.isRefused && (it.row.seq == seq || id != null && it.change.concerns(id)) }
    for (one in all) store.discard(one.row.seq)
}

/**
 * An invoice made without a connection gets the next number this phone knows. When another device took that number in the
 * meantime the invoice moves on to the next free one, but only when nobody typed the number. Gives old and new number.
 */
suspend fun renumber(store: Store, pending: List<Pending>): List<Pair<String, String>> = repairing.withLock {
    val taken = t("cashflow.invoiceNumberInUse")
    val done = mutableListOf<Pair<String, String>>()
    for (item in pending) {
        val change = item.change
        val isAutomatic = change.kind == Kind.INVOICE_SAVE && change.newId != null && change.args?.bool("autoNumber") == true
        if (!isAutomatic || item.row.error != taken) continue
        if (store.pending.value.none { it.row.seq == item.row.seq }) continue
        // Without the numbers of the server the next guess would be the same one.
        if (store.refresh(CashflowDocs.invoices) != null) return@withLock done
        val id = change.newId!!
        val last = store.pending.value.lastOrNull { it.change.concerns(id) }?.change?.invoice() ?: continue
        val numbers = store.peek(CashflowDocs.invoices).orEmpty().map { it.invoiceNumber }
        // Someone who gave it another number in the meantime decided that, so then only that one goes again.
        val typed = last.invoiceNumber.takeIf { it != change.invoice()?.invoiceNumber && it !in numbers }
        val number = typed ?: nextNumber(numbers, last.invoiceNumber.take(4).toIntOrNull() ?: nl.sbase.core.ui.Dates.today().year)
        dropUnsaved(store, item.row.seq)
        val renamed = last.copy(invoiceNumber = number)
        store.submit(CashflowChanges.saveInvoice(renamed, null, renamed.fields(), autoNumber = true))
        done += last.invoiceNumber to number
    }
    done
}

@Composable
internal fun KeepNumbersFree() {
    val core = LocalCore.current
    val notices = LocalNotices.current
    LaunchedEffect(core) {
        core.store.pending.collect { pending ->
            if (pending.none { it.isRefused }) return@collect
            for ((old, new) in renumber(core.store, pending)) notices.say(t("cashflow.app.renumbered", "old" to old, "new" to new))
        }
    }
}
