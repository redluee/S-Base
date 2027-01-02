package nl.sbase.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Sun
import nl.sbase.core.app.LocalCore
import nl.sbase.core.app.Modules
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ColorSheet
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Look
import nl.sbase.core.ui.ModuleBadge
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.ThemeChoice
import nl.sbase.core.ui.hex
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

private val THEMES = listOf(ThemeChoice.Dark to Lucide.Moon, ThemeChoice.Light to Lucide.Sun, ThemeChoice.System to Lucide.Smartphone)

/** Dark, light, or what the phone does: `components/theme-switch.tsx`. */
@Composable
internal fun ThemeRow() {
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val current = Look.appearance.theme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("appearance.theme"), Modifier.semantics { heading() }, style = Sb.type.text)
        val shape = RoundedCornerShape(12.dp)
        Row(Modifier.fillMaxWidth().background(Sb.colors.inset, shape).border(1.dp, Sb.colors.line, shape).padding(4.dp).selectableGroup(), Arrangement.spacedBy(4.dp)) {
            for ((theme, icon) in THEMES) {
                val isOn = theme == current
                val ink = if (isOn) Sb.colors.text else Sb.colors.muted
                val part = RoundedCornerShape(9.dp)
                Column(
                    Modifier.weight(1f).tap(role = Role.RadioButton, shape = part) {
                        haptics.tick()
                        if (!isOn) actions.submit(Look.themeChange(theme))
                    }.semantics { selected = isOn }.then(if (isOn) Modifier.background(Sb.colors.raised, part).border(1.dp, Sb.colors.line, part) else Modifier)
                        .heightIn(min = 56.dp).padding(vertical = 8.dp),
                    Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    Icon(icon, null, Modifier.size(18.dp), tint = if (isOn) Sb.colors.accent else ink)
                    Text(t("appearance.theme." + theme.key), style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = ink, maxLines = 1)
                }
            }
        }
        if (current == ThemeChoice.System) Text(
            t("appearance.systemHint", "theme" to t(if (Look.isLight) "appearance.theme.light" else "appearance.theme.dark").lowercase()),
            style = Sb.type.small, color = Sb.colors.muted,
        )
    }
}

/** The colours that the user picked, or the standard one. */
@Composable
internal fun AccentDots() {
    val colors = Look.appearance.accents.values.distinct().take(4).ifEmpty { listOf(Look.BRAND) }
    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) { for (color in colors) Dot(color, 20.dp) }
}

@Composable
private fun Dot(color: String, size: Dp) = Box(Modifier.size(size).background(hex(color), CircleShape).border(1.dp, Sb.colors.line, CircleShape))

/** A colour for everything and one per module: `settings/accent-row.tsx`. */
@Composable
fun ColorsScreen() {
    val core = LocalCore.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val credentials by core.session.credentials.collectAsStateWithLifecycle()
    val accents = Look.appearance.accents
    var open by remember { mutableStateOf<String?>(null) }
    val modules = credentials.account?.let(Modules::openTo).orEmpty()
    fun name(target: String) = Modules.byId(target)?.title ?: t("appearance.app")
    SbScreen(t("appearance.accents")) { room ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(room).padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(t("appearance.accentsHint"), style = Sb.type.text, color = Sb.colors.muted)
            SbCard(padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                for (target in listOf(Look.APP) + modules.map { it.id }) {
                    val module = Modules.byId(target)
                    if (module != null) HairLine()
                    SbRow(
                        name(target), Modifier.semantics { contentDescription = t("appearance.pick", "name" to name(target)) },
                        detail = if (module == null) t("appearance.appHint") else accents[target]?.uppercase() ?: t("appearance.standardModule"),
                        onClick = { open = target },
                        leading = {
                            if (module != null) ModuleBadge(module) else Box(
                                Modifier.size(40.dp).background(Look.accent(null).copy(alpha = 0.12f), RoundedCornerShape(12.dp)), Alignment.Center,
                            ) { Mark(Modifier.size(32.dp, 12.dp), Look.accent(null)) }
                        },
                        trailing = { Dot(Look.picked(target), 24.dp) },
                    )
                }
            }
            if (accents.isNotEmpty()) SbButton(
                t("appearance.resetAll"),
                {
                    confirm(t("appearance.resetTitle"), t("appearance.resetHint"), t("appearance.resetConfirm")) {
                        actions.submit(Look.accentChange(accents.mapValues { null }))
                    }
                },
                Modifier.fillMaxWidth(), ButtonKind.Ghost, Lucide.RotateCcw,
            )
        }
    }
    open?.let { target ->
        ColorSheet(
            name(target), Look.picked(target), Look.PRESETS, { open = null },
            more = if (target !in accents) null else { close ->
                SbButton(t("appearance.useStandard"), {
                    actions.submit(Look.accentChange(mapOf(target to null)))
                    close()
                }, Modifier.fillMaxWidth(), ButtonKind.Ghost)
            },
        ) { actions.submit(Look.accentChange(mapOf(target to it.lowercase()))) }
    }
}
