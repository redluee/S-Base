package nl.sbase.workout.ui

import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import java.time.Duration
import kotlin.Int
import kotlin.String
import kotlin.Unit
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SwitchKnob
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.ExerciseDraft
import nl.sbase.workout.SetField
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.Workouts
import nl.sbase.workout.decimalInput
import nl.sbase.workout.equipmentList
import nl.sbase.workout.exerciseKey
import nl.sbase.workout.integerInput
import nl.sbase.workout.shiftClockDigits
import nl.sbase.workout.toDraft

/** What the block can do to itself inside a template. */
class BlockMoves(val up: (() -> Unit)?, val down: (() -> Unit)?, val remove: (() -> Unit)?)

/** `exercise-edit-block.tsx`: everything that can be set about an exercise, in one card. */
@Composable
fun ExerciseBlock(
    draft: ExerciseDraft,
    onChange: (ExerciseDraft) -> Unit,
    modifier: Modifier = Modifier,
    index: Int? = null,
    tried: Boolean = false,
    detailed: Boolean = false,
    moves: BlockMoves? = null,
    button: String? = null,
    onCancel: (() -> Unit)? = null,
    onSave: () -> Unit = {},
) {
    var missing by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    RoundCard(modifier, gap = 20.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            if (index != null) Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(24.dp).background(Sb.colors.accent.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
                    Text("${index + 1}", style = css(12, 700, tabular = true), color = Sb.colors.accent)
                }
            }
            NameField(draft, onChange, (tried || missing) && draft.name.isBlank(), Modifier.weight(1f))
            if (moves != null) Row(Modifier.padding(end = 0.dp)) {
                MoveButton(Lucide.ChevronUp, "Move Up", moves.up)
                MoveButton(Lucide.ChevronDown, "Move Down", moves.down)
                if (moves.remove != null) MoveButton(Lucide.X, "Remove", moves.remove)
            }
        }
        CategorySelector(ExerciseKind(draft.category, equipmentList(draft.equipment), draft.assisted), { kind ->
            val next = if (kind.category == draft.category) draft else draft.withCategory(kind.category)
            onChange(next.copy(equipment = kind.equipment.joinToString(", "), assisted = kind.assisted))
        })
        Targets(draft, onChange, detailed)
        if (button != null) Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.03f)))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                if (onCancel != null) SbButton(t("Cancel"), onCancel, kind = ButtonKind.Outline)
                SbButton(button, {
                    focus.clearFocus()
                    if (draft.name.isBlank()) missing = true else onSave()
                }, kind = ButtonKind.Primary, icon = Lucide.Check)
            }
        }
    }
}

@Composable
private fun MoveButton(icon: ImageVector, label: String, onClick: (() -> Unit)?) =
    SbIconButton(icon, t(label), onClick ?: {}, Modifier.graphicsLayer { alpha = if (onClick != null) 1f else 0.4f }, enabled = onClick != null, size = 44.dp, iconSize = 20.dp, tint = Sb.colors.muted)

private fun number(type: KeyboardType = KeyboardType.Number) = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Next)

/** The name, with known exercises under it while it is typed. Choosing one fills in what was done last time. */
@Composable
private fun NameField(draft: ExerciseDraft, onChange: (ExerciseDraft) -> Unit, missing: Boolean, modifier: Modifier) {
    val core = LocalCore.current
    val scope = rememberCoroutineScope()
    val known by rememberDoc(WorkoutDocs.exercises)
    var typing by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(draft)
    Column(modifier) {
        SbField(
            draft.name, {
                typing = true
                onChange(draft.copy(name = it))
            },
            t("Exercise Name"), placeholder = t("Exercise Name"), showLabel = false, error = if (missing) t("Exercise name is required.") else null,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        )
        val found = if (!typing || draft.name.isBlank()) emptyList()
        else matching(known.data.orEmpty(), draft.name).filter { exerciseKey(it.name) != exerciseKey(draft.name) }.take(4)
        if (found.isNotEmpty()) Column(
            Modifier.padding(top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Tw.zinc900).border(1.dp, SoftLine, RoundedCornerShape(10.dp)),
        ) {
            for (item in found) SuggestionRow(item, small = true) {
                typing = false
                scope.launch {
                    val last = Workouts.of(core).suggestion(item.name, null)?.toDraft()
                    onChange(last?.copy(id = now.id) ?: now.copy(name = item.name, equipment = item.allEquipment.joinToString(", ")).withCategory(item.shownCategory))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Targets(draft: ExerciseDraft, onChange: (ExerciseDraft) -> Unit, detailed: Boolean) {
    var effort by rememberSaveable { mutableStateOf(draft.rpe.isNotEmpty()) }
    var heart by rememberSaveable { mutableStateOf(draft.heartRate.isNotEmpty()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallLabel(t("Track Targets"), 600)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TrackChip(t("Reps"), draft.tracksReps) { onChange(draft.toggle(SetField.Reps)) }
            TrackChip(t("Time"), draft.tracksTime) { onChange(draft.toggle(SetField.Duration)) }
            TrackChip(t("Weight"), draft.tracksWeight) { onChange(draft.toggle(SetField.Weight)) }
            TrackChip(t("Distance"), draft.tracksDistance) { onChange(draft.toggle(SetField.Distance)) }
            if (detailed) TrackChip("RPE", effort) {
                effort = !effort
                if (!effort) onChange(draft.copy(rpe = ""))
            }
            if (detailed) TrackChip(t("Heart Rate"), heart) {
                heart = !heart
                if (!heart) onChange(draft.copy(heartRate = ""))
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val setsField = @Composable { modifier: Modifier ->
            Small(draft.sets, { onChange(draft.copy(sets = integerInput(it, 2))) }, t("Sets"), modifier, "3", centred = true)
        }
        when {
            draft.tracksReps -> Labeled(t("Sets x Reps"), Modifier.width(121.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    setsField(Modifier.weight(1f))
                    Text("✕", style = css(12, 700), color = Sb.colors.muted)
                    Small(draft.reps, { onChange(draft.copy(reps = integerInput(it, 3))) }, t("Reps"), Modifier.weight(1f), "10", centred = true)
                }
            }
            draft.tracksTime -> Labeled(t("Sets × Time"), Modifier.width(184.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    setsField(Modifier.width(52.dp))
                    Text("✕", style = css(12, 700), color = Sb.colors.muted)
                    ClockField(draft.duration, { onChange(draft.copy(duration = it)) }, t("Time"), Modifier.weight(1f))
                }
            }
            else -> Labeled(t("Sets"), Modifier.width(80.dp)) { setsField(Modifier) }
        }
        if (draft.tracksWeight) Labeled(
            t(if (draft.category != "Bodyweight") "Weight" else if (draft.assisted) "Assisted (kg)" else "Added Weight (kg)"), Modifier.width(103.dp),
        ) { Small(draft.weight, { onChange(draft.copy(weight = decimalInput(it))) }, t("Weight"), Modifier, "kg", KeyboardType.Decimal) }
        if (draft.tracksDistance) Labeled(t("Distance"), Modifier.width(140.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Small(draft.distance, { onChange(draft.copy(distance = decimalInput(it))) }, t("Distance"), Modifier.weight(1f), "0,0", KeyboardType.Decimal)
                Box(
                    Modifier.tap(label = t("Toggle distance unit"), shape = RoundedCornerShape(8.dp)) { onChange(draft.copy(inMeters = !draft.inMeters)) }
                        .background(Color.White.copy(alpha = 0.05f)).border(1.dp, SoftLine, RoundedCornerShape(8.dp)).size(44.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(if (draft.inMeters) "m" else "km", style = css(12, 600), color = Sb.colors.muted) }
            }
        }
        Labeled(t("Rest Time"), Modifier.width(103.dp)) { ClockField(draft.rest, { onChange(draft.copy(rest = it)) }, t("Rest Time")) }
        if (effort && detailed) Labeled("RPE", Modifier.width(80.dp)) {
            Small(draft.rpe, {
                val text = decimalInput(it, 1)
                onChange(draft.copy(rpe = if ((text.replace(',', '.').toDoubleOrNull() ?: 0.0) > 10) "10" else text))
            }, t("workout.app.rpe"), Modifier, "0–10", KeyboardType.Decimal)
        }
        if (heart && detailed) Labeled(t("Heart Rate"), Modifier.width(103.dp)) {
            Small(draft.heartRate, { onChange(draft.copy(heartRate = integerInput(it, 3))) }, t("Heart Rate"), Modifier, "bpm")
        }
        Labeled(t("Per Side"), Modifier.width(80.dp), centred = true) {
            val haptics = rememberHaptics()
            Box(
                Modifier.size(56.dp, 44.dp).toggleable(draft.perSide, null, null, role = Role.Switch) {
                    haptics.tick()
                    onChange(draft.copy(perSide = it))
                }.semantics { contentDescription = t("Per Side") },
                contentAlignment = Alignment.Center,
            ) { SwitchKnob(draft.perSide) }
        }
    }
}

@Composable
internal fun SmallLabel(text: String, weight: Int = 500) =
    Text(text.uppercase(), style = css(11, weight).copy(letterSpacing = 0.55.sp), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Labeled(text: String, modifier: Modifier, centred: Boolean = false, field: @Composable () -> Unit) = Column(
    modifier, verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start,
) {
    SmallLabel(text)
    field()
}

@Composable
private fun Small(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier, placeholder: String, type: KeyboardType = KeyboardType.Number, centred: Boolean = false,
) = SbField(
    value, onChange, label, modifier, placeholder = placeholder, showLabel = false, keyboard = number(type),
    textStyle = css(16, 500, tabular = true).let { if (centred) it.copy(textAlign = TextAlign.Center) else it },
)

@Composable
private fun TrackChip(text: String, on: Boolean, onTap: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val quick = tween<Color>(150, easing = Motion.InOut)
    val accent = Sb.colors.accent
    val fill by animateColorAsState(if (on) accent.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.05f), quick, label = "track")
    val edge by animateColorAsState(if (on) accent.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f), quick, label = "trackEdge")
    Row(
        Modifier.tap(shape = shape, onTap = onTap).background(fill).border(1.dp, edge, shape).heightIn(min = 44.dp).padding(horizontal = 16.dp)
            .semantics { selected = on },
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = css(12, 500), color = if (on) accent else Sb.colors.muted, maxLines = 1)
        if (on) Text("✓", style = css(10, 500), color = accent.copy(alpha = 0.7f))
    }
}

/** Minutes and seconds; digits come in from the right. */
@Composable
fun ClockField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) = Small(
    value, { onChange(if (it.none(Char::isDigit)) "" else shiftClockDigits(it)) }, label, modifier, "MM:SS",
)
