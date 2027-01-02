package nl.sbase.minor.ui

import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Link2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PenLine
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Unlink
import com.composables.icons.lucide.X
import kotlinx.coroutines.flow.filter
import nl.sbase.core.text.t
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberDoc
import nl.sbase.minor.ACCEPTANCE
import nl.sbase.minor.CRITERION_TYPES
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.SprintFull
import nl.sbase.minor.Story
import nl.sbase.minor.present.Slide
import nl.sbase.minor.present.SlideEditor
import nl.sbase.minor.pretty
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.storyJson
import nl.sbase.minor.storyType

internal fun criteriaTitle(type: String) = if (type == ACCEPTANCE) "Acceptatiecriteria" else "Kwaliteitscriteria"

/** Which window about a story is open. */
internal enum class StoryWindow { View, Edit, Move, Slide }

/** The windows of one story, from reading it to changing everything about it. With [onSprint] the sprint can be seen and chosen too. */
@Composable
internal fun StoryWindows(story: Story, window: StoryWindow, onWindow: (StoryWindow?) -> Unit, onSprint: ((Long) -> Unit)? = null) = when (window) {
    StoryWindow.View -> StoryView(story, onWindow, onSprint)
    StoryWindow.Edit -> StoryEditor(story, story.sprintId, { onWindow(null) }, onMove = { onWindow(StoryWindow.Move) })
    StoryWindow.Move -> MoveWindow(story) { onWindow(null) }
    StoryWindow.Slide -> SlideEditor(story) { onWindow(null) }
}

@Composable
private fun StoryView(story: Story, onWindow: (StoryWindow?) -> Unit, onSprint: ((Long) -> Unit)?) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    val types by rememberDoc(MinorDocs.types)
    val sprints by rememberDoc(MinorDocs.sprints)
    val sprint = sprints.data?.firstOrNull { it.id == story.sprintId }
    val close = { onWindow(null) }
    Window(
        close, story.storyNumber?.let { "${t("Story")} $it" } ?: t("Story details"), width = 768.dp, gap = 20.dp,
        head = {
            TypeBadge(storyType(story.storyTypeCode, types.data ?: DEFAULT_STORY_TYPES), large = true)
            story.storyNumber?.takeIf { it.isNotEmpty() }?.let { Tag(it, size = 12, shape = Control, horizontal = 10.dp, vertical = 4.dp) }
            Spacer(Modifier.weight(1f))
        },
        extra = {
            if (onSprint != null && sprint != null) Push(sprint.sprintNumber, { onSprint(sprint.id) }, icon = Lucide.ExternalLink, iconTint = ink.brand, padding = 12.dp)
            if (onSprint != null && sprint == null) Tag(
                t("Concept Story"), color = ink.amber400, fill = Tw.amber500.copy(alpha = 0.1f), edge = Tw.amber500.copy(alpha = 0.3f), size = 12, weight = 600,
                shape = Control, horizontal = 10.dp, vertical = 4.dp,
            )
        },
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(Lucide.Trash2, t("Verwijderen"), { minor.delete(story); close() }, tint = ink.red400)
                CopyButton(t("Exporteer story als JSON naar klembord"), framed = true) { minor.copy(pretty(storyJson(story))) }
                Push(t("Show & Tell"), { onWindow(StoryWindow.Slide) }, icon = Lucide.Presentation, iconTint = ink.brand, padding = 12.dp)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
                Push(t("Sluiten"), close, look = Look.Plain, padding = 16.dp)
                Push(t("Story Bewerken"), { onWindow(StoryWindow.Edit) }, look = Look.Brand, icon = Lucide.PenLine, iconSize = 16.dp, padding = 16.dp)
            }
        },
    ) {
        Well(gap = 12.dp) {
            Text(story.title, Modifier.semantics { heading() }, style = type(18, 700, spacing = -0.025f), color = ink.white)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${t("Status")}:", style = type(12, 500), color = ink.zinc400)
                StatusSelect(story.status, { minor.setStatus(story, it) })
            }
        }
        if (onSprint != null) Well(padding = 14.dp, gap = 8.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Link2, null, Modifier.size(16.dp), tint = ink.brand)
                Text("${t("Gekoppelde sprint")}:", style = type(12, 600), color = ink.zinc300)
            }
            val stories by rememberDoc(MinorDocs.stories)
            Select(
                story.sprintId, sprintOptions(sprints.data.orEmpty()), { to -> minor.submit(MinorChanges.moveStory(story, to, stories.data.orEmpty().filter { it.sprintId == to })) },
                t("Sprint Koppeling"), showLabel = false, fill = ink.zinc900,
            )
        }
        if (story.hasNarrative) Well(gap = 10.dp) {
            TemplateTitle()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Narrative(story, bright = true) }
        }
        if (story.learningOutcomes.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Caps(t("Gekoppelde Leeruitkomsten"))
            OutcomeNames(story.learningOutcomes)
        }
        for (type in CRITERION_TYPES) {
            val items = story.criteriaOf(type)
            Well(gap = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t(criteriaTitle(type)), Modifier.weight(1f), style = type(14, 700), color = ink.zinc200)
                    Count("${items.count { it.isCompleted }}/${items.size}")
                }
                CriteriaList(items) { item, done -> minor.submit(MinorChanges.toggleCriterion(item, done)) }
            }
        }
        if (story.evidence.isNotEmpty()) Well(gap = 12.dp) {
            Text(t("Bewijsstukken & resultaten"), style = type(14, 700), color = ink.zinc200)
            EvidenceLinks(story.evidence) { minor.open(it.url, it.title) }
        }
    }
}

/** Puts a story in another sprint or back with the concepts. */
@Composable
private fun MoveWindow(story: Story, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    val sprints by rememberDoc(MinorDocs.sprints)
    val stories by rememberDoc(MinorDocs.stories)
    var target by rememberSaveable { mutableStateOf<Long?>(null) }
    Window(
        onClose, t("Story loskoppelen"), Lucide.Unlink, ink.amber400, width = 512.dp,
        footer = {
            FormButtons(onClose, t(if (target == null) "Loskoppelen" else "Verplaatsen"), {
                minor.submit(MinorChanges.moveStory(story, target, stories.data.orEmpty().filter { it.sprintId == target }))
                onClose()
            }, Lucide.Unlink, look = Look.Amber)
        },
    ) {
        Well(padding = 14.dp, gap = 4.dp) {
            Text("${t("Story")}:", style = type(12, 500), color = ink.zinc400)
            Text(listOfNotNull(story.storyNumber?.ifEmpty { null }, story.title).joinToString(" - "), style = type(14, 600), color = ink.white)
        }
        Select(
            target, sprintOptions(sprints.data.orEmpty(), story.sprintId), { target = it }, "${t("Koppel aan andere sprint of bewaar als concept")}:", strong = true,
        )
        Text(
            t(if (target == null) "De story wordt losgekoppeld en bewaard als concept story." else "De story wordt verplaatst naar de geselecteerde sprint."),
            style = type(12), color = ink.zinc500,
        )
    }
}

/** Picks a story that is in no sprint yet. */
@Composable
internal fun LinkWindow(sprint: SprintFull, onClose: () -> Unit, onNew: () -> Unit) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    val stories by rememberDoc(MinorDocs.stories)
    val types by rememberDoc(MinorDocs.types)
    var query by rememberSaveable { mutableStateOf("") }
    val concepts = stories.data.orEmpty().filter { it.sprintId == null }
    val found = concepts.filter { story ->
        query.isBlank() || listOfNotNull(story.title, story.storyNumber, story.storyTypeCode, story.asA, story.iWant).any { it.contains(query.trim(), ignoreCase = true) }
    }
    Window(onClose, t("Concept Story Koppelen"), Lucide.Link2) {
        Text(buildAnnotatedString {
            append("${t("Koppel een bestaande concept story of backlog item aan")} ")
            withStyle(SpanStyle(color = ink.white, fontWeight = FontWeight.SemiBold)) { append("${sprint.sprintNumber}: ${sprintName(sprint.head)}") }
            append(".")
        }, style = type(12), color = ink.zinc400)
        Search(query, { query = it }, t("Zoek op titel, nummer of rol..."))
        if (found.isEmpty()) Well(padding = 32.dp) {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Text(
                    t(if (query.isBlank()) "Er zijn momenteel geen losse concept stories beschikbaar." else "Geen concept stories gevonden voor deze zoekopdracht."),
                    style = type(12), color = ink.zinc400, textAlign = TextAlign.Center,
                )
                Push(t("Nieuwe story aanmaken"), { onClose(); onNew() }, icon = Lucide.Plus, padding = 12.dp)
            }
        } else LazyColumn(Modifier.heightIn(max = 384.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(found, { it.id }) { story ->
                Well(padding = 14.dp, gap = 12.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Flow(gap = 8.dp) {
                            TypeBadge(storyType(story.storyTypeCode, types.data ?: DEFAULT_STORY_TYPES))
                            story.storyNumber?.takeIf { it.isNotEmpty() }?.let { Tag(it, fill = ink.zinc900, size = 11) }
                            Text(story.title, style = type(12, 600), color = ink.white)
                        }
                        val role = story.asA?.ifBlank { null }?.let { t("Als {rol}, ", "rol" to it) }.orEmpty() + story.iWant?.ifBlank { null }?.let { t("wil ik {doel}", "doel" to it) }.orEmpty()
                        if (role.isNotEmpty()) Text(role, style = type(11), color = ink.zinc400, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (story.learningOutcomes.isNotEmpty()) Flow(gap = 4.dp) { for (number in story.learningOutcomes) OutcomeChip(number) }
                    }
                    Push(t("Koppelen"), {
                        minor.submit(MinorChanges.moveStory(story, sprint.id, sprint.stories))
                        onClose()
                    }, Modifier.fillMaxWidth(), Look.Brand, Lucide.Link2)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.End) { Push(t("Sluiten"), onClose, look = Look.Plain, padding = 16.dp) }
    }
}

/** A search field: dark, with a magnifying glass and a cross to empty it. */
@Composable
internal fun Search(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, fill: Color = LocalInk.current.zinc950) = Box(modifier) {
    Field(
        value, onChange, hint, placeholder = hint, showLabel = false, radius = 12.dp, icon = Lucide.Search, fill = fill,
        keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
    )
    if (value.isNotEmpty()) Glyph(Lucide.X, t("app.close"), { onChange("") }, Modifier.align(Alignment.CenterEnd), LocalInk.current.zinc500)
}
