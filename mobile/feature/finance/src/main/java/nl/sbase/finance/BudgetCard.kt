package nl.sbase.finance

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap

/** What is left of the budget. The running month is counted on the phone; how earlier ones ended, only the server knows. */
@Composable
internal fun BudgetCard(scene: Scene, book: Book, report: Report) {
    val limit = scene.data.monthlyBudgetCents ?: return
    val isCurrent = report.start.withDayOfMonth(1) == scene.today.withDayOfMonth(1)
    if (isCurrent) {
        val subscriptions = scene.subscriptions ?: return
        val rows by produceState<List<Transaction>?>(null, book, subscriptions, report.end) {
            value = withContext(Dispatchers.Default) { book.budgetRows(report.start, report.end, subscriptions) }
        }
        rows?.let { list -> Card(limit, list.sumOf { -it.amountCents }, report.start, scene.today) { Rows(list, null) } }
    } else {
        val state by rememberDoc(FinanceDocs.month(report.end))
        val budget = state.data?.budget
        when {
            budget != null -> Card(limit, budget.spendingCents, report.start, scene.today) { ServerRows(report.end) }
            state.error?.isOffline == true -> NoticeRow(t("finance.overview.budgetOffline"))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Card(limit: Long, spent: Long, month: LocalDate, today: LocalDate, rows: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val remaining = limit - spent
    val part by animateFloatAsState(if (limit <= 0) (if (spent > 0) 1f else 0f) else (spent.toFloat() / limit).coerceIn(0f, 1f), spring(0.7f, 120f), label = "budget")
    val title = t("finance.budget.transactions", "month" to Days.month(month))
    Box(
        Modifier.fillMaxWidth().tap(label = title, shape = RoundedCornerShape(Sb.colors.cardRadius)) { open = true }.background(Fin.budget),
    ) {
        Ghost(Shapes.triangle, Sb.colors.accent.copy(alpha = 0.14f), 200.dp, Alignment.BottomEnd, 40.dp, 46.dp)
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Eyebrow(t(if (remaining < 0) "finance.overview.budgetOverBy" else "finance.overview.budgetRemaining"), color = Fin.budgetLabel)
                CountingFigure(remaining, Sb.type.number.copy(fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp), Modifier.fillMaxWidth(), format = Money::plain)
            }
            Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(Fin.budgetTrack)) {
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight().graphicsLayer { translationX = -size.width * (1 - part) }
                        .background(if (remaining < 0) Sb.colors.danger else Sb.colors.accent, CircleShape),
                )
            }
            val left = budgetDaysLeft(month, today)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(t("finance.budget.summary", "spent" to Money.plain(spent), "limit" to Money.plain(limit)), style = Sb.type.small, color = Fin.budgetNote)
                Text(
                    when (left) {
                        null -> t("finance.overview.monthClosed")
                        0 -> t("finance.overview.lastDay")
                        1 -> t("finance.overview.dayLeft")
                        else -> t("finance.overview.daysLeft", "count" to left)
                    },
                    style = Sb.type.small, color = Fin.budgetNote,
                )
            }
        }
    }
    if (open) SbSheet({ open = false }, title = title, scrolls = false) { rows() }
}

@Composable
private fun Rows(rows: List<Transaction>, more: (@Composable () -> Unit)?) {
    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item { Text(t("finance.overview.budgetCaption"), Modifier.padding(bottom = 12.dp), style = Sb.type.small, color = Sb.colors.muted) }
        if (rows.isEmpty()) item { Hint(t("finance.overview.budgetEmpty")) }
        items(rows, { it.id }) { row ->
            PlainRow(
                row.name.ifBlank { row.description }, Days.full(row.date), Money.outgoing(row.amountCents),
                groupShape(row === rows.first(), row === rows.last()),
            )
        }
        if (more != null) item { more() }
    }
}

@Composable
private fun ServerRows(end: LocalDate) {
    val actions = rememberActions()
    var pages by remember(end) { mutableIntStateOf(1) }
    val lists = (1..pages).map { rememberDoc(FinanceDocs.budgetRows(end, it)).value }
    val first = lists.first()
    val rows = lists.flatMap { it.data?.entries.orEmpty() }
    when {
        first.data == null && first.error != null -> FailureState(first.error, { actions.refresh(FinanceDocs.budgetRows(end, 1)) })
        first.data == null -> ListSkeleton(4, 60.dp)
        else -> Rows(rows, if (rows.size < first.data!!.total) ({
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                SbButton(t("finance.overview.loadMore"), { pages++ }, kind = ButtonKind.Outline, busy = lists.last().isLoading)
            }
        }) else null)
    }
}
