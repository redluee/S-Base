package nl.sbase.movies

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import java.time.LocalDate
import kotlin.Unit
import kotlinx.coroutines.flow.drop
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

enum class When { today, yesterday, pick, unknown }

internal fun dayOf(choice: When, picked: LocalDate, today: LocalDate): LocalDate? = when (choice) {
    When.today -> today
    When.yesterday -> today.minusDays(1)
    When.pick -> picked
    When.unknown -> null
}

/** What is filled in for a film that was seen. */
@Stable
internal class LogDraft(val before: Boolean) {
    var choice by mutableStateOf(When.unknown)
    var picked by mutableStateOf(Dates.today().minusDays(1).toString())
    var rating by mutableStateOf<Int?>(null)
    var skip by mutableStateOf(false)
    var favourite by mutableStateOf(before)
    var note by mutableStateOf("")

    val day get() = dayOf(choice, LocalDate.parse(picked), Dates.today())
    val isValid get() = day.let { it == null || Rules.isWatchDay(it, Dates.today()) }
    val isTouched get() = rating != null || note.isNotBlank() || favourite != before

    companion object {
        val saver = listSaver<LogDraft, Any?>({ listOf(it.before, it.choice.name, it.picked, it.rating, it.skip, it.favourite, it.note) }) { kept ->
            LogDraft(kept[0] as Boolean).apply {
                choice = When.valueOf(kept[1] as String)
                picked = kept[2] as String
                rating = kept[3] as Int?
                skip = kept[4] as Boolean
                favourite = kept[5] as Boolean
                note = kept[6] as String
            }
        }
    }
}

/** Sends a draft, tells so, and asks for new tips. */
@Composable
internal fun rememberLogger(): (Film, Mark, LogDraft) -> Unit {
    val core = LocalCore.current
    val actions = rememberMovieActions()
    val toasts = LocalToasts.current
    val haptics = rememberHaptics()
    return { film, mark, draft ->
        haptics.confirm()
        actions.submit(
            Changes.watch(film, mark, draft.day?.toString(), draft.note, if (draft.skip) null else draft.rating, draft.favourite.takeIf { it != draft.before }),
        )
        toasts.show(t(if (draft.favourite) "movies.log.toastFavourite" else "movies.log.toast", "title" to film.title))
        refreshTipsWhenSent(core)
    }
}

/** Writes down that [film] was seen: when, how good, and what stayed with you. */
@Composable
internal fun LogSheet(film: Film, mark: Mark, onClose: () -> Unit) {
    val draft = rememberSaveable(saver = LogDraft.saver) { LogDraft(mark.favourite) }
    val log = rememberLogger()
    SbSheet(onClose, title = t("movies.log.title"), unsaved = draft.isTouched) { close ->
        LogForm(film, draft, null) {
            log(film, mark, draft)
            close()
        }
    }
}

/** `log-form.tsx` */
@Composable
internal fun LogForm(film: Film, draft: LogDraft, onBack: (() -> Unit)?, onSave: () -> Unit) {
    val focus = LocalFocusManager.current
    val haptics = rememberHaptics()
    if (onBack != null) Row(
        Modifier.offset(x = (-8).dp).heightIn(min = 44.dp).tap(shape = CircleShape, onTap = onBack).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Icon(Lucide.ArrowLeft, null, Modifier.size(16.dp), tint = Sb.colors.subtle)
        Text(t("movies.log.otherMovie"), style = Say.note.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.subtle)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        FilmArt(film, Modifier.size(48.dp, 68.dp).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow(t("movies.log.eyebrow"))
            Text(film.title, style = Say.step.copy(fontSize = 22.sp, lineHeight = 1.1.em))
            val meta = Rules.meta(film)
            if (meta.isNotEmpty()) Text(meta, style = Say.tiny, color = Sb.colors.muted)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Eyebrow(t("movies.log.when"))
        val choices = When.entries.map { it to t("movies.log.when.${it.name}") }
        if (isLargeText) {
            Segments(choices.take(2), draft.choice.takeIf { it.ordinal < 2 }, { draft.choice = it!! })
            Segments(choices.drop(2), draft.choice.takeIf { it.ordinal > 1 }, { draft.choice = it!! })
        } else Segments(choices, draft.choice, { draft.choice = it }, name = { if (it == When.pick) t("movies.log.when.pickFull") else if (it == When.unknown) t("movies.log.when.unknownFull") else null })
        if (draft.choice == When.pick) DateBox(t("movies.log.date"), LocalDate.parse(draft.picked)) { draft.picked = it.toString() }
    }
    val faded by animateFloatAsState(if (draft.skip) 0.3f else 1f, tween(300, easing = Motion.InOut), label = "rating")
    Column(Modifier.graphicsLayer { alpha = faded }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val shown = if (draft.skip) null else draft.rating
        RatingHead(shown, if (draft.skip) t("movies.log.rating.skipped") else Rules.word(draft.rating, "movies.log.rating.none"))
        RatingPicker(shown, { draft.rating = it }, enabled = !draft.skip)
    }
    ToggleRow(
        t("movies.favourite.toggle"), t(if (draft.favourite) "movies.favourite.onHint" else "movies.favourite.offHint"), draft.favourite, Role.Checkbox,
        {
            if (it) haptics.confirm() else haptics.tick()
            draft.favourite = it
        },
        before = { Heart(draft.favourite, size = 24.dp) },
    )
    ToggleRow(
        t("movies.log.onlyWatched"), t("movies.log.onlyWatchedHint"), draft.skip, Role.Switch,
        {
            haptics.tick()
            draft.skip = it
        },
        after = { Knob(draft.skip) },
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Eyebrow(t("movies.log.note"))
        SbField(
            draft.note, { draft.note = it.take(Rules.NOTE_MAX) }, t("movies.log.note"), placeholder = t("movies.log.notePlaceholder"), showLabel = false,
            singleLine = false, maxLines = 4, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
    }
    if (!draft.isValid) Notice(t("movies.invalidDate"), isError = true)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SbButton(t("movies.log.save"), onSave, Modifier.fillMaxWidth().height(56.dp), ButtonKind.Primary, enabled = draft.isValid)
        Text(t("movies.log.saveHint"), Modifier.fillMaxWidth(), style = Say.tiny, color = Sb.colors.muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ToggleRow(
    text: String, hint: String, on: Boolean, role: Role, onChange: (Boolean) -> Unit, before: (@Composable () -> Unit)? = null, after: (@Composable () -> Unit)? = null,
) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).toggleable(on, remember { MutableInteractionSource() }, null, role = role, onValueChange = onChange)
        .background(Sb.colors.raised).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    before?.invoke()
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(text, style = Say.note.copy(fontWeight = FontWeight.SemiBold))
        Text(hint, style = Say.tiny, color = Sb.colors.muted)
    }
    after?.invoke()
}

/** The switch of this form: larger than that of the kit, and it jumps past its place. */
@Composable
private fun Knob(on: Boolean) {
    val place = animateFloatAsState(if (on) 1f else 0f, if (Sb.reducedMotion) snap() else tween(500, easing = Motion.Press), label = "knob")
    val track by animateColorAsState(if (on) Sb.colors.accent else Sb.colors.background, tween(300, easing = Motion.InOut), label = "knobTrack")
    val dot by animateColorAsState(if (on) Sb.colors.background else Sb.colors.muted, tween(500, easing = Motion.Out), label = "knobDot")
    Box(Modifier.size(52.dp, 32.dp).background(track, CircleShape).padding(4.dp)) {
        Box(Modifier.size(24.dp).graphicsLayer { translationX = 20.dp.toPx() * place.value }.background(dot, CircleShape))
    }
}
