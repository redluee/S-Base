package nl.sbase.movies

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Trash2
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.ProgressRing
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

@Composable
internal fun Tag(text: String) = Text(
    text, Modifier.background(Sb.colors.surface, CircleShape).padding(horizontal = 13.dp, vertical = 7.dp), style = Sb.type.label, color = Mov.soft,
)

@Composable
internal fun Notice(text: String) = Text(
    text, Modifier.fillMaxWidth().background(Sb.colors.surface, RoundedCornerShape(16.dp)).padding(16.dp), style = Sb.type.text, color = Sb.colors.subtle,
)

@Composable
internal fun LightButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.height(56.dp).tap(shape = CircleShape, onTap = onClick).background(Mov.light).padding(horizontal = 14.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    Icon(Glyphs.seen, null, Modifier.size(20.dp), tint = Mov.lightInk)
    val style = Sb.type.title.copy(color = Mov.lightInk)
    BasicText(text, style = style, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize))
}

@Composable
internal fun HeartButton(label: String, on: Boolean, fill: Color = Sb.colors.raised, onToggle: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        Modifier.size(48.dp).tap(shape = CircleShape) {
            if (on) haptics.tick() else haptics.confirm()
            onToggle()
        }.background(fill, CircleShape).semantics {
            contentDescription = label
            toggleableState = ToggleableState(on)
        },
        contentAlignment = Alignment.Center,
    ) { Heart(on, off = Sb.colors.text) }
}

@Composable
internal fun MatchCard(percent: Int) {
    var shown by rememberSaveable { mutableStateOf(0f) }
    LaunchedEffect(percent) { shown = percent / 100f }
    val name = t("movies.matchRing.label", "percent" to percent)
    SbCard {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clearAndSetSemantics { contentDescription = name }, contentAlignment = Alignment.Center) {
                ProgressRing(shown, Modifier.size(64.dp), stroke = 7.dp)
                Text("$percent%", style = Sb.type.number, color = Mov.strong)
            }
            Text(t("movies.detail.matchFor"), style = Sb.type.title)
        }
    }
}

@Composable
internal fun RatingCard(rating: Int?, onRate: (Int?) -> Unit) = SbCard {
    RatingHead(rating, Rules.word(rating))
    Space(12.dp)
    RatingPicker(rating, { if (it != rating) onRate(it) })
    if (rating != null) SbButton(t("movies.detail.ratingClear"), { onRate(null) }, kind = ButtonKind.Ghost, compact = true)
}

@Composable
internal fun History(film: Film, entry: Entry, actions: MovieActions) {
    var editing by remember { mutableStateOf<Watch?>(null) }
    val past = remember(entry.watches) { Rules.history(entry.watches) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Eyebrow(t("movies.detail.history"), Modifier.weight(1f).semantics { heading() })
            Text(t("movies.detail.historyCount", "count" to entry.watches.size), style = Sb.type.small, color = Sb.colors.muted)
        }
        SbCard(padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            past.forEachIndexed { index, (watch, isFirst) ->
                if (index > 0) HairLine(Modifier.padding(horizontal = 18.dp))
                val day = Dates.day(watch.watchedOn)?.let(Dates::medium) ?: t("movies.detail.unknownDate")
                Row(
                    Modifier.fillMaxWidth().clickable(onClickLabel = t("movies.detail.editWatchLabel", "date" to day)) { editing = watch }
                        .heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 12.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Text(day, style = Sb.type.title)
                        Text(t(if (isFirst) "movies.detail.firstWatch" else "movies.detail.rewatch"), style = Sb.type.small, color = Sb.colors.muted)
                        if (!watch.note.isNullOrEmpty()) Text(watch.note, Modifier.padding(top = 4.dp), style = Sb.type.text, color = Mov.soft)
                    }
                    Icon(Lucide.Pencil, null, Modifier.size(18.dp), tint = Sb.colors.muted)
                }
            }
        }
    }
    editing?.let { WatchSheet(film, entry, it, actions) { editing = null } }
}

@Composable
private fun WatchSheet(film: Film, entry: Entry, watch: Watch, actions: MovieActions, onClose: () -> Unit) {
    val confirm = rememberConfirm()
    val haptics = rememberHaptics()
    val known = Dates.day(watch.watchedOn)
    var unknown by rememberSaveable { mutableStateOf(known == null) }
    var day by rememberSaveable { mutableStateOf((known ?: Dates.today()).toString()) }
    var note by rememberSaveable { mutableStateOf(watch.note.orEmpty()) }
    val picked = Dates.day(day) ?: Dates.today()
    val isValid = unknown || Rules.isWatchDay(picked)
    val change = Changes.editWatch(film, entry, watch, if (unknown) null else day, note)
    SbSheet(onClose, title = t("movies.detail.editWatch"), unsaved = change != null) { close ->
        if (!unknown) DayField(picked, { if (it != null) day = it.toString() }, t("movies.detail.date"), error = if (isValid) null else t("movies.invalidDate"))
        SbSwitch(t("movies.detail.dateUnknown"), unknown, { unknown = it })
        SbField(
            note, { note = it.take(Rules.NOTE_MAX) }, t("movies.detail.note"), placeholder = t("movies.detail.notePlaceholder"),
            singleLine = false, minLines = 3, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SbButton(t("movies.detail.deleteWatch"), {
                confirm(t("movies.detail.editWatch"), t("movies.detail.deleteWatchConfirm"), t("movies.detail.deleteWatch")) {
                    haptics.confirm()
                    actions.submit(Changes.deleteWatch(film, entry, watch))
                    close()
                }
            }, kind = ButtonKind.Danger, icon = Lucide.Trash2)
            SbButton(t("movies.detail.save"), {
                change?.let(actions::submit)
                close()
            }, Modifier.weight(1f), ButtonKind.Primary, enabled = isValid)
        }
    }
}

/** Subscriptions that have the film in the Netherlands, from TMDB and JustWatch. */
@Composable
internal fun StreamingServices(streaming: Streaming) {
    val core = LocalCore.current
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(t("movies.detail.streaming"), Modifier.semantics { heading() })
        if (streaming.providers.isEmpty()) Text(t("movies.detail.streamingNone"), style = Sb.type.text, color = Sb.colors.muted)
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (provider in streaming.providers) {
                val link = streaming.link
                val opens = t("movies.detail.streamingOpen", "name" to provider.name)
                Row(
                    Modifier.then(if (link == null) Modifier else Modifier.tap(shape = CircleShape, label = opens) { core.files.browse(context, link) })
                        .background(Sb.colors.surface, CircleShape).heightIn(min = 48.dp).padding(start = 8.dp, end = 16.dp),
                    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Sb.colors.raised)) { SbImage(Rules.image(provider.logoPath, "w92"), null, Modifier.size(32.dp)) }
                    Text(provider.name, style = Sb.type.label, color = Mov.soft)
                }
            }
        }
        Text(t("movies.detail.streamingSource"), style = Sb.type.small, color = Sb.colors.subtle)
    }
}
