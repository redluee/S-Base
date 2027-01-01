package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarRange
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.Users
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberDocById
import nl.sbase.minor.DashboardStats
import nl.sbase.minor.LearningOutcome
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.PeerHelp
import nl.sbase.minor.Sprint
import nl.sbase.minor.SprintFull
import nl.sbase.minor.TOTAL_REQUIRED_PASSES
import nl.sbase.minor.dashboardStats
import nl.sbase.minor.passProgress

/** Every sprint with its stories, and whether all of them are on the phone. */
@Composable
internal fun rememberDetails(sprints: List<Sprint>): Map<Long, SprintFull> = buildMap {
    for (sprint in sprints) key(sprint.id) {
        val state by rememberDocById(sprint.id, MinorDocs::sprint)
        state.data?.let { put(sprint.id, it) }
    }
}

@Composable
fun DashboardScreen() {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val sprintState by rememberDoc(MinorDocs.sprints)
    val peerHelp by rememberDoc(MinorDocs.peerHelp)
    val answered by rememberDoc(MinorDocs.dashboard)
    val sprints = sprintState.data.orEmpty()
    val details = rememberDetails(sprints)
    val complete = sprintState.data != null && details.size == sprints.size
    val stats = if (complete) remember(sprints, details, peerHelp.data) { dashboardStats(sprints, details, peerHelp.data.orEmpty()) } else answered.data
    var adding by rememberSaveable { mutableStateOf(false) }
    var helping by rememberSaveable { mutableStateOf(false) }

    SbScreen(
        t("Minor Tracker"), large = true,
        actions = {
            SbIconButton(Lucide.Upload, t("Exporteer Portfolio"), { navigate("/minor/export") })
            SbIconButton(Lucide.Settings, t("Instellingen"), { navigate("/minor/settings") })
        },
    ) { padding ->
        PullRefresh(sprintState.refreshing && !sprintState.isLoading, { actions.refresh(*MinorDocs.all.toTypedArray()) }) {
            if (stats == null) {
                if (sprintState.error != null && !sprintState.refreshing) FailureState(sprintState.error, { actions.refresh(MinorDocs.sprints, MinorDocs.dashboard) })
                else ListSkeleton()
                return@PullRefresh
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, padding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item("hero") { Hero(stats, { adding = true }) }
                if (stats.activeSprint != null) item("warnings") { SprintWarnings(stats) }
                item("links") { Links() }
                item("progress") { Progress(stats) }
                item("sprints") {
                    RecentSprints(sprints.takeLast(3).reversed(), { adding = true }, Modifier.animateItem())
                }
                item("help") { Help(stats.recentPeerHelp, { helping = true }) }
            }
        }
    }
    if (adding) SprintForm(null, { adding = false }) { navigate("/minor/sprints/$it") }
    if (helping) PeerHelpForm(null, stats?.activeSprint?.id, { helping = false })
}

@Composable
private fun Hero(stats: DashboardStats, onAdd: () -> Unit) {
    val navigate = LocalNavigate.current
    val sprint = stats.activeSprint
    if (sprint == null) {
        SbCard(padding = PaddingValues(20.dp)) {
            Text(t("Geen actieve sprint gevonden"), style = Sb.type.heading)
            Gap(4.dp)
            Text(t("Maak je eerste sprint aan om je planning en Show & Grow cyclus te starten."), style = Sb.type.text, color = Sb.colors.muted)
            Gap(16.dp)
            SbButton(t("Nieuwe Sprint"), onAdd, kind = ButtonKind.Primary, icon = Lucide.Plus)
        }
        return
    }
    val open = { navigate("/minor/sprints/${sprint.id}") }
    SbCard(onClick = open, padding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(sprintName(sprint), style = Sb.type.heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(period(sprint), style = Sb.type.small, color = Sb.colors.muted)
            }
            SprintPill(sprint.status)
        }
        if (sprint.extendedDays > 0) Text(
            t("minor.longer", "days" to sprint.extendedDays) + sprint.extensionReason?.let { " ($it)" }.orEmpty(),
            Modifier.padding(top = 4.dp), style = Sb.type.small, color = Sb.colors.warning,
        )
        Gap(18.dp)
        FlowRow(itemVerticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val days = stats.daysUntilShowAndGrow
            when {
                days == null -> Unit
                days > 0 -> RollingNumber(days.toString(), style = Sb.type.hero, color = Violet)
                else -> Text(if (days == 0) t("Vandaag!") else t("Verstreken"), style = Sb.type.figure, color = if (days == 0) Violet else Sb.colors.muted)
            }
            Column(Modifier.padding(bottom = 6.dp)) {
                if (days != null && days > 0) Text(if (days == 1) t("minor.dayLeft") else t("dagen te gaan"), style = Sb.type.label)
                Text("Show & Grow · ${Dates.day(sprint.showAndGrowDate)?.let(Dates::weekday) ?: sprint.showAndGrowDate}", style = Sb.type.small, color = Sb.colors.muted)
            }
        }
        Gap(18.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SbButton(t("minor.openSprint"), open, Modifier.weight(1f), ButtonKind.Primary)
            SbButton(t("Presentatie"), { navigate("/minor/sprints/${sprint.id}/present") }, icon = Lucide.Presentation)
        }
    }
}

@Composable
private fun SprintWarnings(stats: DashboardStats) {
    val warnings = stats.activeSprintWarnings ?: return
    if (!warnings.fewLearningOutcomes && !warnings.missingLU5) return
    Notice(Sb.colors.warning) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Lucide.TriangleAlert, null, Modifier.padding(top = 2.dp).size(18.dp), tint = Sb.colors.warning)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (warnings.fewLearningOutcomes) Text(
                    t("Minder dan 3 leeruitkomsten geselecteerd in deze sprint.") + " (${warnings.uniqueLUsCount})", style = Sb.type.small,
                )
                if (warnings.missingLU5) {
                    Text(t("Leeruitkomst 5 (LU 5) ontbreekt in deze sprint."), style = Sb.type.small)
                    Text(t("Vergeet niet om professionele vaardigheden of peer-hulp in te plannen."), style = Sb.type.small, color = Sb.colors.muted)
                }
            }
        }
    }
}

@Composable
private fun Links() {
    val navigate = LocalNavigate.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        @Composable
        fun link(text: String, icon: ImageVector, route: String) = SbCard(
            Modifier.weight(1f), onClick = { navigate(route) }, padding = PaddingValues(12.dp, 14.dp),
        ) {
            Icon(icon, null, Modifier.size(20.dp), tint = Violet)
            Gap(8.dp)
            Text(text, style = Sb.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        link(t("Sprints"), Lucide.Layers, "/minor/sprints")
        link(t("Stories"), Lucide.ListChecks, "/minor/stories")
        link(t("minor.helpShort"), Lucide.Users, "/minor/peer-help")
    }
}

@Composable
private fun Progress(stats: DashboardStats) {
    val official = passProgress(stats.officialPasses)
    val projected = passProgress(stats.projectedPasses)
    SbCard(padding = PaddingValues(20.dp)) {
        Text(t("Leeruitkomsten & Voortgang"), style = Sb.type.title)
        Gap(14.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    RollingNumber(official.total.toString(), style = Sb.type.figure)
                    Text("/$TOTAL_REQUIRED_PASSES", Modifier.padding(bottom = 3.dp), style = Sb.type.small, color = Sb.colors.muted)
                }
                Text(t("Officieel behaald"), style = Sb.type.small, color = Sb.colors.muted)
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    RollingNumber(projected.total.toString(), style = Sb.type.figure, color = Violet)
                    Text("/$TOTAL_REQUIRED_PASSES", Modifier.padding(bottom = 3.dp), style = Sb.type.small, color = Sb.colors.muted)
                }
                Text(t("Prognose"), style = Sb.type.small, color = Sb.colors.muted)
            }
        }
        Gap(12.dp)
        TwoBars(official.total.toFloat() / TOTAL_REQUIRED_PASSES, projected.total.toFloat() / TOTAL_REQUIRED_PASSES)
        Gap(6.dp)
        Text(
            if (official.allMinimumsMet && official.totalTargetMet) t("Doel Bereikt!")
            else "${official.total * 100 / TOTAL_REQUIRED_PASSES}% ${t("compleet")}",
            style = Sb.type.small, color = Sb.colors.muted,
        )
        Gap(18.dp)
        for (outcome in LearningOutcome.entries) {
            val done = stats.officialPasses[outcome.number] ?: 0
            val expected = stats.projectedPasses[outcome.number] ?: 0
            Row(
                Modifier.fillMaxWidth().padding(vertical = 7.dp).semantics(mergeDescendants = true) {
                    contentDescription = "LU ${outcome.number}, ${outcome.short}: $done van ${outcome.target}, prognose $expected"
                },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text("LU ${outcome.number}", style = Sb.type.label, color = Violet)
                        Text("  ${t(outcome.short)}", Modifier.weight(1f), style = Sb.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$done/${outcome.target}", style = Sb.type.label)
                        if (expected > done) Text("  → $expected", style = Sb.type.label, color = Violet)
                    }
                    TwoBars(done.toFloat() / outcome.target, expected.toFloat() / outcome.target)
                }
                val reached = done >= outcome.target
                Box(
                    Modifier.size(20.dp).clip(CircleShape).background(if (reached) Sb.colors.accent else Sb.colors.raised), contentAlignment = Alignment.Center,
                ) { if (reached) Icon(Lucide.Check, t("Behaald"), Modifier.size(13.dp), tint = Sb.colors.onAccent) }
            }
        }
        Gap(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Legend(Sb.colors.accent, t("Officieel toegekend"))
            Legend(Violet, t("Prognose"))
        }
        Gap(8.dp)
        Text(t("Max. 1 voldoende per leeruitkomst per sprint"), style = Sb.type.small, color = Sb.colors.muted)
    }
}

@Composable
private fun Legend(color: androidx.compose.ui.graphics.Color, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).background(color, CircleShape))
    Text(text, Modifier.padding(start = 6.dp), style = Sb.type.tiny, color = Sb.colors.muted)
}

/** What is certain on top of what is expected. */
@Composable
private fun TwoBars(certain: Float, expected: Float) = Box(Modifier.fillMaxWidth().height(6.dp)) {
    ProgressBar(expected.coerceIn(0f, 1f), Modifier.fillMaxWidth().height(6.dp), Violet.copy(alpha = 0.45f))
    Box(Modifier.fillMaxWidth(certain.coerceIn(0f, 1f)).height(6.dp).background(Sb.colors.accent, CircleShape))
}

@Composable
private fun RecentSprints(sprints: List<Sprint>, onAdd: () -> Unit, modifier: Modifier) {
    val navigate = LocalNavigate.current
    Column(modifier) {
        SectionTitle(t("Sprintoverzicht")) { SbIconButton(Lucide.Plus, t("Sprint toevoegen"), onAdd) }
        if (sprints.isEmpty()) {
            Text(t("Nog geen sprints aangemaakt. Maak je eerste sprint aan."), style = Sb.type.text, color = Sb.colors.muted)
            return
        }
        for (sprint in sprints) SbRow(
            sprintName(sprint), detail = period(sprint) + if (sprint.extendedDays > 0) " (+${sprint.extendedDays}d)" else "",
            leading = { Icon(Lucide.CalendarRange, null, Modifier.size(20.dp), tint = Violet) },
            trailing = { SprintPill(sprint.status) }, onClick = { navigate("/minor/sprints/${sprint.id}") },
        )
    }
}

@Composable
private fun Help(entries: List<PeerHelp>, onAdd: () -> Unit) {
    val navigate = LocalNavigate.current
    Column {
        SectionTitle(t("Kennisdeling")) { SbIconButton(Lucide.Plus, t("Kennisdeling loggen"), onAdd) }
        if (entries.isEmpty()) Text(t("Geen kennisdeling geregistreerd."), style = Sb.type.text, color = Sb.colors.muted)
        for (entry in entries.take(3)) SbRow(
            entry.peerName, detail = "${day(entry.date)} · ${entry.description}", onClick = { navigate("/minor/peer-help") },
            trailing = { Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = Sb.colors.subtle) },
        )
    }
}
