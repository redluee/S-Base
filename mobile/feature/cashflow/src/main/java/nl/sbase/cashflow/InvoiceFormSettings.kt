package nl.sbase.cashflow

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CalendarRange
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlin.Long
import kotlin.String
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SwitchKnob

/** What is right by itself on most invoices: folded, with its value in view. */
@Composable
internal fun SettingsPart(form: InvoiceForm, modifier: Modifier) {
    val draft = form.draft
    val errors = form.data.errors
    val navigate = LocalNavigate.current
    var naming by rememberSaveable { mutableStateOf(false) }
    Group(modifier) {
        Disclosure(t("cashflow.projectAndSubject"), form.project?.name ?: draft.name.trim(), look = Looks.projects) {
            PickField(
                t("Project"), form.project?.id?.toString().orEmpty(),
                listOf(Option("", t("cashflow.noProject"))) + form.projects.map { Option(it.id.toString(), it.name, detail = it.clientName.takeIf { form.client == null }) },
            ) { form.chooseProject(it.toLongOrNull()) }
            if (form.project == null) Field(
                draft.name, { text -> form.set { it.copy(name = text) } }, t("cashflow.subject"), placeholder = t("cashflow.subjectExample"), hint = t("cashflow.subjectHint"),
                keyboard = Keys.last,
            )
        }
        val number = draft.numberSummary(form.dueDate, form.gaps)
        Disclosure(
            t("cashflow.numberAndDate"), number.value, look = Look(Lucide.Hash, Hue.Green), attention = number.attention,
            force = "invoiceNumber" in errors || "dateCreated" in errors,
        ) { NumberFields(form) }
        val period = draft.periodSummary(form.data.openLine)
        Disclosure(t("cashflow.period"), period.value, look = Look(Lucide.CalendarRange, Hue.Violet), attention = period.attention) {
            PickField(
                t("Dienstverlening"), draft.automaticPeriod.toString(), listOf(Option("true", t("cashflow.periodFromLines")), Option("false", t("cashflow.periodFixed"))),
                hint = if (draft.automaticPeriod) t("Vul bij elke factuurregel een datum in. Kortingsregels tellen niet mee.") else null,
            ) { automatic -> form.set { it.copy(automaticPeriod = automatic.toBoolean()) } }
            if (!draft.automaticPeriod) DateField(
                dayOrNull(draft.dateService), { day -> form.set { it.copy(dateService = day?.toString().orEmpty()) } }, t("Datum van dienstverlening"), clearable = true,
            )
        }
        val status = draft.statusSummary(form.data.saved)
        Disclosure(t("Status"), status.value, look = Looks.status(draft.status), attention = status.attention, force = "datePaid" in errors) { StatusFields(form) }
        val isOver = "cashflow.missing.kor" in form.gaps
        Disclosure(
            t("cashflow.vatAndKor"), t(if (draft.isKor) "cashflow.kor.applies" else "cashflow.kor.vatOnLines"), look = Looks.kor,
            attention = if (isOver) t("cashflow.overKor") else null,
        ) {
            SwitchLine(t("cashflow.kor.onThisInvoice"), draft.isKor) { on -> form.set { it.copy(isKor = on) } }
            Hint(if (draft.isKor) korHint(form.preview) else t("cashflow.vatPerLine", "rate" to DEFAULT_VAT_RATE), danger = isOver)
            TextAction(t("cashflow.kor.forBusiness"), Lucide.ChevronRight, Modifier.offset(x = (-12).dp), after = true) { navigate("/cashflow/trade-names") }
        }
        Disclosure(t("cashflow.sender"), form.tradeName?.displayName ?: t("cashflow.noTradeName"), look = Looks.business, attention = draft.senderGap(form.gaps)) {
            val incomplete = listOf("iban", "senderAddress", "vatNumber").any { "cashflow.missing.$it" in form.gaps }
            PickField(
                t("cashflow.sender"), form.tradeName?.id?.toString().orEmpty(),
                listOf(Option("", t("cashflow.noTradeName"))) + form.tradeNames.map { Option(it.id.toString(), it.displayName) },
                hint = if (form.tradeName == null) t("cashflow.senderHint") else null, showName = false,
            ) { form.chooseSender(it.toLongOrNull()) }
            val add = form.tradeName == null
            if (add || incomplete) TextAction(
                t(if (add) "Nieuwe handelsnaam" else "cashflow.completeTradeName"), if (add) Lucide.Plus else null, Modifier.offset(x = (-12).dp),
            ) { naming = true }
        }
    }
    if (naming) TradeNameSheet(form.tradeName, { naming = false }) {
        naming = false
        form.tradeNameSaved(it)
    }
}

/** A question with the switch of the web app next to it. */
@Composable
internal fun SwitchLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(checked, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange).heightIn(min = 48.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
    SwitchKnob(checked)
}

@Composable
private fun NumberFields(form: InvoiceForm) {
    val draft = form.draft
    val errors = form.data.errors
    Field(
        draft.invoiceNumber, { text -> form.set("invoiceNumber") { it.copy(invoiceNumber = text) } }, t("Factuurnummer"), error = errors["invoiceNumber"],
        keyboard = Keys.code,
        hint = if (form.data.saved == null && draft.invoiceNumber == form.data.suggested) t("cashflow.app.numberHint") else null,
    )
    DateField(
        dayOrNull(draft.dateCreated), { day -> form.set("dateCreated") { it.copy(dateCreated = day?.toString().orEmpty()) } }, t("Factuurdatum"), clearable = true,
        error = errors["dateCreated"],
    )
    if (isTermPassed(draft.status, form.dueDate)) TextAction(t("cashflow.dateToToday"), null, Modifier.offset(x = (-12).dp, y = (-16).dp)) {
        form.set("dateCreated") { it.copy(dateCreated = Dates.today().toString()) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val style = Sb.type.text.copy(fontSize = 14.sp, lineHeight = 1.43.em)
            Text(t("cashflow.dueDate"), Modifier.weight(1f), style = style, color = Sb.colors.muted)
            Text(dateText(form.dueDate, DateStyle.Long), style = style.copy(fontWeight = FontWeight.Medium))
        }
        Hint(form.dueHint)
    }
}

@Composable
private fun StatusFields(form: InvoiceForm) {
    val draft = form.draft
    val saved = form.data.saved
    PickField(t("Status"), draft.status, listOf(Status.DRAFT, Status.SENT, Status.PAID).map { Option(it, statusWord(it)) }) { status ->
        form.set("datePaid") { it.copy(status = status, datePaid = if (status == Status.PAID && it.datePaid.isEmpty()) Dates.today().toString() else it.datePaid) }
    }
    if (draft.status == Status.PAID) {
        val day = dayOrNull(draft.datePaid)
        DateField(
            day, { picked -> form.set("datePaid") { it.copy(datePaid = picked?.toString().orEmpty()) } }, t("Datum van betaling"), error = form.data.errors["datePaid"],
            hint = earlyPaymentHint(day, momentOf(draft.dateCreated)),
        )
    }
    saved?.mailedAt?.let { Hint(t("cashflow.alreadyMailed", "date" to dateText(it, DateStyle.Long))) }
    saved?.remindedAt?.let { Hint(t("cashflow.lastReminded", "date" to dateText(it, DateStyle.Long))) }
}
