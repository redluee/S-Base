package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap

private val DANGER_INK = Color(0xFFF2D4CF)

/** One thing to deal with: what is wrong, one short sentence each, and what a tap does about it. */
class Problem(val texts: List<String>, val action: String? = null, val onOpen: (() -> Unit)? = null)

/**
 * What is still missing on an invoice before it can go to a client, one row for each place where that is filled in.
 * The details of the client and the sender are filled in right here.
 */
@Composable
fun MissingList(warnings: List<Warning>, invoice: Invoice, before: List<Problem> = emptyList(), onEdit: (() -> Unit)? = null) {
    val navigate = LocalNavigate.current
    val notices = LocalNotices.current
    val clients by rememberDoc(CashflowDocs.clients)
    val names by rememberDoc(CashflowDocs.tradeNames)
    var filling by rememberSaveable { mutableStateOf<Where?>(null) }
    val client = clients.data.orEmpty().byId(invoice.clientId, Client::id)
    val name = names.data.orEmpty().byId(invoice.tradeNameId, TradeName::id)
    val rows = before + warnings.groupBy { it.where }.map { (where, list) ->
        when (where) {
            Where.Invoice -> Problem(list.map { it.text }, t("cashflow.completeInvoice"), onEdit ?: { navigate("/cashflow/invoices/new?edit=${invoice.id}") })
            Where.Sender -> Problem(list.map { it.text }, t("cashflow.completeTradeName"), { filling = where })
            Where.Client -> Problem(list.map { it.text }, t("cashflow.completeClient"), { filling = where })
        }
    }
    if (rows.isNotEmpty()) Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Sb.colors.dangerSurface),
    ) {
        for (row in rows) Row(
            Modifier.fillMaxWidth().then(row.onOpen?.let { Modifier.tap(shape = RoundedCornerShape(0.dp), onTap = it) } ?: Modifier)
                .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.CircleAlert, null, Modifier.size(20.dp), tint = Sb.colors.danger)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (text in row.texts) Text(text, style = Sb.type.small, color = DANGER_INK)
                if (row.action != null) Text(row.action, style = Sb.type.label, color = Sb.colors.danger)
            }
            if (row.onOpen != null) Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = Sb.colors.danger)
        }
    }
    val saved = { text: String ->
        filling = null
        notices.say(t("cashflow.toast.saved", "name" to text))
    }
    if (filling == Where.Client && client != null) ClientSheet(client, { filling = null }) { saved(it.name) }
    if (filling == Where.Sender && name != null) TradeNameSheet(name, { filling = null }) { saved(it.displayName) }
}
