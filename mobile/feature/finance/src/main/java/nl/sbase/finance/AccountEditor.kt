package nl.sbase.finance

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** Name, shape and colour of an account. */
@Composable
internal fun AccountEditor(account: Account, onClose: () -> Unit) {
    val actions = rememberActions()
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    var name by rememberSaveable { mutableStateOf(account.name) }
    var icon by rememberSaveable { mutableStateOf(account.icon) }
    var color by rememberSaveable { mutableStateOf(account.color) }
    val start = remember { account }
    val look = appearanceOf(icon, color, account.type)
    val trimmed = name.trim()
    val isChanged = trimmed != start.name || icon != start.icon || color != start.color
    val pop = remember { Animatable(1f) }
    val calm = Sb.reducedMotion
    LaunchedEffect(look) {
        if (calm) return@LaunchedEffect
        pop.snapTo(0.75f)
        pop.animateTo(1f, spring(0.4f, 500f))
    }
    SbSheet(onClose, title = t("finance.accounts.editTitle", "name" to account.name), unsaved = isChanged) { close ->
        fun save() {
            if (trimmed.isEmpty()) return
            if (isChanged) {
                actions.submit(FinanceChanges.appearance(account.id, trimmed, icon, color))
                haptics.confirm()
                notices.say(t(if (trimmed != start.name) "finance.accounts.renamed" else "finance.accounts.saved", "name" to trimmed))
            }
            close()
        }
        Box(
            Modifier.align(Alignment.CenterHorizontally).size(96.dp).background(Fin.account(look.color).copy(alpha = 0.14f), RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AccountGlyph(
                look,
                Modifier.size(54.dp).graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
            )
        }
        SbField(
            name, { name = it.take(ACCOUNT_NAME_MAX) }, t("finance.accounts.name"), error = if (trimmed.isEmpty()) t("finance.invalidAccountName") else null,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions { save() },
        )
        val original = account.originalName
        if (original != null && trimmed != original) {
            OptionTitle(t("finance.accounts.bankName", "name" to original), t("finance.accounts.resetName")) { name = original.take(ACCOUNT_NAME_MAX) }
        }
        OptionTitle(t("finance.accountShape"), t("finance.accounts.resetShape"), if (icon != null) ({ icon = null }) else null)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in accountIcons.chunked(5)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in row) {
                    val isOn = look.icon == option
                    Box(
                        Modifier.weight(1f).heightIn(max = 80.dp).aspectRatio(1f).tap(role = Role.RadioButton, shape = RoundedCornerShape(16.dp)) {
                            haptics.tick()
                            icon = option
                        }.background(Sb.colors.raised).border(2.dp, if (isOn) Sb.colors.accent else Sb.colors.raised, RoundedCornerShape(16.dp)).semantics {
                            contentDescription = t("finance.shape.$option")
                            selected = isOn
                        },
                        contentAlignment = Alignment.Center,
                    ) { AccountGlyph(Appearance(option, look.color), Modifier.size(26.dp)) }
                }
            }
        }
        OptionTitle(t("finance.accountColor"), t("finance.accounts.resetColor"), if (color != null) ({ color = null }) else null)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in accountColors.chunked(4)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (option in row) {
                    val isOn = look.color == option
                    val tint = Fin.account(option)
                    Box(
                        Modifier.size(52.dp).tap(role = Role.RadioButton, shape = CircleShape) {
                            haptics.tick()
                            color = option
                        }.border(2.dp, if (isOn) tint else Sb.colors.sheet, CircleShape).padding(5.dp).background(tint, CircleShape).semantics {
                            contentDescription = t("finance.color.$option")
                            selected = isOn
                        },
                    )
                }
            }
        }
        SbButton(t("finance.accounts.done"), ::save, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = trimmed.isNotEmpty())
    }
}

@Composable
private fun OptionTitle(text: String, resetLabel: String, onReset: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = Sb.type.label, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (onReset != null) Box(
            Modifier.tap(label = resetLabel, onTap = onReset).heightIn(min = 48.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center,
        ) { Text(t("finance.accounts.default"), style = Sb.type.label, color = Sb.colors.accent) }
    }
}
