package nl.sbase.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Building2
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotebookPen
import com.composables.icons.lucide.ReceiptText
import com.composables.icons.lucide.Tag
import com.composables.icons.lucide.Trash2
import java.time.LocalDate
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** What is known about an expense, with its receipt. */
@Composable
internal fun ExpenseRecord(expense: Expense, look: Look, onClose: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit) {
    val core = LocalCore.current
    var showing by remember { mutableStateOf(false) }
    val receipt = expense.receiptPdfPath
    SbSheet(onClose) { _ ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(look, size = 52.dp)
            Column(Modifier.weight(1f)) {
                Text(expense.description, style = Sb.type.heading)
                Text(euro(expense.amount), style = Sb.type.number, color = Sb.colors.subtle)
            }
        }
        if (receipt != null && !isPdf(expense.receiptPdfName ?: receipt)) SbImage(
            receipt, t("Bon bekijken"), Modifier.fillMaxWidth().height(180.dp).clip(GROUP_SHAPE).tap(shape = GROUP_SHAPE) { showing = true },
        )
        Facts(
            listOf(
                Fact(t("Datum"), dateText(expense.day, DateStyle.Long), icon = Lucide.Calendar),
                Fact(t("Categorie"), expense.kind, icon = Lucide.Tag),
                Fact(t("Handelsnaam"), expense.tradeNameDisplay, icon = Lucide.Building2),
                Fact(t("cashflow.notes"), expense.notes, icon = Lucide.NotebookPen),
                Fact(t("cashflow.receipt"), if (receipt == null) t("cashflow.noReceipt") else null, icon = Lucide.ReceiptText),
            ),
        )
        Group(fill = Sb.colors.inset) {
            if (receipt != null) LinkRow(t("Bon bekijken"), look = Look(Lucide.ReceiptText, Hue.Violet)) { showing = true }
            LinkRow(t("Verwijderen"), look = Look(Lucide.Trash2, Hue.Danger), danger = true, chevron = false, onClick = onRemove)
        }
        RecordFoot(onEdit)
    }
    if (showing && receipt != null) DocumentDialog(expense.description, { attachment(core, receipt, expense.receiptPdfName ?: t("Bon.pdf")) }) { showing = false }
}

private const val OWN_CATEGORY = "__own__"

@Composable
internal fun ExpenseSheet(
    expense: Expense?, categories: List<String>, tradeNames: List<TradeName>, onClose: () -> Unit, shared: Attached? = null, onSaved: (Expense) -> Unit,
) {
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val today = Dates.today()
    val start = expense ?: Expense(0, "", 0.0, DEFAULT_CATEGORY, momentOf(today), tradeNames.singleOrNull()?.id)
    val startReceipt = expense?.receiptPdfPath?.let { Attached(it, expense.receiptPdfName ?: t("Bon.pdf")) } ?: shared
    var typed by rememberSaveable(stateSaver = saver(Expense.serializer())) { mutableStateOf(start) }
    var amount by rememberSaveable { mutableStateOf(amountText(expense?.amount)) }
    var day by rememberSaveable { mutableStateOf(start.day.toString()) }
    var category by rememberSaveable { mutableStateOf(start.kind) }
    var own by rememberSaveable { mutableStateOf("") }
    var receipt by rememberSaveable(stateSaver = saver(ContractHolder.serializer())) { mutableStateOf(ContractHolder(startReceipt)) }
    var checked by rememberSaveable { mutableStateOf(false) }

    val options = (CATEGORIES + categories + listOfNotNull(expense?.kind)).distinct()
    val isOwn = category == OWN_CATEGORY
    val value = parseAmount(amount)
    val date = LocalDate.parse(day)
    val name = tradeNames.firstOrNull { it.id == typed.tradeNameId }
    val changed = typed != start || amount != amountText(expense?.amount) || receipt.file != startReceipt || category != start.kind || date != start.day || shared != null

    SbSheet(onClose, title = t(if (expense == null) "Nieuwe uitgave" else "Uitgave bewerken"), unsaved = changed) { _ ->
        AmountField(
            amount, { amount = it }, t("cashflow.amount"),
            error = if (checked && (value == null || value <= 0)) t("Bedrag is verplicht en moet groter zijn dan 0.") else null,
        )
        SbField(
            typed.description, { typed = typed.copy(description = it) }, t("Omschrijving"), placeholder = t("cashflow.expenseExample"), keyboard = Keys.last,
            error = if (checked && typed.description.isBlank()) t("Omschrijving van de uitgave is verplicht.") else null,
        )
        DayField(date, { picked -> if (picked != null) day = picked.toString() }, t("Datum"))
        if (date > today) Hint(t("cashflow.dateInFuture"))
        PickField(t("Categorie"), category, options.map { Option(it, it) } + Option(OWN_CATEGORY, t("cashflow.ownCategoryOption"))) { category = it }
        if (isOwn) SbField(
            own, { own = it }, t("cashflow.ownCategory"), keyboard = Keys.last, error = if (checked && own.isBlank()) t("cashflow.ownCategoryRequired") else null,
        )
        AttachmentField(receipt.file, { receipt = ContractHolder(it) }, t("Bon / Factuur"), t("Bon.pdf"))
        Group(fill = Sb.colors.inset) {
            if (tradeNames.isNotEmpty()) Disclosure(t("Handelsnaam"), Looks.business, name?.displayName ?: t("cashflow.noTradeName")) {
                PickField(
                    t("Handelsnaam"), typed.tradeNameId?.toString().orEmpty(),
                    listOf(Option("", t("cashflow.noTradeName"))) + tradeNames.map { Option(it.id.toString(), it.displayName) },
                ) { typed = typed.copy(tradeNameId = it.toLongOrNull()) }
            }
            Disclosure(t("cashflow.notes"), Look(Lucide.NotebookPen, Hue.Cyan), typed.notes.orEmpty()) {
                SbField(
                    typed.notes.orEmpty(), { typed = typed.copy(notes = it) }, t("cashflow.notes"), placeholder = t("cashflow.notesExample"),
                    singleLine = false, minLines = 2, keyboard = Keys.long,
                )
            }
        }
        SaveButton(t(if (expense == null) "cashflow.addExpense" else "Opslaan")) {
            checked = true
            if (typed.description.isBlank() || value == null || value <= 0 || isOwn && own.isBlank()) return@SaveButton haptics.reject()
            val file = receipt.file
            val after = typed.copy(
                id = expense?.id ?: newRowId(), createdAt = expense?.createdAt ?: nowText(), description = typed.description.trim(), amount = value,
                category = if (isOwn) own.trim() else category, date = momentOf(date), tradeNameDisplay = name?.displayName,
                receiptPdfPath = file?.url, receiptPdfName = file?.name, notes = typed.notes.orEmpty().trim().ifEmpty { null },
            )
            actions.submit(*withUpload(file, CashflowChanges.saveExpense(after, expense)))
            haptics.confirm()
            onSaved(after)
        }
    }
}
