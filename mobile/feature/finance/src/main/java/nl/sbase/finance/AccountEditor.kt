package nl.sbase.finance

import androidx.annotation.OptIn
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.Unit
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** Name, shape and colour of an account. */
@OptIn(ExperimentalLayoutApi::class)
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
    SbSheet(
        onClose, title = t("finance.accounts.editTitle", "name" to account.name), caption = t("finance.accounts.editCaption"), unsaved = isChanged,
        icon = { AccountGlyph(look, Modifier.size(28.dp), back = 0f) },
    ) { close ->
        fun save() {
            if (trimmed.isEmpty()) return
            if (isChanged) {
                actions.submit(FinanceChanges.appearance(account.id, trimmed, icon, color))
                haptics.confirm()
                notices.say(t(if (trimmed != start.name) "finance.accounts.renamed" else "finance.accounts.saved", "name" to trimmed))
            }
            close()
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SbField(
                    name, { name = it.take(ACCOUNT_NAME_MAX) }, t("finance.accounts.name"), error = if (trimmed.isEmpty()) t("finance.invalidAccountName") else null,
                    keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions { save() },
                )
                val original = account.originalName
                if (original != null && trimmed != original) Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("finance.accounts.bankName", "name" to original), Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Reset(t("finance.accounts.resetName")) { name = original.take(ACCOUNT_NAME_MAX) }
                }
            }
            Box(Modifier.align(Alignment.CenterHorizontally).size(96.dp).background(Sb.colors.raised, RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
                AccountGlyph(look, Modifier.size(52.dp).popOn(look, 0.7f, 480, PreviewPop))
            }
            Option(t("finance.accountShape"), t("finance.accounts.resetShape"), if (icon != null) ({ icon = null }) else null) {
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in accountIcons.chunked(5)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (option in row) {
                            val isOn = look.icon == option
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).tap(role = Role.RadioButton, shape = RoundedCornerShape(16.dp)) {
                                    haptics.tick()
                                    icon = option
                                }.background(Sb.colors.raised).then(if (isOn) Modifier.border(2.dp, Sb.colors.accent, RoundedCornerShape(16.dp)) else Modifier).semantics {
                                    contentDescription = t("finance.shape.$option")
                                    selected = isOn
                                },
                                contentAlignment = Alignment.Center,
                            ) { AccountGlyph(Appearance(option, look.color), Modifier.size(24.dp)) }
                        }
                    }
                }
            }
            Option(t("finance.accountColor"), t("finance.accounts.resetColor"), if (color != null) ({ color = null }) else null) {
                FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (option in accountColors) ColorDot(option, look.color == option) {
                        haptics.tick()
                        color = option
                    }
                }
            }
            SbButton(t("finance.accounts.done"), ::save, Modifier.fillMaxWidth().heightIn(min = 52.dp), ButtonKind.Primary, enabled = trimmed.isNotEmpty())
        }
    }
}

private val PreviewPop = CubicBezierEasing(0.34f, 1.9f, 0.64f, 1f)

/** A disc of 44; the chosen one has a gap and a ring around it. */
@Composable
private fun ColorDot(option: String, isOn: Boolean, onPick: () -> Unit) {
    val tint = Fin.account(option)
    val gap = Sb.colors.sheet
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.size(44.dp).pressable(source).clickable(source, null, role = Role.RadioButton, onClick = onPick).drawBehind {
            drawCircle(tint)
            if (!isOn) return@drawBehind
            drawCircle(gap, size.minDimension / 2 - 1.5.dp.toPx(), style = Stroke(3.dp.toPx()))
            drawCircle(tint, size.minDimension / 2 + 1.dp.toPx(), style = Stroke(2.dp.toPx()))
        }.semantics {
            contentDescription = t("finance.color.$option")
            selected = isOn
        },
    )
}

@Composable
private fun Option(text: String, resetLabel: String, onReset: (() -> Unit)?, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Eyebrow(text, Modifier.weight(1f), small = true)
        if (onReset != null) Reset(resetLabel, onReset)
    }
    content()
}

@Composable
private fun Reset(label: String, onReset: () -> Unit) = Box(
    Modifier.offset(x = 8.dp).tap(label = label, shape = CircleShape, onTap = onReset).heightIn(min = 44.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center,
) { Text(t("finance.accounts.default"), style = Say.meta.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.accent) }
