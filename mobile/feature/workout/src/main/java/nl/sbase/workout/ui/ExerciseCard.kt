package nl.sbase.workout.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.ChevronsDownUp
import com.composables.icons.lucide.ChevronsUpDown
import nl.sbase.core.ui.icons.Dumbbell
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Trash2
import kotlin.Int
import kotlin.Unit
import kotlin.collections.List
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.tap
import nl.sbase.workout.MAX_SETS
import nl.sbase.workout.SessionExercise
import nl.sbase.workout.SessionSet
import nl.sbase.workout.SetField
import nl.sbase.workout.compactTag
import nl.sbase.workout.describeSets
import nl.sbase.workout.equipmentList
import nl.sbase.workout.exerciseTags
import nl.sbase.workout.normalizeCategory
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
    val onKind: (ExerciseKind) -> Unit,
    val onMove: (Int) -> Unit,
    val onOrder: () -> Unit,
    val onRemove: () -> Unit,
)

private val Opening = tween<Float>(300, easing = Motion.Out)

/** One exercise of a workout. Only the one that is being done is open, unless the user opens or closes it. */
@Composable
fun ExerciseCard(
    exercise: SessionExercise, previous: List<SessionSet>, active: Boolean, index: Int, count: Int, flagEmpty: Boolean, actions: ExerciseActions,
    modifier: Modifier = Modifier,
) {
    val confirm = rememberConfirm()
    // What the user chose counts until the exercise becomes the current one, or stops being it.
    var chosen by rememberSaveable(active) { mutableStateOf<Boolean?>(null) }
    var tagsOpen by rememberSaveable(active) { mutableStateOf(false) }
    val open = chosen ?: active
    fun askRemove(lastSet: Boolean) = confirm(
        t("Remove this exercise?"),
        t(if (lastSet) "This is the last set. Deleting it removes the whole exercise from this workout." else "The exercise and all its sets are removed from this workout."),
        t("Remove"), action = actions.onRemove,
    )
    val ring by animateColorAsState(if (exercise.finished) Sb.colors.accent.copy(alpha = 0.4f) else Soft, tween(300, easing = Motion.InOut), label = "ring")
    // On a narrow phone the web app drops the card, so the fields keep their room.
    val frame = if (LocalConfiguration.current.screenWidthDp > 375) Modifier.clip(CardShape).background(Sb.colors.surface).border(1.dp, ring, CardShape)
    else Modifier.drawBehind { if (index > 0) drawLine(Soft, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
    Column(modifier.fillMaxWidth().then(frame).padding(vertical = 12.dp)) {
        Row(Modifier.padding(horizontal = 12.dp)) {
            Row(
                Modifier.weight(1f).tap(label = exercise.exerciseName, shape = CircleShape, scale = 1f, onLongPress = actions.onOrder.takeIf { count > 1 }) { chosen = !open }
                    .heightIn(min = 44.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val quick = tween<Color>(150, easing = Motion.InOut)
                val fill by animateColorAsState(if (exercise.finished) Sb.colors.accent else Soft, quick, label = "number")
                val ink by animateColorAsState(if (exercise.finished) Tw.zinc950 else Sb.colors.accent, quick, label = "numberInk")
                Box(Modifier.size(36.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) { Text("${index + 1}", style = css(14, 500, tabular = true), color = ink) }
                Text(exercise.exerciseName, Modifier.weight(1f, fill = false), style = css(16, 500))
                if (exercise.finished) Box(
                    Modifier.scaleIn().size(20.dp).background(Sb.colors.accent.copy(alpha = 0.2f), CircleShape).semantics { contentDescription = t("All sets completed") },
                    contentAlignment = Alignment.Center,
                ) { Icon(BoldCheck, null, Modifier.size(12.dp), tint = Sb.colors.accent) }
            }
            Row(Modifier.offset(x = 6.dp)) {
                SbIconButton(
                    if (open) Lucide.ChevronsDownUp else Lucide.ChevronsUpDown, t(if (open) "Collapse exercise" else "Expand exercise"), { chosen = !open },
                    tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp,
                )
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    OverflowMenu(
                        listOfNotNull(
                            MenuItem(t("Edit Exercise"), Lucide.Pencil, onClick = actions.onEdit),
                            MenuItem(t("Replace Exercise"), Lucide.RefreshCw, onClick = actions.onReplace),
                            MenuItem(t("View History"), Lucide.History, onClick = actions.onHistory),
                            if (count > 1) MenuItem(t("Move Up"), Lucide.ChevronUp, enabled = index > 0, divided = true) { actions.onMove(-1) } else null,
                            if (count > 1) MenuItem(t("Move Down"), Lucide.ChevronDown, enabled = index < count - 1) { actions.onMove(1) } else null,
                            MenuItem(t("Remove"), Lucide.Trash2, danger = true, divided = true) { askRemove(false) },
                        ),
                        t("More options"), tint = Sb.colors.muted,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (open) TagChip(exercise, tagsOpen) { tagsOpen = !tagsOpen }
                else if (exercise.sets.isNotEmpty()) Text(
                    "${exercise.sets.count { it.done }}/${exercise.sets.size} ${t("sets done")}", Modifier.padding(start = 48.dp), style = css(12, tabular = true), color = Sb.colors.muted,
                )
                val last = if (open && exercise.volume <= 0) describeSets(previous) else null
                if (last != null) Text("${t("Last time")}: $last", style = css(12, tabular = true), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            VolumeCounter(exercise.volume)
        }
        AnimatedVisibility(
            open, enter = if (Sb.reducedMotion) fadeIn() else expandVertically(tween(300, easing = Motion.Out)) + fadeIn(Opening),
            exit = if (Sb.reducedMotion) fadeOut() else shrinkVertically(tween(300, easing = Motion.Out)) + fadeOut(Opening),
        ) {
            Column {
                if (tagsOpen) CategorySelector(
                    ExerciseKind(normalizeCategory(exercise.category), equipmentList(exercise.equipment), exercise.assisted), actions.onKind,
                    Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp).enter(Entrance(180, Motion.EaseOut, y = 6.dp)), fixed = true,
                )
                if (exercise.sets.isNotEmpty()) SetTable(
                    exercise, previous, flagEmpty, actions.onValue, actions.onToggle,
                    { if (exercise.sets.size == 1) askRemove(true) else actions.onRemoveSet(it) }, actions.onTimer,
                )
                Row(
                    Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp).fillMaxWidth()
                        .graphicsLayer { alpha = if (exercise.sets.size < MAX_SETS) 1f else 0.5f }
                        .tap(enabled = exercise.sets.size < MAX_SETS, shape = CircleShape, onTap = actions.onAddSet).background(Softer).heightIn(min = 44.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Lucide.Plus, null, Modifier.size(16.dp), tint = Sb.colors.muted)
                    Text(t("Add Set"), style = css(14, 500), color = Sb.colors.muted)
                }
            }
        }
    }
}

@Composable
private fun TagChip(exercise: SessionExercise, open: Boolean, onToggle: () -> Unit) {
    val tags = exerciseTags(exercise.category, exercise.equipment, exercise.assisted)
    val quick = tween<Color>(150, easing = Motion.InOut)
    val fill by animateColorAsState(if (open) SoftLine else Softer, quick, label = "chip")
    val ink by animateColorAsState(if (open) Sb.colors.text else Sb.colors.muted, quick, label = "chipInk")
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(if (Sb.reducedMotion) 0 else 200, easing = Motion.InOut), label = "chipTurn")
    Box(
        Modifier.heightIn(min = 44.dp).tap(shape = CircleShape, scale = 1f, onTap = onToggle)
            .semantics { contentDescription = "${t("Manage category and equipment")}: ${tags.joinToString(", ")}" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(28.dp).background(fill, CircleShape).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.Dumbbell, null, Modifier.size(14.dp), tint = ink)
            Text(compactTag(tags), style = css(12), color = ink, maxLines = 1)
            Icon(Lucide.ChevronDown, null, Modifier.size(12.dp).graphicsLayer { rotationZ = turn }, tint = ink.copy(alpha = ink.alpha * 0.7f))
        }
    }
}

/** The kilos of this exercise so far. They run up after every set. */
@Composable
private fun VolumeCounter(target: Double) {
    val shown = rememberCountUp(target)
    if (target > 0) Row(Modifier.scaleIn().semantics(mergeDescendants = true) { contentDescription = "${t("Total volume")}: ${volume(target)} kg" }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(volume(shown), Modifier.alignByBaseline(), style = css(14, 500, tabular = true), color = Sb.colors.accent)
        Text("kg", Modifier.alignByBaseline(), style = css(12), color = Sb.colors.muted)
    }
}
