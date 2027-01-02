package nl.sbase.finance

import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.error
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.Unit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.sbase.core.text.t
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap

/** How a month stands against the budget. */
@Immutable
internal data class BudgetSum(val limit: Long, val spent: Long) {
    val left get() = limit - spent
}

/** [rows] is null when only the server knows them; [sum] is null when it is not on the phone. */
@Immutable
internal data class MonthSpent(val sum: BudgetSum?, val rows: List<Transaction>?)

/** The running month is counted on the phone; how earlier ones ended, only the server knows. */
@Composable
internal fun rememberBudget(scene: Scene, book: Book, report: Report): MonthSpent? {
    val limit = scene.data.monthlyBudgetCents ?: return null
    val isCurrent = report.start.withDayOfMonth(1) == scene.today.withDayOfMonth(1)
    if (!isCurrent) {
        val state by rememberDoc(FinanceDocs.month(report.end))
        val budget = state.data?.budget
        return when {
            budget != null -> MonthSpent(BudgetSum(limit, budget.spendingCents), null)
            state.error?.isOffline == true -> MonthSpent(null, null)
            else -> null
        }
    }
    val subscriptions = scene.subscriptions ?: return null
    val rows by produceState<List<Transaction>?>(null, book, subscriptions, report.end) {
        value = withContext(Dispatchers.Default) { book.budgetRows(report.start, report.end, subscriptions) }
    }
    return rows?.let { list -> MonthSpent(BudgetSum(limit, list.sumOf { -it.amountCents }), list) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BudgetCard(budget: MonthSpent, report: Report, today: LocalDate) {
    val sum = budget.sum ?: return NoticeRow(t("finance.overview.budgetOffline"))
    var open by rememberSaveable { mutableStateOf(false) }
    val part = if (sum.limit <= 0) (if (sum.spent > 0) 1f else 0f) else (sum.spent.toFloat() / sum.limit).coerceIn(0f, 1f)
    val calm = Sb.reducedMotion
    val width = remember { Animatable(0f) }
    LaunchedEffect(part) { if (calm) width.snapTo(part) else width.animateTo(part, tween(TWEEN_MS, easing = EaseBack)) }
    val month = report.start.withDayOfMonth(1)
    val title = t("finance.budget.transactions", "month" to Days.month(month))
    Box(Modifier.fillMaxWidth().tap(label = title, shape = RoundedCornerShape(Sb.colors.cardRadius)) { open = true }.background(Fin.budget)) {
        val accent = Sb.colors.accent
        Canvas(Modifier.matchParentSize()) {
            val right = size.width + 36.dp.toPx()
            val bottom = size.height + 40.dp.toPx()
            drawPath(
                Path().apply {
                    moveTo(right - 95.dp.toPx(), bottom - 170.dp.toPx())
                    lineTo(right, bottom)
                    lineTo(right - 190.dp.toPx(), bottom)
                    close()
                },
                accent.copy(alpha = 0.14f),
            )
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Eyebrow(t(if (sum.left < 0) "finance.overview.budgetOverBy" else "finance.overview.budgetRemaining"), color = Fin.budgetLabel)
                CountingFigure(rememberTween(sum.left), Num.figure, Modifier.fillMaxWidth(), format = Money::plain)
            }
            Canvas(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(Fin.budgetTrack)) {
                drawRoundRect(accent, size = Size(size.width * width.value.coerceAtLeast(0f), size.height), cornerRadius = CornerRadius(size.height / 2))
            }
            val left = budgetDaysLeft(month, today)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("finance.budget.summary", "spent" to Money.plain(sum.spent), "limit" to Money.plain(sum.limit)), Modifier.padding(end = 12.dp), style = Say.meta, color = Fin.budgetNote)
                Text(
                    when (left) {
                        null -> t("finance.overview.monthClosed")
                        0 -> t("finance.overview.lastDay")
                        1 -> t("finance.overview.dayLeft")
                        else -> t("finance.overview.daysLeft", "count" to left)
                    },
                    style = Say.meta, color = Fin.budgetNote,
                )
            }
        }
    }
    if (open) SbSheet(
        { open = false }, title = title, caption = t("finance.overview.budgetCaption"), scrolls = false,
        icon = { Glyph(Shapes.triangle, Sb.colors.accent, Modifier.size(28.dp)) },
    ) { if (budget.rows != null) Rows(budget.rows, null) else ServerRows(report.end) }
}

@Composable
private fun Rows(rows: List<Transaction>, more: (@Composable () -> Unit)?) {
    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (rows.isEmpty()) item { EmptyNote(t("finance.overview.budgetEmpty")) }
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
        first.data == null -> RowsSkeleton(4, 60.dp)
        else -> Rows(rows, if (rows.size < first.data!!.total) ({
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                SbButton(t("finance.overview.loadMore"), { pages++ }, compact = true, busy = lists.last().isLoading)
            }
        }) else null)
    }
}
