package nl.sbase.minor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.FolderInput
import com.composables.icons.lucide.Inbox
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberDoc
import nl.sbase.minor.ACCEPTANCE
import nl.sbase.minor.CRITERION_TYPES
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Story
import nl.sbase.minor.present.SlideEditor
import nl.sbase.minor.pretty
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.storyJson
import nl.sbase.minor.storyType

internal fun criteriaTitle(type: String) = if (type == ACCEPTANCE) "Acceptatiecriteria" else "Kwaliteitscriteria"

/** Which window about a story is open. */
internal enum class StoryWindow { View, Edit, Move, Slide }

/** The windows of one story, from reading it to changing everything about it. */
@Composable
internal fun StoryWindows(story: Story, window: StoryWindow, onWindow: (StoryWindow?) -> Unit, onSprint: ((Long) -> Unit)? = null) = when (window) {
    StoryWindow.View -> StorySheet(story, onWindow, onSprint)
    StoryWindow.Edit -> StoryEditor(story, story.sprintId, { onWindow(null) }) { onWindow(StoryWindow.View) }
    StoryWindow.Move -> MoveSheet(story) { onWindow(null) }
    StoryWindow.Slide -> SlideEditor(story) { onWindow(null) }
}

@Composable
private fun StorySheet(story: Story, onWindow: (StoryWindow?) -> Unit, onSprint: ((Long) -> Unit)?) {
    val minor = rememberMinorActions()
    val types by rememberDoc(MinorDocs.types)
    val sprints by rememberDoc(MinorDocs.sprints)
    val sprint = sprints.data?.firstOrNull { it.id == story.sprintId }
    SbSheet(
        { onWindow(null) }, title = story.storyNumber ?: t("Story details"),
        actions = {
            OverflowMenu(listOf(
                MenuItem(t("Show & Tell Presentatie Content"), Lucide.Presentation) { onWindow(StoryWindow.Slide) },
                MenuItem(t(if (story.sprintId == null) "minor.toSprint" else "minor.move"), Lucide.FolderInput) { onWindow(StoryWindow.Move) },
                MenuItem(t("Exporteer story als JSON naar klembord"), Lucide.Copy) { minor.copy(pretty(storyJson(story))) },
                MenuItem(t("app.delete"), Lucide.Trash2, danger = true) {
                    minor.delete(story)
                    onWindow(null)
                },
            ))
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TypeBadge(storyType(story.storyTypeCode, types.data ?: DEFAULT_STORY_TYPES), name = true)
                if (story.sprintId == null) Pill(t("Concept Story"))
            }
            Text(story.title, style = Sb.type.heading)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusButton(story.status, { minor.setStatus(story, it) })
            if (sprint != null && onSprint != null) SbButton(sprintName(sprint), { onSprint(sprint.id) }, kind = ButtonKind.Ghost, icon = Lucide.Layers, compact = true)
        }
        if (!story.asA.isNullOrBlank() || !story.iWant.isNullOrBlank() || !story.soThat.isNullOrBlank()) Notice(Violet) {
            for ((label, value) in listOf("Als" to story.asA, "wil ik" to story.iWant, "zodat" to story.soThat)) Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Violet)) { append("$label ") }
                    append(value?.ifBlank { null } ?: "–")
                },
                style = Sb.type.text,
            )
        }
        if (story.learningOutcomes.isNotEmpty()) Outcomes(story.learningOutcomes, names = true)
        for (type in CRITERION_TYPES) {
            val items = story.criteriaOf(type)
            if (items.isNotEmpty()) Column {
                CountTitle(t(criteriaTitle(type)), items.count { it.isCompleted }, items.size)
                items.forEachIndexed { index, item -> CriterionRow(item, index + 1, { minor.submit(MinorChanges.toggleCriterion(item, it)) }) }
            }
        }
        if (story.evidence.isNotEmpty()) Column {
            Text(t("Bewijsstukken & resultaten"), style = Sb.type.title)
            for (item in story.evidence) EvidenceRow(item, { minor.open(item.url, item.title) })
        }
        SbButton(t("app.edit"), { onWindow(StoryWindow.Edit) }, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Pencil)
    }
}

@Composable
internal fun CountTitle(title: String, done: Int, all: Int) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f), style = Sb.type.title)
    Text("$done/$all", style = Sb.type.label, color = if (done == all) Sb.colors.accent else Sb.colors.muted)
}

/** Puts a story in another sprint or back with the concepts. */
@Composable
private fun MoveSheet(story: Story, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val sprints by rememberDoc(MinorDocs.sprints)
    val stories by rememberDoc(MinorDocs.stories)
    SbSheet(onClose, title = t(if (story.sprintId == null) "minor.toSprint" else "minor.move")) { close ->
        Text(story.title, style = Sb.type.small, color = Sb.colors.muted)
        fun move(to: Long?) {
            minor.submit(MinorChanges.moveStory(story, to, stories.data.orEmpty().filter { it.sprintId == to }))
            close()
        }
        Column {
            if (story.sprintId != null) SbRow(
                t("Geen sprint (Concept / Backlog)"), leading = { Icon(Lucide.Inbox, null, Modifier.size(20.dp), tint = Sb.colors.muted) }, onClick = { move(null) },
            )
            for (sprint in sprints.data.orEmpty().reversed()) if (sprint.id != story.sprintId) SbRow(
                sprintName(sprint), detail = period(sprint), trailing = { SprintPill(sprint.status) },
                leading = { Icon(Lucide.Layers, null, Modifier.size(20.dp), tint = Violet) }, onClick = { move(sprint.id) },
            )
        }
    }
}

/** Picks a story that is in no sprint yet. */
@Composable
internal fun LinkSheet(sprintId: Long, inSprint: List<Story>, onClose: () -> Unit, onNew: () -> Unit) {
    val minor = rememberMinorActions()
    val stories by rememberDoc(MinorDocs.stories)
    val types by rememberDoc(MinorDocs.types)
    var query by rememberSaveable { mutableStateOf("") }
    val concepts = stories.data.orEmpty().filter { it.sprintId == null }
    val found = concepts.filter { story -> query.isBlank() || listOfNotNull(story.title, story.storyNumber, story.asA).any { it.contains(query.trim(), ignoreCase = true) } }
    SbSheet(onClose, title = t("Concept Story Koppelen"), scrolls = false) { close ->
        if (concepts.size > 5) SearchField(query, { query = it }, t("Zoek op titel, nummer of rol..."), Modifier.fillMaxWidth())
        if (found.isEmpty()) Text(t(if (concepts.isEmpty()) "minor.noConcepts" else "minor.noConceptFound"), Modifier.padding(vertical = 12.dp), style = Sb.type.text, color = Sb.colors.muted)
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 480.dp)) {
            items(found, { it.id }) { story ->
                SbRow(
                    story.title, detail = listOfNotNull(story.storyNumber, t(story.status.text)).joinToString(" · "),
                    leading = { TypeBadge(storyType(story.storyTypeCode, types.data ?: DEFAULT_STORY_TYPES)) },
                    trailing = { Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = Sb.colors.subtle) },
                    onClick = {
                        minor.submit(MinorChanges.moveStory(story, sprintId, inSprint))
                        close()
                    },
                )
            }
        }
        SbButton(t("Nieuwe story aanmaken"), { onClose(); onNew() }, Modifier.fillMaxWidth(), icon = Lucide.Plus)
    }
}
