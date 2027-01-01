package nl.sbase.todo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import sh.calvin.reorderable.ReorderableColumn

internal fun subtasksToText(subtasks: List<TodoSubtask>) = subtasks.map { it.title.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

/** The steps of a task. Finished ones sink to the bottom after a moment. */
@Composable
internal fun Subtasks(task: TodoTask, color: Color, actions: TodoActions, modifier: Modifier = Modifier) {
    val copy = rememberCopy()
    val haptics = rememberHaptics()
    val core = LocalCore.current
    val keys = remember(core) { StableKeys(core.store) }
    var selecting by remember { mutableStateOf(false) }
    var sunk by remember { mutableStateOf(task.subtasks.filter { it.done }.map { it.id }.toSet()) }
    val done = task.subtasks.filter { it.done }.map { it.id }.toSet()
    LaunchedEffect(done) {
        if (sunk == done) return@LaunchedEffect
        delay(450)
        sunk = done
    }
    val sorted = task.subtasks.filter { it.id !in sunk } + task.subtasks.filter { it.id in sunk }
    val ids = sorted.map { it.id }
    val order = rememberDragOrder(ids)
    val shown = order.sorted(sorted) { it.id }
    val stable = remember(ids) { keys.of(ids) }

    if (selecting && shown.isNotEmpty()) return SubtaskSelection(shown, modifier) { selecting = false }
    Column(modifier) {
        if (shown.isNotEmpty()) Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${t("todo.block.subtasks")} · ${done.size}/${shown.size}", Modifier.weight(1f), style = Sb.type.label, color = Sb.colors.muted)
            if (shown.size > 1) SmallAction(t("todo.copy.select"), { selecting = true })
            SmallAction(t("todo.copy.copy"), { copy(subtasksToText(shown)) }, label = t("todo.copy.copyAllSubtasks"))
        }
        ReorderableColumn(
            shown,
            onSettle = { from, to ->
                val next = ids.toMutableList().apply { add(to, removeAt(from)) }
                order.ids = next
                moveOf(next, ids[from])?.let { actions.submit(TodoChanges.moveSubtask(shown[from], it)) }
            },
            onMove = { haptics.tick() },
        ) { _, subtask, lifted ->
            key(stable[subtask.id] ?: subtask.id) {
                ReorderableItem {
                    SubtaskRow(subtask, color, lifted, Modifier.draggableHandle(onDragStarted = { haptics.lift() }), actions, { actions.deleteSubtask(task, subtask) })
                }
            }
        }
        AddSubtask(task, actions)
    }
}

@Composable
private fun SmallAction(text: String, onClick: () -> Unit, label: String? = null, enabled: Boolean = true, color: Color = Sb.colors.subtle) {
    Box(Modifier.tap(enabled = enabled, onTap = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, if (label == null) Modifier else Modifier.semantics { contentDescription = label }, style = Sb.type.label, color = color.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@Composable
private fun SubtaskRow(subtask: TodoSubtask, color: Color, lifted: Boolean, handle: Modifier, actions: TodoActions, onDelete: () -> Unit) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val calm = Sb.reducedMotion
    val wave = remember { Animatable(0f) }
    val draft = rememberDraft(subtask.title, Unit, { normalizeTitle(it).ifEmpty { null } }) { actions.submit(TodoChanges.updateSubtask(subtask, "title" to it)) }
    val surface = if (lifted) Sb.colors.raised else Sb.colors.sheet
    SwipeRow(toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("todo.row.deleteShort"), run = onDelete), radius = 12.dp) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(surface).drawWithContent {
                val at = wave.value
                if (at > 0f && at < 1f) {
                    drawRect(color, size = Size(size.width * (at / 0.6f).coerceAtMost(1f), size.height), alpha = 0.35f * (1 - ((at - 0.6f) / 0.4f).coerceIn(0f, 1f)))
                }
                drawContent()
            }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Checkbox) {
                    haptics.tick()
                    if (!subtask.done && !calm) scope.launch {
                        wave.snapTo(0f)
                        wave.animateTo(1f, tween(400))
                    }
                    actions.submit(TodoChanges.updateSubtask(subtask, "done" to !subtask.done))
                }.semantics {
                    contentDescription = subtask.title
                    toggleableState = if (subtask.done) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off
                },
                contentAlignment = Alignment.Center,
            ) { TaskCheck(color, subtask.done, size = 20.dp) }
            BasicTextField(
                draft.field,
                { next ->
                    if (next.text.endsWith('\n') && next.text.length == draft.text.length + 1) focus.clearFocus()
                    else if (next.text.length <= SUBTASK_MAX) draft.field = next.copy(text = next.text.replace('\n', ' '))
                },
                Modifier.weight(1f).padding(top = 13.dp, bottom = 12.dp).onFocusChanged { draft.focus(it.isFocused) }
                    .semantics { contentDescription = t("todo.block.subtaskPlaceholder") },
                textStyle = Sb.type.text.copy(
                    color = if (subtask.done) Sb.colors.muted else Sb.colors.text,
                    textDecoration = if (subtask.done) TextDecoration.LineThrough else null,
                ),
                cursorBrush = SolidColor(Sb.colors.accent),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            )
            subtaskCounter(draft.text.length)?.let { Text(it, Modifier.padding(top = 15.dp, start = 6.dp), style = Sb.type.tiny, color = Sb.colors.muted) }
            Box(handle.size(44.dp, 48.dp).semantics { contentDescription = t("todo.row.reorder") }, contentAlignment = Alignment.Center) {
                Icon(Lucide.GripVertical, null, Modifier.size(17.dp), tint = Sb.colors.subtle.copy(alpha = 0.7f))
            }
        }
    }
}

/** "+ Subtaak"; Enter goes on with the next one. Several pasted lines become several subtasks. */
@Composable
private fun AddSubtask(task: TodoTask, actions: TodoActions) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val view = remember { BringIntoViewRequester() }
    var wasFocused by remember { mutableStateOf(false) }

    fun add(lines: List<String>) {
        var after = task.subtasks.maxByOrNull { it.position }?.id
        val changes = lines.map(::normalizeTitle).filter { it.isNotEmpty() }.map { title ->
            TodoChanges.createSubtask(task.id, title, after).also { after = it.newId }
        }
        if (changes.isNotEmpty()) actions.submit(*changes.toTypedArray())
        text = ""
    }
    LaunchedEffect(adding, task.subtasks.size) {
        if (!adding) return@LaunchedEffect
        runCatching { focus.requestFocus() }
        delay(60)
        view.bringIntoView()
    }
    if (!adding) {
        Row(
            Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(12.dp)) { adding = true }.heightIn(min = 48.dp).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { Text(t("todo.block.addSubtask"), style = Sb.type.text, color = Sb.colors.muted) }
        return
    }
    Row(
        Modifier.fillMaxWidth().bringIntoViewRequester(view).background(Sb.colors.inset, RoundedCornerShape(12.dp)).heightIn(min = 48.dp).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            text,
            { next ->
                if ('\n' in next) add(next.lines()) else if (next.length <= SUBTASK_MAX) text = next
            },
            Modifier.weight(1f).padding(vertical = 12.dp).focusRequester(focus).onFocusChanged {
                if (wasFocused && !it.isFocused) {
                    add(listOf(text))
                    adding = false
                }
                wasFocused = it.isFocused
            }.semantics { contentDescription = t("todo.block.subtaskPlaceholder") },
            textStyle = Sb.type.text.copy(color = Sb.colors.text), cursorBrush = SolidColor(Sb.colors.accent),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { if (text.isBlank()) adding = false else add(listOf(text)) }),
            decorationBox = { field ->
                Box {
                    if (text.isEmpty()) Text(t("todo.block.subtaskPlaceholder"), style = Sb.type.text, color = Sb.colors.subtle)
                    field()
                }
            },
        )
        subtaskCounter(text.length)?.let { Text(it, style = Sb.type.tiny, color = Sb.colors.muted) }
        AnimatedVisibility(text.isNotBlank()) {
            SbIconButton(Lucide.ArrowUp, t("todo.block.subtaskSave"), { add(listOf(text)) }, tint = Sb.colors.accent, iconSize = 20.dp)
        }
    }
}

/** Ticks off which subtasks to copy. */
@Composable
private fun SubtaskSelection(subtasks: List<TodoSubtask>, modifier: Modifier, onClose: () -> Unit) {
    val copy = rememberCopy()
    var chosen by remember { mutableStateOf(emptySet<Long>()) }
    val picked = subtasks.filter { it.id in chosen }
    Column(modifier) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("todo.copy.selectedCount", "count" to picked.size), Modifier.weight(1f), style = Sb.type.label)
            val all = picked.size == subtasks.size
            SmallAction(t(if (all) "todo.copy.selectNone" else "todo.copy.selectAll"), { chosen = if (all) emptySet() else subtasks.map { it.id }.toSet() })
            SmallAction(t("todo.copy.copy"), {
                copy(subtasksToText(picked))
                onClose()
            }, t("todo.copy.copySelected"), picked.isNotEmpty(), Sb.colors.accent)
            SmallAction(t("todo.copy.cancel"), onClose)
        }
        for (subtask in subtasks) {
            val on = subtask.id in chosen
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) Sb.colors.inset else Color.Transparent)
                    .toggleable(on, role = Role.Checkbox) { chosen = if (on) chosen - subtask.id else chosen + subtask.id }.heightIn(min = 48.dp).padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(if (on) Sb.colors.accent else Sb.colors.line),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Icon(Lucide.Check, null, Modifier.size(14.dp), tint = Sb.colors.onAccent) }
                }
                Text(
                    subtask.title, Modifier.padding(vertical = 10.dp), color = if (subtask.done) Sb.colors.muted else Sb.colors.text,
                    style = Sb.type.text.copy(textDecoration = if (subtask.done) TextDecoration.LineThrough else null),
                )
            }
        }
        Text(t("todo.copy.hint"), Modifier.padding(12.dp), style = Sb.type.small, color = Sb.colors.muted)
    }
}
