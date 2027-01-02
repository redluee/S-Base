package nl.sbase.todo

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.Check
import nl.sbase.core.ui.icons.Flag
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

private const val FADE_IN = 160
private const val FADE_OUT = 140
private const val CLOSE = 300
private const val CLOSE_DELAY = 40
private const val CONTENT_DELAY = 110
private const val CONTENT_IN = 240
private const val CONTENT_OUT = 120
private const val BACKDROP = 300
private const val RETURN = 180

/** Opening, closing and dragging of the card: `todo/use-block-morph.ts`. */
@Stable
internal class CardMotion(private val scope: CoroutineScope, private val calm: Boolean) {
    private val opening = Animatable(0f)
    private val leaving = Animatable(0f)
    val drag = Animatable(0f)
    var place by mutableStateOf<Rect?>(null)
    var closing by mutableStateOf(false)
    var onClosed: () -> Unit = {}
    var onLeave: () -> Unit = {}
    /** Whether the card comes out of its row and goes back to it. */
    private var morphs = false

    suspend fun open(fromRow: Boolean) {
        morphs = fromRow && !calm
        opening.animateTo(1f, tween(Motion.MORPH, easing = LinearEasing))
    }

    fun close(toRow: Boolean) {
        if (closing) return
        morphs = toRow && !calm
        closing = true
        onLeave()
        scope.launch {
            try {
                val length = if (morphs) CLOSE + CLOSE_DELAY else BACKDROP
                leaving.animateTo(1f, tween(length, easing = LinearEasing))
            } finally {
                onClosed()
            }
        }
    }

    private val opened get() = opening.value * Motion.MORPH
    private val left get() = leaving.value * if (morphs) CLOSE + CLOSE_DELAY else BACKDROP

    /** How far the card is from its row. */
    val at: Float get() = when {
        !morphs -> 1f
        closing -> 1 - Motion.Sheet.transform(((left - CLOSE_DELAY) / CLOSE).coerceIn(0f, 1f))
        else -> Motion.Sheet.transform(opening.value)
    }
    val alpha: Float get() = when {
        !morphs -> if (closing) 1 - Motion.EaseOut.transform((left / FADE_OUT).coerceAtMost(1f)) else Motion.EaseOut.transform((opened / FADE_IN).coerceAtMost(1f))
        closing -> (at / 0.3f).coerceAtMost(1f)
        else -> (at / 0.2f).coerceAtMost(1f)
    }
    val content: Float get() = when {
        !morphs -> 1f
        closing -> 1 - Motion.EaseOut.transform((left / CONTENT_OUT).coerceAtMost(1f))
        else -> Motion.EaseOut.transform(((opened - CONTENT_DELAY) / CONTENT_IN).coerceIn(0f, 1f))
    }
    /** The dark behind the card, and how blurred the list is. */
    val veil: Float get() {
        val open = Motion.Out.transform(opening.value)
        val gone = if (closing) Motion.EaseOut.transform((left / BACKDROP).coerceAtMost(1f)) else 0f
        return open * (1 - gone) * (1 - drag.value / FADES).coerceAtLeast(0.2f)
    }

    fun dragBy(delta: Float) {
        if (!closing) scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) }
    }

    fun settle() {
        scope.launch { drag.animateTo(0f, tween(RETURN, easing = Motion.Sheet)) }
    }

    fun release(velocity: Float, toRow: Boolean, density: Density) = with(density) {
        if (closing || drag.value == 0f) return@with
        if (drag.value >= 96.dp.toPx() || drag.value > 24.dp.toPx() && velocity >= 600.dp.toPx()) close(toRow) else settle()
    }

    private companion object {
        /** Pixels after which the backdrop is at its lightest, over the density of a common phone. */
        const val FADES = 1_050f
    }
}

internal enum class AfterClose { Nothing, Complete, Delete }

/**
 * The open task, floating over the blurred list. It grows out of its row ([rowPlace]) and shrinks back into it. Every
 * change saves itself. [onClosed] tells what the list should do with the row once the card is back in it.
 */
@Composable
internal fun TaskCard(task: TodoTask, data: TodoSnapshot, motion: CardMotion, rowPlace: () -> Rect?, onClosed: (AfterClose) -> Unit) {
    val focus = LocalFocusManager.current
    val density = LocalDensity.current
    var after by remember { mutableStateOf(AfterClose.Nothing) }
    val closed by rememberUpdatedState(onClosed)
    val row = remember { arrayOfNulls<Rect>(1) }
    fun fromRow(): Boolean {
        row[0] = rowPlace()
        return row[0] != null
    }
    fun close() = motion.close(fromRow())
    motion.onClosed = { closed(after) }
    motion.onLeave = { focus.clearFocus() }

    LaunchedEffect(motion.place != null) { if (motion.place != null) motion.open(fromRow()) }
    PredictiveBackHandler { events ->
        try {
            events.collect { motion.drag.snapTo(with(density) { 64.dp.toPx() } * it.progress) }
            close()
        } catch (error: CancellationException) {
            motion.settle()
            throw error
        }
    }
    val pulls = remember(motion) { pullToClose(motion) { motion.release(it, fromRow(), density) } }

    val veil = if (Sb.colors.isLight) Sb.colors.backdrop else Color.Black.copy(alpha = 0.5f)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = motion.veil }.background(veil)
                .pointerInput(Unit) { detectTapGestures { close() } },
        )
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp), contentAlignment = Alignment.BottomCenter) {
            val radius = 18.dp
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.88f).dp)
                    .onGloballyPositioned { at ->
                        // Parent coordinates do not move with the animation, unlike those of the window.
                        val parent = at.parentLayoutCoordinates?.parentLayoutCoordinates
                        motion.place = parent?.localBoundingBoxOf(at, clipBounds = false) ?: at.boundsInParent()
                    }
                    .graphicsLayer {
                        val card = motion.place
                        if (card == null) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val at = motion.at
                        val from = row[0] ?: card
                        alpha = motion.alpha
                        translationX = (from.left - card.left) * (1 - at)
                        translationY = (from.top - card.top) * (1 - at) + motion.drag.value * at
                        clip = true
                        shape = MorphShape(from.size, 12.dp.toPx(), radius.toPx(), at)
                    }
                    .background(Sb.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }
                    .semantics { paneTitle = task.title },
            ) {
                Box(
                    Modifier.fillMaxWidth().height(24.dp).draggable(
                        rememberDraggableState { motion.dragBy(it) }, Orientation.Vertical,
                        onDragStopped = { motion.release(it, fromRow(), density) },
                    ),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(40.dp, 4.dp).background(Sb.colors.muted.copy(alpha = 0.4f), CircleShape)) }
                CardBody(
                    task, data,
                    Modifier.weight(1f, fill = false).nestedScroll(pulls).graphicsLayer {
                        alpha = motion.content
                        translationY = if (motion.closing) 0f else 4.dp.toPx() * (1 - motion.content)
                    },
                    onClose = {
                        if (!motion.closing) after = it
                        close()
                    },
                )
            }
        }
    }
}

/** Pulling down at the top of the content moves the whole card. */
private fun pullToClose(motion: CardMotion, onRelease: (Float) -> Unit) = object : NestedScrollConnection {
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
        onRelease(available.y)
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
    val href = task.link?.let(::sourceHref)
    fun save(vararg fields: Pair<String, Any?>) = actions.submit(TodoChanges.update(current, *fields))

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 16.dp, end = 12.dp).size(12.dp).background(color, CircleShape))
            TitleField(task, locked, Modifier.weight(1f).heightIn(min = 44.dp).padding(top = 8.dp, bottom = 8.dp, end = 4.dp)) { save("title" to it) }
            SbIconButton(
                if (task.flagged) FilledFlag else Lucide.Flag, t(if (task.flagged) "todo.block.unflag" else "todo.block.flag"),
                {
                    haptics.tick()
                    save("flagged" to !task.flagged)
                },
                tint = if (task.flagged) Sb.colors.accent else Sb.colors.muted, size = 44.dp, iconSize = 20.dp,
            )
            SbIconButton(Lucide.X, t("todo.block.close"), { onClose(AfterClose.Nothing) }, Modifier.padding(start = 4.dp), tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
        }
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (locked) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Lucide.Lock, null, Modifier.size(14.dp), tint = Sb.colors.muted)
                        Text(t("todo.block.locked"), style = Sb.type.text, color = Sb.colors.muted)
                    }
                    Text(listOfNotNull(category?.displayName, project?.name).joinToString(" / "), style = Sb.type.text)
                } else CategoryStrip(
                    data.categories.filter { !it.isSystem }, data.projects, Selection(task.categoryId, task.projectId),
                    { save("categoryId" to it.categoryId, "projectId" to it.projectId) }, Modifier.weight(1f).outset(start = 16.dp, end = 16.dp),
                )
                DueButton(
                    task.dueDate, { picking = !picking }, Modifier.zIndex(1f), emptyLabel = t("todo.date.pick"), enabled = !locked,
                    onClear = { save("dueDate" to null) },
                )
            }
            if (!locked) Box(Modifier.outset(start = 16.dp, end = 16.dp)) {
                DueChoices(picking, task.dueDate, {
                    save("dueDate" to it)
                    picking = false
                }, PaddingValues(horizontal = 16.dp))
            }
        }
        Subtasks(task, color, actions)
        NotesField(task) { save("notes" to it) }
        if (href != null) Box(Modifier.tap { navigate(href) }.heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                t("todo.block.source", "module" to t("todo.source.${task.link.module}")),
                style = Sb.type.text.copy(textDecoration = TextDecoration.Underline), color = Sb.colors.accent,
            )
        }
        Row(Modifier.fillMaxWidth().outset(start = 6.dp, end = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            HeaderButton(
                t("todo.row.completeShort"), { onClose(AfterClose.Complete) }, icon = Lucide.Check,
                label = t("todo.row.complete", "title" to task.title),
            )
            HeaderButton(t("todo.row.deleteShort"), { onClose(AfterClose.Delete) }, icon = Lucide.Trash2)
        }
    }
}

@Composable
private fun TitleField(task: TodoTask, locked: Boolean, modifier: Modifier, onSave: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val style = Sb.type.title.copy(fontSize = 18.sp, lineHeight = 28.sp, color = Sb.colors.text)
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
