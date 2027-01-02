package nl.sbase.todo

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

internal fun subtasksToText(subtasks: List<TodoSubtask>) = subtasks.map { it.title.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

private const val SINK = 420L
private const val WAVE = 380
private const val BACK = 180
private val RowShape = RoundedCornerShape(10.dp)

/** The steps of a task. Finished ones sink to the bottom after a moment. `todo/subtask-list.tsx` */
@Composable
internal fun Subtasks(task: TodoTask, color: Color, actions: TodoActions) {
    val core = LocalCore.current
    val keys = remember(core) { StableKeys(core.store) }
    var selecting by remember { mutableStateOf(false) }
    var sunk by remember { mutableStateOf(task.subtasks.filter { it.done }.map { it.id }.toSet()) }
    val done = task.subtasks.filter { it.done }.map { it.id }.toSet()
    LaunchedEffect(done) {
        if (sunk == done) return@LaunchedEffect
        delay(SINK)
        sunk = done
    }
    val sorted = task.subtasks.filter { it.id !in sunk } + task.subtasks.filter { it.id in sunk }
    val ids = sorted.map { it.id }
    val order = rememberDragOrder(ids)
    val shown = order.sorted(sorted) { it.id }
    val stable = remember(ids) { keys.of(ids) }
    val first = remember { stable.values.toSet() }

    fun move(from: Int, to: Int) {
        val next = ids.toMutableList().apply { add(to, removeAt(from)) }
        order.ids = next
        moveOf(next, ids[from])?.let { actions.submit(TodoChanges.moveSubtask(shown[from], it)) }
    }

    if (selecting && shown.isNotEmpty()) return SubtaskSelection(shown) { selecting = false }
    Column {
        if (shown.isNotEmpty()) Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${t("todo.block.subtasks")} · ${done.size}/${shown.size}", Modifier.weight(1f).padding(horizontal = 4.dp),
                style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted,
            )
            if (shown.size > 1) HeaderButton(t("todo.copy.select"), { selecting = true })
            CopyButton(t("todo.copy.copyAllSubtasks")) { subtasksToText(shown) }
        }
        SlideColumn(shown, { stable[it.id] ?: it.id }, ::move) { index, subtask, lifted ->
            val calm = Sb.reducedMotion
            val scope = rememberCoroutineScope()
            val motion = remember { RowMotion(if (calm || (stable[subtask.id] ?: subtask.id) in first) Arrival.None else Arrival.Grows) }
            LaunchedEffect(motion) { motion.arrive() }
            Box((if (lifted) Modifier.ring(RowShape, 0.1f) else Modifier).then(remember(color) { motion.frame { color } })) {
                SubtaskRow(
                    subtask, color, handle(), actions,
                    onDelete = {
                        scope.launch {
                            try {
                                motion.collapse()
                            } finally {
                                actions.deleteSubtask(task, subtask)
                            }
                        }
                    },
                    onUp = if (index == 0) null else ({ move(index, index - 1) }),
                    onDown = if (index == shown.lastIndex) null else ({ move(index, index + 1) }),
                )
            }
        }
        AddSubtask(task, actions)
    }
}

@Composable
private fun SubtaskRow(
    subtask: TodoSubtask, color: Color, handle: Modifier, actions: TodoActions, onDelete: () -> Unit, onUp: (() -> Unit)?, onDown: (() -> Unit)?,
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val calm = Sb.reducedMotion
    val press = remember { MutableInteractionSource() }
    val wave = remember { Animatable(1f) }
    val draft = rememberDraft(subtask.title, Unit, { normalizeTitle(it).ifEmpty { null } }) { actions.submit(TodoChanges.updateSubtask(subtask, "title" to it)) }
    SwipeAway(onDelete) {
        Row(
            Modifier.fillMaxWidth().background(Sb.colors.surface).drawBehind {
                val at = wave.value
                if (at >= 1f) return@drawBehind
                val wide = CssEaseOut.transform((at / 0.6f).coerceAtMost(1f))
                drawRect(color, size = Size(size.width * wide, size.height), alpha = 0.35f * (1 - ((at - 0.6f) / 0.4f).coerceIn(0f, 1f)))
            }.heightIn(min = 44.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier.size(44.dp).clickable(press, null, role = Role.Checkbox) {
                    haptics.tick()
                    if (!subtask.done && !calm) scope.launch {
                        wave.snapTo(0f)
                        wave.animateTo(1f, tween(WAVE, easing = LinearEasing))
                    }
                    actions.submit(TodoChanges.updateSubtask(subtask, "done" to !subtask.done))
                }.then(handle).semantics {
                    contentDescription = subtask.title
                    toggleableState = ToggleableState(subtask.done)
                    customActions = listOfNotNull(
                        onUp?.let { CustomAccessibilityAction(t("todo.row.up")) { it(); true } },
                        onDown?.let { CustomAccessibilityAction(t("todo.row.down")) { it(); true } },
                        CustomAccessibilityAction(t("todo.row.deleteShort")) { onDelete(); true },
                    )
                },
                contentAlignment = Alignment.Center,
            ) { TaskCheck(color, subtask.done, Modifier.pressable(press, 0.9f), 18.dp) }
            BasicTextField(
                draft.field,
                { next ->
                    if (next.text.endsWith('\n') && next.text.length == draft.text.length + 1) focus.clearFocus()
                    else if (next.text.length <= SUBTASK_MAX) draft.field = next.copy(text = next.text.replace('\n', ' '))
                },
                Modifier.weight(1f).padding(vertical = 10.dp).onFocusChanged { draft.focus(it.isFocused) }
                    .semantics { contentDescription = t("todo.block.subtaskPlaceholder") },
                textStyle = LineStyle.copy(
                    color = if (subtask.done) Sb.colors.muted else Sb.colors.text,
                    textDecoration = if (subtask.done) TextDecoration.LineThrough else null,
                ),
                cursorBrush = SolidColor(Sb.colors.accent),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            )
            Counter(draft.text.length)
        }
    }
}

private val LineStyle @Composable get() = Sb.type.text.copy(lineHeight = 24.sp)

@Composable
private fun Counter(length: Int) {
    val text = subtaskCounter(length) ?: return
    Text(text, Modifier.padding(top = 14.dp, end = 4.dp), style = Sb.type.tiny.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted)
}

/** To the left uncovers the bin; far enough and the row goes. */
@Composable
private fun SwipeAway(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(0) }
    val least = with(LocalDensity.current) { 96.dp.toPx() }
    val armed by remember { derivedStateOf { width > 0 && -offset.value >= maxOf(least, width * 0.28f) } }
    LaunchedEffect(armed) { if (armed) haptics.threshold() }
    Box(
        Modifier.fillMaxWidth().onSizeChanged { width = it.width }.draggable(
            rememberDraggableState { by -> scope.launch { offset.snapTo((offset.value + by).coerceIn(-width.toFloat(), 0f)) } }, Orientation.Horizontal,
            onDragStopped = {
                if (!armed) offset.animateTo(0f, tween(BACK, easing = CssEaseOut))
                else {
                    offset.animateTo(-width.toFloat(), tween(BACK, easing = CssEaseOut))
                    onDelete()
                }
            },
        ),
    ) {
        val fill by animateColorAsState(Tw.red500.copy(alpha = if (armed) 0.8f else 0.25f), tween(150, easing = Motion.Out), label = "bin")
        Row(
            Modifier.matchParentSize().graphicsLayer { alpha = if (offset.value < 0f) 1f else 0f }.background(fill, RowShape).padding(end = 16.dp),
            Arrangement.End, Alignment.CenterVertically,
        ) { Icon(Lucide.Trash2, null, Modifier.size(20.dp), tint = if (armed) Color.White else Tw.red300) }
        Box(Modifier.graphicsLayer { translationX = offset.value }) { content() }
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
        Box(
            Modifier.fillMaxWidth().padding(top = 4.dp).tap { adding = true }.heightIn(min = 44.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart,
        ) { Text(t("todo.block.addSubtask"), style = Sb.type.text, color = Sb.colors.muted) }
        return
    }
    Row(
        Modifier.padding(top = 4.dp).fillMaxWidth().bringIntoViewRequester(view).enter(Entrance(280, Motion.EaseOut, y = 6.dp))
            .background(Sb.colors.text.copy(alpha = 0.06f), RowShape).border(2.dp, Sb.colors.accent, RowShape).heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            text,
            { next ->
                if ('\n' in next) add(next.lines()) else if (next.length <= SUBTASK_MAX) text = next
            },
            Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp).focusRequester(focus).onFocusChanged {
                if (wasFocused && !it.isFocused) {
                    add(listOf(text))
                    adding = false
                }
                wasFocused = it.isFocused
            }.semantics { contentDescription = t("todo.block.subtaskPlaceholder") },
            textStyle = LineStyle.copy(color = Sb.colors.text), cursorBrush = SolidColor(Sb.colors.accent),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { if (text.isBlank()) adding = false else add(listOf(text)) }),
            decorationBox = { field ->
                Box {
                    if (text.isEmpty()) Text(t("todo.block.subtaskPlaceholder"), style = LineStyle, color = Sb.colors.muted)
                    field()
                }
            },
        )
        Counter(text.length)
        val ready = text.isNotBlank()
        SbIconButton(
            remember { Lucide.ArrowUp.drawn(2.5f) }, t("todo.block.subtaskSave"), { add(listOf(text)) }, enabled = ready, size = 44.dp, iconSize = 20.dp,
            tint = if (ready) Sb.colors.accent else Sb.colors.muted.copy(alpha = 0.4f),
        )
    }
}

/** Ticks off which subtasks to copy. */
@Composable
private fun SubtaskSelection(subtasks: List<TodoSubtask>, onClose: () -> Unit) {
    var chosen by remember { mutableStateOf(emptySet<Long>()) }
    val picked = subtasks.filter { it.id in chosen }
    val (accent, edge) = Sb.colors.accent to if (Sb.colors.isLight) Sb.colors.muted else Sb.colors.muted.copy(alpha = 0.6f)
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("todo.copy.selectedCount", "count" to picked.size), Modifier.weight(1f).padding(horizontal = 4.dp),
                style = Sb.type.small.copy(fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val all = picked.size == subtasks.size
            HeaderButton(t(if (all) "todo.copy.selectNone" else "todo.copy.selectAll"), { chosen = if (all) emptySet() else subtasks.map { it.id }.toSet() })
            CopyButton(t("todo.copy.copySelected"), picked.isNotEmpty(), onClose) { subtasksToText(picked) }
            HeaderButton(t("todo.copy.cancel"), onClose)
        }
        for (subtask in subtasks) {
            val on = subtask.id in chosen
            Row(
                Modifier.fillMaxWidth().background(if (on) Sb.colors.text.copy(alpha = 0.08f) else Color.Transparent, RowShape)
                    .toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Checkbox) { chosen = if (on) chosen - subtask.id else chosen + subtask.id }
                    .heightIn(min = 44.dp).padding(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        Modifier.size(20.dp).background(if (on) accent else Color.Transparent, shape).border(1.dp, if (on) accent else edge, shape),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Icon(BoldCheck, null, Modifier.size(14.dp), tint = Sb.colors.onAccent) }
                }
                Text(
                    subtask.title, Modifier.padding(vertical = 10.dp), color = if (subtask.done) Sb.colors.muted else Sb.colors.text,
                    style = LineStyle.copy(textDecoration = if (subtask.done) TextDecoration.LineThrough else null),
                )
            }
        }
        Box(Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp).heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
            Text(t("todo.copy.hint"), style = Sb.type.text, color = Sb.colors.muted)
        }
    }
}
