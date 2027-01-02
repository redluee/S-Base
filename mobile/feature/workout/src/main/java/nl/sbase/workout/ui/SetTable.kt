package nl.sbase.workout.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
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
import kotlin.Int
import kotlin.String
import kotlin.Unit
import kotlin.collections.List
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.Tw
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

private val NUMBER_WIDTH = 28.dp
private val CHECK_WIDTH = 44.dp
private val TIME_WIDTH = 136.dp

/** `workout-sets-table.tsx`: type a value, tick it off, swipe it away. A set that is done cannot be swiped. */
@Composable
fun SetTable(
    exercise: SessionExercise,
    previous: List<SessionSet>,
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
    fun RowScope.place(column: SetColumn) = if (column.kind == InputKind.Time && onTimer != null && columns.size > 1) Modifier.width(TIME_WIDTH) else Modifier.weight(1f)

    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.width(NUMBER_WIDTH))
            for (column in columns) Row(place(column).padding(bottom = 4.dp)) {
                Column(Modifier.weight(1f).padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        column.label.uppercase(), style = css(11, 500, height = 14).copy(letterSpacing = 0.66.sp),
                        color = Sb.colors.muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (column.perSide) Text("(${t("per side")})", style = css(10, height = 13), color = Sb.colors.muted, textAlign = TextAlign.Center, maxLines = 1)
                }
                if (column.kind == InputKind.Time && onTimer != null) Box(Modifier.weight(1f))
            }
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
                SwipeRow(toLeft = remove.takeIf { !set.done }, radius = 0.dp) {
                    val base = if (LocalConfiguration.current.screenWidthDp > 375) Sb.colors.surface else Sb.colors.background
                    val fill by animateColorAsState(if (set.done) Sb.colors.accent.copy(alpha = 0.04f).compositeOver(base) else base, tween(150, easing = Motion.Out), label = "set")
                    Row(Modifier.fillMaxWidth().background(fill), verticalAlignment = Alignment.CenterVertically) {
                        val target = exercise.targetOf(index, previous)
                        val flagged = flagEmpty && exercise.isEmptySet(set, previous)
                        Text("${index + 1}", Modifier.width(NUMBER_WIDTH).padding(start = 12.dp), style = css(12, 500, tabular = true), color = Tw.zinc400, maxLines = 1)
                        columns.forEachIndexed { place, column ->
                            Row(place(column), verticalAlignment = Alignment.CenterVertically) {
                                SetCell(
                                    column, set[column.field],
                                    hint = target?.get(column.field)?.let { shownValue(column, it) } ?: when (column.kind) {
                                        InputKind.Time -> "MM:SS"
                                        InputKind.Decimal -> "0,0"
                                        InputKind.Integer -> "0"
                                    },
                                    soft = set.isProposal(column.field, target?.get(column.field)),
                                    flagged = flagged && column.field != SetField.Weight && column.field != SetField.HeartRate,
                                    name = "${column.label}, ${t("Set")} ${index + 1}", last = place == columns.lastIndex,
                                    modifier = Modifier.weight(1f).padding(2.dp),
                                ) { onValue(index, column.field, it) }
                                if (column.kind == InputKind.Time && onTimer != null) TimerButton(index, Modifier.weight(1f).padding(2.dp)) { onTimer(index, target?.duration) }
                            }
                        }
                        SetCheck(set.done, index + 1) { onToggle(index) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerButton(index: Int, modifier: Modifier, onTap: () -> Unit) = Box(
    modifier.tap(shape = BoxShape, scale = 0.95f, onTap = onTap).background(SoftLine).height(44.dp)
        .semantics { contentDescription = "${t("Start Timer")}, ${t("Set")} ${index + 1}" },
    contentAlignment = Alignment.Center,
) { Icon(Lucide.Timer, null, Modifier.size(20.dp), tint = Tw.zinc300) }

/** Ticked off: the circle pops, a ring runs out of it and the check comes up, as `todo-check-pop`, `-ring` and `-fade-up` do. */
@Composable
private fun SetCheck(done: Boolean, number: Int, onToggle: () -> Unit) {
    val haptics = rememberHaptics()
    val calm = Sb.reducedMotion
    val accent = Sb.colors.accent
    val time = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed && !calm) 0.9f else 1f, tween(150, easing = Motion.Out), label = "press")
    val fill by animateColorAsState(if (done) accent else Soft, tween(150, easing = Motion.Out), label = "checkFill")
    val label = if (done) t("Mark set as not completed") else t("Mark set as completed")
    Box(
        Modifier.size(CHECK_WIDTH, 48.dp).clickable(source, null, role = Role.Checkbox) {
            if (done) haptics.tick() else {
                haptics.confirm()
                if (!calm) scope.launch {
                    time.snapTo(0f)
                    time.animateTo(1f, tween(RING_MS, easing = LinearEasing))
                }
            }
            onToggle()
        }.semantics {
            contentDescription = "$label, ${t("Set")} $number"
            stateDescription = if (done) t("Done") else ""
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(36.dp)) {
            if (time.value >= 1f) return@Canvas
            val at = Motion.EaseOut.transform(time.value)
            drawCircle(accent.copy(alpha = 0.55f * (1 - at)), size.width / 2 * (1 + 0.9f * at), style = Stroke(2.dp.toPx() * (1 + 0.9f * at)))
        }
        Box(
            Modifier.graphicsLayer {
                scaleX = press * popAt(time.value * RING_MS / POP_MS)
                scaleY = scaleX
            }.then(if (done) Modifier.glow(accent.copy(alpha = 0.45f), 16.dp) else Modifier).size(36.dp).background(fill, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (done) BoldCheck else Lucide.Check, null,
                Modifier.size(16.dp).graphicsLayer {
                    val at = Motion.EaseOut.transform((time.value * RING_MS / MARK_MS).coerceAtMost(1f))
                    translationY = 6.dp.toPx() * (1 - at)
                    alpha = (if (done) 1f else 0.25f) * at
                },
                tint = if (done) Sb.colors.onAccent else Tw.zinc500,
            )
        }
    }
}

private const val RING_MS = 360
private const val POP_MS = 220f
private const val MARK_MS = 160f

/** `todo-check-pop`: 0.82, 1.08 at 60%, 1. */
internal fun popAt(now: Float): Float = when {
    now >= 1f -> 1f
    now < 0.6f -> 0.82f + 0.26f * Motion.EaseOut.transform(now / 0.6f)
    else -> 1.08f - 0.08f * Motion.EaseOut.transform((now - 0.6f) / 0.4f)
}

/** One value. Everything is selected on focus, so typing replaces it. */
@Composable
private fun SetCell(
    column: SetColumn, value: Double?, hint: String, soft: Boolean, flagged: Boolean, name: String, last: Boolean,
    modifier: Modifier = Modifier, onValue: (Double?) -> Unit,
) {
    val focus = LocalFocusManager.current
    val proposal = css(16, tabular = true).copy(textAlign = TextAlign.Center, color = Sb.colors.muted, fontStyle = FontStyle.Italic)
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
        textStyle = if (soft && !focused) proposal else css(16, 600, tabular = true).copy(textAlign = TextAlign.Center, color = Sb.colors.text),
        cursorBrush = SolidColor(Sb.colors.accent),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (column.kind == InputKind.Decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Next) }, onDone = { focus.clearFocus() }),
        decorationBox = { field ->
            val edge by animateColorAsState(
                if (flagged) Tw.red500 else if (focused) Sb.colors.accent.copy(alpha = 0.5f) else Color.Transparent, tween(150, easing = Motion.InOut), label = "edge",
            )
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(BoxShape).background(if (!flagged) Soft else if (Sb.colors.isLight) Sb.colors.dangerSurface else Color(0x33460809))
                    .border(1.dp, edge, BoxShape).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (shown.text.isEmpty()) Text(hint, style = proposal, maxLines = 1)
                field()
            }
        },
    )
}
