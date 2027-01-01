package nl.sbase.cashflow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import java.time.LocalDate
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.tap

/** Who the invoice is for, with what is still missing of this client. */
@Composable
internal fun ClientPart(form: InvoiceForm) {
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    var completing by rememberSaveable { mutableStateOf(false) }
    val gap = clientGap(form.client, form.gaps, form.draft.status)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ClientPick(form.clients, form.client, form.data.errors["clientId"], { adding = it }, form::chooseClient)
        if (gap != null) Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Hint(gap, Modifier.weight(1f), danger = true)
            SbButton(t("cashflow.completeClient"), { completing = true }, kind = ButtonKind.Ghost, compact = true)
        }
    }
    adding?.let { name ->
        ClientSheet(null, { adding = null }, name) {
            adding = null
            form.clientSaved(it)
        }
    }
    if (completing) ClientSheet(form.client, { completing = false }) {
        completing = false
        form.clientSaved(it)
    }
}

/** What is charged. One line is open at a time; the others say what they are. */
@Composable
internal fun LinesPart(form: InvoiceForm) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val lines = form.draft.lines
    GroupTitle(t("Factuurregels"))
    form.data.errors["lines"]?.let { Hint(it, Modifier.padding(horizontal = 4.dp), danger = true) }
    Group {
        lines.forEachIndexed { index, line ->
            key(line.localId) {
                if (index > 0) HairLine(Modifier.padding(horizontal = 16.dp))
                LineRow(form, line, index + 1, canRemove = lines.size > 1 || !line.isBlank)
            }
        }
        HairLine(Modifier.padding(horizontal = 16.dp))
        LinkRow(t("Regel toevoegen"), look = Look(Lucide.Plus, Hue.Green), chevron = false, onClick = form::addLine)
    }
    if (form.vat.isNotEmpty()) Group { VatLines(form.vat, sumAmounts(form.amounts.values)) }
    if ("cashflow.missing.vat" in form.gaps) Hint(t("cashflow.missing.vat"), Modifier.padding(horizontal = 4.dp), danger = true)
    if ("cashflow.missing.kor" in form.gaps) Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Hint(t("cashflow.missing.kor"), Modifier.weight(1f), danger = true)
        SbButton(t("cashflow.kor.turnOff"), { form.set { it.copy(isKor = false) } }, kind = ButtonKind.Ghost, compact = true)
    }
}

/** One line of the invoice: folded it says what, how much and the total. */
@Composable
private fun LineRow(form: InvoiceForm, line: DraftLine, position: Int, canRemove: Boolean) {
    val isOpen = form.data.openLine == line.localId
    val isKor = form.draft.isKor
    val (title, meta, isMissing) = line.summary(isKor)
    val wrong = !isOpen && line.errors().isNotEmpty()
    Row(
        Modifier.fillMaxWidth().tap(shape = RectangleShape) { form.openLine(if (isOpen) null else line.localId) }
            .semantics { stateDescription = t(if (isOpen) "cashflow.app.opened" else "cashflow.app.folded") }.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(Looks.line(line.type))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (isMissing && isOpen) t("cashflow.linePosition", "position" to position) else title, style = Sb.type.text.copy(fontWeight = FontWeight.Medium),
                color = if (isMissing && !isOpen || wrong) Sb.colors.danger else Sb.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!isOpen && meta.isNotEmpty()) Text(meta, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!line.isBlank) Amount(form.amounts[line.localId] ?: 0.0)
    }
    AnimatedVisibility(isOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LineFields(form, line)
            if (canRemove) SbButton(
                t("cashflow.removeLine", "position" to position), { form.removeLine(line.localId) }, Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                ButtonKind.Ghost, Lucide.Trash2,
            )
        }
    }
}

private val TYPE_NAMES = mapOf(LineType.HOURS to "Uren", LineType.SERVICE to "Dienst", LineType.TRAVEL to "Reiskosten", LineType.DISCOUNT to "Korting")

/** Everything about one line, in the order in which it is thought of. */
@Composable
private fun LineFields(form: InvoiceForm, line: DraftLine) {
    val errors = line.errors()
    val inset = Modifier.padding(horizontal = 16.dp)
    val focus = remember { FocusRequester() }
    fun set(change: (DraftLine) -> DraftLine) = form.changeLine(line.localId, change)
    // A line that was just added goes straight to typing; the first one of a new invoice waits for the client.
    LaunchedEffect(Unit) { if (line.isBlank && form.draft.lines.size > 1) runCatching { focus.requestFocus() } }
    ChipRow(padding = PaddingValues(horizontal = 16.dp)) {
        for (type in LineType.all) {
            val look = Looks.line(type)
            val place = remember { BringIntoViewRequester() }
            if (line.type == type) LaunchedEffect(type) { place.bringIntoView() }
            SbChip(t(TYPE_NAMES.getValue(type)), line.type == type, { set { it.withType(type, form.rate) } }, Modifier.bringIntoViewRequester(place), icon = look.icon, color = look.hue.color)
        }
    }
    SbField(
        line.description, { text -> set { it.copy(description = text) } }, t("Omschrijving"), inset.focusRequester(focus), singleLine = false, maxLines = 6, keyboard = Keys.text,
    )
    if (line.type == LineType.DISCOUNT) {
        val isPercentage = line.discountType == PERCENTAGE
        Segmented(listOf(PERCENTAGE to "%", AMOUNT to "€"), line.discountType, { kind -> set { it.copy(discountType = kind) } }, inset)
        AmountField(
            line.discountValue, { text -> set { it.copy(discountValue = text) } }, t("Korting"), inset, isMoney = !isPercentage, unit = if (isPercentage) "%" else null,
            error = errors["discountValue"],
        )
    } else {
        Row(inset, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val (quantity, price) = when (line.type) {
                LineType.HOURS -> "uur" to "per uur"
                LineType.TRAVEL -> "km" to "per km"
                else -> null to null
            }
            AmountField(
                line.quantity, { text -> set { it.copy(quantity = text) } }, t("Aantal"), Modifier.weight(0.8f), isMoney = false, unit = quantity?.let { t(it) },
                placeholder = "1", error = errors["quantity"],
            )
            AmountField(
                line.unitPrice, { text -> set { it.copy(unitPrice = text, typedPrice = text.isNotBlank()) } }, t(if (form.draft.isKor) "cashflow.unitPrice" else "cashflow.netUnitPrice"),
                Modifier.weight(1.2f), unit = price?.let { t(it) }, error = errors["unitPrice"],
            )
        }
        if (!form.draft.isKor) Column(inset, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Hint(t("cashflow.vat"))
            Segmented(
                VAT_RATES.map { it.toString() to "$it%" } + ("" to t("cashflow.noVat")), line.vatRate?.toString().orEmpty(), { rate -> set { it.copy(vatRate = rate.toIntOrNull()) } },
            )
        }
    }
    DayField(line.day, { day -> set { it.copy(date = day?.toString().orEmpty()) } }, t("Datum"), inset, clearable = true)
}

internal fun dayOrNull(text: String): LocalDate? = text.takeIf(String::isNotEmpty)?.let(LocalDate::parse)
