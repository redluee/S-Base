package nl.sbase.workout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.workout.EQUIPMENT_BY_CATEGORY
import nl.sbase.workout.ExerciseDraft
import nl.sbase.workout.MAX_SETS
import nl.sbase.workout.SetField
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.decimalInput
import nl.sbase.workout.equipmentList
import nl.sbase.workout.exerciseKey
import nl.sbase.workout.integerInput
import nl.sbase.workout.shiftClockDigits

/** Everything that can be set about an exercise, for a template and for a workout. */
@Composable
fun ExerciseForm(draft: ExerciseDraft, onChange: (ExerciseDraft) -> Unit, button: String, detailed: Boolean = false, onSave: () -> Unit) {
    var missing by rememberSaveable { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        NameField(draft, onChange, missing && draft.name.isBlank())
        KindPicker(draft, onChange)
        Stepper(t("Sets"), draft.setCount, { onChange(draft.copy(sets = it.toString())) })
        Column {
            Text(t("workout.app.track"), Modifier.padding(bottom = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SbChip(t("Weight"), draft.tracksWeight, { onChange(draft.toggle(SetField.Weight)) })
                SbChip(t("Reps"), draft.tracksReps, { onChange(draft.toggle(SetField.Reps)) })
                SbChip(t("Time"), draft.tracksTime, { onChange(draft.toggle(SetField.Duration)) })
                SbChip(t("Distance"), draft.tracksDistance, { onChange(draft.toggle(SetField.Distance)) })
            }
        }
        Values(draft, onChange)
        SbSwitch(t("Per side"), draft.perSide, { onChange(draft.copy(perSide = it)) }, detail = t("workout.app.perSideDetail"))
        if (draft.category == "Bodyweight") SbSwitch(t("Assisted"), draft.assisted, { onChange(draft.copy(assisted = it)) }, detail = t("workout.app.assistedDetail"))
        if (detailed) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SbField(
                draft.rpe, { onChange(draft.copy(rpe = decimalInput(it, 1).let { text -> if ((text.replace(',', '.').toDoubleOrNull() ?: 0.0) > 10) "10" else text })) },
                t("workout.app.rpe"), Modifier.weight(1f), placeholder = "0–10", keyboard = number(KeyboardType.Decimal),
            )
            SbField(draft.heartRate, { onChange(draft.copy(heartRate = integerInput(it, 3))) }, t("Heart Rate"), Modifier.weight(1f), suffix = "bpm", keyboard = number())
        }
        SbButton(button, {
            focus.clearFocus()
            if (draft.name.isBlank()) missing = true else onSave()
        }, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Check)
    }
}

private fun number(type: KeyboardType = KeyboardType.Number) = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Next)

@Composable
private fun NameField(draft: ExerciseDraft, onChange: (ExerciseDraft) -> Unit, missing: Boolean) {
    val known by rememberDoc(WorkoutDocs.exercises)
    var typing by remember { mutableStateOf(false) }
    Column {
        SbField(
            draft.name, {
                typing = true
                onChange(draft.copy(name = it))
            },
            t("Exercise name"), error = if (missing) t("Exercise name is required.") else null,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        )
        val found = if (!typing || draft.name.isBlank()) emptyList()
        else matching(known.data.orEmpty(), draft.name).filter { exerciseKey(it.name) != exerciseKey(draft.name) }.take(4)
        if (found.isNotEmpty()) ChipRow(Modifier.padding(top = 6.dp), androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            for (item in found) SbChip(item.name, false, {
                typing = false
                onChange(draft.copy(name = item.name, equipment = item.equipment ?: draft.equipment).withCategory(item.shownCategory))
            })
        }
    }
}

@Composable
private fun KindPicker(draft: ExerciseDraft, onChange: (ExerciseDraft) -> Unit) {
    val chosen = equipmentList(draft.equipment)
    Column {
        Text(t("Category"), Modifier.padding(bottom = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
        ChipRow(padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            for (category in EQUIPMENT_BY_CATEGORY.keys) SbChip(t(category), draft.category == category, { onChange(draft.withCategory(category)) })
        }
        Text(t("Equipment"), Modifier.padding(top = 6.dp, bottom = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
        ChipRow(padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            val offered = EQUIPMENT_BY_CATEGORY.getValue(draft.category)
            for (equipment in offered + chosen.filter { it !in offered }) SbChip(t(equipment), equipment in chosen, {
                val next = if (equipment in chosen) chosen - equipment else chosen + equipment
                val assisted = if (equipment == "Assisted Machine") equipment in next else draft.assisted
                onChange(draft.copy(equipment = next.joinToString(", "), assisted = assisted && draft.category == "Bodyweight"))
            })
        }
    }
}

@Composable
private fun Values(draft: ExerciseDraft, onChange: (ExerciseDraft) -> Unit) {
    val fields = buildList<@Composable (Modifier) -> Unit> {
        if (draft.tracksWeight) add { modifier ->
            SbField(
                draft.weight, { onChange(draft.copy(weight = decimalInput(it))) }, t(if (draft.assisted) "Assistance" else "Weight"), modifier,
                suffix = "kg", placeholder = "0", keyboard = number(KeyboardType.Decimal),
            )
        }
        if (draft.tracksReps) add { modifier -> SbField(draft.reps, { onChange(draft.copy(reps = integerInput(it, 3))) }, t("Reps"), modifier, keyboard = number()) }
        if (draft.tracksTime) add { modifier -> ClockField(draft.duration, { onChange(draft.copy(duration = it)) }, t("Time"), modifier) }
        if (draft.tracksDistance) add { modifier ->
            SbField(draft.distance, { onChange(draft.copy(distance = decimalInput(it))) }, t("Distance"), modifier, suffix = "km", placeholder = "0", keyboard = number(KeyboardType.Decimal))
        }
        add { modifier -> ClockField(draft.rest, { onChange(draft.copy(rest = it)) }, t("Rest time"), modifier) }
    }
    for (pair in fields.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (field in pair) field(Modifier.weight(1f))
        if (pair.size == 1) Column(Modifier.weight(1f)) {}
    }
}

/** Minutes and seconds; digits come in from the right. */
@Composable
fun ClockField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) = SbField(
    value, { onChange(if (it.none(Char::isDigit)) "" else shiftClockDigits(it)) }, label, modifier, placeholder = "00:00", keyboard = number(),
)

@Composable
fun Stepper(label: String, value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier, range: IntRange = 1..MAX_SETS) {
    val haptics = rememberHaptics()
    Row(modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, Modifier.weight(1f), style = Sb.type.text)
        SbIconButton(Lucide.Minus, "$label −1", { haptics.tick(); onChange(value - 1) }, enabled = value > range.first, fill = Sb.colors.raised, size = 44.dp, iconSize = 18.dp)
        nl.sbase.core.ui.RollingNumber("$value", Modifier.padding(horizontal = 12.dp), Sb.type.heading)
        SbIconButton(Lucide.Plus, "$label +1", { haptics.tick(); onChange(value + 1) }, enabled = value < range.last, fill = Sb.colors.raised, size = 44.dp, iconSize = 18.dp)
    }
}
