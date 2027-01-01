package nl.sbase.pulse

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc
import nl.sbase.pulse.ui.PulseScreen
import nl.sbase.pulse.ui.UserScreen

class PulseFeature : Feature {
    override val id = MODULE

    override fun NavGraphBuilder.screens(core: Core) {
        composable("/pulse") { PulseScreen() }
        composable("/pulse/users/{userId}", listOf(navArgument("userId") { type = NavType.LongType })) { UserScreen(it.arguments!!.getLong("userId")) }
    }

    override fun prefetch(): List<Doc<*>> = listOf(PulseDocs.users, PulseDocs.modules, PulseDocs.glance, PulseDocs.stats, PulseDocs.shutdown)
}
