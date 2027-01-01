package nl.sbase.finance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.tap

/** Swipe right to pause or go on, left to remove; hold to merge. [isChosen] is null when nothing is being merged. */
@Composable
internal fun SubscriptionRow(
    scene: Scene,
    entry: Subscription,
    isOpen: Boolean,
    isChosen: Boolean?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
    onRename: (String) -> Unit,
) {
    val accounts = entry.accountIds.mapNotNull { id -> scene.data.accounts.firstOrNull { it.id == id }?.name }.joinToString(" / ")
    val edge by animateColorAsState(if (isChosen == true) Sb.colors.accent else Sb.colors.surface, label = "chosen")
    val toggleLabel = t(if (entry.inactive) "finance.subs.setActive" else "finance.subs.setInactive", "name" to entry.name)
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    SwipeRow(
        toRight = if (isChosen != null) null else SwipeAction(if (entry.inactive) Lucide.Play else Lucide.Pause, Sb.colors.accent, toggleLabel, leaves = false, run = onToggle),
        toLeft = if (isChosen != null) null else SwipeAction(Lucide.Trash2, Sb.colors.danger, t("finance.subs.delete"), leaves = false, run = onRemove),
    ) {
        Column(Modifier.fillMaxWidth().clip(shape).background(Sb.colors.surface).border(2.dp, edge, shape)) {
            Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isChosen == null) ToggleRing(entry, toggleLabel, onToggle)
                Row(
                    Modifier.weight(1f).tap(shape = RoundedCornerShape(18.dp), onLongPress = onLongPress, onTap = onTap).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isChosen != null) Tick(isChosen)
                    val ink = if (entry.active) Sb.colors.text else Sb.colors.muted
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(entry.name, style = Sb.type.label.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(t("finance.subscriptions.${entry.cadence}"), accounts).filter { it.isNotEmpty() }.joinToString(" · "),
                            style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (entry.active || entry.inactive) t("finance.subs.lastPaid", "date" to Days.full(entry.lastDate)) else t("finance.subs.noRecent"),
                            style = Sb.type.small, color = Sb.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (hasLargeText) Text(t("finance.subs.perMonth", "amount" to Money.exact(entry.monthlyCents)), style = amountStyle, color = ink, maxLines = 1)
                    }
                    if (!hasLargeText) Text(t("finance.subs.perMonth", "amount" to Money.exact(entry.monthlyCents)), style = amountStyle, color = ink, maxLines = 1)
                }
            }
            AnimatedVisibility(isOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { Panel(scene, entry, accounts, onRename, onRemove) }
        }
    }
}

@Composable
private fun ToggleRing(entry: Subscription, label: String, onToggle: () -> Unit) {
    val fill by animateFloatAsState(if (entry.inactive) 0f else 0.3f, label = "ring")
    val color by animateColorAsState(if (entry.active) Sb.colors.accent else Fin.ring, label = "ringColor")
    Box(
        Modifier.size(48.dp).tap(role = Role.Checkbox, shape = CircleShape, onTap = onToggle).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(Shapes.circle, color.copy(alpha = fill), Modifier.size(28.dp))
        Glyph(Shapes.toggle, color, Modifier.size(28.dp))
    }
}

@Composable
private fun Panel(scene: Scene, entry: Subscription, accounts: String, onRename: (String) -> Unit, onRemove: () -> Unit) {
    Column {
        HairLine()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            var name by rememberSaveable(entry.name) { mutableStateOf(entry.name) }
            val canSave = name.isNotBlank() && name.trim() != entry.name
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SbField(
                    name, { name = it.take(NAME_MAX) }, t("finance.subs.name"),
                    keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    actions = KeyboardActions { if (canSave) onRename(name.trim()) },
                )
                AnimatedVisibility(canSave) { SbButton(t("finance.subs.save"), { onRename(name.trim()) }, kind = ButtonKind.Primary) }
            }
            Schedule(scene, entry, accounts)
            Payments(scene, entry)
            SbButton(t("finance.subs.delete"), onRemove, kind = ButtonKind.Danger, icon = Lucide.Trash2)
        }
    }
}

@Composable
private fun Schedule(scene: Scene, entry: Subscription, accounts: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(t("finance.subs.schedule"))
        Text(
            when {
                entry.inactive -> t("finance.subs.scheduleInactive")
                !entry.active -> t("finance.subs.scheduleLapsed")
                entry.cadence == Cadence.Irregular.key -> t("finance.subs.scheduleIrregular", "amount" to Money.exact(entry.monthlyCents), "account" to accounts)
                else -> t("finance.subs.scheduleFixed", "amount" to Money.exact(entry.paymentCents), "cadence" to t("finance.subs.every.${entry.cadence}"), "account" to accounts)
            },
            style = Sb.type.label, color = Fin.soft,
        )
        val upcoming = if (entry.active) remember(entry, scene.today) { upcomingPayments(entry, scene.today) } else emptyList()
        if (upcoming.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            upcoming.forEachIndexed { index, day ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (index == 0) Sb.colors.accent.copy(alpha = 0.12f) else Sb.colors.inset)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(t(if (index == 0) "finance.subs.next" else "finance.subs.then"), style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold), color = if (index == 0) Sb.colors.accent else Sb.colors.muted)
                    Text(
                        if (day.year == scene.today.year) Days.dayMonth(day) else Days.full(day), style = Sb.type.label.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** All payments, found on the phone. */
@Composable
private fun Payments(scene: Scene, entry: Subscription) {
    val book = scene.book
    val rows by produceState<List<Transaction>?>(null, book, entry.sourceKeys) {
        if (book != null) value = withContext(Dispatchers.Default) { book.payments(entry) }
    }
    var count by remember(entry.id) { mutableIntStateOf(PAYMENTS_STEP) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(t("finance.subs.paymentsTitle", "count" to Money.count(entry.paymentCount), "total" to Money.exact(entry.totalCents)))
        val all = rows
        when {
            all == null -> if (scene.ledger.error == null) ListSkeleton(3, 48.dp) else Text(t("finance.subs.paymentsFailed"), style = Sb.type.small, color = Sb.colors.muted)
            all.isEmpty() -> Text(t("finance.subs.noPayments"), style = Sb.type.small, color = Sb.colors.muted)
            else -> {
                val shown = all.take(count)
                val isMerged = entry.sourceKeys.size > 1
                Column(Modifier.clip(RoundedCornerShape(16.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (row in shown) Row(
                        Modifier.fillMaxWidth().background(Sb.colors.inset).heightIn(min = 46.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(Days.full(row.date), style = Sb.type.label)
                            if (isMerged) Text("${row.name.trim()} · ${scene.nameOf(row.accountId)}", style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(Money.outgoing(row.amountCents), style = Sb.type.label.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
                    }
                }
                if (shown.size < all.size) SbButton(t("finance.subs.loadMore"), { count += PAYMENTS_STEP * 4 }, kind = ButtonKind.Outline, compact = true)
            }
        }
    }
}

private const val PAYMENTS_STEP = 12
