package nl.sbase.cashflow

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.ReceiptText
import com.composables.icons.lucide.Trash2
import kotlin.Long
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc

private fun invoicesOf(name: TradeName) = "/cashflow/invoices?q=${android.net.Uri.encode(name.displayName)}"

/** The business itself: whether it uses the KOR, and the names its invoices are sent under. */
@Composable
fun BusinessScreen() {
    val state by rememberDoc(CashflowDocs.tradeNames)
    val kor by rememberDoc(CashflowDocs.kor)
    val invoices by rememberDoc(CashflowDocs.invoices)
    val actions = rememberActions()
    val notices = LocalNotices.current
    val navigate = LocalNavigate.current
    val confirm = rememberConfirm()
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    var form by rememberSaveable { mutableStateOf<Long?>(null) }
    var kept by rememberSaveable { mutableStateOf<Long?>(null) }
    val names = remember(state.data) { state.data.orEmpty().sortedWith { a, b -> byDutchName.compare(a.displayName, b.displayName) } }

    SectionScreen(
        t("cashflow.nav.business"), state, listOf(CashflowDocs.tradeNames, CashflowDocs.kor), t("Nieuwe handelsnaam"), { form = 0 }, spacing = 0.dp,
    ) { _ ->
        kor.data?.let { known -> item("kor") { KorCard(known, invoices.data.orEmpty().count { it.status == Status.DRAFT }, Modifier.part(0)) } }
        if (names.isEmpty()) return@SectionScreen item { Nothing(t("cashflow.noTradeNamesTitle"), t("cashflow.noTradeNamesText"), Looks.business, Modifier.part(1)) }
        item("names") { GroupTitle(t("Handelsnamen"), Modifier.part(1).padding(top = 20.dp, bottom = 8.dp)) }
        itemsIndexed(names, { _, name -> name.id }) { index, name ->
            ListRow(
                name.displayName, name.iban ?: t("cashflow.noIban"), slides().rowComesIn(index).groupRow(index, names.size), metaDanger = name.iban == null,
                note = count("cashflow.invoiceCount", name.invoiceCount), lead = { RowIcon(Looks.business) },
            ) { opened = name.id }
        }
    }

    names.byId(opened, TradeName::id)?.let { name ->
        Pane({ opened = null }, name.displayName, lead = { IconTile(Looks.business, size = 48.dp) }, footer = { EditButton { form = name.id } }) { _ ->
            Facts(
                listOf(
                    Fact(t("IBAN"), name.iban ?: t("cashflow.noIban"), name.iban == null, Lucide.Landmark),
                    Fact(t("Adres"), name.address, icon = Lucide.MapPin),
                    Fact(t("KVK-nummer"), name.kvkNumber, icon = Lucide.Hash),
                    Fact(t("BTW-nummer"), name.vatNumber, icon = Lucide.ReceiptText),
                ),
            )
            Group {
                if (name.invoiceCount > 0) LinkRow(t("Facturen"), end = name.invoiceCount.toString(), look = Looks.invoices) { navigate(invoicesOf(name)) }
                LinkRow(t("Verwijderen"), look = Look(Lucide.Trash2, Hue.Danger), danger = true, chevron = false) {
                    if (name.invoiceCount > 0) kept = name.id
                    else confirm(t("cashflow.deleteTitle", "name" to name.displayName), t("cashflow.tradeNameInUse")) {
                        opened = null
                        actions.submit(CashflowChanges.deleteTradeName(name))
                        notices.say(t("cashflow.toast.deleted", "name" to name.displayName))
                    }
                }
            }
        }
    }
    form?.let { id ->
        TradeNameSheet(names.byId(id, TradeName::id), { form = null }) { saved ->
            notices.say(t(if (id == 0L) "cashflow.toast.added" else "cashflow.toast.saved", "name" to saved.displayName))
            form = null
        }
    }
    names.byId(kept, TradeName::id)?.let { name ->
        InUseSheet(
            t("cashflow.tradeNameStaysTitle", "name" to name.displayName),
            t("cashflow.tradeNameStaysText", "invoices" to count("cashflow.invoiceCount", name.invoiceCount)), invoicesOf(name),
        ) { kept = null }
    }
}
