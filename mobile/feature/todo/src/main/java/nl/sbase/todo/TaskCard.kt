package nl.sbase.todo

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.*
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberHaptics

/** The part of the card that is visible while it grows out of a row: from the size of the row to its own. */
private class GrowingShape(private val from: Size, private val at: Float, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val now = lerp(from, size, at)
        val left = (size.width - now.width) / 2
        return Outline.Rounded(RoundRect(Rect(left, 0f, left + now.width, now.height), CornerRadius(radius)))
    }
}

/** Opening, closing and dragging of the card. [progress] is 0 for the row in the list and 1 for the open card. */
@Stable
private class CardMotion(val progress: Animatable<Float, AnimationVector1D>, private val scope: CoroutineScope, private val calm: Boolean) {
    val drag = Animatable(0f)
    var place by mutableStateOf<Rect?>(null)
    var closing by mutableStateOf(false)
    var onClosed: () -> Unit = {}
    var onLeave: () -> Unit = {}

    suspend fun open() {
        if (calm) progress.animateTo(1f, tween(120)) else progress.animateTo(1f, spring(0.82f, 420f))
    }

    fun close() {
        if (closing) return
        closing = true
        onLeave()
        scope.launch {
            try {
                launch { drag.animateTo(0f, spring(1f, 420f)) }
                if (calm) progress.animateTo(0f, tween(120)) else progress.animateTo(0f, spring(1f, 520f))
            } finally {
                onClosed()
            }
        }
    }

    fun dragBy(delta: Float) {
        if (!closing) scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) }
    }

    fun release(velocity: Float) {
        if (closing || drag.value == 0f) return
        if (drag.value > FAR || velocity > FLING) close() else scope.launch { drag.animateTo(0f, spring(0.8f, 500f), velocity) }
    }

    private companion object {
        /** Pixels, and pixels per second. */
        const val FAR = 260f
        const val FLING = 1_400f
    }
}

internal enum class AfterClose { Nothing, Complete, Delete }

/**
 * The open task, floating over the blurred list. It grows out of its row ([rowPlace]) and shrinks back into it. Every
 * change saves itself. [onClosed] tells what the list should do with the row once the card is back in it.
 */
@Composable
internal fun TaskCard(
    task: TodoTask,
    data: TodoSnapshot,
    progress: Animatable<Float, AnimationVector1D>,
    rowPlace: () -> Rect?,
    onClosed: (AfterClose) -> Unit,
) {
    val calm = Sb.reducedMotion
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val motion = remember { CardMotion(progress, scope, calm) }
    var after by remember { mutableStateOf(AfterClose.Nothing) }
    val closed by rememberUpdatedState(onClosed)
    motion.onClosed = { closed(after) }
    motion.onLeave = { focus.clearFocus() }

    LaunchedEffect(motion.place != null) { if (motion.place != null) motion.open() }
    PredictiveBackHandler { events ->
        try {
            events.collect { if (!calm) progress.snapTo(1f - 0.25f * it.progress) }
            motion.close()
        } catch (error: CancellationException) {
            scope.launch { motion.open() }
            throw error
        }
    }
    val pulls = remember(motion) { pullToClose(motion) }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.55f))
                .pointerInput(Unit) { detectTapGestures { motion.close() } }
                .semantics {
                    contentDescription = t("todo.block.close")
                    onClick {
                        motion.close()
                        true
                    }
                },
        )
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp), contentAlignment = Alignment.BottomCenter) {
            val radius = 22.dp
            val row = remember { arrayOfNulls<Rect>(1) }
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(top = 40.dp)
                    .onGloballyPositioned { at ->
                        // Parent coordinates do not move with the animation, unlike those of the window.
                        val parent = at.parentLayoutCoordinates?.parentLayoutCoordinates
                        motion.place = parent?.localBoundingBoxOf(at, clipBounds = false) ?: at.boundsInParent()
                    }
                    .graphicsLayer {
                        val now = progress.value
                        val card = motion.place
                        if (card == null) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        rowPlace()?.let { row[0] = it }
                        val from = row[0]
                        if (from != null && !calm) {
                            translationY = (from.top - card.top) * (1 - now) + motion.drag.value
                            clip = true
                            shape = GrowingShape(from.size, now.coerceIn(0f, 1f), radius.toPx() * now.coerceIn(0f, 1f) + 1f)
                        } else {
                            alpha = now.coerceIn(0f, 1f)
                            translationY = (if (calm) 0f else 80.dp.toPx() * (1 - now)) + motion.drag.value
                            clip = true
                            shape = GrowingShape(size, 1f, radius.toPx())
                        }
                    }
                    .background(Sb.colors.sheet)
                    .pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }
                    .semantics { paneTitle = task.title },
            ) {
                Box(
                    Modifier.fillMaxWidth().height(24.dp).draggable(
                        rememberDraggableState { motion.dragBy(it) }, Orientation.Vertical,
                        onDragStopped = { motion.release(it) },
                    ),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(36.dp, 4.dp).background(Sb.colors.line.copy(alpha = 0.25f), CircleShape)) }
                CardBody(
                    task, data,
                    Modifier.weight(1f, fill = false).nestedScroll(pulls).graphicsLayer { alpha = ((progress.value - 0.15f) / 0.5f).coerceIn(0f, 1f) },
                    onClose = {
                        if (!motion.closing) after = it
                        motion.close()
                    },
                )
            }
        }
    }
}

/** Pulling down at the top of the content moves the whole card. */
private fun pullToClose(motion: CardMotion) = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (motion.drag.value <= 0f || available.y >= 0f) return Offset.Zero
        val used = available.y.coerceAtLeast(-motion.drag.value)
        motion.dragBy(used)
        return Offset(0f, used)
    }

    override fun onPostScroll(
        consumed: Offset, available: Offset, source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
        motion.dragBy(available.y)
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (motion.drag.value <= 0f) return Velocity.Zero
        motion.release(available.y)
        return available
    }
}

@Composable
private fun CardBody(task: TodoTask, data: TodoSnapshot, modifier: Modifier, onClose: (AfterClose) -> Unit) {
    val actions = rememberTodoActions()
    val navigate = LocalNavigate.current
    val haptics = rememberHaptics()
    val current by rememberUpdatedState(task)
    val category = data.categories.firstOrNull { it.id == task.categoryId }
    val project = data.projects.firstOrNull { it.id == task.projectId }
    val color = todoColor(category?.color)
    val locked = task.link != null
    var picking by rememberSaveable { mutableStateOf(false) }
    val side = PaddingValues(horizontal = 16.dp)
    fun save(vararg fields: Pair<String, Any?>) = actions.submit(TodoChanges.update(current, *fields))

    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(48.dp).semantics { contentDescription = t("todo.row.complete", "title" to task.title) }
                    .pointerInput(Unit) { detectTapGestures { onClose(AfterClose.Complete) } }
                    .semantics {
                        onClick {
                            onClose(AfterClose.Complete)
                            true
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { TaskCheck(color, { 0f }, size = 24.dp) }
            TitleField(task, locked, Modifier.weight(1f).padding(top = 11.dp, bottom = 8.dp, start = 4.dp)) { save("title" to it) }
            SbIconButton(
                Lucide.Flag, t(if (task.flagged) "todo.block.unflag" else "todo.block.flag"),
                {
                    haptics.tick()
                    save("flagged" to !task.flagged)
                },
                tint = if (task.flagged) Sb.colors.accent else Sb.colors.muted,
                fill = if (task.flagged) Sb.colors.accent.copy(alpha = 0.14f) else Color.Transparent,
                size = 44.dp, iconSize = 20.dp,
            )
            OverflowMenu(
                listOf(
                    MenuItem(t("app.delete"), Lucide.Trash2, danger = true) { onClose(AfterClose.Delete) },
                ),
            )
        }
        if (locked) {
            Row(Modifier.padding(side), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(listOfNotNull(category?.displayName, project?.name).joinToString(" › "), style = Sb.type.label)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Lucide.Lock, null, Modifier.size(13.dp), tint = Sb.colors.muted)
                        Text(t("todo.block.locked"), style = Sb.type.small, color = Sb.colors.muted)
                    }
                }
                DueButton(task.dueDate, {}, enabled = false)
            }
        } else {
            CategoryStrip(
                data.categories.filter { !it.isSystem }, data.projects, Selection(task.categoryId, task.projectId),
                { save("categoryId" to it.categoryId, "projectId" to it.projectId) },
            )
            DueButton(task.dueDate, { picking = !picking }, Modifier.padding(side), emptyLabel = t("todo.date.pick"))
            DueChoices(picking, task.dueDate, {
                save("dueDate" to it)
                picking = false
            }, side)
        }
        Subtasks(task, color, actions, Modifier.padding(horizontal = 4.dp))
        NotesField(task, Modifier.padding(horizontal = 8.dp)) { save("notes" to it) }
        val href = task.link?.let(::sourceHref)
        if (href != null) SbButton(
            t("todo.block.source", "module" to t("todo.source.${task.link.module}")), { navigate(href) },
            Modifier.padding(side).fillMaxWidth(), icon = Lucide.ArrowUpRight,
        )
    }
}

@Composable
private fun TitleField(task: TodoTask, locked: Boolean, modifier: Modifier, onSave: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val style = Sb.type.title.copy(fontSize = 18.sp, lineHeight = 25.sp, color = Sb.colors.text)
    if (locked) return Text(task.title, modifier, style = style)
    // The id of a new task changes once the server knows it; the field stays the same one.
    val draft = rememberDraft(task.title, Unit, { normalizeTitle(it).ifEmpty { null } }, onSave)
    BasicTextField(
        draft.field,
        { next ->
            if ('\n' in next.text && '\n' !in draft.text && next.text.length == draft.text.length + 1) focus.clearFocus()
            else if (next.text.length <= TITLE_MAX) draft.field = next.copy(text = next.text.replace('\n', ' '))
        },
        modifier.onFocusChanged { draft.focus(it.isFocused) }.semantics { contentDescription = t("todo.block.title") },
        textStyle = style, cursorBrush = SolidColor(Sb.colors.accent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}
