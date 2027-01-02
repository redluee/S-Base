package nl.sbase.finance

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Lucide
import kotlin.Unit
import kotlin.coroutines.resume
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** Banks and file apps give these files all kinds of types, so the picker shows everything and the content decides. */
private val STATEMENT_TYPES = arrayOf("text/*", "application/xml", "application/zip", "application/csv", "application/vnd.ms-excel", "application/octet-stream")

/** Importing a bank statement, from picking the file to what changed. */
@Composable
internal fun ImportCard(scene: Scene) {
    val session = scene.hub.importer
    val stage by session.stage.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) session.pick(uri) }
    val pick = { picker.launch(STATEMENT_TYPES) }
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    Panel(t("finance.import.card.title"), t("finance.import.card.help")) {
        when (val now = stage) {
            ImportStage.Idle -> Idle(pick)
            is ImportStage.Checking -> Progress(t("finance.import.card.checking", "name" to now.name), 1400)
            is ImportStage.Saving -> Progress(t("finance.import.card.importing", "name" to now.name), 2400)
            is ImportStage.Waiting -> {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Lucide.CloudOff, null, Modifier.size(22.dp), tint = Sb.colors.muted)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(t("finance.import.waiting", "name" to now.name), style = Say.name)
                        Text(t("finance.import.waitingHelp"), style = Sb.type.small, color = Sb.colors.muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbButton(t("finance.import.card.cancel"), session::reset)
                    SbButton(t("finance.retry"), session::resume, kind = ButtonKind.Primary)
                }
            }
            is ImportStage.Failed -> {
                if (now.name.isNotEmpty()) Text(now.name, style = Say.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(now.message, style = Say.note, color = Sb.colors.danger)
                if (now.isCsv) OrderField(session)
                SbButton(t("finance.import.card.another"), {
                    session.reset()
                    pick()
                }, compact = true)
            }
            is ImportStage.Ready -> Ready(scene, session, now) {
                haptics.confirm()
                notices.say(t("finance.import.card.toast", "count" to Money.count(it)))
            }
            is ImportStage.Done -> Done(now, { scene.go(FinanceTab.Overview) }, session::reset)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Done(stage: ImportStage.Done, onShow: () -> Unit, onReset: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.arrive(Entrance.Rise).size(28.dp)) {
            Glyph(Shapes.circle, Sb.colors.accent, Modifier.size(28.dp))
            LineIcon("M7 12L11 16L17 9", Sb.colors.onAccent, Modifier.size(28.dp), 2.6f)
        }
        Text(t("finance.import.card.done", "count" to Money.count(stage.count), "name" to stage.name), Modifier.weight(1f), style = Say.note)
    }
    Text(
        t(
            "finance.import.card.doneDetails", "created" to Money.count(stage.result.createdAccounts),
            "transactions" to Money.count(stage.result.transactionsInserted), "updated" to Money.count(stage.result.updated),
            "removed" to Money.count(stage.result.transactionsRemoved),
        ),
        style = Sb.type.small, color = Sb.colors.muted,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SbButton(t("finance.import.card.importAnother"), onReset, compact = true)
        SbButton(t("finance.nav.overview"), {
            onReset()
            onShow()
        }, compact = true, kind = ButtonKind.Ghost)
    }
}

@Composable
private fun Idle(onPick: () -> Unit) {
    val line = Sb.colors.line
    Column(
        Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(20.dp), scale = 1f, onTap = onPick).drawBehind {
            val stroke = 2.dp.toPx()
            drawRoundRect(
                line, Offset(stroke / 2, stroke / 2), Size(size.width - stroke, size.height - stroke), CornerRadius(19.dp.toPx()),
                style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))),
            )
        }.heightIn(min = 96.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(Lines.UPLOAD, Sb.colors.accent, Modifier.size(18.dp))
            Text(t("finance.import.card.choose"), style = Say.name)
        }
        Text(t("finance.import.chooseApp"), style = Say.tiny, color = Sb.colors.muted, textAlign = TextAlign.Center)
    }
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(14.dp), scale = 1f) { open = !open }.heightIn(min = 44.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Turning(open, 16.dp, Sb.colors.subtle)
            Text(t("finance.import.details"), style = Say.note.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.subtle)
        }
        if (open) Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (key in listOf("appHint", "instructions", "privacy", "coverageHelp")) {
                Text(t("finance.import.$key"), style = Sb.type.small.copy(lineHeight = 1.625.em), color = Sb.colors.muted)
            }
        }
    }
}

/** The server tells nothing while it works, so the bar slows down and waits. */
@Composable
private fun Progress(label: String, millis: Int) {
    val part = remember(millis) { Animatable(0f) }
    LaunchedEffect(part) { part.animateTo(0.9f, tween(millis, easing = Motion.FinOut)) }
    val accent = Sb.colors.accent
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = Say.note, color = FinColors.soft)
        Canvas(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Sb.colors.raised)) {
            drawRoundRect(accent, size = Size(size.width * part.value, size.height), cornerRadius = CornerRadius(size.height / 2))
        }
    }
}

@Composable
private fun OrderField(session: ImportSession, enabled: Boolean = true) {
    val ascending by session.ascending.collectAsStateWithLifecycle()
    Choice(
        t("finance.import.sortOrder"), ascending, listOf(false to t("finance.import.descending"), true to t("finance.import.ascending")), { if (it != ascending) session.setAscending(it) },
        enabled = enabled,
    )
}

@Composable
private fun Ready(scene: Scene, session: ImportSession, stage: ImportStage.Ready, onDone: (Int) -> Unit) {
    val preview = stage.preview
    val review = remember(stage.preview, stage.choices, scene.data) { reviewImport(preview.sources, stage.choices, scene.data) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stage.name, Modifier.weight(1f).alignByBaseline(), style = Say.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                t("finance.import.card.summary", "rows" to Money.count(preview.rowCount), "accounts" to Money.count(preview.sources.size)), Modifier.alignByBaseline(),
                style = Say.note, color = Sb.colors.muted,
            )
        }
        Text(t("finance.import.detected", "format" to t("finance.import.format.${preview.format}")), style = Sb.type.small, color = Sb.colors.muted)
    }
    if (stage.isCsv) OrderField(session, !stage.checking)
    if (review.skipped > 0) Hint(
        t(
            "finance.import.previewSummary", "accounts" to Money.count(preview.sources.size), "rows" to Money.count(preview.rowCount),
            "skipped" to Money.count(review.skipped),
        ),
    )
    for (source in preview.sources) {
        Divider()
        if (source.needsBalance) AnchorSource(session, source, !stage.checking)
        else SourceForm(scene.data, source, stage.choices.getValue(source.sourceKey), !stage.checking) { session.choose(source.sourceKey, it) }
    }
    if (review.duplicates) Hint(t("finance.import.duplicateTarget"), error = true)
    if (review.missingConsent) Hint(t("finance.import.consentRequired"))
    Text(t("finance.import.reviewHelp"), style = Sb.type.small.copy(lineHeight = 1.625.em), color = Sb.colors.muted)
    stage.message?.let { Hint(it, error = true) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SbButton(t("finance.import.card.cancel"), session::reset)
        SbButton(
            t("finance.import.save", "count" to Money.count(review.count)), { session.save(onDone) }, Modifier.weight(1f), ButtonKind.Primary,
            enabled = review.isReady && !stage.checking, busy = stage.checking,
        )
    }
}

/** An account without balances in the file: with its closing balance the server calculates the others. */
@Composable
private fun AnchorSource(session: ImportSession, source: ImportSource, enabled: Boolean) {
    val anchors by session.anchors.collectAsStateWithLifecycle()
    val value = anchors[source.sourceKey].orEmpty()
    val date = Days.numeric(source.lastDate)
    val isWrong = value.isNotBlank() && Money.parse(value) == null
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(source.suggestedName ?: t("finance.import.sourceAccount", "suffix" to source.label), style = Say.name)
        Hint(t("finance.import.anchorHelp", "date" to date, "rows" to Money.count(source.rowCount)))
        SbField(
            value, { session.anchors.value = anchors + (source.sourceKey to it) }, t("finance.import.anchorLabel", "date" to date), enabled = enabled,
            error = if (isWrong) t("finance.invalidMoney") else null,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal), actions = KeyboardActions { if (value.isNotBlank() && !isWrong) session.recheck() },
        )
        SbButton(t("finance.import.recheck"), session::recheck, compact = true, enabled = enabled && value.isNotBlank() && !isWrong)
    }
}
