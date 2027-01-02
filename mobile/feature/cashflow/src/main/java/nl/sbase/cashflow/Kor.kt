package nl.sbase.cashflow

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.PencilLine
import kotlin.Int
import kotlin.String
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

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
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Amount(meter.turnover, Modifier.alignByBaseline().padding(end = 12.dp), figures(20), FinColors.strong)
        Hint(t("cashflow.kor.ofLimit", "limit" to whole(KOR_LIMIT), "year" to meter.year), Modifier.alignByBaseline())
    }
    ShareBar(meter.share, meter.hue.color, height = 12.dp)
    val isOver = meter.level == KorLevel.Over
    Text(
        t(if (isOver) "cashflow.kor.aboveBy" else "cashflow.kor.leftOver", "amount" to euro(meter.distance)),
        style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = if (isOver) Sb.colors.danger else Sb.colors.subtle,
    )
}

/** On the overview: whether the KOR is used and how close its limit is. A tap leads to where it is set. */
@Composable
fun KorTile(kor: Kor, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val meter = korMeter(kor)
    val state = korState(kor)
    Column(
        modifier.fillMaxWidth().tap(shape = RoundedCornerShape(Sb.colors.cardRadius), scale = 0.96f, onTap = onClick).background(Sb.colors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(Look(Looks.kor.icon, if (kor.usesKor) meter.hue else Hue.Sand))
            Column(Modifier.weight(1f)) {
                Text(t(korTitle(state)), style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold))
                val over = kor.notice?.takeIf { it.isOver }
                Hint(if (over != null) count("cashflow.kor.toCorrect", over.withoutVat.size) else t(korShort(state), "rate" to DEFAULT_VAT_RATE))
            }
            Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = Sb.colors.muted)
        }
        if (kor.usesKor || kor.notice != null) Meter(meter)
    }
}

/** Whether this business uses the KOR. New invoices follow it; what was sent stays as it was. */
@Composable
internal fun KorCard(kor: Kor, drafts: Int, modifier: Modifier) {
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
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(
                Modifier.fillMaxWidth().toggleable(kor.usesKor, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = choose),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(Look(Looks.kor.icon, if (kor.usesKor) meter.hue else Hue.Sand), size = 48.dp)
                Column(Modifier.weight(1f)) {
                    Text(t("cashflow.kor.question"), Modifier.semantics { heading() }, style = figures(18).copy(lineHeight = 1.25.em), color = FinColors.strong)
                    Hint(t("cashflow.kor.inFull"))
                }
                LargeSwitch(kor.usesKor)
            }
            Text(t(korFull(korState(kor)), "rate" to DEFAULT_VAT_RATE), style = Sb.type.text, color = FinColors.soft)
            if (kor.usesKor || over != null) Meter(meter)
            over?.withoutVat?.firstOrNull()?.let { first ->
                WithoutVat(count("cashflow.kor.withoutVat", over.withoutVat.size, "number" to first.invoiceNumber)) { navigate("/cashflow/invoices/${first.id}") }
            }
            if (kor.differentDrafts > 0) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RowIcon(Look(Lucide.PencilLine, Hue.Cyan))
                    Text(
                        count(if (kor.isActive) "cashflow.kor.draftsWithVat" else "cashflow.kor.draftsWithoutVat", kor.differentDrafts), Modifier.weight(1f),
                        style = Sb.type.text.copy(fontSize = 14.sp), color = FinColors.soft,
                    )
                }
                SbButton(t(if (kor.isActive) "cashflow.kor.draftsToKor" else "cashflow.kor.draftsToVat"), {
                    actions.submit(CashflowChanges.korToDrafts(kor.isActive))
                    notices.say(count("cashflow.toast.korDrafts", kor.differentDrafts))
                }, Modifier.fillMaxWidth(), compact = true)
            }
        }
        Disclosure(t("cashflow.kor.howItWorks"), null, ink = Sb.colors.subtle) {
            for (key in listOf("cashflow.kor.scope", "cashflow.kor.counts", if (over != null) "cashflow.kor.whatOver" else "cashflow.kor.whatNear"))
                Text(t(key), style = Sb.type.text, color = FinColors.soft)
            TextAction(t("cashflow.kor.invoices", "year" to meter.year), Lucide.ChevronRight, Modifier.offset(x = (-12).dp), after = true) { navigate("/cashflow/invoices?year=${meter.year}") }
        }
    }
}

/** The switch of the kit in the size that goes with a question of its own. */
@Composable
private fun LargeSwitch(checked: Boolean) {
    val place by animateFloatAsState(if (checked) 1f else 0f, tween(150, easing = Motion.InOut), label = "switch")
    val track by animateColorAsState(if (checked) Sb.colors.accent else if (Sb.colors.isLight) FinColors.ring else Color.White.copy(alpha = 0.1f), tween(150, easing = Motion.InOut), label = "track")
    Box(Modifier.size(56.dp, 32.dp).background(track, CircleShape).padding(2.dp)) {
        Box(Modifier.size(28.dp).graphicsLayer { translationX = 24.dp.toPx() * place }.background(Color.White, CircleShape))
    }
}

@Composable
private fun WithoutVat(text: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(scale = 0.96f, onTap = onClick).background(Sb.colors.dangerSurface).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Icon(Lucide.FileText, null, Modifier.size(16.dp), tint = Sb.colors.danger)
    Text(text, Modifier.weight(1f), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 1.4.em), color = FinColors.dangerText)
    Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = Sb.colors.danger)
}
