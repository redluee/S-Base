package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Lucide
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbDialog
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.workout.Session
import nl.sbase.workout.keys
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun NameDialog(name: String, onClose: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(name) }
    fun save() {
        if (text.isNotBlank()) onSave(text.trim().take(200))
        onClose()
    }
    SbDialog(
        t("Edit name"), t("Save"), onClose,
        content = {
            SbField(
                text, { text = it }, t("Workout title"),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions { save() },
            )
        },
        onConfirm = ::save,
    )
}

/** Puts the exercises in another order by dragging. */
@Composable
fun OrderSheet(session: Session, onClose: () -> Unit, onSave: (List<String>) -> Unit) = DragSheet(
    t("workout.app.order"), session.keys.zip(session.exercises) { key, exercise ->
        Triple(key, exercise.exerciseName, "${exercise.sets.count { it.done }}/${exercise.sets.size} ${t("sets done")}")
    },
    onClose, onSave,
)

@Composable
fun DragSheet(title: String, rows: List<Triple<String, String, String>>, onClose: () -> Unit, onSave: (List<String>) -> Unit) {
    val haptics = rememberHaptics()
    var order by remember { mutableStateOf(rows) }
    val list = rememberLazyListState()
    val dragging = rememberReorderableLazyListState(list) { from, to ->
        order = order.toMutableList().apply { add(to.index, removeAt(from.index)) }
        haptics.tick()
    }
    SbSheet(onClose, title = title, scrolls = false, unsaved = order.map { it.first } != rows.map { it.first }) { close ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(t("workout.app.dragHint"), style = Sb.type.small, color = Sb.colors.muted)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp), list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(order, { it.first }) { (key, name, detail) ->
                    ReorderableItem(dragging, key) { held ->
                        Row(
                            Modifier.fillMaxWidth().graphicsLayer { scaleX = if (held) 1.02f else 1f; scaleY = scaleX }
                                .clip(RoundedCornerShape(16.dp)).background(if (held) Sb.colors.raised else Sb.colors.surface)
                                .draggableHandle(onDragStarted = { haptics.lift() }, onDragStopped = { haptics.confirm() })
                                .heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Lucide.GripVertical, null, Modifier.size(20.dp), tint = Sb.colors.subtle)
                            Column(Modifier.weight(1f)) {
                                Text(name, style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(detail, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            SbButton(t("Save"), {
                onSave(order.map { it.first })
                close()
            }, Modifier.fillMaxWidth(), ButtonKind.Primary)
        }
    }
}
