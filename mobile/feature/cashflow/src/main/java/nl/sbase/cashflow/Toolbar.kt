package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowUpDown
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.X
import kotlin.Int
import kotlin.String
import kotlinx.coroutines.flow.filter
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbMenu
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

/** Below this a list is read faster than it is searched. */
const val WORTH_SEARCHING = 8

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
    /** How many there are, above the list, once it is narrowed. */
    saysResult: Boolean = true,
    /** The order of the list, always in view. */
    sort: (@Composable () -> Unit)? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val active = choices.filter { it.chip != null }
    val isSearched = count >= WORTH_SEARCHING || query.isNotEmpty()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isSearched || choices.isNotEmpty() || sort != null) FlowRow(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isSearched) FindField(query, onQuery, searchLabel, if (sort == null) Modifier.weight(1f) else Modifier.fillMaxWidth())
            if (choices.isNotEmpty()) FilterButton(active.size) { open = true }
            sort?.invoke()
        }
        if (active.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (choice in active) key(choice.label) { ActiveChip(choice.chip!!, choice.onClear) }
        }
        if (saysResult && (active.isNotEmpty() || query.isNotBlank())) Hint(result, Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
    }
    if (open) Pane(
        { open = false }, t("cashflow.filterAndSort"),
        footer = { close ->
            if (active.isNotEmpty()) SbButton(t("Wis filters"), onClear, compact = true)
            SbButton(t("cashflow.showResult", "result" to result), close, Modifier.weight(1f), ButtonKind.Primary, compact = true)
        },
    ) { for (choice in choices) PickField(choice.label, choice.value, choice.options, onPick = choice.onChoose) }
}

@Composable
private fun FilterButton(active: Int, onOpen: () -> Unit) = Box {
    SbIconButton(
        Lucide.SlidersHorizontal, if (active == 0) t("cashflow.filterAndSort") else t("cashflow.filtersActive", "count" to active), onOpen,
        fill = Sb.colors.surface, iconSize = 18.dp, size = 44.dp,
    )
    if (active > 0) Box(
        Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).comesIn(Entrance.Popped, always = true).size(12.dp).background(Sb.colors.surface, CircleShape).padding(1.dp)
            .background(Sb.colors.accent, CircleShape),
    )
}

@Composable
private fun ActiveChip(text: String, onClear: () -> Unit) = Row(
    Modifier.comesIn(Entrance.Popped, always = true).tap(shape = CircleShape, scale = 0.96f, onTap = onClear).background(Sb.colors.raised)
        .heightIn(min = 44.dp).padding(start = 16.dp, end = 12.dp)
        .semantics { contentDescription = t("cashflow.removeFilter", "name" to text) },
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f, fill = false), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Icon(Lucide.X, null, Modifier.size(16.dp), tint = Sb.colors.muted)
}

/** The order of a list as one round button that says what it is now. */
@Composable
fun SortPill(label: String, items: List<MenuItem>) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.tap(shape = CircleShape, scale = 0.96f) { open = true }.background(Sb.colors.surface).heightIn(min = 44.dp).padding(horizontal = 16.dp)
                .semantics { contentDescription = "${t("Sorteer op")}: $label" },
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.ArrowUpDown, null, Modifier.size(16.dp), tint = Sb.colors.muted)
            Text(label, style = Sb.type.text.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
            Icon(Lucide.ChevronDown, null, Modifier.size(16.dp), tint = Sb.colors.muted)
        }
        SbMenu(open, { open = false }, items)
    }
}
