package nl.sbase.finance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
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
                val style = Sb.type.number.copy(fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                if (total == null) Figure(Money.NONE, style) else CountingFigure(total, style, Modifier.fillMaxWidth())
            }
        }
        items(cards, { it.account.id }) { AccountCardView(scene, book, it, label) { editing = it.account.id } }
        item(span = StaggeredGridItemSpan.FullLine) {
            Text(t("finance.accounts.transfersNote"), Modifier.padding(top = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
    editing?.let { id -> scene.data.accounts.firstOrNull { it.id == id }?.let { AccountEditor(it) { editing = null } } }
}

@Composable
private fun AccountCardView(scene: Scene, book: Book, card: AccountCard, month: String, onEdit: () -> Unit) {
    var open by rememberSaveable(card.account.id) { mutableStateOf(false) }
    val account = card.account
    val look = appearanceOf(account)
    val name = scene.nameOf(account)
    val tint = Fin.account(look.color)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface)) {
        if (!open) AccountGlyph(look, Modifier.matchParentSize().wrapContentSize(Alignment.BottomEnd, unbounded = true).offset(16.dp, 20.dp).size(132.dp), back = 0.07f, front = 0.12f)
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                Modifier.fillMaxWidth().then(
                    if (card.tracked) Modifier.tap(label = t("finance.accounts.editTitle", "name" to name), shape = RoundedCornerShape(18.dp), onTap = onEdit) else Modifier,
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(56.dp)) {
                    Box(Modifier.align(Alignment.BottomStart).size(52.dp).background(tint.copy(alpha = 0.14f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        AccountGlyph(look, Modifier.size(30.dp))
                    }
                    if (card.tracked) Box(
                        Modifier.align(Alignment.TopEnd).size(22.dp).background(Sb.colors.surface, CircleShape).padding(2.dp).background(Sb.colors.text, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Lucide.Pencil, null, Modifier.size(10.dp), tint = Sb.colors.background) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(name, style = Sb.type.heading.copy(fontSize = 18.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(
                            if (card.tracked) t("finance.${account.type}") else t("finance.accounts.untracked"), account.bank,
                            if (account.archived) t("finance.archived") else null,
                        ).joinToString(" · "),
                        style = Sb.type.small, color = Sb.colors.muted,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Figure(
                    Money.exact(card.balanceCents), Sb.type.number.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
                    Modifier.fillMaxWidth().semantics { contentDescription = "${t("finance.accounts.balance")} ${Money.exact(card.balanceCents)}" },
                )
                if (card.lastDate != null) Text(t("finance.accounts.updated", "date" to Days.full(card.lastDate)), style = Sb.type.small, color = Sb.colors.muted)
                Text(
                    "${t("finance.accounts.monthIn", "month" to month, "amount" to Money.signed(card.flow.incomeCents))} · ${t("finance.accounts.monthOut", "amount" to Money.outgoing(card.flow.spendingCents))}",
                    style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = Fin.soft,
                )
            }
            Column {
                Row(
                    Modifier.fillMaxWidth().tap(label = t(if (open) "finance.accounts.hideHistoryLabel" else "finance.accounts.showHistoryLabel", "name" to name)) { open = !open }
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(t("finance.accounts.showHistory"), style = Sb.type.label.copy(fontWeight = FontWeight.SemiBold), color = Fin.soft)
                    Icon(Lucide.ChevronDown, null, Modifier.size(18.dp).rotate(if (open) 180f else 0f), tint = Sb.colors.muted)
                }
                AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    val series = remember(book, account.id) { accountSeries(book.history, account.id) }
                    Box(Modifier.padding(bottom = 10.dp)) {
                        if (series == null) Text(t("finance.accounts.historyEmpty"), style = Sb.type.small, color = Sb.colors.muted)
                        else {
                            val (start, end) = edgeLabels(PeriodMode.All, series.first, book.history.end, scene.today)
                            BalanceChart(
                                series.second, series.first, start, end, label = t("finance.chart.labelFor", "account" to name),
                                rowsOn = { day -> book.between(day, day).filter { it.accountId == account.id } },
                            )
                        }
                    }
                }
            }
        }
    }
}
