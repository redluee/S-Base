package nl.sbase.minor.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.FileSpreadsheet
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pen
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.TriangleAlert
import kotlin.math.abs
import kotlinx.coroutines.flow.map
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Fonts
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberDocById
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.Feedback
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Reflection
import nl.sbase.minor.SprintFull
import nl.sbase.minor.SprintTab
import nl.sbase.minor.export.ExportFormat
import nl.sbase.minor.pretty
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.sprintJson
import nl.sbase.minor.warningsFor

private val TAB_LOOKS = mapOf(
    SprintTab.Planning to ("1. Planning" to Lucide.Layers), SprintTab.Feedback to ("2. Feedback" to Lucide.Clock),
    SprintTab.Evaluation to ("3. Zelfevaluatie & Beoordeling" to Lucide.CircleCheck), SprintTab.Reflection to ("4. Reflectie" to Lucide.Sparkles),
)

@Composable
fun SprintScreen(id: Long, firstTab: SprintTab = SprintTab.Planning) {
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val core = LocalCore.current
    val actions = rememberActions()
    val focus = LocalFocusManager.current
    val state by rememberDocById(id, MinorDocs::sprint)
    var tab by rememberSaveable { mutableStateOf(firstTab) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var exporting by rememberSaveable { mutableStateOf<ExportFormat?>(null) }
    var importing by rememberSaveable { mutableStateOf(false) }
    var linking by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf<Long?>(null) }
    var window by rememberSaveable { mutableStateOf<StoryWindow?>(null) }
    val sprint = state.data
    val open = { story: Long, which: StoryWindow ->
        viewing = story
        window = which
    }
    val goTo = { next: SprintTab ->
        focus.clearFocus()
        tab = next
    }
    val list = rememberLazyListState()
    val typeState by rememberDoc(MinorDocs.types)
    val types = typeState.data ?: DEFAULT_STORY_TYPES
    val planning = rememberPlanning(sprint, list)
    val unsaved = remember(tab) { Unsaved() }

    MinorPage(
        t("Sprints"), Place.Sprints, state.refreshing && !state.isLoading, { actions.refresh(MinorDocs.sprint(core.store.currentId(id))) },
        Modifier.swipeTabs { step -> SprintTab.entries.getOrNull(tab.ordinal + step)?.let(goTo) }, list,
    ) {
        if (sprint == null) {
            block("wait", wide = true) {
                if (state.loaded && state.error == null && !state.refreshing) Box(Modifier.padding(horizontal = 16.dp)) { Nothing(t("minor.sprintNotFound"), Lucide.Layers) }
                else Waiting(state) { actions.refresh(MinorDocs.sprint(core.store.currentId(id))) }
            }
            return@MinorPage
        }
        block("head") {
            SprintHead(sprint, { editing = true }, { exporting = it }) { navigate("/minor/sprints/${sprint.id}/present") }
        }
        val warnings = warningsFor(sprint.stories)
        if (sprint.extendedDays > 0 || warnings.fewLearningOutcomes || warnings.missingLU5) block("notes") { SprintNotes(sprint) }
        block("tabs", wide = true) { TabRow(tab, goTo) }
        when (tab) {
            SprintTab.Planning -> planning(planning, sprint, types, { linking = true }, { importing = true }, { adding = true }, open)
            SprintTab.Feedback -> feedback(sprint)
            SprintTab.Evaluation -> evaluation(sprint, unsaved)
            SprintTab.Reflection -> reflection(sprint, unsaved)
        }
    }

    if (sprint == null) return
    if (editing) SprintForm(sprint, { editing = false }, onDeleted = back)
    exporting?.let { format -> ExportWindow(listOf(sprint), format, null, { exporting = null }, t("Controleer sprint voor export"), { _, wanted -> goTo(wanted) }) }
    if (importing) StoryImport(sprint.id) { importing = false }
    if (linking) LinkWindow(sprint, { linking = false }) { adding = true }
    if (adding) StoryEditor(null, sprint.id, { adding = false }, count = sprint.stories.size)
    val story = viewing?.let { wanted -> sprint.stories.firstOrNull { it.id == core.store.currentId(wanted) } }
    val shown = window
    if (story != null && shown != null) StoryWindows(story, shown, { window = it })
}

/** A swipe to the side goes to the tab next to it. */
private fun Modifier.swipeTabs(onStep: (Int) -> Unit) = composed {
    val step by rememberUpdatedState(onStep)
    val haptics = rememberHaptics()
    pointerInput(Unit) {
        var moved = 0f
        detectHorizontalDragGestures({ moved = 0f }, {
            if (abs(moved) > 72.dp.toPx()) {
                haptics.tick()
                step(if (moved < 0) 1 else -1)
            }
        }) { change, by ->
            change.consume()
            moved += by
        }
    }
}

@Composable
private fun SprintHead(sprint: SprintFull, onEdit: () -> Unit, onExport: (ExportFormat) -> Unit, onPresent: () -> Unit) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Flow(gap = 8.dp, row = 4.dp) {
                Text(sprintName(sprint.head), Modifier.semantics { heading() }, style = type(24, 400, family = Fonts.display, spacing = -0.025f), color = ink.white)
                Tag(sprint.sprintNumber, fill = ink.zinc800, edge = ink.edge, size = 12, horizontal = 10.dp)
            }
            Text(buildAnnotatedString {
                append("${t("minor.sprintPeriod", "start" to sprint.startDate, "end" to sprint.endDate)} · ${t("Show & Grow")}: ")
                withStyle(SpanStyle(color = ink.white, fontWeight = FontWeight.Bold)) { append(sprint.showAndGrowDate) }
            }, style = type(12), color = ink.zinc400)
        }
        Flow(gap = 6.dp) {
            Push("PDF", { onExport(ExportFormat.Pdf) }, icon = Lucide.FileText, iconTint = ink.brand, padding = 10.dp)
            Push("Excel", { onExport(ExportFormat.Excel) }, icon = Lucide.FileSpreadsheet, iconTint = ink.emerald400, padding = 10.dp)
            CopyButton(t("Sprint kopiëren naar klembord"), framed = true) { minor.copy(pretty(sprintJson(sprint))) }
            Push(null, onPresent, icon = Lucide.Presentation, label = t("Presentatie"), iconTint = ink.brand)
            Push(null, onEdit, icon = Lucide.Pen, label = t("Sprint Bewerken"), iconTint = ink.zinc400)
        }
    }
}

/** What is special about the sprint: made longer, or learning outcomes that are missing. */
@Composable
private fun SprintNotes(sprint: SprintFull) {
    val warnings = warningsFor(sprint.stories)
    val ink = LocalInk.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sprint.extendedDays > 0) Banner(Lucide.Calendar, ink.emerald400, Tw.emerald500, text = ink.emerald300) {
            Text(t("minor.sprintExtended", "days" to sprint.extendedDays, "reason" to sprint.extensionReason.orEmpty()), style = type(12))
        }
        if (warnings.fewLearningOutcomes || warnings.missingLU5) Warning(Lucide.TriangleAlert) {
            if (warnings.fewLearningOutcomes) Text(
                "${t("Minder dan 3 leeruitkomsten geselecteerd in deze sprint.")} (${warnings.uniqueLUsCount} ${t("geselecteerd")})", style = type(12),
            )
            if (warnings.missingLU5) Text(t("Leeruitkomst 5 (LU 5) ontbreekt in deze sprint."), style = type(12))
        }
    }
}

@Composable
private fun TabRow(current: SprintTab, onChange: (SprintTab) -> Unit) {
    val scroll = rememberScrollState()
    val views = remember { SprintTab.entries.map { BringIntoViewRequester() } }
    LaunchedEffect(current) { views[current.ordinal].bringIntoView() }
    Column {
        Row(Modifier.horizontalScroll(scroll).padding(start = 16.dp, end = 16.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            for (tab in SprintTab.entries) {
                val (text, icon) = TAB_LOOKS.getValue(tab)
                Box(Modifier.bringIntoViewRequester(views[tab.ordinal])) { Choice(t(text), tab == current, { onChange(tab) }, icon, shape = Inner, padding = 14.dp, iconSize = 14.dp) }
            }
        }
        Line(color = LocalInk.current.edge)
    }
}
