package nl.sbase.finance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.Unit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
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
    SbSheet(
        onClose, title = t("finance.subs.addTitle"), caption = t("finance.subs.addCaption"), scrolls = false, unsaved = chosen != null,
        icon = { Glyph(Shapes.ring, Sb.colors.accent, Modifier.size(28.dp)) },
    ) { close ->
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
            item("search") {
                Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(t("finance.subscriptions.addHelp"), style = Sb.type.text, color = FinColors.soft)
                    SbField(search, { search = it }, t("finance.subscriptions.search"), keyboard = KeyboardOptions(imeAction = ImeAction.Search))
                    Eyebrow(t("finance.subscriptions.selectTransaction"), small = true)
                }
            }
            val list = rows
            if (list == null) item("loading") { Text(t("finance.loading"), Modifier.padding(vertical = 16.dp), style = Say.note, color = Sb.colors.muted) }
            else if (list.isEmpty()) item("none") { Text(t("finance.subscriptions.noCandidates"), Modifier.padding(vertical = 8.dp), style = Say.note, color = Sb.colors.muted) }
            else items(list, { it.id }) { row ->
                CandidateRow(row, scene.nameOf(row.accountId), row.id == picked?.id, groupShape(row === list.first(), row === list.last(), 16.dp)) {
                    haptics.tick()
                    chosen = if (row.id == picked?.id) null else row
                }
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Choice(t("finance.subscriptions.cadence"), cadence, Cadence.entries.map { it to t("finance.subscriptions.${it.key}") }, { cadence = it })
            if (cadence == Cadence.Irregular) Text(t("finance.subscriptions.irregularHelp"), style = Say.note, color = Sb.colors.muted)
            SbButton(t("finance.subscriptions.add"), ::add, Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(min = 52.dp), ButtonKind.Primary, enabled = picked != null)
        }
    }
}

@Composable
private fun CandidateRow(row: Transaction, account: String, isOn: Boolean, shape: Shape, onPick: () -> Unit) {
    val fill by animateColorAsState(if (isOn) Sb.colors.raised else Sb.colors.inset, tween(200, easing = Motion.InOut), label = "candidate")
    Row(
        Modifier.fillMaxWidth().tap(role = Role.RadioButton, shape = shape, scale = 1f, onTap = onPick).background(fill).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Radio(isOn)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(row.name.trim(), style = Say.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${Days.full(row.date)} · $account", style = Say.meta, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (row.description.isNotBlank()) Text(row.description.trim(), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(Money.exact(row.amountCents), style = amountStyle)
    }
}
