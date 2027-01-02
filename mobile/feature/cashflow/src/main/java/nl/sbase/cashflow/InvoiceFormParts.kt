package nl.sbase.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.error
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import java.time.LocalDate
import kotlin.Int
import kotlin.String
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Sb

/** Who the invoice is for, with what is still missing of this client. */
@Composable
internal fun ClientPart(form: InvoiceForm, modifier: Modifier) {
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    var completing by rememberSaveable { mutableStateOf(false) }
    val gap = clientGap(form.client, form.gaps, form.draft.status)
    Column(modifier) {
        ClientPick(form.clients, form.client, form.data.errors["clientId"], { adding = it }, form::chooseClient)
        if (gap != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Hint(gap, Modifier.weight(1f), danger = true)
            TextAction(t("cashflow.completeClient"), null, Modifier.offset(x = 12.dp)) { completing = true }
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
internal fun LinesPart(form: InvoiceForm, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val lines = form.draft.lines
    GroupTitle(t("Factuurregels"))
    form.data.errors["lines"]?.let { Hint(it, Modifier.padding(horizontal = 4.dp), danger = true) }
    Group {
        lines.forEachIndexed { index, line ->
            key(line.localId) { LineRow(form, line, index + 1, canRemove = lines.size > 1 || !line.isBlank) }
        }
    }
    TextAction(t("Regel toevoegen"), Lucide.Plus, onClick = form::addLine)
    VatLines(form.vat, sumAmounts(form.amounts.values))
    val style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 1.43.em)
    for (gap in listOf("cashflow.missing.vat", "cashflow.missing.kor")) if (gap in form.gaps) Column(Modifier.padding(horizontal = 16.dp)) {
        Text(t(gap), style = style, color = Sb.colors.danger)
        if (gap == "cashflow.missing.kor") TextAction(t("cashflow.kor.turnOff"), null, Modifier.offset(x = (-12).dp)) { form.set { it.copy(isKor = false) } }
    }
}

/** One line of the invoice: folded it says what, how much and the total. */
@Composable
private fun LineRow(form: InvoiceForm, line: DraftLine, position: Int, canRemove: Boolean) {
    val isOpen = form.data.openLine == line.localId
    val (title, meta, isMissing) = line.summary(form.draft.isKor)
    val wrong = !isOpen && line.errors().isNotEmpty()
    Foldable(isOpen, { form.openLine(if (isOpen) null else line.localId) }, Modifier.comesIn(Entrance.Row), header = {
        RowIcon(Looks.line(line.type))
        Column(Modifier.weight(1f).heightIn(min = 44.dp), Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
            Text(
                if (isMissing && isOpen) t("cashflow.linePosition", "position" to position) else title, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold),
                color = if (isMissing && !isOpen || wrong) Sb.colors.danger else Sb.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!isOpen && meta.isNotEmpty()) Text(meta, style = Sb.type.label, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!line.isBlank) Text(euro(form.amounts[line.localId] ?: 0.0), style = figures(16), maxLines = 1)
    }) {
        LineFields(form, line)
        if (canRemove) TextAction(t("cashflow.removeLine", "position" to position), Lucide.Trash2, Modifier.offset(x = (-12).dp, y = (-4).dp)) { form.removeLine(line.localId) }
    }
}

private val TYPE_NAMES = mapOf(LineType.HOURS to "Uren", LineType.SERVICE to "Dienst", LineType.TRAVEL to "Reiskosten", LineType.DISCOUNT to "Korting")

/** Everything about one line, in the order in which it is thought of. Two fields next to each other, unless the letters are large. */
@Composable
private fun LineFields(form: InvoiceForm, line: DraftLine) {
    val errors = line.errors()
    val isKor = form.draft.isKor
    val isDiscount = line.type == LineType.DISCOUNT
    val isPercentage = line.discountType == PERCENTAGE
    val focus = remember { FocusRequester() }
    fun set(change: (DraftLine) -> DraftLine) = form.changeLine(line.localId, change)
    // A line that was just added goes straight to typing; the first one of a new invoice waits for the client.
    LaunchedEffect(Unit) { if (line.isBlank && form.draft.lines.size > 1) runCatching { focus.requestFocus() } }
    PickField(t("Type"), line.type, LineType.all.map { Option(it, t(TYPE_NAMES.getValue(it))) }) { type -> set { it.withType(type, form.rate) } }
    Field(
        line.description, { text -> set { it.copy(description = text) } }, t("Omschrijving"), singleLine = false, maxLines = 6, keyboard = Keys.text,
        input = Modifier.focusRequester(focus),
    )
    val day = @Composable { modifier: Modifier ->
        DateField(line.day, { day -> set { it.copy(date = day?.toString().orEmpty()) } }, t("Datum"), modifier, clearable = true)
    }
    if (isDiscount) {
        SideBySide({ modifier ->
            PickField(t("Kortingstype"), line.discountType, listOf(Option(PERCENTAGE, "%"), Option(AMOUNT, "€")), modifier) { kind -> set { it.copy(discountType = kind) } }
        }) { modifier ->
            AmountField(
                line.discountValue, { text -> set { it.copy(discountValue = text) } }, t("Korting"), modifier, isMoney = !isPercentage, unit = if (isPercentage) "%" else null,
                error = errors["discountValue"],
            )
        }
        day(Modifier)
        return
    }
    val (quantity, price) = when (line.type) {
        LineType.HOURS -> "uur" to "per uur"
        LineType.TRAVEL -> "km" to "per km"
        else -> null to null
    }
    SideBySide({ modifier ->
        AmountField(
            line.quantity, { text -> set { it.copy(quantity = text) } }, t("Aantal"), modifier, isMoney = false, unit = quantity?.let { t(it) }, placeholder = "1",
            error = errors["quantity"],
        )
    }) { modifier ->
        AmountField(
            line.unitPrice, { text -> set { it.copy(unitPrice = text, typedPrice = text.isNotBlank()) } }, t(if (isKor) "cashflow.unitPrice" else "cashflow.netUnitPrice"),
            modifier, unit = price?.let { t(it) }, error = errors["unitPrice"],
        )
    }
    if (isKor) day(Modifier)
    else SideBySide({ modifier ->
        PickField(t("cashflow.vat"), line.vatRate?.toString().orEmpty(), VAT_RATES.map { Option(it.toString(), "$it%") } + Option("", t("cashflow.noVat")), modifier) { rate ->
            set { it.copy(vatRate = rate.toIntOrNull()) }
        }
    }, day)
}

@Composable
private fun SideBySide(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) =
    if (LocalDensity.current.fontScale > 1.15f) {
        first(Modifier)
        second(Modifier)
    } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        first(Modifier.weight(1f))
        second(Modifier.weight(1f))
    }

internal fun dayOrNull(text: String): LocalDate? = text.takeIf(String::isNotEmpty)?.let(LocalDate::parse)
