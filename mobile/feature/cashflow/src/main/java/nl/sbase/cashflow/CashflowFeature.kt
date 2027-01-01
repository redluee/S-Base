package nl.sbase.cashflow

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Store
import nl.sbase.core.ui.Dates

/** How many invoices are kept on the phone in full. The list, with all of them, is always there. */
private const val KEPT_INVOICES = 60

class CashflowFeature : Feature {
    override val id = MODULE

    override fun NavGraphBuilder.screens(core: Core) {
        page("/cashflow", "year") { CashflowHome(Section.Overview, it) }
        page("/cashflow/invoices", "q", "clientId", "projectId", "year", "status", "sortBy", "sortOrder") { CashflowHome(Section.Invoices, it) }
        page("/cashflow/expenses", "q", "year", "category", "tradeNameId", "receipt", "new", "edit", "share") { CashflowHome(Section.Expenses, it) }
        page("/cashflow/clients", "q", "client") { CashflowHome(Section.Clients, it) }
        page("/cashflow/projects", "q", "clientId", "project") { CashflowHome(Section.Projects, it) }
        page("/cashflow/trade-names") { CashflowHome(Section.Business) }
        page("/cashflow/business") { CashflowHome(Section.Business) }
        page("/cashflow/invoices/new", "clientId", "projectId", "edit", "restore") { InvoiceFormScreen(it) }
        composable("/cashflow/invoices/{id}") { InvoiceScreen(it.arguments?.getString("id")?.toLongOrNull() ?: 0) }
    }

    override fun prefetch(): List<Doc<*>> = listOf(
        CashflowDocs.invoices, CashflowDocs.clients, CashflowDocs.projects, CashflowDocs.tradeNames, CashflowDocs.expenses, CashflowDocs.kor,
        CashflowDocs.dashboard(Dates.today().year),
    )

    /** The latest invoices in full, those that wait for an answer first, and the figures of every year. */
    override suspend fun prefetchDetails(store: Store): List<Doc<*>> {
        val rows = store.peek(CashflowDocs.invoices).orEmpty().filter { it.id > 0 }
        val (waiting, done) = rows.sortedByDescending { it.moment }.partition { it.status != Status.PAID }
        val stats = store.peek(CashflowDocs.dashboard(Dates.today().year))
        val years = stats?.let { yearRange(it, Dates.today().year, Dates.today().year).toList() }.orEmpty()
        return (waiting + done).take(KEPT_INVOICES).map { CashflowDocs.invoice(it.id) } + years.map(CashflowDocs::dashboard)
    }
}

private fun NavGraphBuilder.page(route: String, vararg names: String, content: @androidx.compose.runtime.Composable (Query) -> Unit) {
    val pattern = if (names.isEmpty()) route else route + names.joinToString("&", "?") { "$it={$it}" }
    val arguments = names.map { name ->
        navArgument(name) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        }
    }
    composable(pattern, arguments) { entry: NavBackStackEntry -> content(Query(names.associateWith { entry.arguments?.getString(it) })) }
}
