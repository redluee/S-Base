package nl.sbase.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarRange
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.Segmented

/** What is right by itself on most invoices: folded, with its value in view. */
@Composable
internal fun SettingsPart(form: InvoiceForm) {
    val draft = form.draft
    val errors = form.data.errors
    val navigate = LocalNavigate.current
    var naming by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupTitle(t("Factuurdetails"))
        Group {
            Disclosure(t("cashflow.projectAndSubject"), Looks.projects, form.project?.name ?: draft.name.trim()) {
                PickField(
                    t("Project"), form.project?.id?.toString().orEmpty(),
                    listOf(Option("", t("cashflow.noProject"))) + form.projects.map { Option(it.id.toString(), it.name, detail = it.clientName.takeIf { form.client == null }) },
                ) { form.chooseProject(it.toLongOrNull()) }
                if (form.project == null) SbField(
                    draft.name, { text -> form.set { it.copy(name = text) } }, t("cashflow.subject"), placeholder = t("cashflow.subjectExample"), hint = t("cashflow.subjectHint"),
                    keyboard = Keys.last,
                )
            }
            val number = draft.numberSummary(form.dueDate, form.gaps)
            Disclosure(t("cashflow.numberAndDate"), Look(Lucide.Hash, Hue.Green), number.value, attention = number.attention, force = "invoiceNumber" in errors || "dateCreated" in errors) {
                NumberFields(form)
            }
            val period = draft.periodSummary(form.data.openLine)
            Disclosure(t("cashflow.period"), Look(Lucide.CalendarRange, Hue.Violet), period.value, attention = period.attention) {
                Segmented(
                    listOf(true to t("cashflow.periodFromLines"), false to t("cashflow.periodFixed")), draft.automaticPeriod,
                    { automatic -> form.set { it.copy(automaticPeriod = automatic) } },
                )
                if (draft.automaticPeriod) Hint(t("Vul bij elke factuurregel een datum in. Kortingsregels tellen niet mee."))
                else DayField(
                    dayOrNull(draft.dateService), { day -> form.set { it.copy(dateService = day?.toString().orEmpty()) } }, t("Datum van dienstverlening"), clearable = true,
                )
            }
            val status = draft.statusSummary(form.data.saved)
            Disclosure(t("Status"), Looks.status(draft.status), status.value, attention = status.attention, force = "datePaid" in errors) { StatusFields(form) }
            Disclosure(
                t("cashflow.vatAndKor"), Looks.kor, t(if (draft.isKor) "cashflow.kor.applies" else "cashflow.kor.vatOnLines"),
                attention = if ("cashflow.missing.kor" in form.gaps) t("cashflow.overKor") else null,
            ) {
                SbSwitch(t("cashflow.kor.onThisInvoice"), draft.isKor, { on -> form.set { it.copy(isKor = on) } })
                Hint(if (draft.isKor) korHint(form.preview) else t("cashflow.vatPerLine", "rate" to DEFAULT_VAT_RATE))
                SbButton(t("cashflow.kor.forBusiness"), { navigate("/cashflow/trade-names") }, kind = ButtonKind.Ghost)
            }
            Disclosure(t("cashflow.sender"), Looks.business, form.tradeName?.displayName ?: t("cashflow.noTradeName"), attention = draft.senderGap(form.gaps)) {
                val incomplete = listOf("iban", "senderAddress", "vatNumber").any { "cashflow.missing.$it" in form.gaps }
                PickField(
                    t("cashflow.sender"), form.tradeName?.id?.toString().orEmpty(),
                    listOf(Option("", t("cashflow.noTradeName"))) + form.tradeNames.map { Option(it.id.toString(), it.displayName) },
                    hint = if (form.tradeName == null) t("cashflow.senderHint") else null,
                ) { form.chooseSender(it.toLongOrNull()) }
                if (form.tradeName == null) SbButton(t("Nieuwe handelsnaam"), { naming = true }, kind = ButtonKind.Outline, icon = Lucide.Plus)
                else if (incomplete) SbButton(t("cashflow.completeTradeName"), { naming = true }, kind = ButtonKind.Outline)
            }
        }
    }
    if (naming) TradeNameSheet(form.tradeName, { naming = false }) {
        naming = false
        form.tradeNameSaved(it)
    }
}

@Composable
private fun NumberFields(form: InvoiceForm) {
    val draft = form.draft
    val errors = form.data.errors
    SbField(
        draft.invoiceNumber, { text -> form.set("invoiceNumber") { it.copy(invoiceNumber = text) } }, t("Factuurnummer"), error = errors["invoiceNumber"],
        keyboard = Keys.code,
        hint = if (form.data.saved == null && draft.invoiceNumber == form.data.suggested) t("cashflow.app.numberHint") else null,
    )
    DayField(
        dayOrNull(draft.dateCreated), { day -> form.set("dateCreated") { it.copy(dateCreated = day?.toString().orEmpty()) } }, t("Factuurdatum"), clearable = true,
        error = errors["dateCreated"],
    )
    if (isTermPassed(draft.status, form.dueDate)) SbButton(
        t("cashflow.dateToToday"), { form.set("dateCreated") { it.copy(dateCreated = Dates.today().toString()) } }, kind = ButtonKind.Outline,
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Hint(t("cashflow.dueDate"), Modifier.weight(1f))
            Text(dateText(form.dueDate, DateStyle.Long), style = Sb.type.label)
        }
        Hint(form.dueHint)
    }
}

@Composable
private fun StatusFields(form: InvoiceForm) {
    val draft = form.draft
    val saved = form.data.saved
    Segmented(
        listOf(Status.DRAFT, Status.SENT, Status.PAID).map { it to statusWord(it) }, draft.status,
        { status ->
            form.set("datePaid") { it.copy(status = status, datePaid = if (status == Status.PAID && it.datePaid.isEmpty()) Dates.today().toString() else it.datePaid) }
        },
    )
    if (draft.status == Status.PAID) {
        val day = dayOrNull(draft.datePaid)
        DayField(day, { picked -> form.set("datePaid") { it.copy(datePaid = picked?.toString().orEmpty()) } }, t("Datum van betaling"), error = form.data.errors["datePaid"])
        earlyPaymentHint(day, momentOf(draft.dateCreated))?.let { Hint(it) }
    }
    saved?.mailedAt?.let { Hint(t("cashflow.alreadyMailed", "date" to dateText(it, DateStyle.Long))) }
    saved?.remindedAt?.let { Hint(t("cashflow.lastReminded", "date" to dateText(it, DateStyle.Long))) }
}
