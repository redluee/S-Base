package nl.sbase.finance

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Combine
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics

@Composable
internal fun SubscriptionsTab(scene: Scene, padding: PaddingValues) {
    val list = scene.subscriptions ?: return ListSkeleton(6, 84.dp)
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

    fun remove(entry: Subscription) = confirm(
        t("finance.subs.delete"), t("finance.subs.deleteText", "name" to entry.name), t("finance.subs.deleteConfirm"),
    ) {
        open = null
        actions.submit(FinanceChanges.remove(entry))
        notices.say(t("finance.subs.deleted", "name" to entry.name))
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item("total") { Total(list) }
            item("buttons") {
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbButton(t("finance.subscriptions.add"), { adding = true }, Modifier.weight(1f), kind = ButtonKind.Primary, icon = Lucide.Plus)
                    if (list.entries.size > 1) RoundButton(
                        if (chosen != null) Lucide.X else Lucide.Combine, t(if (chosen != null) "finance.subs.cancelSelect" else "finance.subs.select"),
                        {
                            chosen = if (chosen == null) emptyList() else null
                            open = null
                        },
                    )
                }
            }
            if (chosen != null) item("hint") { Text(t("finance.subs.selectHint"), style = Sb.type.small, color = Sb.colors.muted) }
            if (list.entries.isEmpty()) item("empty") { Hint(t("finance.subscriptions.empty")) }
            items(list.entries, { it.id }) { entry ->
                Column(Modifier.animateItem()) {
                    if (entry.id == firstInactive) Eyebrow(t("finance.subs.inactiveDivider"), Modifier.padding(start = 6.dp, top = 12.dp, bottom = 10.dp))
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
                        onRemove = { remove(entry) },
                        onRename = { name ->
                            actions.submit(FinanceChanges.rename(entry, name))
                            notices.say(t("finance.subs.renamed", "name" to name))
                        },
                    )
                }
            }
            if (chosen != null) item("room") { Box(Modifier.padding(36.dp)) }
        }
        AnimatedVisibility(
            chosen != null, Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding() - 12.dp),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            SbButton(
                if (picked.size >= 2) t("finance.subs.mergeCount", "count" to picked.size) else t("finance.subs.selectMore", "count" to 2 - picked.size),
                { merging = true }, kind = if (picked.size >= 2) ButtonKind.Primary else ButtonKind.Default, enabled = picked.size >= 2,
            )
        }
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
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow(t("finance.subs.monthlyTotal"), color = Fin.budgetLabel)
            CountingFigure(list.monthlyCents, Sb.type.number.copy(fontSize = 42.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp), Modifier.fillMaxWidth())
            Text(
                t("finance.subs.summary", "active" to Money.count(list.entries.count { it.active }), "yearly" to Money.exact(list.yearlyCents)),
                style = Sb.type.label, color = Fin.budgetNote,
            )
        }
    }
}

@Composable
private fun MergeSheet(entries: List<Subscription>, onClose: () -> Unit, onMerge: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(entries.first().name) }
    SbSheet(onClose, title = t("finance.subs.mergeTitle")) { close ->
        fun save() {
            if (name.isBlank()) return
            onMerge(name.trim())
            close()
        }
        val names = entries.map { it.name }
        Text(t("finance.subs.mergeIntro", "names" to "${names.dropLast(1).joinToString()} ${t("finance.subs.and")} ${names.last()}"), style = Sb.type.text, color = Fin.soft)
        SbField(
            name, { name = it.take(NAME_MAX) }, t("finance.subs.newName"),
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions { save() },
        )
        SbButton(t("finance.subs.merge"), ::save, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = name.isNotBlank())
    }
}
