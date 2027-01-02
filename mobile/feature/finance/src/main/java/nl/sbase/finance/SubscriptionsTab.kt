package nl.sbase.finance

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlin.Unit
import kotlinx.coroutines.flow.filter
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubscriptionsTab(scene: Scene, padding: PaddingValues) {
    val list = scene.subscriptions ?: return FinanceSkeleton(Modifier.padding(padding))
    val actions = rememberActions()
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    val confirm = rememberConfirm()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    /** Null while nothing is being chosen. */
    var chosen by remember { mutableStateOf<List<String>?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var merging by remember { mutableStateOf(false) }
    val picked = list.entries.filter { it.id in chosen.orEmpty() }
    val firstInactive = list.entries.firstOrNull { !it.active }?.id
    BackHandler(chosen != null) { chosen = null }

    fun toggle(entry: Subscription) {
        haptics.confirm()
        val inactive = !entry.inactive
        val text = t(if (inactive) "finance.subs.nowInactive" else "finance.subs.nowActive", "name" to entry.name)
        actions.submitWithUndo(FinanceChanges.setInactive(entry, inactive), text) { FinanceChanges.setInactive(entry, !inactive) }
    }

    fun remove(entry: Subscription) {
        open = null
        actions.submit(FinanceChanges.remove(entry))
        notices.say(t("finance.subs.deleted", "name" to entry.name))
    }

    fun askRemove(entry: Subscription) =
        confirm(t("finance.subs.delete"), t("finance.subs.deleteText", "name" to entry.name), t("finance.subs.deleteConfirm")) { remove(entry) }

    val stagger = rememberStagger()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), remember { LazyListState() }, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item("total") { Total(list) }
            item("buttons") {
                FlowRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbButton(t("finance.subscriptions.add"), { adding = true }, kind = ButtonKind.Primary, icon = Lucide.Plus)
                    if (list.entries.size > 1) SbButton(
                        t(if (chosen != null) "finance.subs.cancelSelect" else "finance.subs.select"),
                        {
                            chosen = if (chosen == null) emptyList() else null
                            open = null
                        },
                    )
                }
            }
            if (chosen != null) item("hint") { Text(t("finance.subs.selectHint"), Modifier.padding(bottom = 10.dp), style = Say.note, color = Sb.colors.muted) }
            if (list.entries.isEmpty()) item("empty") { EmptyNote(t("finance.subscriptions.empty")) }
            itemsIndexed(list.entries, { _, it -> it.id }) { index, entry ->
                Column(Modifier.animateItem().staggered(stagger, index)) {
                    if (entry.id == firstInactive) Eyebrow(t("finance.subs.inactiveDivider"), Modifier.padding(start = 6.dp, top = 12.dp, bottom = 10.dp), small = true)
                    SubscriptionRow(
                        scene, entry, isOpen = open == entry.id && chosen == null, isChosen = chosen?.contains(entry.id),
                        onTap = {
                            val now = chosen
                            if (now != null) {
                                haptics.tick()
                                chosen = if (entry.id in now) now - entry.id else now + entry.id
                            } else open = if (open == entry.id) null else entry.id
                        },
                        onLongPress = {
                            haptics.lift()
                            open = null
                            chosen = chosen.orEmpty() + entry.id
                        },
                        onToggle = { toggle(entry) },
                        onRemove = { ask -> if (ask) askRemove(entry) else remove(entry) },
                        onRename = { name ->
                            actions.submit(FinanceChanges.rename(entry, name))
                            notices.say(t("finance.subs.renamed", "name" to name))
                        },
                    )
                }
            }
            if (chosen != null) item("room") { Box(Modifier.padding(36.dp)) }
        }
        if (chosen != null) MergeButton(picked.size, Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding() - NAV_ROOM + 76.dp)) { merging = true }
    }
    if (adding) AddSubscriptionSheet(scene) { adding = false }
    if (merging && picked.size >= 2) MergeSheet(picked, { merging = false }) { name ->
        actions.submit(FinanceChanges.merge(picked.map { it.id }, name, scene.book?.lastImported.orEmpty()))
        haptics.confirm()
        notices.say(t("finance.subs.merged", "name" to name))
        chosen = null
    }
}

@Composable
private fun Total(list: Subscriptions) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Fin.budget)) {
        Ghost(Shapes.ring, Sb.colors.accent.copy(alpha = 0.14f), 220.dp, Alignment.TopEnd, 60.dp, (-50).dp)
        Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow(t("finance.subs.monthlyTotal"), color = Fin.budgetLabel)
            Figure(Money.exact(list.monthlyCents), Num.total, Modifier.fillMaxWidth())
            Text(
                t("finance.subs.summary", "active" to Money.count(list.entries.count { it.active }), "yearly" to Money.exact(list.yearlyCents)),
                style = Say.note.copy(fontWeight = FontWeight.Medium), color = Fin.budgetNote,
            )
        }
    }
}

/** Floats above the tabs while choosing. */
@Composable
private fun MergeButton(count: Int, modifier: Modifier, onClick: () -> Unit) {
    val isReady = count >= 2
    Box(
        modifier.arrive(Entrance.Rise).dropShadow(CircleShape, Shadow(radius = 40.dp, color = Color.Black.copy(alpha = if (Sb.colors.isLight) 0.16f else 0.5f), offset = DpOffset(0.dp, 16.dp)))
            .tap(isReady, shape = CircleShape, onTap = onClick).background(if (isReady) Sb.colors.accent else Sb.colors.line).height(52.dp).padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (isReady) t("finance.subs.mergeCount", "count" to count) else t("finance.subs.selectMore", "count" to 2 - count),
            style = Say.name.copy(fontWeight = FontWeight.Bold), color = if (isReady) Sb.colors.onAccent else Sb.colors.subtle,
        )
    }
}

@Composable
private fun MergeSheet(entries: List<Subscription>, onClose: () -> Unit, onMerge: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(entries.first().name) }
    SbSheet(
        onClose, title = t("finance.subs.mergeTitle"), caption = t("finance.subs.selected", "count" to Money.count(entries.size)),
        icon = { Glyph(Shapes.ring, Sb.colors.accent, Modifier.size(28.dp)) },
    ) { close ->
        fun save() {
            if (name.isBlank()) return
            onMerge(name.trim())
            close()
        }
        val names = entries.map { it.name }
        Text(t("finance.subs.mergeIntro", "names" to "${names.dropLast(1).joinToString()} ${t("finance.subs.and")} ${names.last()}"), style = Sb.type.text, color = FinColors.soft)
        SbField(
            name, { name = it.take(NAME_MAX) }, t("finance.subs.newName"),
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions { save() },
        )
        SbButton(t("finance.subs.merge"), ::save, Modifier.fillMaxWidth().heightIn(min = 52.dp), ButtonKind.Primary, enabled = name.isNotBlank())
    }
}
