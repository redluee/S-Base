package nl.sbase.finance

import androidx.annotation.OptIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.Unit
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

@Composable
internal fun SettingsTab(scene: Scene, padding: PaddingValues) {
    var wiping by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().verticalScroll(remember { ScrollState(0) }).padding(padding), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BudgetSetting(scene)
            ImportCard(scene)
            if (scene.data.accounts.isNotEmpty() || scene.data.monthlyBudgetCents != null) DangerZone { wiping = true }
        }
    }
    if (wiping) WipeSheet(scene) { wiping = false }
}

/** The size of a card title here. */
private val titleStyle: TextStyle @Composable get() = Say.name.copy(fontSize = 17.sp, lineHeight = 1.4.em)
internal val helpStyle: TextStyle @Composable get() = Say.note.copy(lineHeight = 1.45.em)

@Composable
private fun DangerZone(onWipe: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    Column(Modifier.fillMaxWidth().clip(shape).background(Sb.colors.surface)) {
        Row(
            Modifier.fillMaxWidth().tap(shape = shape, scale = 1f) { open = !open }.padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(t("finance.settings.danger.title"), style = titleStyle)
                Text(t("finance.settings.danger.caption"), style = Say.note, color = Sb.colors.muted)
            }
            Turning(open, 18.dp, Sb.colors.muted)
        }
        if (open) Column(Modifier.arrive(Entrance.Rise).padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(t("finance.settings.danger.help"), style = helpStyle, color = Sb.colors.subtle)
            SbButton(t("finance.settings.danger.open"), onWipe, kind = ButtonKind.Danger, compact = true)
        }
    }
}

@Composable
internal fun Panel(title: String, help: String?, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = titleStyle)
            if (help != null) Text(help, style = helpStyle, color = Sb.colors.muted)
        }
        content()
    }
}

/** The budget that an input stands for: null for none. Throws nothing; [isValid] tells whether it can be saved. */
internal class BudgetInput(text: String) {
    val cents = if (text.isBlank()) null else Money.parse(text)
    val isValid = text.isBlank() || (cents != null && cents >= 0)
}

/** From no budget, a step up starts at € 50 and a step down stays at none. */
internal fun stepBudget(cents: Long?, direction: Int): Long? =
    if (cents == null && direction < 0) null else ((cents ?: 0) + direction * BUDGET_STEP_CENTS).coerceIn(0, 1_000_000_000_000L)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetSetting(scene: Scene) {
    val saved = scene.data.monthlyBudgetCents
    val monthly = scene.subscriptions?.monthlyCents ?: 0
    val actions = rememberActions()
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    var text by remember { mutableStateOf(Money.input(saved, short = true)) }
    var dirty by remember { mutableStateOf(false) }
    val input = BudgetInput(text)
    val now by rememberUpdatedState(saved)
    LaunchedEffect(saved) { if (!dirty) text = Money.input(saved, short = true) }

    fun save() {
        val entered = BudgetInput(text)
        if (!dirty || !entered.isValid) return
        dirty = false
        if (entered.cents == now) return
        actions.submit(FinanceChanges.budget(entered.cents))
        notices.say(if (entered.cents == null) t("finance.settings.budget.cleared") else t("finance.settings.budget.savedTo", "amount" to Money.exact(entered.cents)))
    }
    LaunchedEffect(text) {
        if (!dirty) return@LaunchedEffect
        delay(SAVE_DELAY_MS)
        save()
    }
    // Leaving the tab or the app within that time still saves.
    LifecycleResumeEffect(Unit) { onPauseOrDispose { save() } }
    fun step(direction: Int) {
        haptics.tick()
        text = Money.input(stepBudget(if (input.isValid) input.cents else saved, direction), short = true)
        dirty = true
    }

    Panel(t("finance.settings.budget.title"), t("finance.settings.budget.help", "amount" to Money.exact(monthly))) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            StepButton(t("finance.settings.budget.lower"), "M4 12H20") { step(-1) }
            val style = Sb.type.number.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = FinColors.strong)
            BasicTextField(
                text,
                {
                    text = it
                    dirty = true
                },
                Modifier.weight(1f).onFocusChanged { if (!it.isFocused) save() }.semantics { contentDescription = t("finance.settings.budget.input") },
                textStyle = style, singleLine = true, cursorBrush = SolidColor(Sb.colors.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions {
                    save()
                    focus.clearFocus()
                },
                decorationBox = { field ->
                    Box(Modifier.background(Sb.colors.background, RoundedCornerShape(16.dp)).heightIn(min = 56.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        if (text.isEmpty()) Text(t("finance.settings.budget.none"), style = Say.name, color = Sb.colors.muted)
                        field()
                    }
                },
            )
            StepButton(t("finance.settings.budget.raise"), Lines.PLUS) { step(1) }
        }
        input.cents?.takeIf { input.isValid }?.let { cents ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Divider()
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(t("finance.settings.budget.total"), Modifier.padding(end = 12.dp), style = Sb.type.small, color = Sb.colors.muted)
                    Text(Money.exact(cents + monthly), style = amountStyle.copy(fontSize = 13.sp))
                }
            }
        }
        if (!input.isValid) Text(t(if (input.cents == null) "finance.invalidMoney" else "finance.budget.nonnegative"), style = Say.note, color = Sb.colors.danger)
    }
}

@Composable
private fun StepButton(label: String, icon: String, onClick: () -> Unit) =
    RoundButton(label, onClick, fill = Sb.colors.raised, size = 52.dp) { LineIcon(icon, Sb.colors.text, Modifier.size(18.dp), 3f) }

private const val SAVE_DELAY_MS = 800L
