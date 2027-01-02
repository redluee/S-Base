package nl.sbase.workout.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Ruler
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import java.time.LocalDate
import kotlin.String
import kotlin.Unit
import kotlinx.coroutines.flow.filter
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.BodyField
import nl.sbase.workout.Measurement
import nl.sbase.workout.MeasurementPhoto
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.bmi
import nl.sbase.workout.decimalInput
import nl.sbase.workout.fatMass
import nl.sbase.workout.inputText
import nl.sbase.workout.knownHeight
import nl.sbase.workout.label
import nl.sbase.workout.number
import nl.sbase.workout.parseDecimal
import nl.sbase.workout.value
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.SignalDark
import nl.sbase.core.ui.Tw

private fun texts(log: Measurement?) = BodyField.entries.filter { it != BodyField.FatMass }.associate { it.id to inputText(log?.let(it.value)) }

/** A measurement of one day. A day that was measured before opens with those values, so nothing gets lost. */
@Composable
fun MeasurementSheet(log: Measurement?, onClose: () -> Unit) {
    val core = LocalCore.current
    val state by rememberDoc(WorkoutDocs.measurements)
    val all = state.data.orEmpty()
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    fun fresh(day: LocalDate) = all.firstOrNull { it.date == day.toString() }?.let(::texts)
        ?: (texts(null) + (BodyField.Height.id to inputText(knownHeight(day, all))))

    var day by rememberSaveable { mutableStateOf((log?.date?.let(Dates::day) ?: Dates.today()).toString()) }
    val date = LocalDate.parse(day)
    var fields by rememberSaveable { mutableStateOf(HashMap(log?.let(::texts) ?: fresh(date))) }
    var first by rememberSaveable { mutableStateOf(fields) }
    var more by rememberSaveable { mutableStateOf(BodyField.circumferences.any { !fields[it.id].isNullOrEmpty() }) }
    val same = all.firstOrNull { it.date == day }
    val taken = log != null && same != null && core.store.currentId(same.measurementId) != core.store.currentId(log.measurementId)
    val weight = parseDecimal(fields[BodyField.Weight.id].orEmpty())
    val mass = fatMass(weight, parseDecimal(fields[BodyField.Fat.id].orEmpty()))
    val filled = fields.any { (key, value) -> key != BodyField.Height.id && value.isNotEmpty() }

    SbSheet(onClose, title = t(if (log != null || same != null) "Edit measurement" else "New measurement"), unsaved = fields != first) { close ->
        DayField(date, { picked ->
            if (picked == null) return@DayField
            day = minOf(picked, Dates.today()).toString()
            if (log == null && (fields == first || all.any { it.date == day })) {
                fields = HashMap(fresh(LocalDate.parse(day)))
                first = fields
                more = BodyField.circumferences.any { !fields[it.id].isNullOrEmpty() }
            }
        }, t("Date"), error = if (taken) t("A measurement already exists for this date.") else null)
        if (log == null && same != null) Text(t("workout.app.sameDay"), style = css(12), color = Sb.colors.muted)

        @Composable
        fun field(item: BodyField, modifier: Modifier, last: Boolean = false) = Boxed(t(item.label), item.unit, modifier) {
            SoftBox(
                fields[item.id].orEmpty(), { text -> fields = HashMap(fields + (item.id to decimalInput(text, 2))) }, t(item.label),
                KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (last) ImeAction.Done else ImeAction.Next),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((left, right) in listOf(BodyField.Height to BodyField.Weight, BodyField.Fat to BodyField.Muscle)) Columns(gap = 10.dp) {
                field(left, Modifier.weight(1f))
                field(right, Modifier.weight(1f), right == BodyField.Muscle && !more)
            }
            Columns(gap = 10.dp) {
                Boxed(t("Fat Mass"), "kg", Modifier.weight(1f)) { Given(mass?.let { number(it, 1) } ?: t("workout.body.calculated"), mass != null) }
                val index = bmi(weight, parseDecimal(fields[BodyField.Height.id].orEmpty()))
                Boxed("BMI", "", Modifier.weight(1f)) { Given(index?.let { number(it, 1) } ?: t("workout.body.calculated"), index != null) }
            }
        }
        Row(
            Modifier.tap(shape = CircleShape) { more = !more }.heightIn(min = 44.dp).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.Ruler, null, Modifier.size(14.dp), tint = Sb.colors.accent)
            Text(t(if (more) "Lichaamsmetingen verbergen" else "+ Lichaamsmetingen toevoegen"), style = css(12, 600), color = Sb.colors.accent)
            Icon(if (more) Lucide.ChevronUp else Lucide.ChevronDown, null, Modifier.size(14.dp), tint = Sb.colors.accent)
        }
        if (more) Column(Modifier.enter(Entrance(200, Motion.Ease)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (pair in BodyField.circumferences.chunked(2)) Columns(gap = 10.dp) {
                for (item in pair) field(item, Modifier.weight(1f), item == BodyField.Calves)
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            PillButton(t("Cancel"), close, kind = PillKind.Outline, style = css(14, 500))
            PillButton(t("Save"), {
                focus.clearFocus()
                val values = BodyField.entries.associateWith { if (it == BodyField.FatMass) mass else parseDecimal(fields[it.id].orEmpty()) }
                val known = log ?: same
                actions.submit(if (known == null) WorkoutChanges.saveMeasurement(date, values) else WorkoutChanges.editMeasurement(known.measurementId, date, values))
                haptics.confirm()
                close()
            }, enabled = filled && !taken)
        }
    }
}

@Composable
private fun Boxed(label: String, unit: String, modifier: Modifier, field: @Composable () -> Unit) = Column(
    modifier.background(Soft, BoxShape).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    Text((if (unit.isEmpty()) label else "$label ($unit)").uppercase(), style = css(10, 700), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    field()
}

private val InputShape = RoundedCornerShape(12.dp)

@Composable
private fun Given(text: String, known: Boolean) = Box(
    Modifier.fillMaxWidth().background(Tw.black.copy(alpha = 0.4f), InputShape).heightIn(min = 44.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart,
) { Text(text, style = css(if (known) 16 else 12, tabular = true), color = Sb.colors.muted, maxLines = 1) }

@Composable
private fun SoftBox(value: String, onChange: (String) -> Unit, label: String, keyboard: KeyboardOptions) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val edge by animateColorAsState(if (focused) Sb.colors.accent else Sb.colors.field, tween(150, easing = Motion.InOut), label = "box")
    BasicTextField(
        value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = label }, textStyle = css(16, 500, tabular = true).copy(color = Sb.colors.text), singleLine = true,
        keyboardOptions = keyboard, interactionSource = source, cursorBrush = SolidColor(Sb.colors.accent),
        decorationBox = { field ->
            Box(
                Modifier.fillMaxWidth().background(Sb.colors.background, InputShape).border(1.dp, edge, InputShape).heightIn(min = 44.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart,
            ) { field() }
        },
    )
}

/** A progress photo over the whole screen. Two fingers zoom. */
@Composable
fun PhotoViewer(photo: MeasurementPhoto, onClose: () -> Unit) {
    val actions = rememberActions()
    val confirm = rememberConfirm()
    var scale by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    val zoom = rememberTransformableState { by, pan, _ ->
        scale = (scale * by).coerceIn(1f, 5f)
        shift = if (scale == 1f) Offset.Zero else shift + pan
    }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        SbTheme(SignalDark) {
            Box(Modifier.fillMaxSize().enter(Entrance(200, Motion.Ease)).background(Color.Black.copy(alpha = 0.9f)).safeDrawingPadding().padding(16.dp)) {
                SbImage(
                    photo.filePath, t("workout.body.photoLarge"),
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            scale = if (scale > 1f) 1f else 2.5f
                            shift = Offset.Zero
                        })
                    }.transformable(zoom, canPan = { scale > 1f }).graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = shift.x
                        translationY = shift.y
                    },
                    ContentScale.Fit,
                )
                Row(Modifier.align(Alignment.TopEnd).padding(0.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbIconButton(Lucide.Trash2, t("Delete photo"), {
                        confirm(t("workout.body.photoDeleteConfirm")) {
                            actions.submit(WorkoutChanges.deletePhoto(photo.photoId))
                            onClose()
                        }
                    }, fill = Color.Black.copy(alpha = 0.6f))
                    SbIconButton(Lucide.X, t("app.close"), onClose, fill = Color.Black.copy(alpha = 0.6f))
                }
            }
        }
    }
}
