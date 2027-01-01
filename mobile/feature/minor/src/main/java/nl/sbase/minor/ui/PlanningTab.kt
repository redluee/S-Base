package nl.sbase.minor.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Paperclip
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.RotateCcw
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.SprintFull
import nl.sbase.minor.Story
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.StoryType
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.storyType
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
internal fun PlanningTab(
    sprint: SprintFull,
    padding: PaddingValues,
    onAdd: () -> Unit,
    onOpen: (Long, StoryWindow) -> Unit,
) {
    val minor = rememberMinorActions()
    val haptics = rememberHaptics()
    val typeState by rememberDoc(MinorDocs.types)
    val types = typeState.data ?: DEFAULT_STORY_TYPES
    var linking by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    var order by remember { mutableStateOf<List<Long>?>(null) }
    val usual = sprint.stories.map { it.id }
    LaunchedEffect(usual) { order = null }
    val stories = order?.mapNotNull { id -> sprint.stories.firstOrNull { it.id == id } } ?: sprint.stories
    val drag = rememberReorderableLazyListState(list) { from, to ->
        val now = (order ?: usual).toMutableList()
        val end = now.indexOf(to.key)
        if (end >= 0 && now.remove(from.key)) {
            now.add(end, from.key as Long)
            order = now
            haptics.tick()
        }
    }
    fun move(story: Story, by: Int) {
        val at = usual.indexOf(story.id)
        val ids = usual.toMutableList()
        if (at + by !in ids.indices) return
        ids.add(at + by, ids.removeAt(at))
        minor.submit(MinorChanges.reorderStories(sprint.id, ids))
    }

    LazyColumn(
        Modifier.fillMaxSize(), list, PaddingValues(16.dp, 8.dp, 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item("head") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SprintHead(sprint)
                SprintNotes(sprint)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${t("Stories")} (${sprint.stories.size})", Modifier.weight(1f), style = Sb.type.title)
                    SbButton(t("Koppelen"), { linking = true }, kind = ButtonKind.Ghost, icon = Lucide.Link, compact = true)
                }
            }
        }
        if (stories.isEmpty()) item("empty") {
            EmptyState(t("Geen stories in deze sprint."), icon = Lucide.ListChecks) {
                SbButton(t("Voeg je eerste story toe"), onAdd, kind = ButtonKind.Primary, icon = Lucide.Plus)
            }
        }
        items(stories, { it.id }, { "story" }) { story ->
            ReorderableItem(drag, story.id) { dragging ->
                SwipeRow(
                    Modifier.zIndex(if (dragging) 1f else 0f),
                    toRight = if (story.status == StoryStatus.Done) {
                        SwipeAction(Lucide.RotateCcw, Busy, t("Bezig"), leaves = false) { minor.setStatus(story, StoryStatus.InProgress) }
                    } else SwipeAction(Lucide.Check, Sb.colors.accent, t("Voltooid"), leaves = false) { minor.setStatus(story, StoryStatus.Done) },
                    toLeft = SwipeAction(Lucide.Pencil, Violet, t("app.edit"), leaves = false) { onOpen(story.id, StoryWindow.Edit) },
                ) {
                    StoryCard(
                        story, types, onOpen = { onOpen(story.id, StoryWindow.View) }, onSlide = { onOpen(story.id, StoryWindow.Slide) },
                        modifier = Modifier.longPressDraggableHandle(
                            onDragStarted = { haptics.lift() },
                            onDragStopped = { order?.takeIf { it != usual }?.let { minor.submit(MinorChanges.reorderStories(sprint.id, it)) } },
                        ).semantics {
                            customActions = listOf(
                                CustomAccessibilityAction(t("Omhoog")) { move(story, -1); true },
                                CustomAccessibilityAction(t("Omlaag")) { move(story, 1); true },
                            )
                        },
                    )
                }
            }
        }
        if (stories.size > 1) item("hint") {
            Text(t("minor.dragHint"), Modifier.fillMaxWidth().padding(top = 4.dp), style = Sb.type.tiny, color = Sb.colors.subtle)
        }
    }
    if (linking) LinkSheet(sprint.id, sprint.stories, { linking = false }, onAdd)
}

@Composable
private fun SprintHead(sprint: SprintFull) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(period(sprint), style = Sb.type.label)
            Text("Show & Grow ${day(sprint.showAndGrowDate)}", style = Sb.type.small, color = Sb.colors.muted)
        }
        SprintPill(sprint.status)
    }
    if (sprint.stories.isNotEmpty()) {
        val done = sprint.stories.count { it.status == StoryStatus.Done }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProgressBar(done.toFloat() / sprint.stories.size, Modifier.weight(1f).height(6.dp))
            Text("$done/${sprint.stories.size}", style = Sb.type.label)
        }
    }
}

/** A story in a list. [sprint] is the name of its sprint where that is not clear from the screen. */
@Composable
internal fun StoryCard(
    story: Story,
    types: List<StoryType>,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    sprint: String? = null,
    onSlide: (() -> Unit)? = null,
    below: @Composable () -> Unit = {},
) {
    val minor = rememberMinorActions()
    SbCard(modifier.animateContentSize(), onClick = onOpen, padding = PaddingValues(start = 16.dp, top = 14.dp, end = 12.dp, bottom = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TypeBadge(storyType(story.storyTypeCode, types))
            Text(listOfNotNull(story.storyNumber, sprint).joinToString(" · "), Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (story.evidence.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Paperclip, t("Bewijsstukken"), Modifier.size(13.dp), tint = Sb.colors.subtle)
                Text(" ${story.evidence.size}", style = Sb.type.tiny, color = Sb.colors.muted)
            }
        }
        Text(story.title, Modifier.padding(top = 8.dp), style = Sb.type.title, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (story.learningOutcomes.isNotEmpty()) Outcomes(story.learningOutcomes, Modifier.padding(top = 10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusButton(story.status, { minor.setStatus(story, it) }, Modifier.weight(1f))
            if (story.criteria.isNotEmpty()) Text(
                "${story.criteria.count { it.isCompleted }}/${story.criteria.size} ${t("criteria")}", style = Sb.type.small, color = Sb.colors.muted,
            )
            if (onSlide != null) nl.sbase.core.ui.SbIconButton(Lucide.Presentation, t("Presentatie bewerken"), onSlide, tint = Sb.colors.muted, iconSize = 18.dp)
        }
        below()
    }
}
