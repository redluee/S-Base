package nl.sbase.workout.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.History
import com.composables.icons.lucide.ListOrdered
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Replace
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.tap
import nl.sbase.workout.MAX_SETS
import nl.sbase.workout.SessionExercise
import nl.sbase.workout.SessionSet
import nl.sbase.workout.SetField
import nl.sbase.workout.describeSets
import nl.sbase.workout.exerciseTags
import nl.sbase.workout.volume

class ExerciseActions(
    val onValue: (Int, SetField, Double?) -> Unit,
    val onToggle: (Int) -> Unit,
    val onAddSet: () -> Unit,
    val onRemoveSet: (Int) -> Unit,
    val onTimer: ((Int, Int?) -> Unit)?,
    val onHistory: () -> Unit,
    val onEdit: () -> Unit,
    val onReplace: () -> Unit,
    val onOrder: () -> Unit,
    val onRemove: () -> Unit,
)

/** One exercise of a workout. Only the one that is being done is open, unless the user opens or closes it. */
@Composable
fun ExerciseCard(
    exercise: SessionExercise, previous: List<SessionSet>, active: Boolean, next: Int?, count: Int, flagEmpty: Boolean, actions: ExerciseActions,
    modifier: Modifier = Modifier,
) {
    val confirm = rememberConfirm()
    // What the user chose counts until the exercise becomes the current one, or stops being it.
    var chosen by rememberSaveable(active) { mutableStateOf<Boolean?>(null) }
    val open = chosen ?: active
    val done = exercise.sets.count { it.done }
    val shape = RoundedCornerShape(Sb.colors.cardRadius)

    fun askRemove(lastSet: Boolean) = confirm(
        t("Remove this exercise?"),
        t(if (lastSet) "This is the last set. Deleting it removes the whole exercise from this workout." else "The exercise and all its sets are removed from this workout."),
        t("Remove"), action = actions.onRemove,
    )

    Column(
        modifier.fillMaxWidth().clip(shape).background(Sb.colors.surface)
            .then(if (exercise.finished) Modifier.border(1.dp, Sb.colors.accent.copy(alpha = 0.35f), shape) else Modifier)
            .padding(horizontal = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).tap(label = exercise.exerciseName, onLongPress = actions.onOrder.takeIf { count > 1 }) { chosen = !open }
                    .heightIn(min = 64.dp).padding(start = 10.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (exercise.finished) Box(Modifier.size(24.dp).background(Sb.colors.accent, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Lucide.Check, t("Done"), Modifier.size(14.dp), tint = Sb.colors.onAccent)
                }
                Column(Modifier.weight(1f)) {
                    Text(exercise.exerciseName, style = Sb.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (open) listOfNotNull(
                            exerciseTags(null, exercise.equipment, exercise.assisted, exercise.bothSides).drop(1).joinToString(" · ").ifEmpty { null },
                            describeSets(previous)?.let { "${t("Last time")}: $it" },
                        ).joinToString(" · ").ifEmpty { t(nl.sbase.workout.normalizeCategory(exercise.category)) }
                        else "$done/${exercise.sets.size} ${t("sets done")}",
                        style = Sb.type.small, color = Sb.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                val volume = exercise.volume
                if (volume > 0) RollingNumber(nl.sbase.workout.volume(volume), style = Sb.type.label.copy(fontFeatureSettings = "tnum"), color = Sb.colors.accent)
                if (volume > 0) Text("kg", style = Sb.type.tiny, color = Sb.colors.muted)
                val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
                Icon(Lucide.ChevronDown, null, Modifier.size(18.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.subtle)
            }
            OverflowMenu(
                listOfNotNull(
                    MenuItem(t("Exercise History"), Lucide.History, onClick = actions.onHistory),
                    MenuItem(t("Edit"), Lucide.Pencil, onClick = actions.onEdit),
                    MenuItem(t("Replace"), Lucide.Replace, onClick = actions.onReplace),
                    if (count > 1) MenuItem(t("workout.app.order"), Lucide.ListOrdered, onClick = actions.onOrder) else null,
                    MenuItem(t("Remove"), Lucide.Trash2, danger = true) { askRemove(false) },
                ),
            )
        }
        AnimatedVisibility(
            open, enter = if (Sb.reducedMotion) fadeIn() else expandVertically() + fadeIn(), exit = if (Sb.reducedMotion) fadeOut() else shrinkVertically() + fadeOut(),
        ) {
            Column(Modifier.padding(bottom = 8.dp)) {
                SetTable(
                    exercise, previous, next, flagEmpty, actions.onValue, actions.onToggle,
                    { if (exercise.sets.size == 1) askRemove(true) else actions.onRemoveSet(it) }, actions.onTimer,
                )
                SbButton(
                    t("Add Set"), actions.onAddSet, Modifier.fillMaxWidth().padding(top = 4.dp), ButtonKind.Ghost, Lucide.Plus,
                    enabled = exercise.sets.size < MAX_SETS,
                )
            }
        }
    }
}
