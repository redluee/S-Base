package nl.sbase.dashboard

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc
import nl.sbase.dashboard.ui.DashboardScreen

class DashboardFeature : Feature {
    override val id = "dashboard"

    override fun NavGraphBuilder.screens(core: Core) {
        composable("/dashboard") { DashboardScreen() }
    }

    override fun prefetch(): List<Doc<*>> = listOf(DashboardDocs.glances, DashboardDocs.layout)
}
