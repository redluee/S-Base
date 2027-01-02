package nl.sbase.workout.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.BicepsFlexed
import nl.sbase.core.ui.icons.Dumbbell
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PersonStanding
import kotlin.String
import kotlin.Unit
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.Workouts
import nl.sbase.core.ui.Tw

enum class WorkoutTab(val path: String, val label: String, val icon: ImageVector) {
    Workouts("/workouts", "Workouts", Lucide.Dumbbell),
    Body("/workouts/body", "Body", Lucide.PersonStanding),
    Exercises("/workouts/exercises", "Exercises", Lucide.BicepsFlexed),
    History("/workouts/history", "History", Lucide.History),
    Activity("/workouts/activity", "workout.activity.title", Lucide.Activity),
}

/** The parts of the module next to each other. Every address of the web app opens its own part. */
@Composable
fun WorkoutHome(start: WorkoutTab) {
    var tab by rememberSaveable { mutableStateOf(start) }
    val kept = rememberSaveableStateHolder()
    val starter = rememberWorkoutStarter()
    val calm = Sb.reducedMotion
    SbScreen(t(tab.label), maxWidth = 1040.dp) { padding ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Subnav(tab) { tab = it }
            AnimatedContent(
                tab, Modifier.weight(1f),
                transitionSpec = { fadeIn(tween(if (calm) 0 else 150)) togetherWith fadeOut(tween(if (calm) 0 else 90)) }, label = "workouts",
            ) { shown ->
                kept.SaveableStateProvider(shown) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        val room = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding())
                        when (shown) {
                            WorkoutTab.Workouts -> WorkoutsTab(room, starter)
                            WorkoutTab.History -> HistoryTab(room, starter)
                            WorkoutTab.Activity -> ActivityTab(room)
                            WorkoutTab.Exercises -> ExercisesTab(room)
                            WorkoutTab.Body -> BodyTab(room)
                        }
                    }
                }
            }
        }
    }
}

/** `workout-subnav.tsx`: five icons in a pill. */
@Composable
private fun Subnav(tab: WorkoutTab, onSelect: (WorkoutTab) -> Unit) {
    val haptics = rememberHaptics()
    Row(
        Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 8.dp).widthIn(max = 720.dp).fillMaxWidth()
            .clip(CircleShape).background(Sb.colors.surface).border(1.dp, Soft, CircleShape).padding(4.dp),
    ) {
        for (item in WorkoutTab.entries) {
            val here = item == tab
            val quick = tween<Color>(150, easing = Motion.Out)
            val fill by animateColorAsState(if (here) SoftLine else Tw.white.copy(alpha = 0f), quick, label = "tab")
            val ink by animateColorAsState(if (here) Sb.colors.accent else Sb.colors.muted, quick, label = "tabInk")
            val name = t(item.label)
            Box(
                Modifier.weight(1f).height(48.dp)
                    .tap(role = Role.Tab, shape = CircleShape) {
                        if (!here) haptics.tick()
                        onSelect(item)
                    }
                    .background(fill).semantics {
                        contentDescription = name
                        selected = here
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(item.icon, null, Modifier.size(if (item == WorkoutTab.Body) 24.dp else 20.dp), tint = ink) }
        }
    }
}
