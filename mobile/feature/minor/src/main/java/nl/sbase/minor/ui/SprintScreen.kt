package nl.sbase.minor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarRange
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.FileInput
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.Upload
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDocById
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.SprintFull
import nl.sbase.minor.SprintTab
import nl.sbase.minor.pretty
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.sprintJson
import nl.sbase.minor.warningsFor

@Composable
fun SprintScreen(id: Long, firstTab: SprintTab = SprintTab.Planning) {
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val core = LocalCore.current
    val actions = rememberActions()
    val minor = rememberMinorActions()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val state by rememberDocById(id, MinorDocs::sprint)
    val pager = rememberPagerState(firstTab.ordinal) { SprintTab.entries.size }
    var editing by rememberSaveable { mutableStateOf(false) }
    var exporting by rememberSaveable { mutableStateOf(false) }
    var importing by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf<Long?>(null) }
    var window by rememberSaveable { mutableStateOf<StoryWindow?>(null) }
    val sprint = state.data
    val open = { story: Long, which: StoryWindow ->
        viewing = story
        window = which
    }
    val goTo = { tab: SprintTab ->
        focus.clearFocus()
        scope.launch { pager.animateScrollToPage(tab.ordinal) }
        Unit
    }

    SbScreen(
        sprint?.head?.let(::sprintName) ?: t("Sprint"),
        actions = {
            if (sprint != null) {
                SbIconButton(Lucide.Presentation, t("Presentatie"), { navigate("/minor/sprints/${sprint.id}/present") }, tint = Violet)
                OverflowMenu(listOf(
                    MenuItem(t("Sprint Bewerken"), Lucide.Pencil) { editing = true },
                    MenuItem(t("Exporteren"), Lucide.Upload) { exporting = true },
                    MenuItem(t("Sprint kopiëren naar klembord"), Lucide.Copy) { minor.copy(pretty(sprintJson(sprint))) },
                    MenuItem(t("Story Importeren (JSON)"), Lucide.FileInput) { importing = true },
                ))
            }
        },
        fab = if (sprint != null && pager.currentPage == SprintTab.Planning.ordinal) {
            { SbFab(Lucide.Plus, t("Nieuwe Story"), { adding = true }, color = Violet) }
        } else null,
    ) { padding ->
        Loaded(state, { actions.refresh(MinorDocs.sprint(core.store.currentId(id))) }) { data ->
            Column(Modifier.fillMaxSize()) {
                Segmented(
                    SprintTab.entries.map { it to t(it.text) }, SprintTab.entries[pager.targetPage], goTo,
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                )
                PullRefresh(state.refreshing && !state.isLoading, { actions.refresh(MinorDocs.sprint(data.id)) }, Modifier.weight(1f)) {
                    HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
                        when (SprintTab.entries[page]) {
                            SprintTab.Planning -> PlanningTab(data, padding, { adding = true }, open)
                            SprintTab.Feedback -> FeedbackTab(data, padding)
                            SprintTab.Evaluation -> EvaluationTab(data, padding)
                            SprintTab.Reflection -> ReflectionTab(data, padding)
                        }
                    }
                }
            }
        }
        if (sprint == null && state.loaded && state.error == null) EmptyState(t("minor.sprintNotFound"), icon = Lucide.CalendarRange)
    }

    if (sprint == null) return
    if (editing) SprintForm(sprint, { editing = false }, onDeleted = back)
    if (exporting) ExportSheet(listOf(sprint), { exporting = false }, onFix = { _, tab -> goTo(tab) })
    if (importing) StoryImportSheet(sprint.id, { importing = false }) { open(it, StoryWindow.View) }
    if (adding) StoryEditor(null, sprint.id, { adding = false }, count = sprint.stories.size) { open(it, StoryWindow.View) }
    val story = viewing?.let { wanted -> sprint.stories.firstOrNull { it.id == core.store.currentId(wanted) } }
    val shown = window
    if (story != null && shown != null) StoryWindows(story, shown, { window = it })
}

/** What is special about the sprint: made longer, or learning outcomes that are missing. */
@Composable
internal fun SprintNotes(sprint: SprintFull) {
    val warnings = warningsFor(sprint.stories)
    if (sprint.extendedDays == 0 && (sprint.stories.isEmpty() || (!warnings.fewLearningOutcomes && !warnings.missingLU5))) return
    Notice(Sb.colors.warning) {
        if (sprint.extendedDays > 0) Text(
            t("minor.sprintExtended", "days" to sprint.extendedDays, "reason" to sprint.extensionReason.orEmpty()), style = Sb.type.small,
        )
        if (sprint.stories.isNotEmpty()) {
            if (warnings.fewLearningOutcomes) Text(t("Minder dan 3 leeruitkomsten geselecteerd in deze sprint.") + " (${warnings.uniqueLUsCount})", style = Sb.type.small)
            if (warnings.missingLU5) Text(t("Leeruitkomst 5 (LU 5) ontbreekt in deze sprint."), style = Sb.type.small)
        }
    }
}
