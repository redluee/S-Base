package nl.sbase.cashflow

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.TrendingUp
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc

/** Opens the mail app with a new message. */
@Composable
fun rememberMailTo(): (String) -> Unit {
    val context = LocalContext.current
    val notices = LocalNotices.current
    return { address ->
        runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null))) }
            .onFailure { notices.error(t("app.noApp")) }
    }
}

@Composable
fun ClientsScreen(query: Query) {
    val state by rememberDoc(CashflowDocs.clients)
    val invoices by rememberDoc(CashflowDocs.invoices)
    val actions = rememberActions()
    val notices = LocalNotices.current
    val confirm = rememberConfirm()
    var text by rememberSaveable { mutableStateOf(query["q"].orEmpty()) }
    var sort by rememberSaveable { mutableStateOf(ClientSort.Relevance) }
    var opened by rememberSaveable { mutableStateOf(query.id("client")) }
    var form by rememberSaveable { mutableStateOf<Long?>(null) }
    var kept by rememberSaveable { mutableStateOf<Long?>(null) }
    val clients = state.data.orEmpty()
    val found = remember(state.data, text, sort) {
        sortClients(clients.filter { matches(text, listOf(it.name, it.email, it.address, it.kvkNumber)) }, sort)
    }

    SectionScreen(t("Klanten"), state, listOf(CashflowDocs.clients, CashflowDocs.invoices), t("Nieuwe klant"), { form = 0 }, spacing = 0.dp) { all ->
        if (all.isEmpty()) return@SectionScreen item { Nothing(t("cashflow.noClientsTitle"), t("cashflow.noClientsText"), Looks.clients, Modifier.part(0)) }
        val active = all.filter { it.stats.chargedCount > 0 }
        if (active.size > 1) item("figures") { AllClients(all, active.size, Modifier.part(0).padding(bottom = 20.dp)) }
        item("find") {
            ListToolbar(
                text, { text = it }, t("cashflow.searchClients"), all.size, emptyList(), { text = "" }, count("cashflow.clientCount", found.size),
                Modifier.part(1).padding(bottom = 12.dp),
                sort = if (all.size < 2) null else {
                    -> SortPill(sort.label, ClientSort.entries.map { MenuItem(it.label, selected = it == sort) { sort = it } })
                },
            )
        }
        if (found.isEmpty()) item("nothing") { NoMatch(true, Modifier.part(2)) { text = "" } }
        itemsIndexed(found, { _, client -> client.id }) { index, client ->
            val (value, note) = clientIncome(client)
            val meta = clientSummary(client)
            ListRow(
                client.name, meta.text, slides().rowComesIn(index).groupRow(index, found.size), metaDanger = meta.danger, value = value, note = note,
                lead = { ClientAvatar(client.id, client.name) },
            ) { opened = client.id }
        }
    }

    clients.byId(opened, Client::id)?.let { client ->
        ClientRecord(client, shareOf(client, clients), invoices.data.orEmpty(), { opened = null }, { form = client.id }) {
            if (client.invoiceCount > 0) kept = client.id
            else confirm(
                t("cashflow.deleteTitle", "name" to client.name),
                if (client.projectCount > 0) t("cashflow.clientProjectsGoToo", "projects" to count("cashflow.projectCount", client.projectCount)) else t("cashflow.clientIsEmpty"),
            ) {
                opened = null
                actions.submit(CashflowChanges.deleteClient(client))
                notices.say(t("cashflow.toast.deleted", "name" to client.name))
            }
        }
    }
    form?.let { id ->
        ClientSheet(clients.byId(id, Client::id), { form = null }) { saved ->
            notices.say(t(if (id == 0L) "cashflow.toast.added" else "cashflow.toast.saved", "name" to saved.name))
            form = null
        }
    }
    clients.byId(kept, Client::id)?.let { client ->
        InUseSheet(
            t("cashflow.clientStaysTitle", "name" to client.name),
            t("cashflow.clientStaysText", "invoices" to count("cashflow.invoiceCount", client.invoiceCount)), "/cashflow/invoices?clientId=${client.id}",
        ) { kept = null }
    }
}

internal val INCOME_LOOK = Look(Lucide.TrendingUp, Hue.Green)
internal val OPEN_LOOK = Look(Lucide.Hourglass, Hue.Yellow)
internal val DAYS_LOOK = Look(Lucide.Timer, Hue.Cyan)

@Composable
private fun AllClients(clients: List<Client>, active: Int, modifier: Modifier) = StatGrid(
    listOfNotNull(
        Stat(INCOME_LOOK, t("Omzet"), sumAmounts(clients.map { it.stats.income })),
        Stat(OPEN_LOOK, t("Openstaand"), sumAmounts(clients.map { it.totalOpen })),
        averageDaysToPay(clients)?.let { Stat(DAYS_LOOK, t("cashflow.paysAfter"), value = count("cashflow.dayCount", it)) },
        Stat(Looks.clients, t("cashflow.withInvoices"), value = count("cashflow.clientCount", active)),
    ),
    modifier, Hue.Pink.color.copy(alpha = 0.1f),
)
