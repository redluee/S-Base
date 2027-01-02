package nl.sbase.workout.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ArrowUpDown
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Save
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Trophy
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.workout.PersonalRecord
import nl.sbase.workout.Session
import nl.sbase.workout.SessionEditor
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.Workouts
import nl.sbase.workout.endAfter
import nl.sbase.workout.inOrder
import nl.sbase.workout.integerInput
import nl.sbase.workout.label
import nl.sbase.workout.personalRecords
import nl.sbase.workout.shown
import nl.sbase.workout.volume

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
            Modifier.fillMaxWidth().imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(t("Workout Review & Edits"), Modifier.semantics { heading() }, style = Sb.type.display.copy(fontSize = 24.sp, lineHeight = 30.sp))
                    Text(t("Review your session performance before saving to history."), style = css(14), color = Sb.colors.muted)
                }
            }
            item {
                RoundCard(gap = 16.dp) {
                    Captioned(t("Workout title")) {
                        SoftInput(name, { name = it.take(200) }, t("Workout title"))
                    }
                    Captioned(t("Notes")) { SoftInput(notes, { notes = it }, t("Notes"), t("Write session feedback, how you felt, details..."), lines = 3) }
                }
            }
            item {
                RoundCard(gap = 12.dp) {
                    Caption(t("Duration Editor"))
                    DurationFields(seconds) { seconds = it }
                }
            }
            item { Performance(session, records) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(t("Save"), ::save, Modifier.fillMaxWidth(), height = 48.dp, style = css(16, 600), busy = busy)
                    PillButton(t("Return to workout"), onReturn, Modifier.fillMaxWidth(), PillKind.Outline, style = css(14, 500), ink = Sb.colors.muted)
                    PillButton(t("Discard Workout"), onDiscard, Modifier.fillMaxWidth(), PillKind.Ghost, style = css(14, 500), ink = Sb.colors.danger)
                }
            }
        }
    }
}

@Composable
private fun Performance(session: Session, records: List<PersonalRecord>) = RoundCard(gap = 16.dp) {
    Caption(t("Performance Summary"))
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Total(Modifier.weight(1f), volume(session.volume) + " kg", t("Total volume lifted"), Sb.colors.accent)
        Box(Modifier.width(1.dp).fillMaxHeight().background(SoftLine))
        Total(Modifier.weight(1f), "${records.size}", t("PRs (Personal Records)"), Sb.colors.text)
    }
    if (records.isEmpty()) Text(
        t("No new personal records this time. Consistency builds strength."), Modifier.fillMaxWidth(), style = css(12), color = Sb.colors.muted, textAlign = TextAlign.Center,
    )
    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.Sparkles, null, Modifier.size(14.dp), tint = Sb.colors.accent)
            Text(t("New PRs Set!"), style = css(12, 500), color = Sb.colors.accent)
        }
        for (record in records) RecordRow(record)
    }
}

@Composable
private fun Total(modifier: Modifier, value: String, label: String, color: Color) = Column(
    modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text(value, style = css(24, 500, tabular = true), color = color, maxLines = 1)
    Text(label, style = css(12), color = Sb.colors.muted, textAlign = TextAlign.Center)
}

@Composable
private fun Captioned(text: String, icon: ImageVector? = null, field: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = Sb.colors.accent)
        Caption(text)
    }
    field()
}

/** A field without a line around it: `bg-white/5 border-none rounded-2xl`. */
@Composable
internal fun SoftInput(
    value: String, onChange: (String) -> Unit, label: String, placeholder: String = "", modifier: Modifier = Modifier, lines: Int = 1,
    style: TextStyle = css(16), keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (lines == 1) ImeAction.Next else ImeAction.Default),
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val edge by animateColorAsState(if (focused) Color(0x80737373) else Color.Transparent, tween(150, easing = Motion.InOut), label = "soft")
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().semantics { contentDescription = label }, textStyle = style.copy(color = Sb.colors.text), singleLine = lines == 1,
        minLines = lines, keyboardOptions = keyboard, interactionSource = source, cursorBrush = SolidColor(Sb.colors.accent),
        decorationBox = { field ->
            Box(
                Modifier.fillMaxWidth().clip(BoxShape).background(Color.White.copy(alpha = 0.05f)).border(2.dp, edge, BoxShape)
                    .heightIn(min = if (lines == 1) 44.dp else 90.dp).padding(horizontal = 12.dp, vertical = 9.dp),
                contentAlignment = if (lines == 1) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.isEmpty()) Text(placeholder, Modifier.fillMaxWidth(), style = style, color = Sb.colors.muted)
                field()
            }
        },
    )
}

@Composable
fun DurationFields(seconds: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val parts = listOf(t("Hours") to seconds / 3600, t("Minutes") to seconds % 3600 / 60, t("Seconds") to seconds % 60)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        parts.forEachIndexed { index, (label, value) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallLabel(label)
                SoftInput(
                    if (value == 0) "" else "$value", { onChange(durationWith(seconds, index, it)) }, label, "0", style = css(18, 500, tabular = true).copy(textAlign = TextAlign.Center),
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (index == 2) ImeAction.Done else ImeAction.Next),
                )
            }
        }
    }
}

/** [seconds] with its hours, minutes or seconds typed over. */
internal fun durationWith(seconds: Int, part: Int, raw: String): Int {
    val typed = (integerInput(raw, 3).toIntOrNull() ?: 0).coerceAtMost(if (part == 0) 99 else 59)
    val parts = intArrayOf(seconds / 3600, seconds % 3600 / 60, seconds % 60).also { it[part] = typed }
    return parts[0] * 3600 + parts[1] * 60 + parts[2]
}

/** `session-records-card.tsx`. */
@Composable
fun RecordsCard(records: List<PersonalRecord>, modifier: Modifier = Modifier) = RoundCard(modifier) {
    Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Lucide.Sparkles, null, Modifier.size(14.dp), tint = Sb.colors.accent)
        Text(t("Records set in this workout").uppercase(), style = css(12, 600).copy(letterSpacing = 0.6.sp), color = Sb.colors.accent)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { for (record in records) RecordRow(record) }
}

@Composable
private fun RecordRow(record: PersonalRecord) = FlowRow(
    Modifier.fillMaxWidth().background(Soft, BoxShape).padding(horizontal = 12.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(2.dp),
) {
    Text(listOfNotNull(record.exerciseName, record.label).joinToString(": "), Modifier.padding(end = 12.dp), style = css(12, 500))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Lucide.Trophy, null, Modifier.size(14.dp), tint = Sb.colors.accent)
        Text(record.shown, style = css(12, 600, tabular = true), color = Sb.colors.accent)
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

    val history by editor.history.collectAsStateWithLifecycle()
    val sessions by rememberDoc(WorkoutDocs.sessions)
    val records = remember(session, history, sessions.data) { personalRecords(session, { history[it] }, sessions.data.orEmpty()) }
    SbScreen(
        session.name ?: t("Workout Session"), onBack = ::leave,
        actions = { OverflowMenu(listOf(
            MenuItem(t("Edit name"), Lucide.Pencil) { naming = true },
            MenuItem(t("workout.app.order"), Lucide.ArrowUpDown, enabled = session.exercises.size > 1) { ordering = true },
        ), t("More options")) },
    ) { padding ->
        ExerciseList(
            editor, session, null, flagEmpty = false, onOrder = { ordering = true }, bottom = padding.calculateBottomPadding() + 24.dp,
            header = {
                Column(Modifier.padding(horizontal = if (LocalConfiguration.current.screenWidthDp > 375) 0.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TimePill(editor.elapsed().toInt()) { seconds -> editor.edit(later = true) { it.copy(completedAt = it.endAfter(seconds.toLong())) } }
                        PillButton(t("Save"), ::leave, icon = Lucide.Save)
                    }
                    RoundCard {
                        Captioned(t("Notes"), Lucide.FileText) {
                            SoftInput(
                                session.notes.orEmpty(), { notes -> editor.edit(later = true) { it.copy(notes = notes) } }, t("Notes"),
                                t("Write session feedback, how you felt, details..."), lines = 2,
                            )
                        }
                    }
                    if (records.isNotEmpty()) RecordsCard(records)
                }
            },
        )
    }
    if (naming) NameDialog("", { naming = false }) { name -> editor.edit { it.copy(name = name) } }
    if (ordering) OrderSheet(session, { ordering = false }) { keys -> editor.edit { it.inOrder(keys) } }
}

/** The length of a finished workout, typed over where it stands. */
@Composable
private fun TimePill(seconds: Int, onChange: (Int) -> Unit) = Row(
    Modifier.background(Soft, CircleShape).height(44.dp).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Icon(Lucide.Timer, null, Modifier.padding(end = 6.dp).size(16.dp), tint = Sb.colors.accent)
    val style = css(16, 500, tabular = true).copy(textAlign = TextAlign.Center, color = Sb.colors.text)
    val names = listOf("Hours", "Minutes", "Seconds")
    for (index in 0..2) {
        if (index > 0) Text(":", style = style, color = Sb.colors.muted)
        val value = listOf(seconds / 3600, seconds % 3600 / 60, seconds % 60)[index]
        val line = Tw.zinc700
        BasicTextField(
            value.toString(), { onChange(durationWith(seconds, index, it.takeLast(2))) },
            Modifier.width(36.dp).drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.semantics { contentDescription = t(names[index]) },
            textStyle = style, singleLine = true, cursorBrush = SolidColor(Sb.colors.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (index == 2) ImeAction.Done else ImeAction.Next),
        )
    }
}
