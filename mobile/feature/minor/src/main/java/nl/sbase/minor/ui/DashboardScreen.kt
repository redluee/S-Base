package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.TrendingUp
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.Users
import kotlin.math.round
import kotlinx.serialization.json.put
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberDocById
import nl.sbase.core.ui.tap
import nl.sbase.minor.DashboardStats
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.PeerHelp
import nl.sbase.minor.Sprint
import nl.sbase.minor.SprintFull
import nl.sbase.minor.TOTAL_REQUIRED_PASSES
import nl.sbase.minor.dashboardStats
import nl.sbase.minor.passProgress
import nl.sbase.minor.rememberMinorActions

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

    MinorPage(t("Future-proof met AI"), Place.Dashboard, sprintState.refreshing && !sprintState.isLoading, { actions.refresh(*MinorDocs.all.toTypedArray()) }) {
        block("lead") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Lead(t("Centraal overzicht van je sprintplanning, Show & Grow sessies en leeruitkomsten."))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Push(null, { navigate("/minor/sprints") }, icon = Lucide.Layers, label = t("Alle sprints bekijken"))
                    Push(null, { navigate("/minor/export") }, look = Look.Brand, icon = Lucide.Upload, label = t("Exporteer Portfolio"))
                }
            }
        }
        if (stats == null) {
            block("wait", wide = true) {
                if (sprintState.error != null && !sprintState.refreshing) FailureState(sprintState.error, { actions.refresh(MinorDocs.sprints, MinorDocs.dashboard) })
                else ListSkeleton()
            }
            return@MinorPage
        }
        val warnings = stats.activeSprintWarnings
        if (stats.activeSprint != null && warnings != null && (warnings.fewLearningOutcomes || warnings.missingLU5)) block("warnings", 32.dp) { Warnings(stats) }
        block("hero", 32.dp) { Hero(stats) { adding = true } }
        block("status", 20.dp) { Status(stats) }
        block("progress", 32.dp) { OutcomeProgress(stats) }
        block("sprints", 32.dp) { RecentSprints(sprints.takeLast(3)) { adding = true } }
        block("help", 24.dp) { Help(stats.recentPeerHelp) { helping = true } }
    }
    if (adding) SprintForm(null, { adding = false }) { navigate("/minor/sprints/$it") }
    if (helping) PeerHelpForm(null, stats?.activeSprint?.id, { helping = false })
}

@Composable
private fun Warnings(stats: DashboardStats) {
    val ink = LocalInk.current
    val warnings = stats.activeSprintWarnings ?: return
    Column(
        Modifier.enter(Entrance(200, Motion.Ease)).fillMaxWidth().clip(Inner).background(Tw.amber500.copy(alpha = 0.1f))
            .border(1.dp, Tw.amber500.copy(alpha = 0.2f), Inner).padding(16.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.TriangleAlert, null, Modifier.size(16.dp), tint = ink.amber400)
            Text(t("Waarschuwingssysteem Minorvereisten"), style = type(12, 600), color = ink.amber300)
        }
        @Composable
        fun point(text: String) = Text("•  $text", Modifier.padding(start = 4.dp), style = type(12), color = ink.zinc300)
        if (warnings.fewLearningOutcomes) point("${t("Minder dan 3 leeruitkomsten geselecteerd in deze sprint.")} (${warnings.uniqueLUsCount} ${t("geselecteerd")})")
        if (warnings.missingLU5) point("${t("Leeruitkomst 5 (LU 5) ontbreekt in deze sprint.")} ${t("Vergeet niet om professionele vaardigheden of peer-hulp in te plannen.")}")
    }
}

@Composable
private fun Hero(stats: DashboardStats, onAdd: () -> Unit) {
    val navigate = LocalNavigate.current
    val ink = LocalInk.current
    val sprint = stats.activeSprint
    val open = { navigate("/minor/sprints/${sprint?.id}") }
    Column(
        Modifier.fillMaxWidth().then(if (sprint != null) Modifier.tap(shape = Outer, onTap = open) else Modifier).clip(Outer).background(ink.background)
            .background(Brush.linearGradient(listOf(ink.emerald950.copy(alpha = 0.3f), ink.zinc900.copy(alpha = 0.9f), ink.zinc900.copy(alpha = 0.6f)), Offset.Zero, Offset.Infinite))
            .border(1.dp, Tw.emerald500.copy(alpha = 0.2f), Outer).padding(24.dp),
    ) {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(
                t("Actieve Sprint").uppercase(),
                Modifier.background(ink.brand.copy(alpha = 0.1f), CircleShape).border(1.dp, ink.brand.copy(alpha = 0.2f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                style = type(12, 600, spacing = 0.05f), color = ink.brand,
            )
            if (sprint != null) Text("${sprint.startDate} → ${sprint.endDate}", style = mono(12), color = ink.zinc400)
        }
        if (sprint == null) {
            Text(t("Geen actieve sprint gevonden"), Modifier.padding(top = 12.dp), style = type(20, 600), color = ink.zinc300)
            Text(t("Maak je eerste sprint aan om je planning en Show & Grow cyclus te starten."), Modifier.padding(top = 4.dp), style = type(12), color = ink.zinc400)
        } else {
            Text(sprintName(sprint), Modifier.padding(top = 12.dp), style = type(24, 700, spacing = -0.025f), color = ink.white)
            if (sprint.extendedDays > 0) Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Icon(Lucide.Calendar, null, Modifier.size(14.dp), tint = ink.emerald400)
                Text(extended(sprint.extendedDays, sprint.extensionReason), style = type(12), color = ink.emerald400)
            }
        }
        Line(Modifier.padding(top = 16.dp, bottom = 24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.Clock, null, Modifier.size(16.dp), tint = ink.brand)
            Text(buildAnnotatedString {
                append("${t("Show & Grow op woensdag")}: ")
                withStyle(SpanStyle(color = ink.white, fontWeight = FontWeight.Bold)) { append(stats.nextShowAndGrowDate ?: "-") }
            }, Modifier.weight(1f, fill = false), style = type(12), color = ink.zinc300)
            stats.daysUntilShowAndGrow?.let { days ->
                Text("(${if (days > 0) "$days ${t(if (days == 1) "minor.dayLeft" else "dagen te gaan")}" else if (days == 0) t("Vandaag!") else t("Verstreken")})", style = mono(11), color = ink.zinc400)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = if (sprint == null) 12.dp else 0.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            if (sprint == null) Push(t("Nieuwe Sprint"), onAdd, look = Look.Brand, icon = Lucide.Plus) else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Sprintplanning openen"), style = type(12, 600), color = ink.brand)
                    Icon(Lucide.ArrowRight, null, Modifier.size(14.dp), tint = ink.brand)
                }
                Glyph(Lucide.Presentation, t("Presentatie"), { navigate("/minor/sprints/${sprint.id}/present") })
            }
        }
    }
}

internal fun extended(days: Int, reason: String?) = t("Verlengd met {days} vakantiedagen", "days" to days) + reason?.let { " ($it)" }.orEmpty()

@Composable
private fun Status(stats: DashboardStats) {
    val ink = LocalInk.current
    val official = passProgress(stats.officialPasses).total
    val projected = passProgress(stats.projectedPasses).total
    Panel(padding = PaddingValues(24.dp), gap = 16.dp) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(t("Minor Status").uppercase(), style = type(12, 700, spacing = 0.05f), color = ink.zinc400)
            Icon(Lucide.CircleCheck, null, Modifier.size(16.dp), tint = ink.brand)
        }
        Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
            val tile = Modifier.weight(1f).fillMaxHeight().clip(Inner).background(ink.zinc950.copy(alpha = 0.6f)).border(1.dp, ink.faint, Inner).padding(12.dp)
            Column(tile) {
                Text(t("Totaal Sprints"), style = type(11), color = ink.zinc500)
                Text("${stats.totalSprints}", style = mono(20, 700), color = ink.white)
            }
            Column(tile) {
                Text(t("Behaalde V's"), style = type(11), color = ink.zinc500)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("$official", Modifier.alignByBaseline(), style = mono(20, 700), color = ink.brand)
                    Text("/ $TOTAL_REQUIRED_PASSES", Modifier.alignByBaseline(), style = mono(12), color = ink.zinc500)
                }
                Bar(official.toFloat() / TOTAL_REQUIRED_PASSES, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
        Column {
            Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Icon(Lucide.TrendingUp, null, Modifier.size(14.dp), tint = ink.emerald400)
                Text("${t("Prognose inclusief actieve sprints")}:", style = type(12, 500), color = ink.zinc300)
            }
            Text("$projected / $TOTAL_REQUIRED_PASSES ${t("voldoendes verwacht")} (${percent(projected)}%)", style = mono(12, 600), color = ink.emerald400)
            Text(t("Max. 1 voldoende per leeruitkomst per sprint"), Modifier.padding(top = 2.dp), style = type(11), color = ink.zinc500)
        }
    }
}

internal fun percent(passes: Int) = minOf(100, Math.round(passes * 100f / TOTAL_REQUIRED_PASSES))

@Composable
private fun RecentSprints(sprints: List<Sprint>, onAdd: () -> Unit) {
    val navigate = LocalNavigate.current
    val ink = LocalInk.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Heading(t("Sprintoverzicht"), Modifier.weight(1f), size = 16)
            Glyph(Lucide.Plus, t("Sprint toevoegen"), onAdd, tint = ink.zinc300, size = 14.dp)
            Text("·", style = type(12), color = ink.zinc600)
            More(t("Beheer sprints"), { navigate("/minor/sprints") })
        }
        if (sprints.isEmpty()) Nothing(t("Nog geen sprints aangemaakt. Maak je eerste sprint aan."))
        for (sprint in sprints) Row(
            Modifier.fillMaxWidth().tap(shape = Inner) { navigate("/minor/sprints/${sprint.id}") }.background(ink.zinc900.copy(alpha = 0.7f), Inner).border(1.dp, ink.edge, Inner).padding(14.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            NumberTile(sprint.sprintNumber, 32, ink.zinc300)
            Column(Modifier.weight(1f)) {
                Text(sprintName(sprint), style = type(12, 600), color = ink.white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${sprint.startDate} t/m ${sprint.endDate} · Show & Grow: ${sprint.showAndGrowDate}", style = type(11), color = ink.zinc400, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SprintBadge(sprint.status)
        }
    }
}

/** The number of a sprint as a tile. */
@Composable
internal fun NumberTile(number: String, size: Int, color: Color) {
    val ink = LocalInk.current
    val shape = RoundedCornerShape(if (size > 32) 12.dp else 8.dp)
    Box(
        Modifier.defaultMinSize(size.dp, size.dp).background(ink.zinc800, shape).border(1.dp, ink.edge, shape).padding(horizontal = if (size > 32) 10.dp else 8.dp), Alignment.Center,
    ) { Text(number, style = mono(12, 700), color = color, maxLines = 1) }
}

@Composable
private fun Help(entries: List<PeerHelp>, onAdd: () -> Unit) {
    val navigate = LocalNavigate.current
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Heading(t("Kennisdeling"), icon = Lucide.Users, size = 16, tint = ink.purple400)
            More(t("Alles bekijken"), { navigate("/minor/peer-help") }, ink.purple400)
        }
        Push(t("Kennisdeling loggen"), onAdd, Modifier.fillMaxWidth(), icon = Lucide.Plus, radius = 12.dp)
        if (entries.isEmpty()) Nothing(t("Geen kennisdeling geregistreerd."))
        for (entry in entries) Panel(padding = PaddingValues(12.dp), shape = Inner, fill = ink.zinc900.copy(alpha = 0.7f), gap = 4.dp) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(entry.peerName, Modifier.weight(1f), style = type(12, 600), color = ink.white)
                Text(entry.date, style = mono(10), color = ink.zinc500)
            }
            Text(entry.description, style = type(11), color = ink.zinc400, maxLines = 2, overflow = TextOverflow.Ellipsis)
            entry.links?.let { link ->
                Row(
                    Modifier.tap(shape = Small) { minor.open(firstLink(link), entry.peerName) }.heightIn(min = 24.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                ) {
                    Icon(Lucide.ExternalLink, null, Modifier.size(10.dp), tint = ink.sky400)
                    Text(t("Link naar bewijs"), style = type(10), color = ink.sky400)
                }
            }
        }
    }
}

internal fun firstLink(links: String) = links.trim().substringBefore(' ').substringBefore('\n')
