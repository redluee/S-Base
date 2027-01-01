package nl.sbase.movies

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayDialog
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberHaptics

enum class When { today, yesterday, pick, unknown }

internal fun dayOf(choice: When, picked: LocalDate, today: LocalDate): LocalDate? = when (choice) {
    When.today -> today
    When.yesterday -> today.minusDays(1)
    When.pick -> picked
    When.unknown -> null
}

/** Writes down that a film was seen: when, how good, and what stayed with you. */
@Composable
fun LogSheet(film: Film, mark: Mark, onClose: () -> Unit, onSaved: () -> Unit = {}) {
    val core = LocalCore.current
    val actions = rememberMovieActions()
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    val today = Dates.today()
    var choice by rememberSaveable { mutableStateOf(When.unknown) }
    var picked by rememberSaveable { mutableStateOf(today.minusDays(1).toString()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var rating by rememberSaveable { mutableStateOf<Int?>(null) }
    var skip by rememberSaveable { mutableStateOf(false) }
    val before = rememberSaveable { mark.favourite }
    var favourite by rememberSaveable { mutableStateOf(before) }
    var note by rememberSaveable { mutableStateOf("") }
    val day = dayOf(choice, LocalDate.parse(picked), today)
    val isValid = day == null || Rules.isWatchDay(day, today)

    SbSheet(onClose, title = t("movies.log.title"), unsaved = rating != null || note.isNotBlank() || favourite != before) { close ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            FilmArt(film, Modifier.size(48.dp, 68.dp).clip(RoundedCornerShape(12.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(film.title, style = Sb.type.heading, color = Mov.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(Rules.meta(film), style = Sb.type.small, color = Sb.colors.muted)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Eyebrow(t("movies.log.when"))
            val choices = When.entries.map { it to t("movies.log.when.${it.name}") }
            val choose = { next: When ->
                choice = next
                picking = next == When.pick
            }
            if (isLargeText) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((value, label) in choices) SbChip(label, value == choice, { choose(value) })
            } else Segmented(choices, choice, choose)
            if (choice == When.pick) {
                DayField(LocalDate.parse(picked), { if (it != null) picked = it.toString() }, t("movies.log.date"), error = if (isValid) null else t("movies.invalidDate"))
            }
        }
        RatingHead(if (skip) null else rating, if (skip) t("movies.log.rating.skipped") else Rules.word(rating, "movies.log.rating.none"), figure = true)
        RatingPicker(if (skip) null else rating, { rating = it }, enabled = !skip)
        Column {
            SbSwitch(t("movies.favourite.toggle"), favourite, { favourite = it }, detail = t(if (favourite) "movies.favourite.onHint" else "movies.favourite.offHint"))
            SbSwitch(t("movies.log.onlyWatched"), skip, { skip = it }, detail = t("movies.log.onlyWatchedHint"))
        }
        SbField(
            note, { note = it.take(Rules.NOTE_MAX) }, t("movies.log.note"), placeholder = t("movies.log.notePlaceholder"),
            singleLine = false, maxLines = 4,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
        SbButton(t("movies.log.save"), {
            haptics.confirm()
            actions.submit(Changes.watch(film, mark, day?.toString(), note, if (skip) null else rating, favourite.takeIf { it != before }))
            notices.say(t(if (favourite) "movies.log.toastFavourite" else "movies.log.toast", "title" to film.title))
            refreshTipsWhenSent(core)
            onSaved()
            close()
        }, Modifier.fillMaxWidth().height(56.dp), ButtonKind.Primary, enabled = isValid)
        Text(t("movies.log.saveHint"), Modifier.fillMaxWidth(), style = Sb.type.small, color = Sb.colors.muted, textAlign = TextAlign.Center)
    }
    if (picking) DayDialog(LocalDate.parse(picked), { picking = false }) { if (it != null) picked = it.toString() }
}
