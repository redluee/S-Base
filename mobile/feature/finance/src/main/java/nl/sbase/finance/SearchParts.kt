package nl.sbase.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDownWideNarrow
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.CreditCard
import com.composables.icons.lucide.Euro
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import java.time.LocalDate
import kotlin.Unit
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.isActive
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField

internal val searchSaver = listSaver<Search?, String?>(
    save = { search -> search?.run { listOf(name, min, max, from?.toString(), to?.toString(), method) } ?: emptyList() },
    restore = { it.takeIf { it.isNotEmpty() }?.let { Search(it[0].orEmpty(), it[1].orEmpty(), it[2].orEmpty(), it[3]?.let(LocalDate::parse), it[4]?.let(LocalDate::parse), it[5]) } },
)

private enum class SearchOption(val key: String, val icon: ImageVector) {
    Amount("amount", Lucide.Euro), Date("date", Lucide.Calendar), Method("method", Lucide.CreditCard),
    Direction("direction", Lucide.ArrowLeftRight), View("view", Lucide.ArrowDownWideNarrow),
}

/** Looks through all transactions, whatever period was shown. The name is always there; the rest unfolds one at a time. */
@Composable
internal fun SearchPanel(value: Search, onChange: (Search) -> Unit, missingMethods: Boolean, direction: String, kinds: @Composable () -> Unit, view: @Composable () -> Unit) {
    var option by rememberSaveable { mutableStateOf<SearchOption?>(null) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (!value.isActive) runCatching { focus.requestFocus() } }
    Column(Modifier.arrive(Entrance.Rise), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchBox(
            value.name, { onChange(value.copy(name = it)) }, t("finance.search.name"),
            Modifier.focusRequester(focus).onFocusChanged { if (it.isFocused) option = null }, fill = Sb.colors.surface, hasIcon = false,
        )
        val values = mapOf(
            SearchOption.Amount to amountLabel(value), SearchOption.Date to dateLabel(value),
            SearchOption.Method to value.method?.let { t("finance.method.$it") }, SearchOption.Direction to direction.ifEmpty { null },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (choice in SearchOption.entries) {
                val label = t("finance.search.chip.${choice.key}")
                val current = values[choice]
                RoundButton(
                    choice.icon, if (current == null) label else "$label: $current",
                    {
                        keyboard?.hide()
                        option = choice.takeIf { it != option }
                    },
                    fill = if (option == choice) Sb.colors.raised else Sb.colors.surface, size = 44.dp, tint = if (current != null) Sb.colors.accent else Sb.colors.text,
                )
            }
            Spacer(Modifier.weight(1f))
            if (value.isActive) RoundButton(Lucide.RotateCcw, t("finance.search.clear"), {
                onChange(Search())
                option = null
            }, size = 44.dp)
        }
        val chosen = values.values.filterNotNull().joinToString(" · ")
        if (chosen.isNotEmpty()) Text(chosen, Modifier.padding(horizontal = 4.dp), style = Say.meta.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.accent)
        when (option) {
            SearchOption.Amount -> Twin {
                val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                SbField(value.min, { onChange(value.copy(min = it)) }, t("finance.search.min"), Modifier.weight(1f), placeholder = "0,00", keyboard = decimal, fill = Sb.colors.surface)
                SbField(value.max, { onChange(value.copy(max = it)) }, t("finance.search.max"), Modifier.weight(1f), placeholder = "0,00", keyboard = decimal, fill = Sb.colors.surface)
            }
            SearchOption.Date -> Twin {
                DateBox(t("finance.search.from"), value.from, { onChange(value.copy(from = it)) }, Modifier.weight(1f), Sb.colors.surface, clearable = true)
                DateBox(t("finance.search.to"), value.to, { onChange(value.copy(to = it)) }, Modifier.weight(1f), Sb.colors.surface, clearable = true)
            }
            SearchOption.Method -> {
                val options = listOf(null to t("finance.search.anyMethod")) + (transactionMethods + Search.UNKNOWN_METHOD).map { it to t("finance.method.$it") }
                Choice(t("finance.search.method"), value.method, options, { onChange(value.copy(method = it)) }, fill = Sb.colors.surface, showLabel = false)
                if (missingMethods) Notice(t("finance.search.missingMethods"))
            }
            SearchOption.Direction -> kinds()
            SearchOption.View -> view()
            null -> Unit
        }
        value.error?.let { Notice(t(it), error = true) }
    }
}

@Composable
private fun Twin(content: @Composable RowScope.() -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** `Notice`: a block on the page itself. */
@Composable
internal fun Notice(text: String, modifier: Modifier = Modifier, error: Boolean = false) = Text(
    text, modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (error) Sb.colors.dangerSurface else Sb.colors.surface).padding(horizontal = 16.dp, vertical = 12.dp),
    style = Say.note, color = if (error) FinColors.dangerText else Sb.colors.subtle,
)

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

/** Sorting and grouping. */
@Composable
internal fun ViewChoices(sort: Sort, grouping: Grouping, onSort: (Sort) -> Unit, onGrouping: (Grouping) -> Unit) = Twin {
    Choice(t("finance.activityScreen.sortLabel"), sort, Sort.entries.map { it to t("finance.activityScreen.sort.${it.key}") }, onSort, Modifier.weight(1f), Sb.colors.surface)
    Choice(t("finance.activityScreen.groupLabel"), grouping, Grouping.entries.map { it to t("finance.activityScreen.group.${it.key}") }, onGrouping, Modifier.weight(1f), Sb.colors.surface)
}
