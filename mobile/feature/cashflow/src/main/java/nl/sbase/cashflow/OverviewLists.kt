package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import kotlin.Int
import kotlin.String
import kotlin.math.round
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.tap

/** What still has to be paid, the longest overdue first, and what still has to be sent. */
@Composable
internal fun ToReceive(invoices: List<InvoiceRow>, hidesDrafts: Boolean, modifier: Modifier) {
    val navigate = LocalNavigate.current
    val openInvoice = rememberOpenInvoice()
    val open = remember(invoices) { openInvoices(invoices) }
    val drafts = invoices.count { it.status == Status.DRAFT }
    val nothingSent = invoices.size == drafts
    Titled(t("cashflow.toReceive"), modifier, if (open.isEmpty()) null else euro(totalOf(open))) {
        Group {
            if (open.isEmpty()) Row(
                Modifier.fillMaxWidth().background(rowFill()).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                RowIcon(Looks.status(if (nothingSent) Status.DRAFT else Status.PAID))
                Text(
                    t(if (invoices.isEmpty()) "cashflow.noInvoicesYet" else if (nothingSent) "cashflow.nothingSent" else "cashflow.allPaid"),
                    style = Sb.type.text.copy(fontSize = 14.sp), color = Sb.colors.subtle,
                )
            }
            open.take(3).forEachIndexed { index, row -> InvoiceItem(row, Modifier.rowComesIn(index), RowDate.Due) { openInvoice(row) } }
            if (open.size > 3) LinkRow(t("cashflow.showAllOpen"), detail = open.size.toString()) { navigate("/cashflow/invoices?status=open") }
            if (drafts > 0 && !hidesDrafts) LinkRow(
                count("cashflow.draftCount", drafts), detail = if (nothingSent) null else t("cashflow.notSentYet"), look = Looks.status(Status.DRAFT),
            ) { navigate("/cashflow/invoices?status=draft") }
        }
    }
}

/** Who brought in the most in the chosen year, with their part of all of it. A year to come has what is planned instead. */
@Composable
internal fun TopClients(clients: List<Client>, year: Int, modifier: Modifier, onAll: () -> Unit) {
    val navigate = LocalNavigate.current
    val (isPlanned, amounts) = remember(clients, year) { broughtIn(clients, year) }
    if (amounts.isEmpty()) return
    val all = sumAmounts(amounts.map { it.second })
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface).padding(16.dp), Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(Looks.clients)
            CapsTitle(t(if (isPlanned) "cashflow.plannedPerClient" else "cashflow.topClients"), Modifier.weight(1f))
            TextAction(t("cashflow.allClients"), Lucide.ChevronRight, Modifier.offset(x = 8.dp), after = true, onClick = onAll)
        }
        amounts.take(4).forEachIndexed { index, (client, amount) ->
            val share = Math.round(amount / all * 100).toInt()
            Row(
                Modifier.rowComesIn(index).fillMaxWidth().tap(shape = RoundedCornerShape(14.dp), scale = 0.96f) { navigate("/cashflow/clients?client=${client.id}") }.heightIn(min = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                ClientAvatar(client.id, client.name)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            client.name, Modifier.weight(1f).alignByBaseline(), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(euro(amount), Modifier.alignByBaseline(), style = figures(14))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ShareBar(share / 100f, if (isPlanned) Hue.Cyan.color else INCOME, Modifier.weight(1f))
                        Text("$share%", style = Sb.type.label.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"), color = Sb.colors.muted)
                    }
                }
            }
        }
    }
}

/** What a first invoice needs, in the order that saves the most typing. */
@Composable
internal fun FirstSteps(hasName: Boolean, hasKor: Boolean, hasClient: Boolean) {
    val navigate = LocalNavigate.current
    val goTo = LocalSection.current
    val notices = LocalNotices.current
    var adding by rememberSaveable { mutableStateOf("") }
    val steps = listOf(
        Triple("tradeName", Looks.business, hasName), Triple("kor", Looks.kor, hasKor), Triple("client", Looks.clients, hasClient), Triple("invoice", Looks.invoices, false),
    )
    val next = steps.firstOrNull { !it.third }?.first
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.part(0).padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(t("cashflow.welcomeTitle"), Modifier.semantics { heading() }, style = Sb.type.sheet.copy(fontSize = 20.sp, lineHeight = 1.25.em), color = FinColors.strong)
            Text(t("cashflow.welcomeText"), style = Sb.type.text, color = Sb.colors.subtle)
        }
        Group(Modifier.part(1)) {
            steps.forEachIndexed { index, (step, look, done) ->
                Row(
                    Modifier.rowComesIn(index).rowTap(!done) {
                        when (step) {
                            "kor" -> goTo(Section.Business)
                            "invoice" -> navigate("/cashflow/invoices/new")
                            else -> adding = step
                        }
                    }.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    key(done) { IconTile(if (done) Look(Lucide.Check, Hue.Green) else look, if (done) Modifier.comesIn(Entrance.Popped) else Modifier, solid = step == next) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(t("cashflow.step.$step"), style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), color = if (done) Sb.colors.muted else Sb.colors.text)
                        Hint(t(if (done) "cashflow.step.done" else "cashflow.step.${step}Text"))
                    }
                    if (!done) Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = Sb.colors.muted)
                }
            }
        }
    }
    val added = { name: String ->
        adding = ""
        notices.say(t("cashflow.toast.added", "name" to name))
    }
    if (adding == "tradeName") TradeNameSheet(null, { adding = "" }) { added(it.displayName) }
    if (adding == "client") ClientSheet(null, { adding = "" }) { added(it.name) }
}
