package nl.sbase.cashflow

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.error
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlin.Long
import kotlin.String
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.serialization.serializer
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc

@Composable
fun ExpensesScreen(query: Query) {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val actions = rememberActions()
    val state by rememberDoc(CashflowDocs.expenses)
    val names by rememberDoc(CashflowDocs.tradeNames)
    var filters by rememberSaveable(stateSaver = filterSaver) {
        mutableStateOf(
            ExpenseFilters(query["q"].orEmpty(), query["year"].orEmpty(), query["category"].orEmpty(), query["tradeNameId"].orEmpty(), query["receipt"].orEmpty()),
        )
    }
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    var form by rememberSaveable { mutableStateOf(query.id("edit") ?: if (query.has("new")) 0L else null) }
    var shared by rememberSaveable(stateSaver = saver(ContractHolder.serializer())) { mutableStateOf(ContractHolder()) }
    var tookShare by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val address = query["share"]
        if (address == null || tookShare) return@LaunchedEffect
        tookShare = true
        try {
            val file = core.files.take(Uri.parse(address), 2048)
            shared = ContractHolder(Attached(file.url, file.name, file))
        } catch (error: ApiException) {
            notices.error(error.message.orEmpty())
        }
        form = 0
    }

    val expenses = state.data.orEmpty()
    val usualYear = remember(state.data) { defaultYear(expenses) }
    val year = filters.year.ifEmpty { usualYear }
    val inScope = remember(state.data, filters, year) { filterExpenses(expenses, filters, year) }
    val found = remember(inScope, filters.category) { if (filters.category.isEmpty()) inScope else inScope.filter { it.kind == filters.category } }
    val months = remember(found) { byMonth(found) }
    val categories = remember(state.data) { expenses.map { it.kind }.distinct().sortedWith(byDutchName) }
    val lookOf = remember(categories) { categoryLooks(categories) }

    fun remove(expense: Expense) {
        opened = null
        actions.submitWithUndo(CashflowChanges.deleteExpense(expense), t("cashflow.toast.deleted", "name" to expense.description)) {
            CashflowChanges.saveExpense(expense.copy(id = newRowId()), null)
        }
    }

    SectionScreen(t("Uitgaven"), state, listOf(CashflowDocs.expenses, CashflowDocs.tradeNames), t("Nieuwe uitgave"), { form = 0 }, spacing = 0.dp) { all ->
        if (all.isEmpty()) return@SectionScreen item { Nothing(t("cashflow.noExpensesTitle"), t("cashflow.noExpensesText"), Looks.expenses, Modifier.part(0)) }
        item("find") {
            ListToolbar(
                filters.query, { filters = filters.copy(query = it) }, t("cashflow.searchExpenses"), all.size,
                expenseChoices(all, categories, names.data.orEmpty(), filters, year, usualYear) { filters = it }, { filters = ExpenseFilters() },
                count("cashflow.expenseCount", found.size), Modifier.part(0),
            )
        }
        item("spent") {
            Spent(totalLabel(filters, year), sumAmounts(found.map { it.amount }), remember(inScope) { byCategory(inScope) }, filters.category, lookOf, Modifier.part(1).padding(top = 16.dp)) {
                filters = filters.copy(category = it)
            }
        }
        if (found.isEmpty()) item("nothing") {
            val onlySearched = filters.copy(query = "") == ExpenseFilters()
            NoMatch(onlySearched, Modifier.part(2)) { filters = if (onlySearched) filters.copy(query = "") else ExpenseFilters() }
        }
        for (month in months) {
            item("month-${month.key}") { GroupTitle(monthText(month.key), slides().part(2).padding(top = 22.dp, bottom = 8.dp), euro(month.total)) }
            itemsIndexed(month.expenses, { _, expense -> expense.id }) { index, expense ->
                SwipeRow(
                    slides().rowComesIn(index).groupRow(index, month.expenses.size), radius = 0.dp,
                    toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("Verwijderen")) { remove(expense) },
                ) {
                    ListRow(
                        expense.description, expenseLine(expense), value = euro(expense.amount),
                        lead = { RowIcon(lookOf(expense.kind)) },
                    ) { opened = expense.id }
                }
            }
        }
    }

    expenses.byId(opened, Expense::id)?.let { expense ->
        ExpenseRecord(expense, lookOf(expense.kind), { opened = null }, { form = expense.id }) { remove(expense) }
    }
    form?.let { id ->
        // The row to change may still be on its way when the page was opened with a link.
        if (id == 0L || state.data != null) ExpenseSheet(
            expenses.byId(id, Expense::id), categories, names.data.orEmpty(),
            {
                form = null
                shared = ContractHolder()
            },
            shared.file.takeIf { id == 0L },
        ) { saved ->
            notices.say(t(if (id == 0L) "cashflow.toast.added" else "cashflow.toast.saved", "name" to saved.description))
            form = null
            shared = ContractHolder()
            // Otherwise an expense of another year is saved out of sight.
            val itsYear = saved.day.year.toString()
            if (year != ALL_YEARS && itsYear != year) filters = filters.copy(year = itsYear)
        }
    }
}

private val filterSaver = androidx.compose.runtime.saveable.listSaver<ExpenseFilters, String>(
    { listOf(it.query, it.year, it.category, it.tradeNameId, it.receipt) },
    { (query, year, category, name, receipt) -> ExpenseFilters(query, year, category, name, receipt) },
)

/** What a row says under the name: its day and its kind. */
internal fun expenseLine(expense: Expense) = joined(dateText(expense.day, DateStyle.Day), expense.kind)

private fun expenseChoices(
    expenses: List<Expense>, categories: List<String>, names: List<TradeName>, filters: ExpenseFilters, year: String, usualYear: String,
    onChange: (ExpenseFilters) -> Unit,
): List<Choice> {
    val years = (yearsOf(expenses) + listOfNotNull(year.takeIf { it != ALL_YEARS })).distinct().sortedDescending()
    fun countOf(receipt: String) = filterExpenses(expenses, filters.copy(receipt = receipt), year).count { filters.category.isEmpty() || it.kind == filters.category }
    val receipts = listOf(WITH_RECEIPT to "cashflow.withReceipt", WITHOUT_RECEIPT to "cashflow.withoutReceipt")
    return listOfNotNull(
        Choice(
            t("Jaar"), year, listOf(Option(ALL_YEARS, t("Alle jaren"))) + years.map { Option(it, it) },
            if (year == usualYear) null else if (year == ALL_YEARS) t("Alle jaren") else year, { onChange(filters.copy(year = "")) },
        ) { onChange(filters.copy(year = if (it == usualYear) "" else it)) },
        Choice(
            t("Categorie"), filters.category, listOf(Option("", t("Alle categorieën"))) + categories.map { Option(it, it) },
            filters.category.ifEmpty { null }, { onChange(filters.copy(category = "")) },
        ) { onChange(filters.copy(category = it)) },
        if (names.size < 2 && filters.tradeNameId.isEmpty()) null else Choice(
            t("Handelsnaam"), filters.tradeNameId,
            listOf(Option("", t("Alle handelsnamen")), Option(NO_TRADE_NAME, t("cashflow.noTradeName"))) + names.map { Option(it.id.toString(), it.displayName) },
            if (filters.tradeNameId.isEmpty()) null
            else names.firstOrNull { it.id.toString() == filters.tradeNameId }?.displayName ?: t(if (filters.tradeNameId == NO_TRADE_NAME) "cashflow.noTradeName" else "Handelsnaam"),
            { onChange(filters.copy(tradeNameId = "")) },
        ) { onChange(filters.copy(tradeNameId = it)) },
        Choice(
            t("cashflow.receipt"), filters.receipt,
            listOf(Option("", t("cashflow.allReceipts"))) + receipts.map { (value, label) -> Option(value, "${t(label)} (${countOf(value)})") },
            receipts.firstOrNull { it.first == filters.receipt }?.let { t(it.second) }, { onChange(filters.copy(receipt = "")) },
        ) { onChange(filters.copy(receipt = it)) },
    )
}
