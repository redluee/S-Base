package nl.sbase.finance

import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import kotlin.Unit
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.tap

@Composable
internal fun AccountsTab(scene: Scene, padding: PaddingValues) {
    val book = scene.book ?: return
    val report by scene.rememberReport(Period.initial(scene.today))
    val month = report ?: return
    val cards = remember(scene.data, month) { accountCards(scene.data, month) }
    // Archived accounts count as well: their money is part of the total on the first tab.
    val total = month.closing ?: cards.mapNotNull { it.balanceCents }.takeIf { it.isNotEmpty() }?.sum()
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val label = Days.monthName(scene.today).replaceFirstChar(Char::uppercase)
    LazyVerticalStaggeredGrid(
        StaggeredGridCells.Adaptive(300.dp), Modifier.fillMaxSize(), contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalItemSpacing = 12.dp,
    ) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Eyebrow(t("finance.accounts.total"))
                Figure(Money.exact(total), Num.total, Modifier.fillMaxWidth())
            }
        }
        items(cards, { it.account.id }) { AccountCardView(scene, book, it, label) { editing = it.account.id } }
        item(span = StaggeredGridItemSpan.FullLine) {
            Text(t("finance.accounts.transfersNote"), Modifier.padding(top = 8.dp), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
    editing?.let { id -> scene.data.accounts.firstOrNull { it.id == id }?.let { AccountEditor(it) { editing = null } } }
}

/** Shrinks to [from] and comes back when [trigger] changes, not when it first appears. */
@Composable
internal fun Modifier.popOn(trigger: Any, from: Float, millis: Int, easing: Easing): Modifier {
    val calm = Sb.reducedMotion
    val size = remember { Animatable(1f) }
    val before = remember { mutableStateOf(trigger) }
    LaunchedEffect(trigger) {
        if (before.value == trigger || calm) return@LaunchedEffect
        before.value = trigger
        size.snapTo(from)
        size.animateTo(1f, tween(millis, easing = easing))
    }
    return graphicsLayer {
        scaleX = size.value
        scaleY = size.value
    }
}

private val GhostPop = CubicBezierEasing(0.34f, 1.5f, 0.64f, 1f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountCardView(scene: Scene, book: Book, card: AccountCard, month: String, onEdit: () -> Unit) {
    var open by rememberSaveable(card.account.id) { mutableStateOf(false) }
    val account = card.account
    val look = appearanceOf(account)
    val name = scene.nameOf(account)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface)) {
        if (!open) AccountGlyph(
            look, Modifier.matchParentSize().wrapContentSize(Alignment.BottomEnd, unbounded = true).offset(14.dp, 18.dp).size(132.dp).popOn(look, 0.8f, 560, GhostPop),
            back = 0.04f, front = 0.07f,
        )
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            CardHead(card, look, name, onEdit)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Eyebrow(t("finance.accounts.balance"), small = true)
                Figure(Money.exact(card.balanceCents), Num.figure, Modifier.fillMaxWidth(), if (card.balanceCents == null) Sb.colors.muted else FinColors.strong)
                if (card.lastDate != null) Text(t("finance.accounts.updated", "date" to Days.full(card.lastDate)), style = Say.meta, color = Sb.colors.muted)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(t("finance.accounts.monthIn", "month" to month, "amount" to Money.signed(card.flow.incomeCents)), style = Say.meta, color = Sb.colors.subtle)
                Text(t("finance.accounts.monthOut", "amount" to Money.outgoing(card.flow.spendingCents)), style = Say.meta, color = Sb.colors.subtle)
            }
            Column(Modifier.layout { content, room ->
                val extra = 8.dp.roundToPx()
                val placed = content.measure(room.offset(horizontal = 2 * extra))
                layout(placed.width - 2 * extra, placed.height) { placed.place(-extra, 0) }
            }) {
                Divider()
                Row(
                    Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp).fillMaxWidth()
                        .tap(label = t(if (open) "finance.accounts.hideHistoryLabel" else "finance.accounts.showHistoryLabel", "name" to name), shape = RoundedCornerShape(7.dp)) { open = !open }
                        .heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("finance.accounts.showHistory"), Modifier.weight(1f), style = Say.meta.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.subtle)
                    Turning(open, 14.dp, Sb.colors.subtle, 300, Motion.FinOut)
                }
                if (open) Box(Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) { History(scene, book, account.id, name) }
            }
        }
    }
}

@Composable
private fun CardHead(card: AccountCard, look: Appearance, name: String, onEdit: () -> Unit) {
    val account = card.account
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        val source = remember { MutableInteractionSource() }
        val edge = Sb.colors.surface
        Box(
            Modifier.size(52.dp).then(
                if (!card.tracked) Modifier
                else Modifier.pressable(source).clickable(source, null, role = Role.Button, onClick = onEdit).semantics { contentDescription = t("finance.accounts.editIcon", "name" to name) },
            ).background(Fin.account(look.color).copy(alpha = 0.14f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AccountGlyph(look, Modifier.size(30.dp))
            if (card.tracked) Box(
                Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).requiredSize(18.dp).drawBehind { drawCircle(edge, size.minDimension / 2 + 3.dp.toPx()) }
                    .background(Sb.colors.text, CircleShape),
                contentAlignment = Alignment.Center,
            ) { LineIcon(Lines.PENCIL, Sb.colors.background, Modifier.size(9.dp), 3f) }
        }
        Column(
            Modifier.weight(1f).then(
                if (card.tracked) Modifier.tap(label = t("finance.accounts.editName", "name" to name), shape = RoundedCornerShape(7.dp), onTap = onEdit) else Modifier,
            ).heightIn(min = 44.dp).padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(name, style = Say.name.copy(fontSize = 16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    if (card.tracked) t("finance.${account.type}") else t("finance.accounts.untracked"), account.bank,
                    if (account.archived) t("finance.archived") else null,
                ).joinToString(" · "),
                style = Say.meta, color = Sb.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun History(scene: Scene, book: Book, id: Long, name: String) {
    val series = remember(book, id) { accountSeries(book.history, id) }
    if (series == null) return Text(t("finance.accounts.historyEmpty"), Modifier.padding(bottom = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
    BalanceChart(
        series.second, series.first, Days.full(series.first), Days.full(book.history.end), label = t("finance.chart.labelFor", "account" to name), onCard = true,
        rowsOn = { day -> book.between(day, day).filter { it.accountId == id } },
    )
}
