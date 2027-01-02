package nl.sbase.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlin.Long
import kotlin.String
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Doc
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions

/** A part of cashflow: its title, the button to add something, and a list that can be pulled down to refresh. */
@Composable
fun <T : Any> SectionScreen(
    title: String,
    state: DocState<T>,
    docs: List<Doc<*>>,
    addLabel: String,
    onAdd: () -> Unit,
    list: LazyListState = rememberLazyListState(),
    spacing: Dp = 20.dp,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.(T) -> Unit,
) {
    val does = rememberActions()
    val refresh = { does.refresh(*docs.toTypedArray()) }
    val visit = remember { Visit(list) }
    SbScreen(title, actions = {
        actions()
        SbIconButton(Lucide.Plus, addLabel, onAdd, Modifier.padding(start = 8.dp, end = 8.dp), Sb.colors.onAccent, Sb.colors.accent, size = 44.dp, iconSize = 20.dp)
    }) { padding ->
        PullRefresh(state.refreshing, refresh) {
            Loaded(state, refresh) { data ->
                CompositionLocalProvider(LocalVisit provides visit) {
                    LazyColumn(
                        state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding() + NAV_ROOM),
                        verticalArrangement = Arrangement.spacedBy(spacing),
                    ) { content(data) }
                }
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
        // Above the drafts it says already that they are.
        title, invoiceLine(row, rowDate), modifier, value = euro(row.total), note = if (rowDate == RowDate.Draft) null else statusNote(row.status, row.paymentDueDate),
        noteDanger = row.status == Status.OVERDUE, lead = { RowIcon(Looks.status(row.status)) }, onLongPress = onLongPress, onClick = onClick,
    )
}

/** Why a client or trade name that is on invoices can not be deleted. */
@Composable
fun InUseSheet(title: String, text: String, invoicesPath: String, onClose: () -> Unit) {
    val navigate = LocalNavigate.current
    Pane(onClose, title, footer = { close ->
        Answers(t("cashflow.showInvoices"), close, icon = Lucide.FileText, cancel = t("Sluiten")) {
            close()
            navigate(invoicesPath)
        }
    }) { Text(text, style = Sb.type.text, color = Sb.colors.subtle) }
}

/** The store id behind an id that may have been made on this phone. */
@Composable
fun <T> List<T>.byId(id: Long?, idOf: (T) -> Long): T? {
    if (id == null) return null
    val current = LocalCore.current.store.currentId(id)
    return firstOrNull { idOf(it) == current || idOf(it) == id }
}
