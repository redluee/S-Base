package nl.sbase.workout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trophy
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.workout.PersonalRecord
import nl.sbase.workout.SessionEditor
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.Workouts
import nl.sbase.workout.endAfter
import nl.sbase.workout.inOrder
import nl.sbase.workout.integerInput
import nl.sbase.workout.label
import nl.sbase.workout.personalRecords
import nl.sbase.workout.shown

/** What was done, just before it goes into the history: name, notes, length and the records. */
@Composable
fun SummaryScreen(editor: SessionEditor, workouts: Workouts, onReturn: () -> Unit, onDiscard: () -> Unit, onSaved: (Boolean) -> Unit) {
    val state by editor.state.collectAsStateWithLifecycle()
    val session = state.data ?: return
    val history by editor.history.collectAsStateWithLifecycle()
    val sessions by rememberDoc(WorkoutDocs.sessions)
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val started = remember { editor.elapsed().toInt() }
    var name by rememberSaveable { mutableStateOf(session.name.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(session.notes.orEmpty()) }
    var seconds by rememberSaveable { mutableStateOf(started) }
    var busy by remember { mutableStateOf(false) }
    val records = remember(session, history, sessions.data, seconds) {
        personalRecords(session, { history[it] }, sessions.data.orEmpty(), seconds.toLong())
    }
    BackHandler(onBack = onReturn)

    fun save() {
        if (busy) return
        busy = true
        haptics.confirm()
        scope.launch {
            editor.finish(name.trim(), notes, seconds.toLong())
            workouts.follow(null)
            onSaved(records.isNotEmpty())
        }
    }

    SbScreen(t("Finish"), onBack = onReturn) { padding ->
        LazyColumn(
            Modifier.fillMaxWidth().imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Columns {
                    Tile(Modifier.weight(1f)) { Figure(t("Total volume lifted"), nl.sbase.workout.volume(session.volume), unit = "kg", color = Sb.colors.accent) }
                    Tile(Modifier.weight(1f)) { Figure(t("Sets completed"), "${session.doneSets}", unit = "/ ${session.totalSets}") }
                }
            }
            item { RecordsCard(records) }
            item {
                SbCard {
                    Text(t("Duration Editor"), style = Sb.type.title)
                    DurationFields(seconds, Modifier.padding(top = 10.dp)) { seconds = it }
                }
            }
            item {
                SbCard {
                    SbField(
                        name, { name = it.take(200) }, t("Workout title"),
                        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    )
                    SbField(
                        notes, { notes = it }, t("Notes"), Modifier.padding(top = 12.dp), placeholder = t("Write session feedback, how you felt, details..."),
                        singleLine = false, minLines = 3, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbButton(t("Save"), ::save, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Check, busy = busy)
                    SbButton(t("Return to workout"), onReturn, Modifier.fillMaxWidth(), ButtonKind.Outline)
                    SbButton(t("Discard Workout"), onDiscard, Modifier.fillMaxWidth(), ButtonKind.Danger)
                }
            }
        }
    }
}

@Composable
fun DurationFields(seconds: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val parts = listOf(t("Hours") to seconds / 3600, t("Minutes") to seconds % 3600 / 60, t("Seconds") to seconds % 60)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        parts.forEachIndexed { index, (label, value) ->
            SbField(
                if (value == 0) "" else "$value", { raw ->
                    val typed = (integerInput(raw, 3).toIntOrNull() ?: 0).coerceAtMost(if (index == 0) 99 else 59)
                    val next = parts.mapIndexed { place, part -> if (place == index) typed else part.second }
                    onChange(next[0] * 3600 + next[1] * 60 + next[2])
                },
                label, Modifier.weight(1f), placeholder = "0",
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (index == 2) ImeAction.Done else ImeAction.Next),
            )
        }
    }
}

@Composable
fun RecordsCard(records: List<PersonalRecord>, modifier: Modifier = Modifier) = SbCard(modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Lucide.Trophy, null, Modifier.size(18.dp), tint = if (records.isEmpty()) Sb.colors.subtle else Sb.colors.accent)
        Text(
            when (records.size) {
                0 -> t("PRs (Personal Records)")
                1 -> t("workout.app.recordOne")
                else -> t("workout.app.records", "count" to records.size)
            },
            style = Sb.type.title,
        )
    }
    if (records.isEmpty()) Text(
        t("No new personal records this time. Consistency builds strength."), Modifier.padding(top = 6.dp), style = Sb.type.small, color = Sb.colors.muted,
    )
    else Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { for (record in records) RecordRow(record) }
}

@Composable
private fun RecordRow(record: PersonalRecord) = Inset {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(record.exerciseName ?: record.label, style = Sb.type.label)
            if (record.exerciseName != null) Text(record.label, style = Sb.type.small, color = Sb.colors.muted)
        }
        Text(record.shown, style = Sb.type.label.copy(fontFeatureSettings = "tnum"), color = Sb.colors.accent)
    }
}

/** A finished workout, to correct what was typed in. Every change is saved at once. */
@Composable
fun EditSessionScreen(editor: SessionEditor) {
    val state by editor.state.collectAsStateWithLifecycle()
    val session = state.data ?: return
    val scope = rememberCoroutineScope()
    val back = nl.sbase.core.ui.LocalBack.current
    var naming by rememberSaveable { mutableStateOf(false) }
    var ordering by rememberSaveable { mutableStateOf(false) }

    fun leave() {
        scope.launch {
            editor.flush()
            back()
        }
    }

    SbScreen(t("workout.app.editWorkout"), onBack = ::leave, actions = { SbButton(t("Done"), ::leave, Modifier.padding(end = 10.dp), ButtonKind.Primary, compact = true) }) { padding ->
        ExerciseList(
            editor, session, null, flagEmpty = false, onOrder = { ordering = true },
            padding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = padding.calculateBottomPadding()),
            header = {
                SbCard {
                    SbField(
                        session.name.orEmpty(), { name -> if (name.isNotBlank()) editor.edit(later = true) { it.copy(name = name.take(200)) } else naming = true },
                        t("Workout title"), keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    )
                    DurationFields(editor.elapsed().toInt(), Modifier.padding(top = 12.dp)) { seconds ->
                        editor.edit(later = true) { it.copy(completedAt = it.endAfter(seconds.toLong())) }
                    }
                    SbField(
                        session.notes.orEmpty(), { notes -> editor.edit(later = true) { it.copy(notes = notes) } }, t("Notes"), Modifier.padding(top = 12.dp),
                        placeholder = t("Write session feedback, how you felt, details..."), singleLine = false, minLines = 2,
                        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                }
            },
        )
    }
    if (naming) NameDialog("", { naming = false }) { name -> editor.edit { it.copy(name = name) } }
    if (ordering) OrderSheet(session, { ordering = false }) { keys -> editor.edit { it.inOrder(keys) } }
}
