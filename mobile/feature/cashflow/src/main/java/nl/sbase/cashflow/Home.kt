package nl.sbase.cashflow

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Lucide
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.rememberHaptics

enum class Section(val label: String, val look: Look) {
    Overview("cashflow.nav.overview", Looks.overview),
    Invoices("cashflow.nav.invoices", Looks.invoices),
    Expenses("cashflow.nav.expenses", Looks.expenses),
    Clients("cashflow.nav.clients", Looks.clients),
    Projects("cashflow.nav.projects", Looks.projects),
    Business("cashflow.nav.business", Looks.business),
}

/** What the address that opened the page asked for. */
class Query(private val values: Map<String, String?> = emptyMap()) {
    operator fun get(name: String): String? = values[name]?.takeIf(String::isNotEmpty)
    fun id(name: String): Long? = get(name)?.toLongOrNull()
    fun has(name: String) = get(name) in setOf("1", "true")
}

/** Switches to another part of cashflow without leaving the page. */
val LocalSection = staticCompositionLocalOf<(Section) -> Unit> { {} }

/** The six parts of cashflow. They keep their place and filters while another one is shown. */
@Composable
fun CashflowHome(start: Section, query: Query = Query()) = SbTheme(FinPalette) {
    var section by rememberSaveable { mutableStateOf(start) }
    val places = rememberSaveableStateHolder()
    KeepNumbersFree()
    BarRoom(72.dp)
    BackHandler(section != start) { section = start }
    CompositionLocalProvider(LocalSection provides { section = it }) {
        val bar = @Composable { CashflowBar(section) { section = it } }
        Crossfade(section, animationSpec = if (Sb.reducedMotion) snap() else tween(180), label = "section") { shown ->
            places.SaveableStateProvider(shown.name) {
                val asked = if (shown == start) query else Query()
                when (shown) {
                    Section.Overview -> OverviewScreen(asked, bar)
                    Section.Invoices -> InvoicesScreen(asked, bar)
                    Section.Expenses -> ExpensesScreen(asked, bar)
                    Section.Clients -> ClientsScreen(asked, bar)
                    Section.Projects -> ProjectsScreen(asked, bar)
                    Section.Business -> BusinessScreen(bar)
                }
            }
        }
    }
}

/** Keeps messages above a bar at the bottom of the page. */
@Composable
fun BarRoom(height: Dp) {
    val notices = LocalNotices.current
    DisposableEffect(notices, height) {
        notices.room = height
        onDispose { notices.room = 0.dp }
    }
}

@Composable
private fun CashflowBar(current: Section, onChoose: (Section) -> Unit) {
    val haptics = rememberHaptics()
    var more by rememberSaveable { mutableStateOf(false) }
    val main = Section.entries.take(4)
    // Five names next to each other have no room for letters that are much larger.
    val labelSize = Sb.type.tiny.fontSize * (minOf(LocalDensity.current.fontScale, 1.1f) / LocalDensity.current.fontScale)
    Box(Modifier.fillMaxWidth().background(Sb.colors.background).navigationBarsPadding(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 560.dp).fillMaxWidth().clip(CircleShape).background(Sb.colors.surface).padding(5.dp)
                .semantics { contentDescription = t("cashflow.nav.label") },
        ) {
            @Composable
            fun cell(look: Look, label: String, selected: Boolean, onTap: () -> Unit) = Column(
                Modifier.weight(1f).height(54.dp).clip(CircleShape)
                    .background(if (selected) Sb.colors.accent else Color.Transparent)
                    .selectable(selected, role = Role.Tab) {
                        haptics.tick()
                        onTap()
                    },
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val ink = if (selected) Sb.colors.onAccent else Sb.colors.subtle
                Icon(look.icon, null, Modifier.size(20.dp), tint = ink)
                Text(t(label), style = Sb.type.tiny.copy(fontSize = labelSize), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            for (section in main) cell(section.look, section.label, section == current) { onChoose(section) }
            cell(Look(Lucide.Ellipsis, Hue.Grey), "cashflow.nav.more", current !in main) { more = true }
        }
    }
    if (more) SbSheet({ more = false }, title = t("cashflow.nav.more")) { close ->
        Group(fill = Sb.colors.inset) {
            for (section in Section.entries.drop(4)) LinkRow(
                t(section.label), look = section.look,
                detail = if (section == Section.Business) t("cashflow.nav.businessHint") else null,
            ) {
                onChoose(section)
                close()
            }
        }
    }
}
