package nl.sbase.finance

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import java.util.WeakHashMap
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Store
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.SbTheme

class FinanceFeature : Feature {
    override val id = "finance"

    override fun NavGraphBuilder.screens(core: Core) {
        val arguments = listOf("tab", "import").map {
            navArgument(it) {
                type = NavType.StringType
                nullable = true
            }
        }
        composable("/finance?tab={tab}&import={import}", arguments) { entry ->
            SbTheme(FinPalette) { FinanceScreen(FinanceTab.of(entry.arguments?.getString("tab")), entry.arguments?.getString("import")) }
        }
        composable("/finance/subscriptions") { SbTheme(FinPalette) { FinanceScreen(FinanceTab.Subscriptions) } }
    }

    override fun prefetch(): List<Doc<*>> = FinanceDocs.needed
    override suspend fun prefetchDetails(store: Store): List<Doc<*>> = missingPages(store)
}

/** What lives as long as the user is logged in: all transactions, and an import that goes on after leaving the screen. */
internal class Hub(core: Core) {
    private val owner = core.session.owner
    val ledger = Ledger(core)
    val importer = ImportSession(core, ledger)

    companion object {
        private val hubs = WeakHashMap<Core, Hub>()
        fun of(core: Core): Hub = synchronized(hubs) {
            hubs[core]?.takeIf { it.owner == core.session.owner } ?: Hub(core).also { hubs[core] = it }
        }
    }
}
