package nl.sbase.cashflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.PencilLine
import com.composables.icons.lucide.ReceiptText
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

private fun invoicesOf(name: TradeName) = "/cashflow/invoices?q=${android.net.Uri.encode(name.displayName)}"

/** The business itself: whether it uses the KOR, and the names its invoices are sent under. */
@Composable
fun BusinessScreen(bar: @Composable () -> Unit) {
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
        t("cashflow.nav.business"), bar, state, listOf(CashflowDocs.tradeNames, CashflowDocs.kor), t("Nieuwe handelsnaam"), { form = 0 }, spacing = 0.dp,
    ) { _ ->
        kor.data?.let { known -> item("kor") { KorCard(known, invoices.data.orEmpty().count { it.status == Status.DRAFT }) } }
        if (names.isEmpty()) return@SectionScreen item { EmptyState(t("cashflow.noTradeNamesTitle"), text = t("cashflow.noTradeNamesText"), icon = Looks.business.icon) }
        item("names") { GroupTitle(t("Handelsnamen"), Modifier.padding(top = 16.dp, bottom = 8.dp)) }
        itemsIndexed(names, { _, name -> name.id }) { index, name ->
            ListRow(
                name.displayName, name.iban ?: t("cashflow.noIban"), Modifier.animateItem().groupRow(index, names.size), metaDanger = name.iban == null,
                note = count("cashflow.invoiceCount", name.invoiceCount), lead = { RowIcon(Looks.business) },
            ) { opened = name.id }
        }
    }

    names.byId(opened, TradeName::id)?.let { name ->
        SbSheet({ opened = null }) { _ ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(Looks.business, size = 52.dp)
                Text(name.displayName, Modifier.weight(1f), style = Sb.type.heading)
            }
            Facts(
                listOf(
                    Fact(t("IBAN"), name.iban ?: t("cashflow.noIban"), name.iban == null, Lucide.Landmark),
                    Fact(t("Adres"), name.address, icon = Lucide.MapPin),
                    Fact(t("KVK-nummer"), name.kvkNumber, icon = Lucide.Hash),
                    Fact(t("BTW-nummer"), name.vatNumber, icon = Lucide.ReceiptText),
                ),
            )
            Group(fill = Sb.colors.inset) {
                if (name.invoiceCount > 0) LinkRow(t("Facturen"), detail = name.invoiceCount.toString(), look = Looks.invoices) { navigate(invoicesOf(name)) }
                LinkRow(t("Verwijderen"), look = Look(Lucide.Trash2, Hue.Danger), danger = true, chevron = false) {
                    if (name.invoiceCount > 0) kept = name.id
                    else confirm(t("cashflow.deleteTitle", "name" to name.displayName), t("cashflow.tradeNameInUse")) {
                        opened = null
                        actions.submit(CashflowChanges.deleteTradeName(name))
                        notices.say(t("cashflow.toast.deleted", "name" to name.displayName))
                    }
                }
            }
            RecordFoot({ form = name.id })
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

private fun korTitle(state: KorState) = when (state) {
    KorState.On -> "cashflow.kor.isOn"
    KorState.Ended -> "cashflow.kor.hasEnded"
    KorState.Off -> "cashflow.kor.isOff"
}

private fun korShort(state: KorState) = when (state) {
    KorState.On -> "cashflow.kor.onShort"
    KorState.Ended -> "cashflow.kor.endedShort"
    KorState.Off -> "cashflow.kor.offShort"
}

private fun korFull(state: KorState) = when (state) {
    KorState.On -> "cashflow.kor.onText"
    KorState.Ended -> "cashflow.kor.endedText"
    KorState.Off -> "cashflow.kor.offText"
}

@Composable
private fun Meter(meter: KorMeter) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        Amount(meter.turnover, Modifier.alignByBaseline(), Sb.type.number.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold), STRONG)
        Text(t("cashflow.kor.ofLimit", "limit" to whole(KOR_LIMIT), "year" to meter.year), Modifier.alignByBaseline(), style = Sb.type.small, color = Sb.colors.muted)
    }
    ProgressBar(meter.share, Modifier.fillMaxWidth().height(8.dp), color = meter.hue.color)
    Hint(t(if (meter.level == KorLevel.Over) "cashflow.kor.aboveBy" else "cashflow.kor.leftOver", "amount" to euro(meter.distance)), danger = meter.level == KorLevel.Over)
}

/** On the overview: whether the KOR is used and how close its limit is. A tap leads to where it is set. */
@Composable
fun KorTile(kor: Kor, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val meter = korMeter(kor)
    val state = korState(kor)
    Column(
        modifier.fillMaxWidth().tap(shape = RoundedCornerShape(Sb.colors.cardRadius), onTap = onClick).background(Sb.colors.surface).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(Look(Looks.kor.icon, if (kor.usesKor) meter.hue else Hue.Sand))
            Column(Modifier.weight(1f)) {
                Text(t(korTitle(state)), style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold))
                val over = kor.notice?.takeIf { it.isOver }
                Hint(if (over != null) count("cashflow.kor.toCorrect", over.withoutVat.size) else t(korShort(state), "rate" to DEFAULT_VAT_RATE), danger = over != null)
            }
            Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = Sb.colors.muted)
        }
        if (kor.usesKor || kor.notice != null) Meter(meter)
    }
}

/** Whether this business uses the KOR. New invoices follow it; what was sent stays as it was. */
@Composable
private fun KorCard(kor: Kor, drafts: Int) {
    val actions = rememberActions()
    val notices = LocalNotices.current
    val navigate = LocalNavigate.current
    val haptics = rememberHaptics()
    val meter = korMeter(kor)
    val over = kor.notice?.takeIf { it.isOver }
    val choose = { next: Boolean ->
        haptics.tick()
        actions.submit(CashflowChanges.chooseKor(next, drafts))
        notices.say(t(if (next) "cashflow.toast.korOn" else "cashflow.toast.korOff", "rate" to DEFAULT_VAT_RATE))
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface).padding(vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().toggleable(kor.usesKor, role = Role.Switch, onValueChange = choose).padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(Look(Looks.kor.icon, if (kor.usesKor) meter.hue else Hue.Sand))
            Column(Modifier.weight(1f)) {
                Text(t("cashflow.kor.question"), Modifier.semantics { heading() }, style = Sb.type.title)
                Hint(t("cashflow.kor.inFull"))
            }
            Switch(
                kor.usesKor, null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = Sb.colors.accent, checkedThumbColor = Sb.colors.onAccent, uncheckedTrackColor = Sb.colors.raised,
                    uncheckedThumbColor = Sb.colors.muted, uncheckedBorderColor = Sb.colors.line,
                ),
            )
        }
        Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(t(korFull(korState(kor)), "rate" to DEFAULT_VAT_RATE), style = Sb.type.text, color = Sb.colors.subtle)
            if (kor.usesKor || over != null) Meter(meter)
            over?.withoutVat?.firstOrNull()?.let { first ->
                Attention(count("cashflow.kor.withoutVat", over.withoutVat.size, "number" to first.invoiceNumber)) { navigate("/cashflow/invoices/${first.id}") }
            }
            if (kor.differentDrafts > 0) Column(
                Modifier.fillMaxWidth().clip(GROUP_SHAPE).background(Sb.colors.inset).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RowIcon(Look(Lucide.PencilLine, Hue.Cyan))
                    Text(count(if (kor.isActive) "cashflow.kor.draftsWithVat" else "cashflow.kor.draftsWithoutVat", kor.differentDrafts), Modifier.weight(1f), style = Sb.type.small)
                }
                SbButton(
                    t(if (kor.isActive) "cashflow.kor.draftsToKor" else "cashflow.kor.draftsToVat"),
                    {
                        actions.submit(CashflowChanges.korToDrafts(kor.isActive))
                        notices.say(count("cashflow.toast.korDrafts", kor.differentDrafts))
                    },
                    Modifier.fillMaxWidth(), ButtonKind.Outline,
                )
            }
        }
        Disclosure(t("cashflow.kor.howItWorks"), Look(Lucide.CircleHelp, Hue.Grey), "") {
            for (key in listOf("cashflow.kor.scope", "cashflow.kor.counts", if (over != null) "cashflow.kor.whatOver" else "cashflow.kor.whatNear"))
                Text(t(key), style = Sb.type.text, color = Sb.colors.subtle)
            Row(
                Modifier.fillMaxWidth().tap { navigate("/cashflow/invoices?year=${meter.year}") }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
            ) { Text(t("cashflow.kor.invoices", "year" to meter.year), style = Sb.type.label, color = Sb.colors.accent) }
        }
    }
}
