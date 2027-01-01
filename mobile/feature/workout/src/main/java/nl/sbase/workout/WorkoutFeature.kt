package nl.sbase.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.app.core
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Store
import nl.sbase.workout.ui.EditTemplateScreen
import nl.sbase.workout.ui.NewTemplateScreen
import nl.sbase.workout.ui.ProgressScreen
import nl.sbase.workout.ui.SessionDetailScreen
import nl.sbase.workout.ui.SessionScreen
import nl.sbase.workout.ui.TemplateScreen
import nl.sbase.workout.ui.WorkoutHome
import nl.sbase.workout.ui.WorkoutTab
import nl.sbase.workout.ui.rememberWorkoutStarter

/**
 * Workouts, body measurements and sports. For other modules: `WorkoutDocs` and `WorkoutChanges` hold the data,
 * `rememberWorkoutStarter()` begins a workout, `RunningCard` and `SportSheet` are complete by themselves.
 */
class WorkoutFeature : Feature {
    override val id = "workout"

    override fun prefetch(): List<Doc<*>> = WorkoutDocs.offline

    override suspend fun prefetchDetails(store: Store): List<Doc<*>> = WorkoutDocs.missing(store)

    override fun NavGraphBuilder.screens(core: Core) {
        Workouts.attach(core)
        val byId = listOf(navArgument("id") { type = NavType.LongType })
        fun text(name: String) = navArgument(name) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        }
        for (tab in WorkoutTab.entries) composable(tab.path) { WorkoutHome(tab) }
        composable("/workouts/exercises/{name}?equipment={equipment}", listOf(text("equipment"))) { entry ->
            ProgressScreen(entry.arguments!!.getString("name").orEmpty(), entry.arguments!!.getString("equipment"))
        }
        composable("/workouts/history/{id}?celebrate={celebrate}", byId + text("celebrate")) { entry ->
            SessionDetailScreen(entry.arguments!!.getLong("id"), entry.arguments!!.getString("celebrate") != null)
        }
        composable("/workouts/new?vanSessie={vanSessie}", listOf(text("vanSessie"))) { entry ->
            NewTemplateScreen(entry.arguments!!.getString("vanSessie")?.toLongOrNull())
        }
        composable("/workouts/t/{id}", byId) { entry -> TemplateScreen(entry.arguments!!.getLong("id")) }
        composable("/workouts/t/{id}/edit", byId) { entry -> EditTemplateScreen(entry.arguments!!.getLong("id")) }
        composable("/workouts/session/quick") { QuickStart() }
        composable("/workouts/session/{id}?afronden={afronden}", byId + text("afronden")) { entry ->
            SessionScreen(entry.arguments!!.getLong("id"), entry.arguments!!.getString("afronden") != null)
        }
    }
}

/** The address for a shortcut: begins an empty workout and makes place for it. */
@Composable
private fun QuickStart() {
    val starter = rememberWorkoutStarter()
    var begun by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!begun) starter.start(null)
        begun = true
    }
    WorkoutHome(WorkoutTab.Workouts)
}
