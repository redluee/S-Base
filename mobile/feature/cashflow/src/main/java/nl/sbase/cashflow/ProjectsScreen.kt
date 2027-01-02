package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.AlignLeft
import com.composables.icons.lucide.Building2
import com.composables.icons.lucide.FilePlus
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserRound
import kotlin.Long
import kotlin.math.abs
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc

@Composable
fun ProjectsScreen(query: Query) {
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
        t("Projecten"), state, listOf(CashflowDocs.projects, CashflowDocs.clients, CashflowDocs.tradeNames), t("Nieuw project"), { form = 0 }, spacing = 0.dp,
    ) { all ->
        if (all.isEmpty()) return@SectionScreen item { Nothing(t("cashflow.noProjectsTitle"), t("cashflow.noProjectsText"), Looks.projects, Modifier.part(0)) }
        item("find") {
            ListToolbar(
                text, { text = it }, t("cashflow.searchProjects"), all.size,
                listOf(
                    Choice(
                        t("Klant"), clientId?.toString().orEmpty(), listOf(Option("", t("Alle klanten"))) + clients.map { Option(it.id.toString(), it.name) },
                        if (clientId == null) null else client?.name ?: t("Klant"), { clientId = null },
                    ) { clientId = it.toLongOrNull() },
                ),
                clear, count("cashflow.projectCount", found.size), Modifier.part(0).padding(bottom = 20.dp),
            )
        }
        if (found.isEmpty()) item("nothing") { NoMatch(clientId == null, Modifier.part(1), clear) }
        itemsIndexed(found, { _, project -> project.id }) { index, project ->
            val (late, open) = owed(project.totalOpen, project.totalOverdue)
            ListRow(
                project.name, project.clientName, slides().rowComesIn(index).groupRow(index, found.size), value = late ?: open,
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
    Pane(onClose, project.name, lead = { ClientAvatar(project.clientId, project.clientName, size = 56.dp) }, footer = { EditButton(onEdit) }) { _ ->
        owed(project.totalOpen, project.totalOverdue).late?.let { late -> Attention(t("cashflow.amountOverdue", "total" to late)) { navigate("$path&status=overdue") } }
        if (project.invoiceCount > 0) StatGrid(
            listOf(
                Stat(Looks.status(Status.PAID), t("Betaald"), project.totalBilled),
                Stat(OPEN_LOOK, t("Openstaand"), project.totalOpen),
            ),
        )
        Facts(
            listOf(
                Fact(t("Klant"), project.clientName, icon = Lucide.UserRound),
                Fact(t("Locatie"), project.location, icon = Lucide.MapPin),
                Fact(t("Omschrijving"), project.description, icon = Lucide.AlignLeft),
                Fact(t("Handelsnaam"), project.tradeNameDisplay, icon = Lucide.Building2),
            ),
        )
        Group {
            LinkRow(t("Nieuwe factuur"), look = Look(Lucide.FilePlus, Hue.Green)) { navigate("/cashflow/invoices/new?projectId=${project.id}") }
            if (project.invoiceCount > 0) LinkRow(t("Facturen"), end = project.invoiceCount.toString(), look = Looks.invoices) { navigate(path) }
            LinkRow(t("Verwijderen"), look = Look(Lucide.Trash2, Hue.Danger), danger = true, chevron = false, onClick = onRemove)
        }
    }
}

/** Asks what should happen to the invoices of a project before the project goes. */
@Composable
internal fun DeleteProject(project: Project, onClose: () -> Unit, onDelete: (Boolean) -> Unit) {
    var withInvoices by rememberSaveable { mutableStateOf(false) }
    Pane(onClose, t("cashflow.deleteTitle", "name" to project.name), footer = { close ->
        Answers(t(if (withInvoices) "cashflow.deleteProjectAndInvoices" else "cashflow.deleteProject"), close, ButtonKind.Destroy) { onDelete(withInvoices) }
    }) { _ ->
        val style = Sb.type.text.copy(fontSize = 14.sp, lineHeight = 1.43.em)
        Text(t("cashflow.projectHasInvoices", "invoices" to count("cashflow.invoiceCount", project.invoiceCount)), style = style, color = Sb.colors.subtle)
        Group(Modifier.selectableGroup()) {
            for (choice in listOf(false, true)) Row(
                Modifier.rowTap(role = Role.RadioButton) { withInvoices = choice }.semantics { selected = withInvoices == choice }.heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioMark(withInvoices == choice, Modifier.padding(top = 2.dp))
                Column(Modifier.weight(1f)) {
                    Text(t(if (choice) "cashflow.deleteInvoicesToo" else "cashflow.keepInvoices"), style = style.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        if (choice) t("cashflow.deleteInvoicesTooText") else t("cashflow.keepInvoicesText", "client" to project.clientName), style = style,
                        color = Sb.colors.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun RadioMark(chosen: Boolean, modifier: Modifier) {
    val color = if (chosen) Sb.colors.text else Sb.colors.muted
    Box(modifier.size(16.dp).border(if (chosen) 2.dp else 1.5.dp, color, CircleShape), contentAlignment = Alignment.Center) {
        if (chosen) Box(Modifier.size(8.dp).background(color, CircleShape))
    }
}
