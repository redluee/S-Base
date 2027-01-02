package nl.sbase.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlin.String
import kotlinx.coroutines.flow.filter
import nl.sbase.core.ui.Sb

/** [group] is a heading above the first option that has it. */
data class Option(val value: String, val label: String, val group: String? = null, val detail: String? = null)

/** A field that opens a list to choose from, with a search field when the list is long. */
@Composable
fun PickField(
    label: String,
    value: String,
    options: List<Option>,
    modifier: Modifier = Modifier,
    error: String? = null,
    hint: String? = null,
    placeholder: String? = null,
    /** Offers to make what was typed. */
    createLabel: ((String) -> String)? = null,
    onCreate: (String) -> Unit = {},
    showName: Boolean = true,
    onPick: (String) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    OpeningField(options.firstOrNull { it.value == value }?.label.orEmpty(), label, Lucide.ChevronDown, modifier, placeholder, error, hint, showName) { open = true }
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
    Pane(onClose, title, scrolls = false) { close ->
        if (options.size >= WORTH_SEARCHING || createLabel != null) FindField(query, { query = it }, title)
        LazyColumn(Modifier.fillMaxWidth().clip(GROUP_SHAPE), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(found, { _, option -> option.value }) { index, option ->
                if (option.group != null && found.getOrNull(index - 1)?.group != option.group) GroupTitle(option.group, Modifier.padding(top = 14.dp, bottom = 8.dp))
                OptionRow(option, option.value == value) {
                    onPick(option.value)
                    close()
                }
            }
            val isNew = query.isNotBlank() && options.none { it.label.trim().equals(query.trim(), ignoreCase = true) }
            if (createLabel != null && (isNew || query.isBlank())) item("new") {
                LinkRow(createLabel(query.trim()), look = Look(Lucide.Plus, Hue.Green), chevron = false) {
                    onCreate(query.trim())
                    close()
                }
            }
        }
    }
}

@Composable
private fun OptionRow(option: Option, chosen: Boolean, onPick: () -> Unit) = Row(
    Modifier.rowTap(onTap = onPick).semantics { selected = chosen }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(option.label, style = Sb.type.text.copy(fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (option.detail != null) Text(option.detail, style = Sb.type.label, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (chosen) Icon(Lucide.Check, null, Modifier.size(18.dp), tint = Sb.colors.accent)
}
