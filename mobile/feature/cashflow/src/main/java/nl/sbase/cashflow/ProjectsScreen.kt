package nl.sbase.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.AlignLeft
import com.composables.icons.lucide.Building2
import com.composables.icons.lucide.CircleCheckBig
import com.composables.icons.lucide.FilePlus
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserRound
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc

@Composable
fun ProjectsScreen(query: Query, bar: @Composable () -> Unit) {
    val core = LocalCore.current
    val store = core.store
    val state by rememberDoc(CashflowDocs.projects)
    val clientState by rememberDoc(CashflowDocs.clients)
    val names by rememberDoc(CashflowDocs.tradeNames)
    val invoices by rememberDoc(CashflowDocs.invoices)
    val actions = rememberActions()
    val notices = LocalNotices.current
    val confirm = rememberConfirm()
    var text by rememberSaveable { mutableStateOf(query["q"].orEmpty()) }
    var clientId by rememberSaveable { mutableStateOf(query.id("clientId")) }
    var opened by rememberSaveable { mutableStateOf(query.id("project")) }
    var form by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletes by rememberSaveable { mutableStateOf<Long?>(null) }
    val projects = state.data.orEmpty()
    val clients = clientState.data.orEmpty()
    val client = clients.byId(clientId, Client::id)
    val found = remember(state.data, text, clientId) {
        projects.filter { clientId == null || it.clientId == clientId?.let(store::currentId) }
            .filter { matches(text, listOf(it.name, it.clientName, it.location, it.description, it.tradeNameDisplay)) }
            // The newest first; one made just now has an id below zero until the server knows it.
            .sortedWith(compareByDescending<Project> { it.id < 0 }.thenByDescending { kotlin.math.abs(it.id) })
    }
    val clear = {
        text = ""
        clientId = null
    }

    SectionScreen(
        t("Projecten"), bar, state, listOf(CashflowDocs.projects, CashflowDocs.clients, CashflowDocs.tradeNames), t("Nieuw project"), { form = 0 }, spacing = 0.dp,
    ) { all ->
        if (all.isEmpty()) return@SectionScreen item { EmptyState(t("cashflow.noProjectsTitle"), text = t("cashflow.noProjectsText"), icon = Looks.projects.icon) }
        item("find") {
            ListToolbar(
                text, { text = it }, t("cashflow.searchProjects"), all.size,
                listOf(
                    Choice(
                        t("Klant"), clientId?.toString().orEmpty(), listOf(Option("", t("Alle klanten"))) + clients.map { Option(it.id.toString(), it.name) },
                        if (clientId == null) null else client?.name ?: t("Klant"), { clientId = null },
                    ) { clientId = it.toLongOrNull() },
                ),
                clear, count("cashflow.projectCount", found.size), Modifier.padding(bottom = 10.dp),
            )
        }
        if (found.isEmpty()) item { NoMatch(clientId == null, clear) }
        itemsIndexed(found, { _, project -> project.id }) { index, project ->
            val (late, open) = owed(project.totalOpen, project.totalOverdue)
            ListRow(
                project.name, project.clientName, Modifier.animateItem().groupRow(index, found.size), value = late ?: open,
                note = if (late != null) t("Te laat") else if (open != null) t("Openstaand") else null, noteDanger = late != null,
                lead = { ClientAvatar(project.clientId, project.clientName) },
            ) { opened = project.id }
        }
    }

    projects.byId(opened, Project::id)?.let { project ->
        ProjectRecord(project, { opened = null }, { form = project.id }) {
            if (project.invoiceCount > 0) deletes = project.id
            else confirm(t("cashflow.deleteTitle", "name" to project.name), t("cashflow.projectIsEmpty")) {
                opened = null
                actions.submit(CashflowChanges.deleteProject(project, false))
                notices.say(t("cashflow.toast.deleted", "name" to project.name))
            }
        }
    }
    form?.let { id ->
        ProjectSheet(projects.byId(id, Project::id), clients, names.data.orEmpty(), { form = null }, clientId) { saved ->
            notices.say(t(if (id == 0L) "cashflow.toast.added" else "cashflow.toast.saved", "name" to saved.name))
            form = null
        }
    }
    projects.byId(deletes, Project::id)?.let { project ->
        DeleteProject(project, { deletes = null }) { withInvoices ->
            deletes = null
            opened = null
            // Their details tell the totals what goes; an invoice that is not on the phone counts with what the list knows.
            val rows = if (withInvoices) invoices.data.orEmpty().filter { it.projectId == project.id } else emptyList()
            core.scope.launch {
                val invoicesInFull = rows.map { store.peek(CashflowDocs.invoice(it.id)) ?: it.asInvoice() }
                store.submit(CashflowChanges.deleteProject(project, withInvoices, invoicesInFull))
            }
            notices.say(t("cashflow.toast.deleted", "name" to project.name))
        }
    }
}

@Composable
private fun ProjectRecord(project: Project, onClose: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit) {
    val navigate = LocalNavigate.current
    val path = "/cashflow/invoices?projectId=${project.id}"
    SbSheet(onClose) { _ ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ClientAvatar(project.clientId, project.clientName, size = 52.dp)
            Text(project.name, Modifier.weight(1f), style = Sb.type.heading)
        }
        owed(project.totalOpen, project.totalOverdue).late?.let { late -> Attention(t("cashflow.amountOverdue", "total" to late)) { navigate("$path&status=overdue") } }
        if (project.invoiceCount > 0) StatGrid(
            listOf(
                Stat(Look(Lucide.CircleCheckBig, Hue.Green), t("Betaald"), project.totalBilled),
                Stat(Look(Lucide.Hourglass, Hue.Yellow), t("Openstaand"), project.totalOpen),
            ),
            fill = Sb.colors.inset,
        )
        Facts(
            listOf(
                Fact(t("Klant"), project.clientName, icon = Lucide.UserRound) { navigate("/cashflow/clients?client=${project.clientId}") },
                Fact(t("Locatie"), project.location, icon = Lucide.MapPin),
                Fact(t("Omschrijving"), project.description, icon = Lucide.AlignLeft),
                Fact(t("Handelsnaam"), project.tradeNameDisplay, icon = Lucide.Building2),
            ),
        )
        Group(fill = Sb.colors.inset) {
            if (project.invoiceCount > 0) LinkRow(t("Facturen"), detail = project.invoiceCount.toString(), look = Looks.invoices) { navigate(path) }
            LinkRow(t("Verwijderen"), look = Look(Lucide.Trash2, Hue.Danger), danger = true, chevron = false, onClick = onRemove)
        }
        RecordFoot(onEdit) { SbButton(t("Nieuwe factuur"), { navigate("/cashflow/invoices/new?projectId=${project.id}") }, it, ButtonKind.Primary, Lucide.FilePlus) }
    }
}

/** Asks what should happen to the invoices of a project before the project goes. */
@Composable
private fun DeleteProject(project: Project, onClose: () -> Unit, onDelete: (Boolean) -> Unit) {
    var withInvoices by rememberSaveable { mutableStateOf(false) }
    SbSheet(onClose, title = t("cashflow.deleteTitle", "name" to project.name)) { close ->
        Text(t("cashflow.projectHasInvoices", "invoices" to count("cashflow.invoiceCount", project.invoiceCount)), style = Sb.type.text, color = Sb.colors.subtle)
        Group(Modifier.selectableGroup(), Sb.colors.inset) {
            for (choice in listOf(false, true)) Row(
                Modifier.fillMaxWidth().selectable(withInvoices == choice, role = Role.RadioButton) { withInvoices = choice }.heightIn(min = 64.dp).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    withInvoices == choice, null, Modifier.size(24.dp),
                    colors = RadioButtonDefaults.colors(if (choice) Sb.colors.danger else Sb.colors.accent, Sb.colors.muted),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(t(if (choice) "cashflow.deleteInvoicesToo" else "cashflow.keepInvoices"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium))
                    Hint(if (choice) t("cashflow.deleteInvoicesTooText") else t("cashflow.keepInvoicesText", "client" to project.clientName))
                }
            }
        }
        TwoButtons(
            { SbButton(t("Annuleren"), close, it, ButtonKind.Outline) },
            { SbButton(t(if (withInvoices) "cashflow.deleteProjectAndInvoices" else "cashflow.deleteProject"), { onDelete(withInvoices) }, it, ButtonKind.Danger, compact = withInvoices) },
        )
    }
}
