package nl.sbase.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Doc
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions

/** A part of cashflow: its title, the button to add something, and a list that can be pulled down to refresh. */
@Composable
fun <T : Any> SectionScreen(
    title: String,
    bar: @Composable () -> Unit,
    state: DocState<T>,
    docs: List<Doc<*>>,
    addLabel: String?,
    onAdd: () -> Unit,
    list: LazyListState = rememberLazyListState(),
    spacing: androidx.compose.ui.unit.Dp = 12.dp,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    content: LazyListScope.(T) -> Unit,
) {
    val does = rememberActions()
    val refresh = { does.refresh(*docs.toTypedArray()) }
    SbScreen(title, large = true, actions = actions, fab = addLabel?.let { label -> { SbFab(Lucide.Plus, label, onAdd) } }, bottom = bar) { padding ->
        PullRefresh(state.refreshing, refresh) {
            Loaded(state, refresh) { data ->
                LazyColumn(
                    state = list,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding()),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                ) { content(data) }
            }
        }
    }
}

/** Opens an invoice: a draft where it is worked on, any other as it was sent. */
@Composable
fun rememberOpenInvoice(): (InvoiceRow) -> Unit {
    val navigate = LocalNavigate.current
    return { row -> navigate(if (row.status == Status.DRAFT) "/cashflow/invoices/new?edit=${row.id}" else "/cashflow/invoices/${row.id}") }
}

@Composable
fun InvoiceItem(
    row: InvoiceRow,
    modifier: Modifier = Modifier,
    rowDate: RowDate = RowDate.Invoice,
    hidesClient: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val title = if (hidesClient) row.projectName ?: row.name ?: t("cashflow.invoiceTitle", "number" to row.invoiceNumber) else row.clientName
    ListRow(
        title, invoiceLine(row, rowDate), modifier, value = euro(row.total), note = statusNote(row.status, row.paymentDueDate),
        noteDanger = row.status == Status.OVERDUE, lead = { RowIcon(Looks.status(row.status)) }, onLongPress = onLongPress, onClick = onClick,
    )
}

/** Why a client or trade name that is on invoices can not be deleted. */
@Composable
fun InUseSheet(title: String, text: String, invoicesPath: String, onClose: () -> Unit) {
    val navigate = LocalNavigate.current
    SbSheet(onClose, title = title) { close ->
        Text(text, style = Sb.type.text, color = Sb.colors.subtle)
        TwoButtons(
            { SbButton(t("Sluiten"), close, it, ButtonKind.Outline) },
            {
                SbButton(t("cashflow.showInvoices"), {
                    close()
                    navigate(invoicesPath)
                }, it, ButtonKind.Primary, Lucide.FileText)
            },
        )
    }
}

/** The store id behind an id that may have been made on this phone. */
@Composable
fun <T> List<T>.byId(id: Long?, idOf: (T) -> Long): T? {
    if (id == null) return null
    val current = LocalCore.current.store.currentId(id)
    return firstOrNull { idOf(it) == current || idOf(it) == id }
}

/** Two buttons in the foot of a record: change it, and the most used thing to do with it. */
@Composable
fun RecordFoot(onEdit: () -> Unit, extra: (@Composable (Modifier) -> Unit)? = null) {
    val edit = @Composable { modifier: Modifier -> SbButton(t("Bewerken"), onEdit, modifier, ButtonKind.Outline) }
    if (extra == null) edit(Modifier.fillMaxWidth()) else TwoButtons(edit, extra)
}
