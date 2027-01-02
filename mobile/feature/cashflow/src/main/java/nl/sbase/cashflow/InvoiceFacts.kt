package nl.sbase.cashflow

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserRound
import kotlin.Long
import kotlin.String
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb

/** How the total came about: what it is without btw, and the btw per rate. Nothing when none is charged. */
@Composable
fun VatLines(groups: List<VatGroup>, net: Double) {
    if (groups.isEmpty()) return
    val rows = listOf(t("cashflow.withoutVatTotal") to net) + groups.map { group ->
        // Over which part only needs saying when it is not all of it.
        (if (group.net == net) vatName(group.rate) else t("cashflow.vatOver", "vat" to vatName(group.rate), "amount" to euro(group.net))) to group.vat
    }
    val style = Sb.type.text.copy(fontSize = 14.sp, lineHeight = 1.43.em)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((label, amount) in rows) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, Modifier.weight(1f), style = style, color = Sb.colors.muted)
            Text(euro(amount), style = style.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), color = Sb.colors.subtle)
        }
    }
}

/** Everything about an invoice that is not at the top of its page or in its lines, folded with the main value in view. */
@Composable
internal fun InvoiceFacts(invoice: Invoice, modifier: Modifier) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val navigate = LocalNavigate.current
    val mail = rememberMailTo()
    fun copy(label: String, value: String): () -> Unit = {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, value)))
            notices.say(t("common.copy.copied"))
        }
    }
    fun address(value: String?) = Fact(t("Adres"), value?.ifEmpty { null } ?: t("cashflow.missing"), value.isNullOrEmpty())
    val email = invoice.clientEmail?.ifEmpty { null }
    val iban = invoice.tradeNameIban?.ifEmpty { null }
    val name = invoice.tradeNameDisplay
    val isDueInView = isOpen(invoice.status) && invoice.paymentDueDate != null
    Group(modifier) {
        Disclosure(t("cashflow.payment"), iban ?: invoice.invoiceNumber, look = Look(Lucide.Landmark, Hue.Green)) {
            FactLines(
                listOf(
                    Fact(t("IBAN"), iban, copies = true, onClick = iban?.let { copy(t("IBAN"), it) }),
                    Fact(t("Betalingsreferentie"), invoice.invoiceNumber, copies = true, onClick = copy(t("Betalingsreferentie"), invoice.invoiceNumber)),
                ),
            )
        }
        Disclosure(t("Klant"), email ?: invoice.clientAddress?.ifEmpty { null } ?: invoice.clientName, look = Look(Lucide.UserRound, Hue.Pink)) {
            FactLines(
                listOf(
                    Fact(t("cashflow.name"), invoice.clientName) { navigate("/cashflow/clients?client=${invoice.clientId}") },
                    address(invoice.clientAddress),
                    Fact(t("cashflow.emailShort"), email, onClick = email?.let { { mail(it) } }),
                    Fact(t("KVK-nummer"), invoice.clientKvk),
                ),
            )
        }
        if (!name.isNullOrEmpty()) Disclosure(t("cashflow.sender"), name, look = Looks.business) {
            FactLines(listOf(Fact(t("cashflow.name"), name), address(invoice.tradeNameAddress), Fact(t("KVK-nummer"), invoice.tradeNameKvk), Fact(t("BTW-nummer"), invoice.tradeNameVat)))
        }
        fun date(moment: Long?) = moment?.let { dateText(it) }
        Disclosure(t("Factuurdetails"), date(invoice.dateCreated) ?: t("cashflow.withoutDate"), look = Look(Lucide.CalendarDays, Hue.Cyan)) {
            FactLines(
                listOf(
                    Fact(t("Project"), invoice.projectName) { navigate("/cashflow/projects?project=${invoice.projectId}") },
                    // Without a project it is at the top, next to the client.
                    Fact(t("cashflow.subject"), if (invoice.projectName.isNullOrEmpty()) null else invoice.name),
                    Fact(t("Factuurdatum"), date(invoice.dateCreated)),
                    Fact(t("cashflow.period"), periodText(invoice.period())),
                    Fact(t("cashflow.dueDate"), if (isDueInView) null else date(invoice.paymentDueDate)),
                    Fact(t("cashflow.mailedOn"), date(invoice.mailedAt)),
                    Fact(t("cashflow.reminderMailedOn"), if (invoice.status == Status.OVERDUE) null else date(invoice.remindedAt)),
                    Fact(t("cashflow.withKor"), t(if (invoice.isKor) "Van toepassing" else "Niet van toepassing")),
                ),
            )
        }
    }
}
