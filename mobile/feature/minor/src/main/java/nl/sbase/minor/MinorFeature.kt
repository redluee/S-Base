package nl.sbase.minor

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Store
import nl.sbase.minor.present.PresentationScreen
import nl.sbase.minor.ui.DashboardScreen
import nl.sbase.minor.ui.ExportScreen
import nl.sbase.minor.ui.PeerHelpScreen
import nl.sbase.minor.ui.SettingsScreen
import nl.sbase.minor.ui.SprintScreen
import nl.sbase.minor.ui.SprintsScreen
import nl.sbase.minor.ui.StoriesScreen

class MinorFeature : Feature {
    override val id = "minor"

    override fun prefetch(): List<Doc<*>> = MinorDocs.all
    override suspend fun prefetchDetails(store: Store): List<Doc<*>> = MinorDocs.missingSprints(store)

    override fun NavGraphBuilder.screens(core: Core) {
        val id = navArgument("id") { type = NavType.LongType }
        val tab = navArgument("tab") {
            type = NavType.IntType
            defaultValue = 0
        }
        composable("/minor") { DashboardScreen() }
        composable("/minor/sprints") { SprintsScreen() }
        composable("/minor/sprints/{id}?tab={tab}", listOf(id, tab)) { entry ->
            val arguments = entry.arguments!!
            SprintScreen(arguments.getLong("id"), SprintTab.entries.getOrElse(arguments.getInt("tab")) { SprintTab.Planning })
        }
        composable("/minor/sprints/{id}/present", listOf(id)) { entry -> PresentationScreen(entry.arguments!!.getLong("id")) }
        composable("/minor/stories") { StoriesScreen() }
        composable("/minor/peer-help") { PeerHelpScreen() }
        composable("/minor/settings") { SettingsScreen() }
        composable("/minor/export") { ExportScreen() }
    }
}
