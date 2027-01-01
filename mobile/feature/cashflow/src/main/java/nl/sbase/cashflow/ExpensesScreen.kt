package nl.sbase.cashflow

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap

@Composable
fun ExpensesScreen(query: Query, bar: @Composable () -> Unit) {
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

    SectionScreen(t("Uitgaven"), bar, state, listOf(CashflowDocs.expenses, CashflowDocs.tradeNames), t("Nieuwe uitgave"), { form = 0 }, spacing = 0.dp) { all ->
        if (all.isEmpty()) return@SectionScreen item { EmptyState(t("cashflow.noExpensesTitle"), text = t("cashflow.noExpensesText"), icon = Looks.expenses.icon) }
        item("find") {
            ListToolbar(
                filters.query, { filters = filters.copy(query = it) }, t("cashflow.searchExpenses"), all.size,
                expenseChoices(all, categories, names.data.orEmpty(), filters, year, usualYear) { filters = it }, { filters = ExpenseFilters() },
                count("cashflow.expenseCount", found.size), Modifier.padding(bottom = 10.dp),
            )
        }
        item("spent") {
            Spent(totalLabel(filters, year), sumAmounts(found.map { it.amount }), remember(inScope) { byCategory(inScope) }, filters.category, lookOf) {
                filters = filters.copy(category = it)
            }
        }
        if (found.isEmpty()) item {
            val onlySearched = filters.copy(query = "") == ExpenseFilters()
            NoMatch(onlySearched) { filters = if (onlySearched) filters.copy(query = "") else ExpenseFilters() }
        }
        for (month in months) {
            item("month-${month.key}") { GroupTitle(monthText(month.key), Modifier.padding(top = 14.dp, bottom = 8.dp), euro(month.total)) }
            itemsIndexed(month.expenses, { _, expense -> expense.id }) { index, expense ->
                SwipeRow(
                    Modifier.animateItem().groupRow(index, month.expenses.size), radius = 0.dp,
                    toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("Verwijderen")) { remove(expense) },
                ) {
                    ListRow(
                        expense.description, expenseLine(expense), Modifier.background(Sb.colors.surface), value = euro(expense.amount),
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

/** What was spent and what the money went to. A tap on a category shows only its expenses, a second tap all of them again. */
@Composable
private fun Spent(label: String, total: Double, groups: List<ExpenseGroup>, chosen: String, lookOf: (String) -> Look, onChoose: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    val positive = groups.filter { it.total > 0 }
    val highest = positive.maxOfOrNull { it.total } ?: 0.0
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Hue.Violet.color.copy(alpha = 0.12f)).padding(8.dp)) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = Sb.type.label, color = Sb.colors.subtle)
            Amount(total, style = Sb.type.figure.copy(fontSize = 30.sp), color = STRONG)
        }
        if (positive.isNotEmpty()) Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp).fillMaxWidth().height(12.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (group in positive) {
                val alpha by animateFloatAsState(if (chosen.isEmpty() || group.key == chosen) 1f else 0.25f, label = "part")
                Box(Modifier.weight(group.total.toFloat()).fillMaxHeight().background(lookOf(group.key).hue.color.copy(alpha = alpha)))
            }
        }
        if (groups.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().tap { open = !open }.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t("cashflow.perCategory"), Modifier.weight(1f), style = Sb.type.label)
                Icon(Lucide.ChevronDown, null, Modifier.size(18.dp).rotate(turn), tint = Sb.colors.muted)
            }
            AnimatedVisibility(open) {
                Column {
                    for (group in groups) {
                        val active = group.key == chosen
                        val look = lookOf(group.key)
                        Row(
                            Modifier.fillMaxWidth().tap { onChoose(if (active) "" else group.key) }
                                .background(if (active) Sb.colors.text.copy(alpha = 0.08f) else androidx.compose.ui.graphics.Color.Transparent)
                                .semantics { selected = active }.heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RowIcon(look)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(group.key, Modifier.weight(1f), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(euro(group.total), style = Sb.type.number)
                                }
                                ProgressBar(if (highest > 0) (group.total / highest).coerceIn(0.0, 1.0).toFloat() else 0f, Modifier.fillMaxWidth().height(6.dp), color = look.hue.color)
                            }
                        }
                    }
                }
            }
        }
    }
}
