package nl.sbase.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics

@Composable
internal fun SettingsTab(scene: Scene, padding: PaddingValues) {
    var wiping by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BudgetSetting(scene)
            ImportCard(scene)
            if (scene.data.accounts.isNotEmpty() || scene.data.monthlyBudgetCents != null) Panel(t("finance.settings.danger.title"), t("finance.settings.danger.help")) {
                SbButton(t("finance.settings.danger.open"), { wiping = true }, kind = ButtonKind.Danger, icon = Lucide.Trash2)
            }
        }
    }
    if (wiping) WipeSheet(scene) { wiping = false }
}

@Composable
internal fun Panel(title: String, help: String?, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = Sb.type.heading.copy(fontSize = 18.sp))
            if (help != null) Text(help, style = Sb.type.label.copy(fontWeight = FontWeight.Normal), color = Sb.colors.muted)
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
            RoundButton(Lucide.Minus, t("finance.settings.budget.lower"), { step(-1) }, fill = Sb.colors.raised)
            val style = Sb.type.number.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = Fin.strong)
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
                    Box(Modifier.background(Sb.colors.background, RoundedCornerShape(16.dp)).heightIn(min = 56.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        if (text.isEmpty()) Text(t("finance.settings.budget.none"), style = Sb.type.label.copy(fontSize = 15.sp), color = Sb.colors.muted)
                        field()
                    }
                },
            )
            RoundButton(Lucide.Plus, t("finance.settings.budget.raise"), { step(1) }, fill = Sb.colors.raised)
        }
        if (!input.isValid) Hint(t(if (input.cents == null) "finance.invalidMoney" else "finance.budget.nonnegative"), error = true)
        input.cents?.takeIf { input.isValid }?.let { cents ->
            HairLine()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t("finance.settings.budget.total"), Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted)
                Text(Money.exact(cents + monthly), style = amountStyle)
            }
        }
    }
}

private const val SAVE_DELAY_MS = 800L
