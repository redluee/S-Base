package nl.sbase.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** Debits that can become a subscription, one per payee and account: the newest. */
internal fun candidates(book: Book, search: String): List<Transaction> {
    val words = search.lowercase().split(' ').filter { it.isNotBlank() }
    val seen = HashSet<Pair<Long, String>>()
    return book.rows.filterIndexed { index, row ->
        row.amountCents < 0 && !row.internalTransfer && row.name.isNotBlank() && words.all { it in book.texts[index] } &&
            seen.add(row.accountId to counterpartyName(row.name))
    }
}

/** Picks a debit; then how often it is paid. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddSubscriptionSheet(scene: Scene, onClose: () -> Unit) {
    val book = scene.book
    val actions = rememberActions()
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<Transaction?>(null) }
    var cadence by remember { mutableStateOf(Cadence.Monthly) }
    val rows by produceState<List<Transaction>?>(null, book, search) {
        if (book == null) return@produceState
        if (value != null) delay(120)
        value = withContext(Dispatchers.Default) { candidates(book, search) }
    }
    SbSheet(onClose, title = t("finance.subs.addTitle"), scrolls = false, unsaved = chosen != null) { close ->
        val picked = chosen
        fun add() {
            if (picked == null || book == null) return
            scope.launch {
                val entry = withContext(Dispatchers.Default) {
                    val key = book.keyOf(picked)
                    val asOf = scene.subscriptions?.asOf?.ifEmpty { null } ?: scene.today.toString()
                    subscriptionFrom(book.rows.filter { it.accountId == picked.accountId && book.keyOf(it) == key }, cadence, book.lastImported[picked.accountId] ?: picked.date, asOf)
                }
                actions.submit(FinanceChanges.add(picked, cadence, entry))
                haptics.confirm()
                notices.say(t("finance.subs.added", "name" to picked.name.trim()))
                chosen = null
                close()
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item {
                Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(t("finance.subscriptions.addHelp"), style = Sb.type.label, color = Fin.soft)
                    SearchField(search, { search = it }, t("finance.subscriptions.search"))
                }
            }
            val list = rows
            if (list == null) item { ListSkeleton(4, 60.dp) }
            else if (list.isEmpty()) item { Hint(t("finance.subscriptions.noCandidates")) }
            else items(list, { it.id }) { row ->
                val isOn = row.id == picked?.id
                Row(
                    Modifier.fillMaxWidth().tap(role = Role.RadioButton, shape = groupShape(row === list.first(), row === list.last())) {
                        haptics.tick()
                        chosen = if (isOn) null else row
                    }.background(if (isOn) Sb.colors.raised else Sb.colors.surface).padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Tick(isOn, round = true)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(row.name.trim(), style = Sb.type.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${Days.full(row.date)} · ${scene.nameOf(row.accountId)}", style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(Money.exact(row.amountCents), style = amountStyle)
                }
            }
        }
        if (picked != null) {
            Text(t("finance.subscriptions.cadence"), style = Sb.type.label, color = Sb.colors.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in Cadence.entries) SbChip(t("finance.subscriptions.${option.key}"), option == cadence, { cadence = option })
            }
            if (cadence == Cadence.Irregular) Text(t("finance.subscriptions.irregularHelp"), style = Sb.type.small, color = Sb.colors.muted)
            SbButton(t("finance.subscriptions.add"), ::add, Modifier.fillMaxWidth(), ButtonKind.Primary)
        }
    }
}
