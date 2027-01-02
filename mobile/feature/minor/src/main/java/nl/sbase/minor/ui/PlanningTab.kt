package nl.sbase.minor.ui

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Link2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pen
import com.composables.icons.lucide.PenLine
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.SquareCheckBig
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.SprintFull
import nl.sbase.minor.Story
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.StoryType
import nl.sbase.minor.present.Slide
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.storyType
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

/** The order of the stories while one of them is dragged, and the ways to change it. */
internal class Planning(
    val stories: List<Story>,
    val drag: ReorderableLazyListState,
    val move: (Story, Int) -> Unit,
    val drop: () -> Unit,
)

@Composable
internal fun rememberPlanning(sprint: SprintFull?, list: LazyListState): Planning {
    val minor = rememberMinorActions()
    val haptics = rememberHaptics()
    var order by remember { mutableStateOf<List<Long>?>(null) }
    val all = sprint?.stories.orEmpty()
    val usual = all.map { it.id }
    LaunchedEffect(usual) { order = null }
    val drag = rememberReorderableLazyListState(list) { from, to ->
        val now = (order ?: usual).toMutableList()
        val end = now.indexOf(to.key)
        if (end >= 0 && now.remove(from.key)) {
            now.add(end, from.key as Long)
            order = now
            haptics.tick()
        }
    }
    fun save(ids: List<Long>) {
        if (sprint != null && ids != usual) minor.submit(MinorChanges.reorderStories(sprint.id, ids))
    }
    return Planning(
        order?.mapNotNull { id -> all.firstOrNull { it.id == id } } ?: all, drag,
        { story, by ->
            val at = usual.indexOf(story.id)
            val ids = usual.toMutableList()
            if (at + by in ids.indices) {
                ids.add(at + by, ids.removeAt(at))
                haptics.tick()
                save(ids)
            }
        },
        { order?.let(::save) },
    )
}

internal fun Page.planning(
    planning: Planning, sprint: SprintFull, types: List<StoryType>, onLink: () -> Unit, onImport: () -> Unit, onAdd: () -> Unit, onOpen: (Long, StoryWindow) -> Unit,
) {
    val stories = planning.stories
    block("planning") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Heading("${t("Sprintplanning & Stories")} (${stories.size})", size = 16)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Push(null, onLink, icon = Lucide.Link2, label = t("Bestaande concept story koppelen"))
                Push(null, onImport, icon = Lucide.Download, label = t("Story importeren (JSON)"))
                Push(t("Nieuwe Story"), onAdd, look = Look.Brand, icon = Lucide.Plus, padding = 12.dp)
            }
        }
    }
    if (stories.isEmpty()) block("no-stories", 16.dp) {
        Nothing(t("Geen stories in deze sprint."), Lucide.Layers) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Push(null, onLink, icon = Lucide.Link2, label = t("Bestaande concept story koppelen"))
                Push(null, onImport, icon = Lucide.Download, label = t("Story importeren (JSON)"))
                Push(t("Voeg je eerste story toe"), onAdd, padding = 16.dp)
            }
        }
    }
    blocks(stories, { it.id }, 10.dp, 16.dp, "story") { index, story ->
        val minor = rememberMinorActions()
        val haptics = rememberHaptics()
        val ink = LocalInk.current
        ReorderableItem(planning.drag, story.id) { dragging ->
            SwipeRow(
                Modifier.zIndex(if (dragging) 1f else 0f),
                toRight = if (story.status == StoryStatus.Done) {
                    SwipeAction(Lucide.RotateCcw, ink.amber400, t("Bezig"), leaves = false) { minor.setStatus(story, StoryStatus.InProgress) }
                } else SwipeAction(Lucide.Check, ink.brand, t("Voltooid"), leaves = false) { minor.setStatus(story, StoryStatus.Done) },
                toLeft = SwipeAction(Lucide.Pen, ink.brand, t("app.edit"), leaves = false) { onOpen(story.id, StoryWindow.Edit) },
                radius = 12.dp,
            ) {
                StoryRow(
                    story, storyType(story.storyTypeCode, types), index, stories.size, { planning.move(story, it) }, { onOpen(story.id, it) },
                    Modifier.longPressDraggableHandle(onDragStarted = { haptics.lift() }, onDragStopped = planning.drop),
                )
            }
        }
    }
    if (stories.size > 1) block("hint", 12.dp) { Text(t("minor.dragHint"), style = type(11), color = LocalInk.current.zinc500) }
}

@Composable
private fun StoryRow(story: Story, type: StoryType, index: Int, count: Int, onMove: (Int) -> Unit, onOpen: (StoryWindow) -> Unit, modifier: Modifier) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    // Opaque, because a swipe uncovers a colour below the card.
    Panel(modifier.background(ink.background, Inner), PaddingValues(14.dp), Inner, gap = 10.dp, onClick = { onOpen(StoryWindow.View) }) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            TypeBadge(type)
            story.storyNumber?.takeIf { it.isNotEmpty() }?.let { NumberBadge(it) }
            Spacer(Modifier.weight(1f))
            StatusSelect(story.status, { minor.setStatus(story, it) }, title = story.title, shape = Small)
        }
        Text(story.title, style = type(14, 600, 19.25, spacing = -0.025f), color = ink.white)
        Line()
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Flow(Modifier.weight(1f), 4.dp) {
                for (number in story.learningOutcomes) OutcomeChip(number)
                if (story.criteria.isNotEmpty()) CriteriaCount(story.criteria.count { it.isCompleted }, story.criteria.size)
            }
            Row {
                if (count > 1) {
                    Glyph(Lucide.ChevronUp, t("Move Up"), { onMove(-1) }, Modifier.width(36.dp), enabled = index > 0)
                    Glyph(Lucide.ChevronDown, t("Move Down"), { onMove(1) }, Modifier.width(36.dp), enabled = index < count - 1)
                }
                Glyph(Lucide.Presentation, t("Show & Tell content bewerken"), { onOpen(StoryWindow.Slide) }, Modifier.width(40.dp), size = 14.dp)
                Glyph(Lucide.PenLine, t("Bewerken"), { onOpen(StoryWindow.Edit) }, Modifier.width(40.dp), size = 14.dp)
            }
        }
    }
}

@Composable
private fun CriteriaCount(done: Int, all: Int) {
    val ink = LocalInk.current
    val color = if (done == all) ink.emerald400 else ink.zinc400
    val label = t("{done} van {total} criteria voltooid", "done" to done, "total" to all)
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = label }
            .background(if (done == all) Tw.emerald500.copy(alpha = 0.1f) else ink.zinc950, RoundedCornerShape(6.dp))
            .border(1.dp, if (done == all) Tw.emerald500.copy(alpha = 0.2f) else ink.faint, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(Lucide.SquareCheckBig, null, Modifier.size(12.dp), tint = color)
        Text("$done/$all", style = mono(11, 500), color = color)
    }
}
