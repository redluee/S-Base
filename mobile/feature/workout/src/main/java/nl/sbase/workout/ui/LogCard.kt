package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Ruler
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.tap
import nl.sbase.workout.BodyField
import nl.sbase.workout.Measurement
import nl.sbase.workout.MeasurementPhoto
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.bmi
import nl.sbase.workout.number
import nl.sbase.workout.shareOfWeight
import nl.sbase.workout.value

/** One day in the log book: what was measured, and the photos of that day. */
@Composable
fun LogCard(log: Measurement, modifier: Modifier, onEdit: () -> Unit, onPhoto: (MeasurementPhoto) -> Unit) {
    val actions = rememberActions()
    val confirm = rememberConfirm()
    var adding by rememberSaveable { mutableStateOf(false) }
    val picker = rememberFilePicker { file -> actions.submit(*WorkoutChanges.addPhoto(log.measurementId, file).toTypedArray()) }
    RoundCard(modifier, padding = PaddingValues(20.dp), gap = 16.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.Calendar, null, Modifier.size(16.dp), tint = Sb.colors.accent)
            Text(Dates.day(log.date)?.let(Dates::medium).orEmpty(), Modifier.weight(1f), style = css(16, 500))
            RoundAction(Lucide.Pencil, t("Edit"), onEdit)
            RoundAction(Lucide.Trash2, t("Delete")) {
                confirm(t("Are you sure you want to delete this log?"), t("The measurement and its photos are permanently removed.")) { actions.submit(WorkoutChanges.deleteMeasurement(log)) }
            }
        }
        val facts = listOfNotNull(
            log.height?.let { t("Height") to "${number(it)} cm" }, log.weight?.let { t("Weight") to "${number(it)} kg" },
            shareOfWeight(log.fatMass, log.bodyFat, log.weight)?.let { t("Body Fat") to it }, shareOfWeight(log.skeletalMuscle, null, log.weight)?.let { t("Skeletal Muscle") to it },
        )
        if (facts.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (pair in facts.chunked(2)) Columns(gap = 10.dp) {
                for ((name, value) in pair) Column(
                    Modifier.weight(1f).fillMaxHeight().background(Soft, BoxShape).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(name.uppercase(), style = css(10, 700), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(value, style = css(14, 500, tabular = true), color = if (name == t("Weight")) Sb.colors.accent else Sb.colors.text, textAlign = TextAlign.Center)
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        val around = BodyField.circumferences.mapNotNull { field -> field.value(log)?.let { "${t(field.label)}: ${number(it)} cm" } }
        if (around.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Ruler, null, Modifier.size(12.dp), tint = Sb.colors.muted)
                Text(t("Lichaamsmetingen").uppercase(), style = css(10, 700), color = Sb.colors.muted)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { for (text in around) Tag(text) }
        }
        Column {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.05f)))
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                log.bmi?.let {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("BMI:", style = css(12), color = Sb.colors.muted)
                        Text(number(it, 1), style = css(12, 500, tabular = true))
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (photo in log.photos) SbImage(photo.filePath, t("Measurement photo"), Modifier.size(44.dp).tap(shape = BoxShape) { onPhoto(photo) }.background(Soft))
                    Box(Modifier.tap(label = t("Add photo"), shape = BoxShape) { adding = true }.dashed(Sb.colors.field, 16.dp).size(44.dp), contentAlignment = Alignment.Center) {
                        Icon(Lucide.Camera, null, Modifier.size(16.dp), tint = Sb.colors.muted)
                    }
                }
            }
        }
    }
    if (adding) FileSourceSheet(picker, { adding = false })
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, onTap: () -> Unit) = Box(
    Modifier.tap(label = label, shape = CircleShape, onTap = onTap).background(Sb.colors.inset).border(1.dp, Sb.colors.field, CircleShape).size(44.dp), contentAlignment = Alignment.Center,
) { Icon(icon, null, Modifier.size(14.dp), tint = Sb.colors.muted) }
