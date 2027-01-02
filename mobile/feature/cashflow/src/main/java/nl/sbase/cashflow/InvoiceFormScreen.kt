package nl.sbase.cashflow

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import nl.sbase.core.ui.icons.Send
import com.composables.icons.lucide.Trash2
import kotlin.String
import kotlin.Suppress
import kotlinx.coroutines.launch
import kotlinx.serialization.serializer
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics

private val formSaver = Saver<FormData?, String>(
    { if (it == null) "" else AppJson.encodeToString(FormData.serializer(), it) },
    { if (it.isEmpty()) null else AppJson.decodeFromString(FormData.serializer(), it) },
)

/** Waits for what the form needs from the phone, then opens it once. What changes later does not touch what was typed. */
@Composable
fun InvoiceFormScreen(query: Query) = SbTheme(FinPalette) {
    val store = LocalCore.current.store
    val actions = rememberActions()
    val clients by rememberDoc(CashflowDocs.clients)
    val projects by rememberDoc(CashflowDocs.projects)
    val names by rememberDoc(CashflowDocs.tradeNames)
    val rows by rememberDoc(CashflowDocs.invoices)
    val kor by rememberDoc(CashflowDocs.kor)
    val held = rememberSaveable(stateSaver = formSaver) { mutableStateOf<FormData?>(null) }
    val editId = query.id("edit")?.let(store::currentId)
    val edited by produceState<DocState<Invoice>?>(null, editId) {
        if (editId != null) store.watch(CashflowDocs.invoice(editId)).collect { value = it }
    }
    val needed = listOfNotNull(clients, projects, names, rows, kor, edited)
    val lists = if (needed.any { it.data == null } || editId != null && edited == null) null
    else remember(clients.data, projects.data, names.data, rows.data, kor.data) { FormLists(clients.data!!, projects.data!!, names.data!!, rows.data!!, kor.data!!) }

    LaunchedEffect(lists != null) {
        if (lists == null || held.value != null) return@LaunchedEffect
        val seq = query.id("restore")
        val unsaved = seq?.let { asked -> unsavedInvoices(store.pending.value).firstOrNull { it.seq == asked } }
        held.value = when {
            unsaved != null -> restoredForm(lists, unsaved, store.peek(CashflowDocs.invoice(unsaved.invoice.id)))
            editId != null -> editForm(lists, edited!!.data!!.current())
            else -> newForm(lists, query.id("clientId")?.let(store::currentId), query.id("projectId")?.let(store::currentId))
        }
    }
    val data = held.value
    if (data == null || lists == null) SbScreen(t("Nieuwe factuur")) {
        val failed = needed.firstOrNull { it.data == null && !it.isLoading }
        if (failed == null) ListSkeleton()
        else FailureState(failed.error, {
            actions.refresh(*listOfNotNull(
                CashflowDocs.clients, CashflowDocs.projects, CashflowDocs.tradeNames, CashflowDocs.invoices, CashflowDocs.kor, editId?.let(CashflowDocs::invoice),
            ).toTypedArray())
        })
    }
    else {
        @Suppress("UNCHECKED_CAST")
        val form = remember(data, lists) { InvoiceForm(held as MutableState<FormData>, lists, store) }
        FormPage(form)
    }
}

@Composable
private fun FormPage(form: InvoiceForm) {
    val core = LocalCore.current
    val back = LocalBack.current
    val navigate = LocalNavigate.current
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    val confirm = rememberConfirm()
    val openedAs = rememberSaveable { form.data.saved?.status.orEmpty() }
    val saved = form.data.saved
    val isDraft = form.draft.status == Status.DRAFT
    val scroll = rememberScrollState()
    val visit = remember { Visit() }
    var refused by remember { mutableStateOf(0) }
    LaunchedEffect(refused) { if (refused > 0 && "clientId" in form.data.errors) scroll.animateScrollTo(0) }
    BarRoom(84.dp)

    /** A draft goes back to where it came from, a sent invoice to its own page, which is already under an edit. */
    fun leave(invoice: Invoice) {
        back()
        val cameFromPage = openedAs.isNotEmpty() && openedAs != Status.DRAFT
        if (invoice.status != Status.DRAFT && !cameFromPage) navigate("/cashflow/invoices/${core.store.currentId(invoice.id)}")
    }
    fun saySaved(invoice: Invoice) =
        notices.say(t(if (invoice.status == Status.DRAFT) "cashflow.toast.draftSaved" else "cashflow.toast.invoiceSaved", "number" to invoice.invoiceNumber))
    val actions = rememberInvoiceActions(
        onRemoved = back,
        onSent = { core.scope.launch { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { leave(form.preview.copy(status = Status.SENT)) } } },
        onEdit = {}, onMailClosed = { form.data.saved?.let(::saySaved) }, onMailed = ::leave,
    )
    fun save(toSend: Boolean = false, then: (Invoice) -> Unit) {
        core.scope.launch(kotlinx.coroutines.Dispatchers.Main) {
            val done = if (form.dirty || saved == null || toSend) form.save(toSend) else saved
            if (done == null) {
                haptics.reject()
                refused++
            } else {
                haptics.confirm()
                then(done)
            }
        }
    }
    val close = { if (form.dirty) confirm(t("app.discardTitle"), t("app.discardText"), t("app.discard"), action = back) else back() }
    BackHandler(form.dirty) { close() }

    SbScreen(
        saved?.invoiceNumber ?: t("Nieuwe factuur"),
        actions = {
            SbIconButton(Lucide.Eye, t("PDF-voorbeeld"), { actions.preview(form.preview) }, fill = Sb.colors.raised, size = 44.dp, iconSize = 20.dp)
            if (saved != null) Box(Modifier.padding(start = 8.dp)) { RowMenu(
                listOfNotNull(
                    if (saved.status != Status.DRAFT || !isDraft) null else MenuItem(t("cashflow.markSent"), Lucide.Send) { save { actions.markSent(it) } },
                    if (isDraft) null else MenuItem(t("cashflow.saveAndMail"), Lucide.Mail) { save(true) { actions.mail(it) } },
                    MenuItem(t("Verwijderen"), Lucide.Trash2, danger = true) { actions.remove(saved) },
                ),
                saved.invoiceNumber, Sb.colors.raised,
            ) }
        },
        bottom = {
            SaveBar(
                form.preview.total, form.vat.isNotEmpty(), isDraft,
                {
                    save { done ->
                        saySaved(done)
                        leave(done)
                    }
                },
            ) { save(true) { actions.mail(it) } }
        },
    ) { padding ->
        CompositionLocalProvider(LocalVisit provides visit) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding() + 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                if (saved?.status == Status.OVERDUE) StatusLabel(saved.status, Modifier.part(0))
                ClientPart(form, Modifier.part(0))
                LinesPart(form, Modifier.part(1))
                SettingsPart(form, Modifier.part(2))
            }
        }
    }
}

/** What is wrong with the invoice that is being changed, in the words of its status. */
@Composable
private fun StatusLabel(status: String, modifier: Modifier) =
    Row(modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        RowIcon(Looks.status(status))
        Text(statusWord(status), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = Sb.colors.danger)
    }

/** The total with saving and, for a draft, sending: always in view. With large letters the total gets a line of its own. */
@Composable
private fun SaveBar(total: Double, hasVat: Boolean, isDraft: Boolean, onSave: () -> Unit, onMail: () -> Unit) {
    val isTall = LocalDensity.current.fontScale > 1.15f
    val label = t(if (hasVat) "cashflow.totalWithVat" else "Totaal")
    val spoken = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }

    @Composable
    fun total() {
        Hint(label)
        Text(euro(total), style = figures(18).copy(lineHeight = 1.25.em), color = FinColors.strong, maxLines = 1, softWrap = false)
    }

    @Composable
    fun buttons(modifier: Modifier) {
        SbButton(t(if (isDraft) "cashflow.asDraft" else "Opslaan"), onSave, modifier, if (isDraft) ButtonKind.Default else ButtonKind.Primary, compact = true)
        if (isDraft) SbButton(t("Versturen"), onMail, modifier, ButtonKind.Primary, compact = true)
    }

    val edge = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val shade = Color.Black.copy(alpha = if (Sb.colors.isLight) 0.4f else 1f)
    Column(
        Modifier.fillMaxWidth().shadow(16.dp, edge, clip = false, ambientColor = shade, spotColor = shade).background(FinColors.glass, edge)
            .imePadding().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isTall) Row(
            Modifier.fillMaxWidth().then(spoken), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) { total() }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!isTall) Column(Modifier.weight(1f).then(spoken)) { total() }
            buttons(if (isTall) Modifier.weight(1f) else Modifier)
        }
    }
}
