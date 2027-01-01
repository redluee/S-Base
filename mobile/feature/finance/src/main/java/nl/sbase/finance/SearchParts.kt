package nl.sbase.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDownWideNarrow
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.X
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import java.time.LocalDate

internal val searchSaver = listSaver<Search?, String?>(
    save = { search -> search?.run { listOf(name, min, max, from?.toString(), to?.toString(), method) } ?: emptyList() },
    restore = { it.takeIf { it.isNotEmpty() }?.let { Search(it[0].orEmpty(), it[1].orEmpty(), it[2].orEmpty(), it[3]?.let(LocalDate::parse), it[4]?.let(LocalDate::parse), it[5]) } },
)

/** Looks through all transactions, whatever period was shown. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchPanel(value: Search, onChange: (Search?) -> Unit, missingMethods: Boolean, view: @Composable () -> Unit) {
    var filtering by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!value.isActive) runCatching { focus.requestFocus() } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchField(value.name, { onChange(value.copy(name = it)) }, t("finance.search.name"), Modifier.weight(1f).focusRequester(focus))
            RoundButton(Lucide.X, t("finance.search.close"), { onChange(null) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SbButton(
                if (value.filters > 0) t("finance.search.filtersOn", "count" to value.filters) else t("finance.search.filters"), { filtering = true },
                icon = Lucide.SlidersHorizontal, modifier = Modifier.weight(1f, fill = false),
            )
            view()
        }
        if (value.filters > 0) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            amountLabel(value)?.let { label -> SbChip(label, true, { onChange(value.copy(min = "", max = "")) }, icon = Lucide.X) }
            dateLabel(value)?.let { label -> SbChip(label, true, { onChange(value.copy(from = null, to = null)) }, icon = Lucide.X) }
            value.method?.let { method -> SbChip(t("finance.method.$method"), true, { onChange(value.copy(method = null)) }, icon = Lucide.X) }
        }
        value.error?.let { Hint(t(it), error = true) }
    }
    if (filtering) FilterSheet(value, onChange, missingMethods) { filtering = false }
}

private fun amountLabel(search: Search): String? {
    val low = search.min.trim()
    val high = search.max.trim()
    return when {
        low.isNotEmpty() && high.isNotEmpty() -> "€\u00a0$low – $high"
        low.isNotEmpty() -> t("finance.search.atLeast", "amount" to low)
        high.isNotEmpty() -> t("finance.search.atMost", "amount" to high)
        else -> null
    }
}

private fun dateLabel(search: Search): String? = when {
    search.from != null && search.to != null && search.from <= search.to -> Days.range(search.from, search.to)
    search.from != null -> Days.full(search.from)
    search.to != null -> t("finance.search.until", "date" to Days.full(search.to))
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(value: Search, onChange: (Search) -> Unit, missingMethods: Boolean, onClose: () -> Unit) {
    SbSheet(onClose, title = t("finance.search.filters")) { close ->
        val keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SbField(value.min, { onChange(value.copy(min = it)) }, t("finance.search.min"), Modifier.weight(1f), placeholder = "0,00", keyboard = keyboard, prefix = "€")
            SbField(value.max, { onChange(value.copy(max = it)) }, t("finance.search.max"), Modifier.weight(1f), placeholder = "0,00", keyboard = keyboard, prefix = "€")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DayField(value.from, { onChange(value.copy(from = it)) }, t("finance.search.from"), Modifier.weight(1f), clearable = true)
            DayField(value.to, { onChange(value.copy(to = it)) }, t("finance.search.to"), Modifier.weight(1f), clearable = true)
        }
        Text(t("finance.search.method"), style = Sb.type.label, color = Sb.colors.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SbChip(t("finance.search.anyMethod"), value.method == null, { onChange(value.copy(method = null)) })
            for (method in transactionMethods + Search.UNKNOWN_METHOD) {
                SbChip(t("finance.method.$method"), value.method == method, { onChange(value.copy(method = method.takeIf { it != value.method })) })
            }
        }
        if (missingMethods) Hint(t("finance.search.missingMethods"))
        value.error?.let { Hint(t(it), error = true) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SbButton(t("finance.search.clear"), { onChange(Search(name = value.name)) }, enabled = value.filters > 0)
            SbButton(t("finance.accounts.done"), close, Modifier.weight(1f).fillMaxWidth(), kind = ButtonKind.Primary)
        }
    }
}

/** Sorting and grouping. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ViewButton(sort: Sort, grouping: Grouping, onSort: (Sort) -> Unit, onGrouping: (Grouping) -> Unit) {
    var open by remember { mutableStateOf(false) }
    RoundButton(Lucide.ArrowDownWideNarrow, t("finance.search.chip.view"), { open = true })
    if (open) SbSheet({ open = false }, title = t("finance.search.chip.view")) {
        Text(t("finance.activityScreen.sortLabel"), style = Sb.type.label, color = Sb.colors.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in Sort.entries) SbChip(t("finance.activityScreen.sort.${option.key}"), option == sort, { onSort(option) })
        }
        Text(t("finance.activityScreen.groupLabel"), style = Sb.type.label, color = Sb.colors.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in Grouping.entries) SbChip(t("finance.activityScreen.group.${option.key}"), option == grouping, { onGrouping(option) })
        }
    }
}
