package nl.sbase.workout.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.BicepsFlexed
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Dumbbell
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Ruler
import com.composables.icons.lucide.Zap
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbScreen

enum class WorkoutTab(val path: String, val label: String, val icon: ImageVector) {
    Workouts("/workouts", "Workouts", Lucide.Dumbbell),
    History("/workouts/history", "workout.app.tabHistory", Lucide.History),
    Activity("/workouts/activity", "workout.activity.title", Lucide.CalendarDays),
    Exercises("/workouts/exercises", "Exercises", Lucide.BicepsFlexed),
    Body("/workouts/body", "workout.app.tabBody", Lucide.Ruler),
}

/** The parts of the module next to each other. Every address of the web app opens its own part. */
@Composable
fun WorkoutHome(start: WorkoutTab) {
    var tab by rememberSaveable { mutableStateOf(start) }
    val kept = rememberSaveableStateHolder()
    val starter = rememberWorkoutStarter()
    var measuring by rememberSaveable { mutableStateOf(false) }
    val calm = Sb.reducedMotion
    SbScreen(
        t("Workouts"), large = true, maxWidth = 1040.dp,
        fab = {
            when (tab) {
                WorkoutTab.Workouts -> SbFab(Lucide.Zap, t("workout.app.quickStart"), { starter.start(null) })
                WorkoutTab.Body -> SbFab(Lucide.Plus, t("New measurement"), { measuring = true })
                else -> {}
            }
        },
    ) { padding ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Tabs(tab) { tab = it }
            AnimatedContent(
                tab, Modifier.weight(1f),
                transitionSpec = { fadeIn(tween(if (calm) 0 else 180)) togetherWith fadeOut(tween(if (calm) 0 else 90)) }, label = "workouts",
            ) { shown ->
                kept.SaveableStateProvider(shown) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        val room = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding())
                        when (shown) {
                            WorkoutTab.Workouts -> WorkoutsTab(room, starter) { tab = it }
                            WorkoutTab.History -> HistoryTab(room)
                            WorkoutTab.Activity -> ActivityTab(room)
                            WorkoutTab.Exercises -> ExercisesTab(room)
                            WorkoutTab.Body -> BodyTab(room, { measuring = true })
                        }
                    }
                }
            }
        }
    }
    if (measuring) MeasurementSheet(null) { measuring = false }
}

@Composable
private fun Tabs(tab: WorkoutTab, onSelect: (WorkoutTab) -> Unit) {
    val state = rememberLazyListState(maxOf(0, tab.ordinal - 1))
    LaunchedEffect(tab) { state.animateScrollToItem(maxOf(0, tab.ordinal - 1)) }
    LazyRow(Modifier.fillMaxWidth().padding(bottom = 4.dp), state, PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(WorkoutTab.entries) { _, item -> SbChip(t(item.label), item == tab, { onSelect(item) }, icon = item.icon, color = WorkoutColor) }
    }
}
