package nl.sbase.movies

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import kotlin.Unit
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

@Composable
internal fun Tag(text: String) = Text(
    text, Modifier.background(Sb.colors.surface, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
    style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = FinColors.soft,
)

@Composable
internal fun LightButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.height(56.dp).tap(shape = CircleShape, onTap = onClick).background(Mov.light).padding(horizontal = 14.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    Icon(Glyphs.seen, null, Modifier.size(20.dp), tint = Mov.lightInk)
    val style = Sb.type.text.copy(color = Mov.lightInk, fontWeight = FontWeight.Bold, lineHeight = 1.2.em)
    BasicText(text, style = style.copy(fontSize = 16.sp), maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 16.sp))
}

/** `detail-match.tsx` with its ring, that fills up to the match. */
@Composable
internal fun MatchCard(percent: Int, modifier: Modifier) {
    val calm = Sb.reducedMotion
    val share = remember { Animatable(0f) }
    LaunchedEffect(percent) { if (calm) share.snapTo(percent / 100f) else share.animateTo(percent / 100f, tween(1_200, easing = Motion.Bounce)) }
    val name = t("movies.matchRing.label", "percent" to percent)
    val track = Sb.colors.raised
    val accent = Sb.colors.accent
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Sb.colors.surface)) {
        Disc(accent.copy(alpha = 0.05f), 180.dp, Alignment.TopEnd, 60.dp, (-70).dp)
        Row(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Box(
                Modifier.size(72.dp).clearAndSetSemantics { contentDescription = name }.drawBehind {
                    val line = Stroke(8.dp.toPx(), cap = StrokeCap.Round)
                    val at = Offset(6.dp.toPx(), 6.dp.toPx())
                    val area = Size(60.dp.toPx(), 60.dp.toPx())
                    drawArc(track, 0f, 360f, false, at, area, style = line)
                    if (share.value > 0f) drawArc(accent, -90f, 360f * share.value.coerceAtMost(1f), false, at, area, style = line)
                },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    buildAnnotatedString {
                        append(percent.toString())
                        withStyle(SpanStyle(fontSize = 12.sp)) { append("%") }
                    },
                    style = Say.stat.copy(fontSize = 18.sp, letterSpacing = 0.em), color = FinColors.strong,
                )
            }
            Eyebrow(t("movies.detail.matchFor"))
        }
    }
}

/** `detail-rating.tsx` */
@Composable
internal fun RatingCard(rating: Int?, onRate: (Int?) -> Unit) = Column(
    Modifier.fillMaxWidth().background(Sb.colors.surface, RoundedCornerShape(24.dp)).padding(20.dp), Arrangement.spacedBy(16.dp),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Eyebrow(t("movies.detail.rating"))
            Text(Rules.word(rating), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Say.name)
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(if (rating == null) Sb.colors.muted else Mov.amber)) { append(rating?.toString() ?: "–") }
                append("/5")
            },
            Modifier.clearAndSetSemantics { }, style = Say.stat, color = Sb.colors.muted,
        )
    }
    RatingPicker(rating, { if (it != rating) onRate(it) }, shapes = Shapes.Detail)
    if (rating != null) Box(Modifier.heightIn(min = 28.dp).tap(shape = CircleShape, scale = 1f) { onRate(null) }.padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
        Text(t("movies.detail.ratingClear"), style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.muted)
    }
}

/** `detail-history.tsx` */
@Composable
internal fun History(film: Film, entry: Entry, actions: MovieActions) {
    var editing by remember { mutableStateOf<Watch?>(null) }
    val past = remember(entry.watches) { Rules.history(entry.watches) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Eyebrow(t("movies.detail.history"), Modifier.weight(1f).alignByBaseline().semantics { heading() })
            Text(t("movies.detail.historyCount", "count" to entry.watches.size), Modifier.alignByBaseline(), style = Sb.type.small, color = Sb.colors.muted)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Sb.colors.surface)) {
            past.forEachIndexed { index, (watch, isFirst) ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(FinColors.divider))
                val day = Dates.day(watch.watchedOn)?.let(Dates::medium) ?: t("movies.detail.unknownDate")
                Row(
                    Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, onClickLabel = t("movies.detail.editWatchLabel", "date" to day)) { editing = watch }
                        .padding(start = 20.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp), Arrangement.spacedBy(2.dp)) {
                        Text(day, style = Say.name)
                        Text(t(if (isFirst) "movies.detail.firstWatch" else "movies.detail.rewatch"), style = Sb.type.small, color = Sb.colors.muted)
                        if (!watch.note.isNullOrEmpty()) Text(watch.note, Modifier.padding(top = 4.dp), style = Sb.type.small, color = FinColors.soft)
                    }
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Icon(Lucide.Pencil, null, Modifier.size(18.dp), tint = Sb.colors.muted) }
                }
            }
        }
    }
    editing?.let { WatchSheet(film, entry, it, actions) { editing = null } }
}

@Composable
private fun WatchSheet(film: Film, entry: Entry, watch: Watch, actions: MovieActions, onClose: () -> Unit) {
    val haptics = rememberHaptics()
    val known = Dates.day(watch.watchedOn)
    var unknown by rememberSaveable { mutableStateOf(known == null) }
    var day by rememberSaveable { mutableStateOf((known ?: Dates.today()).toString()) }
    var note by rememberSaveable { mutableStateOf(watch.note.orEmpty()) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val picked = Dates.day(day) ?: Dates.today()
    val isValid = unknown || Rules.isWatchDay(picked)
    val change = Changes.editWatch(film, entry, watch, if (unknown) null else day, note)
    SbSheet(onClose, title = t("movies.detail.editWatch"), unsaved = change != null) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Eyebrow(t("movies.detail.date"))
                DateBox(t("movies.detail.date"), if (unknown) null else picked, !unknown) { day = it.toString() }
            }
            Row(
                Modifier.fillMaxWidth().toggleable(unknown, remember { MutableInteractionSource() }, null, role = Role.Checkbox) {
                    haptics.tick()
                    unknown = it
                }.heightIn(min = 44.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                CheckMark(unknown)
                Text(t("movies.detail.dateUnknown"), style = Sb.type.text)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Eyebrow(t("movies.detail.note"))
                SbField(
                    note, { note = it.take(Rules.NOTE_MAX) }, t("movies.detail.note"), placeholder = t("movies.detail.notePlaceholder"), showLabel = false,
                    singleLine = false, minLines = 3, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
            if (!isValid) Notice(t("movies.invalidDate"), isError = true)
            if (asking) Column(Modifier.fillMaxWidth().background(Sb.colors.dangerSurface, RoundedCornerShape(16.dp)).padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Text(t("movies.detail.deleteWatchConfirm"), style = Say.note, color = FinColors.dangerText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbButton(t("movies.detail.deleteWatch"), {
                        haptics.confirm()
                        actions.submit(Changes.deleteWatch(film, entry, watch))
                        close()
                    }, kind = ButtonKind.Destroy, compact = true)
                    SbButton(t("movies.detail.cancel"), { asking = false }, kind = ButtonKind.Ghost, compact = true)
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SbButton(t("movies.detail.deleteWatch"), { asking = true }, kind = ButtonKind.Danger)
                SbButton(t("movies.detail.save"), {
                    change?.let(actions::submit)
                    close()
                }, Modifier.weight(1f), ButtonKind.Primary, enabled = isValid)
            }
        }
    }
}

@Composable
private fun CheckMark(on: Boolean) = Box(
    Modifier.size(20.dp).background(if (on) Sb.colors.accent else Sb.colors.raised, RoundedCornerShape(4.dp))
        .then(if (on) Modifier else Modifier.border(1.5.dp, FinColors.ring, RoundedCornerShape(4.dp))),
    contentAlignment = Alignment.Center,
) { if (on) Icon(Glyphs.check, null, Modifier.size(16.dp), tint = Sb.colors.onAccent) }

/** Subscriptions that have the film in the Netherlands, from TMDB and JustWatch. */
@Composable
internal fun StreamingServices(streaming: Streaming, modifier: Modifier) {
    val core = LocalCore.current
    val context = LocalContext.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Eyebrow(t("movies.detail.streaming"), Modifier.semantics { heading() })
        if (streaming.providers.isEmpty()) Text(t("movies.detail.streamingNone"), style = Sb.type.small, color = Sb.colors.muted)
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (provider in streaming.providers) {
                val link = streaming.link
                val opens = t("movies.detail.streamingOpen", "name" to provider.name)
                Row(
                    Modifier.then(if (link == null) Modifier else Modifier.tap(shape = CircleShape, label = opens) { core.files.browse(context, link) })
                        .background(Sb.colors.surface, CircleShape).heightIn(min = 44.dp).padding(start = 6.dp, end = 16.dp),
                    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Sb.colors.raised)) { SbImage(Rules.image(provider.logoPath, "w92"), null, Modifier.size(32.dp)) }
                    Text(provider.name, style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = FinColors.soft)
                }
            }
        }
        Text(t("movies.detail.streamingSource"), style = Say.tiny, color = Sb.colors.subtle)
    }
}
