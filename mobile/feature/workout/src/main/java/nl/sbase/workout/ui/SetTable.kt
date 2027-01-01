package nl.sbase.workout.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.DustBurst
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.InputKind
import nl.sbase.workout.SessionExercise
import nl.sbase.workout.SessionSet
import nl.sbase.workout.SetColumn
import nl.sbase.workout.SetField
import nl.sbase.workout.clockInput
import nl.sbase.workout.columns
import nl.sbase.workout.decimalInput
import nl.sbase.workout.get
import nl.sbase.workout.integerInput
import nl.sbase.workout.isEmptySet
import nl.sbase.workout.isProposal
import nl.sbase.workout.parseClock
import nl.sbase.workout.parseDecimal
import nl.sbase.workout.shiftClockDigits
import nl.sbase.workout.shownValue
import nl.sbase.workout.targetOf

private val CHECK_WIDTH = 52.dp
private val NUMBER_WIDTH = 30.dp

/**
 * The sets of one exercise: type a value, tick it off, swipe it away. A set that is done cannot be swiped. The first
 * open set stands out, because that is the one that the user looks for between two sets.
 */
@Composable
fun SetTable(
    exercise: SessionExercise,
    previous: List<SessionSet>,
    current: Int?,
    flagEmpty: Boolean,
    onValue: (Int, SetField, Double?) -> Unit,
    onToggle: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onTimer: ((Int, Int?) -> Unit)?,
) {
    val columns = exercise.columns(previous)
    val rows = remember { mutableStateListOf<Int>() }
    var last by remember { mutableStateOf(0) }
    while (rows.size < exercise.sets.size) rows += last++
    while (rows.size > exercise.sets.size) rows.removeAt(rows.lastIndex)

    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.width(NUMBER_WIDTH))
            for (column in columns) Text(
                column.label + if (column.perSide) " (${t("per side")})" else "", Modifier.weight(1f).padding(horizontal = 4.dp),
                style = Sb.type.tiny, color = Sb.colors.muted, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (onTimer != null && columns.any { it.kind == InputKind.Time }) Box(Modifier.width(48.dp))
            Box(Modifier.width(CHECK_WIDTH))
        }
        exercise.sets.forEachIndexed { index, set ->
            val row = rows[index]
            key(row) {
                val remove = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("Delete set")) {
                    val place = rows.indexOf(row)
                    if (place >= 0) {
                        rows.removeAt(place)
                        onRemove(place)
                    }
                }
                SwipeRow(toLeft = remove.takeIf { !set.done }, radius = 16.dp) {
                    SetRow(exercise, set, index, previous, columns, index == current, flagEmpty && exercise.isEmptySet(set, previous), onValue, onToggle, onTimer)
                }
            }
        }
    }
}

@Composable
private fun SetRow(
    exercise: SessionExercise, set: SessionSet, index: Int, previous: List<SessionSet>, columns: List<SetColumn>, current: Boolean, flagged: Boolean,
    onValue: (Int, SetField, Double?) -> Unit, onToggle: (Int) -> Unit, onTimer: ((Int, Int?) -> Unit)?,
) {
    val target = exercise.targetOf(index, previous)
    val fill by animateColorAsState(
        if (set.done) Sb.colors.accent.copy(alpha = 0.07f).compositeOnSurface() else Sb.colors.surface, label = "set",
    )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(fill).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${index + 1}", Modifier.width(NUMBER_WIDTH), textAlign = TextAlign.Center, style = Sb.type.label,
            color = if (current) Sb.colors.accent else Sb.colors.muted,
        )
        columns.forEachIndexed { place, column ->
            SetCell(
                column, set[column.field],
                hint = target?.get(column.field)?.let { shownValue(column, it) } ?: if (column.kind == InputKind.Time) "0:00" else "0",
                soft = set.isProposal(column.field, target?.get(column.field)),
                flagged = flagged && column.field != SetField.Weight && column.field != SetField.HeartRate,
                name = "${column.label}, ${t("Set")} ${index + 1}", last = place == columns.lastIndex,
                modifier = Modifier.weight(1f).padding(horizontal = 3.dp),
            ) { onValue(index, column.field, it) }
            if (column.kind == InputKind.Time && onTimer != null) SbIconButton(
                Lucide.Timer, "${t("Start Timer")}, ${t("Set")} ${index + 1}", { onTimer(index, target?.duration) },
                fill = Sb.colors.raised, size = 44.dp, iconSize = 20.dp, enabled = !set.done,
            )
        }
        SetCheck(set.done, current, index + 1) { onToggle(index) }
    }
}

@Composable
private fun Color.compositeOnSurface(): Color = androidx.compose.ui.graphics.lerp(Sb.colors.surface, copy(alpha = 1f), alpha)

@Composable
private fun SetCheck(done: Boolean, current: Boolean, number: Int, onToggle: () -> Unit) {
    val haptics = rememberHaptics()
    var burst by remember { mutableStateOf(0) }
    val size by animateFloatAsState(if (done) 1f else 0.94f, spring(0.4f, 500f), label = "check")
    val fill by animateColorAsState(if (done) Sb.colors.accent else Sb.colors.raised, label = "checkFill")
    val label = if (done) t("Mark set as not completed") else t("Mark set as completed")
    Box(
        Modifier.width(CHECK_WIDTH).height(50.dp).tap(shape = CircleShape, role = Role.Checkbox) {
            if (done) haptics.tick() else {
                haptics.confirm()
                burst++
            }
            onToggle()
        }.semantics {
            contentDescription = "$label, ${t("Set")} $number"
            stateDescription = if (done) t("Done") else ""
        },
        contentAlignment = Alignment.Center,
    ) {
        DustBurst(burst, Sb.colors.accent, Modifier.size(50.dp))
        Box(
            Modifier.size(38.dp).graphicsLayer { scaleX = size; scaleY = size }.clip(CircleShape).background(fill)
                .then(if (current && !done) Modifier.border(1.5.dp, Sb.colors.accent.copy(alpha = 0.7f), CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.Check, null, Modifier.size(19.dp), tint = if (done) Sb.colors.onAccent else Sb.colors.muted) }
    }
}

/** One value. Everything is selected on focus, so typing replaces it. */
@Composable
private fun SetCell(
    column: SetColumn, value: Double?, hint: String, soft: Boolean, flagged: Boolean, name: String, last: Boolean,
    modifier: Modifier = Modifier, onValue: (Double?) -> Unit,
) {
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf(TextFieldValue()) }
    val shown = if (focused) typed else TextFieldValue(shownValue(column, value))
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        // A tap puts the cursor somewhere after the focus arrives.
        withFrameNanos { }
        withFrameNanos { }
        typed = typed.copy(selection = TextRange(0, typed.text.length))
    }
    BasicTextField(
        shown,
        { next ->
            if (!focused) return@BasicTextField
            if (next.text == typed.text) {
                typed = next
                return@BasicTextField
            }
            val text = when (column.kind) {
                InputKind.Time -> if (next.text.none(Char::isDigit)) "" else shiftClockDigits(next.text)
                InputKind.Integer -> integerInput(next.text)
                InputKind.Decimal -> decimalInput(next.text)
            }
            typed = if (text == next.text) next else TextFieldValue(text, TextRange(text.length))
            onValue(if (column.kind == InputKind.Time) parseClock(text)?.toDouble() else parseDecimal(text))
        },
        modifier.semantics { contentDescription = name }.onFocusChanged {
            if (it.isFocused && !focused) typed = TextFieldValue(if (column.kind == InputKind.Time) clockInput(value?.toInt()) else shownValue(column, value))
            focused = it.isFocused
        },
        singleLine = true,
        textStyle = Sb.type.number.copy(
            fontSize = 17.sp, textAlign = TextAlign.Center, color = if (soft && !focused) Sb.colors.muted else Sb.colors.text,
            fontWeight = if (soft && !focused) FontWeight.Normal else FontWeight.SemiBold,
        ),
        cursorBrush = SolidColor(Sb.colors.accent),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (column.kind == InputKind.Decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Next) }, onDone = { focus.clearFocus() }),
        decorationBox = { field ->
            val edge = if (flagged) Sb.colors.danger else if (focused) Sb.colors.accent.copy(alpha = 0.7f) else Color.Transparent
            Box(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(Sb.colors.raised)
                    .border(1.5.dp, edge, RoundedCornerShape(14.dp)).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (shown.text.isEmpty()) Text(hint, style = Sb.type.number.copy(fontSize = 17.sp, fontWeight = FontWeight.Normal), color = Sb.colors.subtle, maxLines = 1)
                field()
            }
        },
    )
}
