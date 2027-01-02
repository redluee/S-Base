package nl.sbase.finance

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.Unit
import kotlinx.coroutines.flow.filter
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.tap

/** One bank account of the file: where it goes and which days are imported. */
@Composable
internal fun SourceForm(data: FinanceData, source: ImportSource, choice: ImportChoice, enabled: Boolean, onChange: (ImportChoice) -> Unit) {
    val rows = remember(source, data, choice.target) { importRows(source, data, choice.target) }
    val account = (choice.target as? Target.Existing)?.let { target -> data.accounts.firstOrNull { it.id == target.id } }
    val last = rows.lastOrNull()
    val later = if (account == null || last == null) null
    else data.observations.filter { it.accountId == account.id && it.date > last.date }.maxByOrNull { it.date }
    val title = source.suggestedName?.let { "$it · ${source.label}" } ?: t("finance.import.sourceAccount", "suffix" to source.label)
    val defaultName = source.suggestedName ?: t("finance.import.defaultName", "suffix" to source.label)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = Say.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val summary = if (rows.isEmpty()) null else t(
                    "finance.import.sourceSummary", "rows" to Money.count(source.rowCount), "days" to Money.count(rows.size),
                    "start" to Days.numeric(rows.first().date), "end" to Days.numeric(rows.last().date),
                )
                Text(listOfNotNull(source.bank, summary).joinToString(" · "), style = Sb.type.small, color = Sb.colors.muted)
            }
            if (last != null) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Eyebrow(Days.numeric(last.date), small = true)
                Text(Money.exact(last.balanceCents), style = Num.stat, color = FinColors.strong)
            }
        }
        if (later != null) Hint(t("finance.import.laterBalance", "date" to Days.numeric(later.date), "amount" to Money.exact(later.balanceCents)))
        if (source.reconstructedRowCount > 0) Hint(t("finance.import.reconstructed", "count" to Money.count(source.reconstructedRowCount)))
        Choice(
            t("finance.import.destination"), choice.target,
            listOf(Target.Skip to t("finance.import.skipAccount"), Target.New to t("finance.import.createAccount")) +
                data.accounts.map { Target.Existing(it.id) to it.name + if (it.archived) " · ${t("finance.archived")}" else "" },
            { onChange(defaultChoice(source, data, it, choice.name.ifBlank { defaultName })) }, enabled = enabled,
        )
        if (choice.target == Target.New) {
            SbField(
                choice.name, { onChange(choice.copy(name = it.take(NAME_MAX))) }, t("finance.accountName"), enabled = enabled,
                error = if (choice.name.isBlank()) t("finance.invalidName") else null,
            )
            Choice(
                t("finance.accountType"), choice.type, listOf("current" to t("finance.current"), "savings" to t("finance.savings")), { onChange(choice.copy(type = it)) },
                enabled = enabled,
            )
        }
        if (account?.archived == true) Hint(t("finance.import.archivedHelp"))
        if (choice.target != Target.Skip) {
            if (account != null && rows.any { it.date in choice.dates && it.date < account.openingDate }) {
                CheckRow(choice.extendOpening, enabled, { onChange(choice.copy(extendOpening = it)) }, Modifier.clip(RoundedCornerShape(14.dp))) {
                    Text(t("finance.import.extendOpening", "date" to Days.numeric(account.openingDate)), style = Sb.type.small, color = FinColors.soft)
                }
            }
            if (rows.any { it.state == RowState.Conflict }) Hint(t("finance.import.conflictHelp"))
            DayChoices(source, rows, choice, enabled, onChange)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayChoices(source: ImportSource, rows: List<ImportRow>, choice: ImportChoice, enabled: Boolean, onChange: (ImportChoice) -> Unit) {
    var open by rememberSaveable(source.sourceKey) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(14.dp), scale = 1f) { open = !open }.heightIn(min = 44.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                t("finance.import.card.showDates", "selected" to Money.count(choice.dates.size), "total" to Money.count(rows.size)),
                style = Say.note.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                t(
                    "finance.import.selectionSummary", "selected" to Money.count(choice.dates.size),
                    "same" to Money.count(rows.count { it.state == RowState.Same }), "conflicts" to Money.count(rows.count { it.state == RowState.Conflict }),
                ),
                style = Say.meta, color = Sb.colors.muted,
            )
        }
        Turning(open, 18.dp, Sb.colors.muted)
    }
    if (open) {
        Column(Modifier.arrive(Entrance.Rise), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SbButton(
                    t("finance.import.selectSafe"),
                    { onChange(choice.copy(dates = rows.filter { it.state != RowState.Conflict }.map { it.date }.toSet())) }, enabled = enabled, compact = true,
                )
                SbButton(t("finance.import.selectNone"), { onChange(choice.copy(dates = emptySet())) }, kind = ButtonKind.Ghost, enabled = enabled, compact = true)
            }
            LazyColumn(Modifier.heightIn(max = 320.dp).clip(RoundedCornerShape(14.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(rows, { it.date }) { row ->
                    CheckRow(row.date in choice.dates, enabled, { onChange(choice.copy(dates = if (it) choice.dates + row.date else choice.dates - row.date)) }) {
                        Row {
                            Text(Days.numeric(row.date), Modifier.weight(1f), style = Sb.type.small, color = if (row.state == RowState.Same) Sb.colors.muted else FinColors.soft)
                            Text(Money.exact(row.balanceCents), style = amountStyle.copy(fontSize = 13.sp))
                        }
                        Text(
                            when (row.state) {
                                RowState.New -> t("finance.import.row.new")
                                RowState.Same -> t("finance.import.row.same")
                                RowState.Conflict -> t("finance.import.replace", "amount" to Money.exact(row.expectedCents))
                            },
                            style = Say.tiny, color = if (row.state == RowState.Conflict) Sb.colors.danger else Sb.colors.muted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().tap(enabled, role = Role.Checkbox, shape = RoundedCornerShape(0.dp), scale = 1f) { onChange(!checked) }.background(Sb.colors.inset)
            .heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Tick(checked, size = 20.dp, radius = 4.dp)
        Column(Modifier.weight(1f)) { content() }
    }
}
