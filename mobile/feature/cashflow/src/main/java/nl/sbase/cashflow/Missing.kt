package nl.sbase.cashflow

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import kotlin.String
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberDoc

/** One thing to deal with: what is wrong, one short sentence each, and what a tap does about it. [isClear]: what is wrong says that already. */
class Problem(val texts: List<String>, val action: String? = null, val isClear: Boolean = false, val onOpen: (() -> Unit)? = null)

/**
 * What is still missing on an invoice before it can go to a client, one row for each place where that is filled in.
 * The details of the client and the sender are filled in right here.
 */
@Composable
fun MissingList(
    warnings: List<Warning>, invoice: Invoice, modifier: Modifier = Modifier, before: List<Problem> = emptyList(), onEdit: (() -> Unit)? = null,
) {
    val navigate = LocalNavigate.current
    val notices = LocalNotices.current
    val clients by rememberDoc(CashflowDocs.clients)
    val names by rememberDoc(CashflowDocs.tradeNames)
    var filling by rememberSaveable { mutableStateOf<Where?>(null) }
    val client = clients.data.orEmpty().byId(invoice.clientId, Client::id)
    val name = names.data.orEmpty().byId(invoice.tradeNameId, TradeName::id)
    val rows = before + warnings.groupBy { it.where }.map { (where, list) ->
        when (where) {
            Where.Invoice -> Problem(list.map { it.text }, t("cashflow.completeInvoice"), true, onEdit ?: { navigate("/cashflow/invoices/new?edit=${invoice.id}") })
            Where.Sender -> Problem(list.map { it.text }, t("cashflow.completeTradeName"), true, { filling = where })
            Where.Client -> Problem(list.map { it.text }, t("cashflow.completeClient"), true, { filling = where })
        }
    }
    if (rows.isNotEmpty()) Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) { for (row in rows) ProblemRow(row) }
    val saved = { text: String ->
        filling = null
        notices.say(t("cashflow.toast.saved", "name" to text))
    }
    if (filling == Where.Client && client != null) ClientSheet(client, { filling = null }) { saved(it.name) }
    if (filling == Where.Sender && name != null) TradeNameSheet(name, { filling = null }) { saved(it.displayName) }
}

@Composable
private fun ProblemRow(problem: Problem) {
    val style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 1.43.em)
    val source = remember { MutableInteractionSource() }
    val held by source.collectIsPressedAsState()
    val fill by animateColorAsState(if (held) FinColors.dangerRaised else Sb.colors.dangerSurface, tween(150, easing = Motion.InOut), label = "row")
    Row(
        Modifier.fillMaxWidth().background(fill).then(problem.onOpen?.let { Modifier.clickable(source, null, onClickLabel = problem.action, role = Role.Button, onClick = it) } ?: Modifier)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.align(Alignment.Top).padding(top = 6.dp).size(8.dp).background(Sb.colors.danger, CircleShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (text in problem.texts) Text(text, style = style, color = FinColors.dangerText)
            if (problem.action != null && !problem.isClear) Text(problem.action, style = style.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.danger)
        }
        if (problem.onOpen != null) Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = Sb.colors.danger)
    }
}
