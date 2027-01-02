package nl.sbase.finance

import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Trash2
import kotlin.Unit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.withContext
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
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
    /** With true it still has to ask. */
    onRemove: (Boolean) -> Unit,
    onRename: (String) -> Unit,
) {
    val accounts = entry.accountIds.mapNotNull { id -> scene.data.accounts.firstOrNull { it.id == id }?.name }.joinToString(" / ")
    val edge by animateColorAsState(if (isChosen == true) Sb.colors.accent else Color.Transparent, tween(250, easing = Motion.InOut), label = "chosen")
    val toggleLabel = t(if (entry.inactive) "finance.subs.setActive" else "finance.subs.setInactive", "name" to entry.name)
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    SwipeRow(
        toRight = if (isChosen != null) null else SwipeAction(if (entry.inactive) Lucide.Play else Lucide.Pause, Sb.colors.accent, toggleLabel, leaves = false, run = onToggle),
        toLeft = if (isChosen != null) null else SwipeAction(Lucide.Trash2, Sb.colors.danger, t("finance.subs.delete"), leaves = false, run = { onRemove(true) }),
    ) {
        Column(Modifier.fillMaxWidth().clip(shape).background(Sb.colors.surface).border(2.dp, edge, shape)) {
            Row(Modifier.padding(start = 6.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                ToggleRing(entry, toggleLabel, onToggle)
                Row(
                    Modifier.weight(1f).tap(shape = RoundedCornerShape(18.dp), scale = 1f, onLongPress = onLongPress, onTap = onTap).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isChosen != null) Tick(isChosen)
                    val ink = if (entry.active) Sb.colors.text else Sb.colors.muted
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(entry.name, style = Say.name.copy(fontSize = 16.sp), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(t("finance.subscriptions.${entry.cadence}"), accounts).filter { it.isNotEmpty() }.joinToString(" · "),
                            style = Say.meta, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (entry.active || entry.inactive) t("finance.subs.lastPaid", "date" to Days.full(entry.lastDate)) else t("finance.subs.noRecent"),
                            style = Say.meta, color = Sb.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (hasLargeText) Text(t("finance.subs.perMonth", "amount" to Money.exact(entry.monthlyCents)), style = amountStyle, color = ink, maxLines = 1)
                    }
                    if (!hasLargeText) Text(t("finance.subs.perMonth", "amount" to Money.exact(entry.monthlyCents)), style = amountStyle.copy(fontSize = 17.sp), color = ink, maxLines = 1)
                }
            }
            if (isOpen) Panel(scene, entry, accounts, onRename, onRemove)
        }
    }
}

@Composable
private fun ToggleRing(entry: Subscription, label: String, onToggle: () -> Unit) {
    val fill by animateFloatAsState(if (entry.inactive) 0f else 0.3f, tween(200, easing = Motion.InOut), label = "ring")
    val color = if (entry.active) Sb.colors.accent else FinColors.ring
    var pressed by remember { mutableStateOf(false) }
    val calm = Sb.reducedMotion
    val size by animateFloatAsState(if (pressed && !calm) 0.7f else 1f, tween(460, easing = Motion.Press), label = "ringPop")
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        delay(140)
        pressed = false
    }
    Box(
        Modifier.size(48.dp).tap(role = Role.Checkbox, shape = CircleShape, scale = 1f) {
            pressed = true
            onToggle()
        }.semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(28.dp).graphicsLayer {
            scaleX = size
            scaleY = size
        }) {
            Glyph(Shapes.circle, color.copy(alpha = fill), Modifier.size(28.dp))
            Glyph(Shapes.toggle, color, Modifier.size(28.dp))
        }
    }
}

@Composable
private fun Panel(scene: Scene, entry: Subscription, accounts: String, onRename: (String) -> Unit, onRemove: (Boolean) -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.arrive(Entrance.Rise)) {
        Divider()
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            var name by rememberSaveable(entry.name) { mutableStateOf(entry.name) }
            val canSave = name.isNotBlank() && name.trim() != entry.name
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                SbField(
                    name, { name = it.take(NAME_MAX) }, t("finance.subs.name"), Modifier.weight(1f),
                    keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    actions = KeyboardActions { if (canSave) onRename(name.trim()) },
                )
                SbButton(t("finance.subs.save"), { onRename(name.trim()) }, Modifier.padding(bottom = 2.dp), ButtonKind.Primary, enabled = canSave, compact = true)
            }
            Schedule(scene, entry, accounts)
            Payments(scene, entry)
            if (!confirming) SbButton(t("finance.subs.delete"), { confirming = true }, kind = ButtonKind.Danger, compact = true)
            else ConfirmRemove(entry, { confirming = false }) { onRemove(false) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfirmRemove(entry: Subscription, onKeep: () -> Unit, onRemove: () -> Unit) = Column(
    Modifier.arrive(Entrance.Rise).fillMaxWidth().background(Sb.colors.dangerSurface, RoundedCornerShape(16.dp)).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    Text(t("finance.subs.deleteText", "name" to entry.name), style = Say.note, color = FinColors.dangerText)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.tap(shape = CircleShape, onTap = onKeep).background(FinColors.dangerRaised).heightIn(min = 44.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center,
        ) { Text(t("finance.subs.keep"), style = Say.note.copy(fontWeight = FontWeight.SemiBold), color = FinColors.dangerText) }
        SbButton(t("finance.subs.deleteConfirm"), onRemove, kind = ButtonKind.Destroy, compact = true)
    }
}

@Composable
private fun Schedule(scene: Scene, entry: Subscription, accounts: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(t("finance.subs.schedule"), small = true)
        Text(
            when {
                entry.inactive -> t("finance.subs.scheduleInactive")
                !entry.active -> t("finance.subs.scheduleLapsed")
                entry.cadence == Cadence.Irregular.key -> t("finance.subs.scheduleIrregular", "amount" to Money.exact(entry.monthlyCents), "account" to accounts)
                else -> t("finance.subs.scheduleFixed", "amount" to Money.exact(entry.paymentCents), "cadence" to t("finance.subs.every.${entry.cadence}"), "account" to accounts)
            },
            style = Say.note, color = FinColors.soft,
        )
        val upcoming = if (entry.active) remember(entry, scene.today) { upcomingPayments(entry, scene.today) } else emptyList()
        if (upcoming.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            upcoming.forEachIndexed { index, day ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (index == 0) Sb.colors.accent.copy(alpha = 0.12f) else Sb.colors.inset)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(t(if (index == 0) "finance.subs.next" else "finance.subs.then"), style = Say.tiny.copy(fontWeight = FontWeight.SemiBold), color = if (index == 0) Sb.colors.accent else Sb.colors.muted)
                    Text(
                        if (day.year == scene.today.year) Days.dayMonth(day) else Days.full(day), style = amountStyle.copy(fontSize = 15.sp),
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
        Eyebrow(t("finance.subs.paymentsTitle", "count" to Money.count(entry.paymentCount), "total" to Money.exact(entry.totalCents)), small = true, lines = 2)
        val all = rows
        when {
            all == null -> Text(t(if (scene.ledger.error == null) "finance.loading" else "finance.subs.paymentsFailed"), style = Say.note, color = Sb.colors.muted)
            all.isEmpty() -> Text(t("finance.subs.noPayments"), style = Say.note, color = Sb.colors.muted)
            else -> {
                val shown = all.take(count)
                val isMerged = entry.sourceKeys.size > 1
                Column(Modifier.clip(RoundedCornerShape(16.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (row in shown) Row(
                        Modifier.fillMaxWidth().background(Sb.colors.inset).padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(Days.full(row.date), style = Say.note, color = FinColors.soft)
                        Text(
                            if (isMerged) row.name.trim() else scene.nameOf(row.accountId), Modifier.weight(1f), style = Say.note, color = Sb.colors.muted,
                            textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(Money.exact(row.amountCents), style = amountStyle.copy(fontSize = 14.sp), maxLines = 1)
                    }
                }
                if (shown.size < all.size) SbButton(t("finance.subs.loadMore"), { count += PAYMENTS_STEP * 4 }, compact = true)
            }
        }
    }
}

private const val PAYMENTS_STEP = 50
