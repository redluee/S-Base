package nl.sbase.cashflow

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.Long
import kotlin.String
import kotlin.collections.Map
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.SbTheme

enum class Section(val label: String, val look: Look, val path: String) {
    Overview("cashflow.nav.overview", Looks.overview, "/cashflow"),
    Invoices("cashflow.nav.invoices", Looks.invoices, "/cashflow/invoices"),
    Expenses("cashflow.nav.expenses", Looks.expenses, "/cashflow/expenses"),
    Clients("cashflow.nav.clients", Looks.clients, "/cashflow/clients"),
    Projects("cashflow.nav.projects", Looks.projects, "/cashflow/projects"),
    Business("cashflow.nav.business", Looks.business, "/cashflow/trade-names"),
}

/** What the address that opened the page asked for. */
class Query(private val values: Map<String, String?> = emptyMap()) {
    operator fun get(name: String): String? = values[name]?.takeIf(String::isNotEmpty)
    fun id(name: String): Long? = get(name)?.toLongOrNull()
    fun has(name: String) = get(name) in setOf("1", "true")
}

/** Switches to another part of cashflow without leaving the page. */
val LocalSection = staticCompositionLocalOf<(Section) -> Unit> { {} }

/** The six parts of cashflow. They keep their place and filters while another one is shown. */
@Composable
fun CashflowHome(start: Section, query: Query = Query()) = SbTheme(FinPalette) {
    var section by rememberSaveable { mutableStateOf(start) }
    val places = rememberSaveableStateHolder()
    KeepNumbersFree()
    BackHandler(section != start) { section = start }
    CompositionLocalProvider(LocalSection provides { section = it }) {
        Box(Modifier.fillMaxSize()) {
            places.SaveableStateProvider(section.name) {
                val asked = if (section == start) query else Query()
                when (section) {
                    Section.Overview -> OverviewScreen(asked)
                    Section.Invoices -> InvoicesScreen(asked)
                    Section.Expenses -> ExpensesScreen(asked)
                    Section.Clients -> ClientsScreen(asked)
                    Section.Projects -> ProjectsScreen(asked)
                    Section.Business -> BusinessScreen()
                }
            }
            CashflowNav(section, Modifier.align(Alignment.BottomCenter)) { section = it }
        }
    }
}
