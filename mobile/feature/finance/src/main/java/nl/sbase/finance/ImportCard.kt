package nl.sbase.finance

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Upload
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SelectField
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
    Panel(t("finance.import.card.title"), if (stage is ImportStage.Idle) t("finance.import.card.help") else null) {
        when (val now = stage) {
            ImportStage.Idle -> Idle(pick)
            is ImportStage.Checking -> Progress(t("finance.import.card.checking", "name" to now.name))
            is ImportStage.Saving -> Progress(t("finance.import.card.importing", "name" to now.name))
            is ImportStage.Waiting -> {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Lucide.CloudOff, null, Modifier.size(22.dp), tint = Sb.colors.muted)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(t("finance.import.waiting", "name" to now.name), style = Sb.type.label.copy(fontWeight = FontWeight.SemiBold))
                        Text(t("finance.import.waitingHelp"), style = Sb.type.small, color = Sb.colors.muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbButton(t("finance.import.card.cancel"), session::reset)
                    SbButton(t("finance.retry"), session::resume, kind = ButtonKind.Primary)
                }
            }
            is ImportStage.Failed -> {
                if (now.name.isNotEmpty()) Text(now.name, style = Sb.type.label.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Hint(now.message, error = true)
                if (now.isCsv) OrderField(session)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbButton(t("finance.import.card.cancel"), session::reset)
                    SbButton(t("finance.import.card.another"), pick, kind = ButtonKind.Primary)
                }
            }
            is ImportStage.Ready -> Ready(scene, session, now) {
                haptics.confirm()
                notices.say(t("finance.import.card.toast", "count" to Money.count(it)))
            }
            is ImportStage.Done -> {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tick(true, round = true)
                    Text(t("finance.import.card.done", "count" to Money.count(now.count), "name" to now.name), Modifier.weight(1f), style = Sb.type.label)
                }
                Text(
                    t(
                        "finance.import.card.doneDetails", "created" to Money.count(now.result.createdAccounts),
                        "transactions" to Money.count(now.result.transactionsInserted), "updated" to Money.count(now.result.updated),
                        "removed" to Money.count(now.result.transactionsRemoved),
                    ),
                    style = Sb.type.small, color = Sb.colors.muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbButton(t("finance.import.card.importAnother"), {
                        session.reset()
                        pick()
                    })
                    SbButton(t("finance.nav.overview"), {
                        session.reset()
                        scene.go(FinanceTab.Overview)
                    }, kind = ButtonKind.Primary)
                }
            }
        }
    }
}

@Composable
private fun Idle(onPick: () -> Unit) {
    val line = Sb.colors.line
    Column(
        Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(20.dp), onTap = onPick).drawBehind {
            val stroke = 2.dp.toPx()
            drawRoundRect(
                line, cornerRadius = CornerRadius(20.dp.toPx()),
                style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))),
            )
        }.heightIn(min = 104.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.Upload, null, Modifier.size(20.dp), tint = Sb.colors.accent)
            Text(t("finance.import.card.choose"), style = Sb.type.label.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
        }
        Text(t("finance.import.chooseApp"), style = Sb.type.small, color = Sb.colors.muted, textAlign = TextAlign.Center)
    }
    Text(t("finance.import.appHint"), style = Sb.type.small, color = Sb.colors.muted)
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().tap { open = !open }.heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.ChevronDown, null, Modifier.size(18.dp).rotate(if (open) 180f else 0f), tint = Sb.colors.subtle)
            Text(t("finance.import.details"), style = Sb.type.label.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.subtle)
        }
        AnimatedVisibility(open) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (key in listOf("instructions", "privacy", "coverageHelp")) Text(t("finance.import.$key"), style = Sb.type.small, color = Sb.colors.muted)
            }
        }
    }
}

/** The server tells nothing while it works, so the bar slows down and waits. */
@Composable
private fun Progress(label: String) {
    val part = remember { Animatable(0f) }
    LaunchedEffect(label) { part.animateTo(0.9f, tween(2400)) }
    Text(label, style = Sb.type.label, color = Fin.soft)
    ProgressBar(part.value)
}

@Composable
private fun OrderField(session: ImportSession, enabled: Boolean = true) {
    val ascending by session.ascending.collectAsStateWithLifecycle()
    SelectField(
        ascending, listOf(false to t("finance.import.descending"), true to t("finance.import.ascending")), { if (it != ascending) session.setAscending(it) },
        t("finance.import.sortOrder"), enabled = enabled,
    )
}

@Composable
private fun Ready(scene: Scene, session: ImportSession, stage: ImportStage.Ready, onDone: (Int) -> Unit) {
    val preview = stage.preview
    val review = remember(stage.preview, stage.choices, scene.data) { reviewImport(preview.sources, stage.choices, scene.data) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stage.name, style = Sb.type.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            t("finance.import.card.summary", "rows" to Money.count(preview.rowCount), "accounts" to Money.count(preview.sources.size)) +
                " · " + t("finance.import.format.${preview.format}"),
            style = Sb.type.small, color = Sb.colors.muted,
        )
    }
    if (stage.isCsv) OrderField(session, !stage.checking)
    if (review.skipped > 0) Hint(
        t(
            "finance.import.previewSummary", "accounts" to Money.count(preview.sources.size), "rows" to Money.count(preview.rowCount),
            "skipped" to Money.count(review.skipped),
        ),
    )
    for (source in preview.sources) {
        HairLine()
        if (source.needsBalance) AnchorSource(session, source, !stage.checking)
        else SourceForm(scene.data, source, stage.choices.getValue(source.sourceKey), !stage.checking) { session.choose(source.sourceKey, it) }
    }
    HairLine()
    if (review.duplicates) Hint(t("finance.import.duplicateTarget"), error = true)
    if (review.missingConsent) Hint(t("finance.import.consentRequired"))
    Text(t("finance.import.reviewHelp"), style = Sb.type.small, color = Sb.colors.muted)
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
    Box(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(source.suggestedName ?: t("finance.import.sourceAccount", "suffix" to source.label), style = Sb.type.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
            Hint(t("finance.import.anchorHelp", "date" to date, "rows" to Money.count(source.rowCount)))
            SbField(
                value, { session.anchors.value = anchors + (source.sourceKey to it) }, t("finance.import.anchorLabel", "date" to date), enabled = enabled,
                error = if (isWrong) t("finance.invalidMoney") else null,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal), actions = KeyboardActions { if (value.isNotBlank() && !isWrong) session.recheck() },
            )
            SbButton(t("finance.import.recheck"), session::recheck, enabled = enabled && value.isNotBlank() && !isWrong)
        }
    }
}
