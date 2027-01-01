package nl.sbase.lists

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc
import nl.sbase.lists.ui.ListsScreen

/** `/lists`, `/lists?list=<id>` and `/lists?share=<text>` for what another app shares. */
class ListsFeature : Feature {
    override val id = ListsDocs.MODULE

    override fun NavGraphBuilder.screens(core: Core) {
        composable("/lists?list={list}&share={share}", listOf(optional("list"), optional("share"))) { entry ->
            ListsScreen(entry.arguments?.getString("list"), entry.arguments?.getString("share"))
        }
    }

    private fun optional(name: String) = navArgument(name) {
        type = NavType.StringType
        nullable = true
        defaultValue = null
    }

    override fun prefetch(): List<Doc<*>> = listOf(ListsDocs.snapshot)
}
