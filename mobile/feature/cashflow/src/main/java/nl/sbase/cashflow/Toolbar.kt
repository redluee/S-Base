package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronsUpDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.X
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.tap

/** One way to narrow a list. [chip] is there while something is chosen. */
data class Choice(
    val label: String,
    val value: String,
    val options: List<Option>,
    val chip: String? = null,
    val onClear: () -> Unit = {},
    val onChoose: (String) -> Unit,
)

/** [group] is a heading above the first option that has it. */
data class Option(val value: String, val label: String, val group: String? = null, val detail: String? = null)

/** Below this a list is read faster than it is searched. */
private const val WORTH_SEARCHING = 8

/** Finding something in a list: a search field, the filters behind one button, and what is set as chips that a tap removes. */
@Composable
fun ListToolbar(
    query: String,
    onQuery: (String) -> Unit,
    searchLabel: String,
    count: Int,
    choices: List<Choice>,
    onClear: () -> Unit,
    result: String,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val active = choices.filter { it.chip != null }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (count >= WORTH_SEARCHING || query.isNotEmpty()) SearchField(query, onQuery, searchLabel, Modifier.weight(1f))
            else Text(result, Modifier.weight(1f).padding(start = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
            if (choices.isNotEmpty()) Box {
                SbIconButton(
                    Lucide.SlidersHorizontal,
                    if (active.isEmpty()) t("cashflow.filterAndSort") else t("cashflow.filtersActive", "count" to active.size),
                    { open = true }, fill = Sb.colors.raised, iconSize = 20.dp,
                )
                if (active.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(10.dp).background(Sb.colors.accent, CircleShape))
            }
        }
        if (active.isNotEmpty()) ChipRow(padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            for (choice in active) SbChip(choice.chip!!, true, choice.onClear, icon = Lucide.X, color = Hue.Grey.color)
        }
    }
    if (open) SbSheet({ open = false }, title = t("cashflow.filterAndSort")) { close ->
        for (choice in choices) PickField(choice.label, choice.value, choice.options, onPick = choice.onChoose)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (active.isNotEmpty()) SbButton(t("Wis filters"), onClear, Modifier.weight(0.8f), ButtonKind.Outline)
            SbButton(t("cashflow.showResult", "result" to result), close, Modifier.weight(1.4f), ButtonKind.Primary, compact = true)
        }
    }
}

/** A field that opens a list to choose from, with a search field when the list is long. */
@Composable
fun PickField(
    label: String,
    value: String,
    options: List<Option>,
    modifier: Modifier = Modifier,
    error: String? = null,
    hint: String? = null,
    enabled: Boolean = true,
    /** Offers to make what was typed. */
    createLabel: ((String) -> String)? = null,
    onCreate: (String) -> Unit = {},
    onPick: (String) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier) {
        SbField(
            options.firstOrNull { it.value == value }?.label.orEmpty(), {}, label, readOnly = true, error = error, hint = hint, enabled = enabled,
            trailing = { Icon(Lucide.ChevronsUpDown, null, Modifier.size(18.dp), tint = Sb.colors.muted) },
        )
        if (enabled) Box(Modifier.matchParentSize().tap(label = label) { open = true })
    }
    if (open) PickSheet(label, value, options, { open = false }, createLabel, onCreate, onPick)
}

@Composable
fun PickSheet(
    title: String,
    value: String,
    options: List<Option>,
    onClose: () -> Unit,
    createLabel: ((String) -> String)? = null,
    onCreate: (String) -> Unit = {},
    onPick: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(options, query) { options.filter { matches(query, listOf(it.label, it.detail)) } }
    SbSheet(onClose, title = title, scrolls = false) { close ->
        if (options.size >= WORTH_SEARCHING || createLabel != null) SearchField(query, { query = it }, title)
        LazyColumn(Modifier.fillMaxWidth()) {
            items(found) { option ->
                val index = found.indexOf(option)
                if (option.group != null && found.getOrNull(index - 1)?.group != option.group) GroupTitle(option.group, Modifier.padding(vertical = 8.dp))
                Row(
                    Modifier.fillMaxWidth().tap {
                        onPick(option.value)
                        close()
                    }.heightIn(min = 52.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    val chosen = option.value == value
                    Column(Modifier.weight(1f)) {
                        Text(
                            option.label, style = Sb.type.text.copy(fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (option.detail != null) Text(option.detail, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Lucide.Check, null, Modifier.size(20.dp), tint = if (chosen) Sb.colors.accent else Color.Transparent)
                }
            }
            val isNew = query.isNotBlank() && options.none { it.label.trim().equals(query.trim(), ignoreCase = true) }
            if (createLabel != null && (isNew || query.isBlank())) item {
                LinkRow(createLabel(query.trim()), look = Look(Lucide.Plus, Hue.Green), chevron = false) {
                    onCreate(query.trim())
                    close()
                }
            }
        }
    }
}
