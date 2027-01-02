package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import kotlin.math.round
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.tap
import nl.sbase.minor.CRITERION_TYPES
import nl.sbase.minor.LEARNING_OUTCOMES
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.Sprint
import nl.sbase.minor.Story
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.StoryType
import nl.sbase.minor.rememberMinorActions

/** `story-metrics.tsx`: how many stories there are of what kind. */
@Composable
internal fun StoryMetrics(stories: List<Story>) {
    val ink = LocalInk.current
    fun count(code: String) = stories.count { it.storyTypeCode.equals(code, ignoreCase = true) }
    fun count(status: StoryStatus) = stories.count { it.status == status }
    val concepts = stories.count { it.sprintId == null }
    val done = count(StoryStatus.Done)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Pair2({ Metric(t("Totaal Stories"), stories.size, ink.white, if (concepts > 0) "($concepts ${t("concept")})" else "", ink.amber400, it) }) {
            Metric(t("User Stories (US)"), count("US"), ink.emerald300, modifier = it, tint = Tw.emerald500, label = ink.emerald400)
        }
        Pair2({ Metric(t("Research (RS)"), count("RS"), if (ink.isLight) ink.orange400 else ORANGE_300, modifier = it, tint = Orange500, label = ink.orange400) }) {
            Metric(t("Learning (LS)"), count("LS"), ink.purple300, modifier = it, tint = Purple500, label = ink.purple400)
        }
        Pair2({ Metric(t("Voltooid"), done, ink.white, "(${if (stories.isEmpty()) 0 else Math.round(done * 100f / stories.size)}%)", ink.zinc400, it) }) {
            Metric(t("In Uitvoering"), count(StoryStatus.InProgress), ink.amber400, "/ ${count(StoryStatus.Todo)} todo", ink.zinc400, it)
        }
    }
}

private val ORANGE_300 = Color(0xFFFFB86A)

@Composable
private fun Pair2(left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit) = Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
    left(Modifier.weight(1f).fillMaxHeight())
    right(Modifier.weight(1f).fillMaxHeight())
}

@Composable
private fun Metric(name: String, value: Int, color: Color, more: String = "", moreColor: Color = color, modifier: Modifier = Modifier, tint: Color? = null, label: Color = LocalInk.current.zinc400) {
    val ink = LocalInk.current
    Panel(modifier, fill = tint?.copy(alpha = 0.1f) ?: ink.zinc900.copy(alpha = 0.6f), edge = tint?.copy(alpha = 0.2f) ?: ink.edge, gap = 4.dp) {
        Text(name.uppercase(), style = type(11, 600, spacing = 0.05f), color = label)
        Flow(gap = 6.dp, row = 0.dp) {
            Text("$value", style = mono(24, 700), color = color)
            if (more.isNotEmpty()) Text(more, style = mono(12), color = moreColor)
        }
    }
}

/** `story-filters.tsx`. The types say how many stories they have. */
@Composable
internal fun StoryFilters(filter: StoryFilter, onChange: (StoryFilter) -> Unit, stories: List<Story>, sprints: List<Sprint>, types: List<StoryType>) {
    val ink = LocalInk.current
    Panel(gap = 12.dp) {
        Search(filter.query, { onChange(filter.copy(query = it)) }, t("Zoek op titel, nummer, criterium, rol..."))
        Select(
            filter.sprint, listOf<Pair<Long?, String>>(null to t("Alle Sprints & Concepten"), 0L to t("Concepten / Geen sprint")) +
                sprints.map { it.id to "${it.sprintNumber}: ${sprintName(it)}" },
            { onChange(filter.copy(sprint = it)) }, t("Sprint"), showLabel = false, color = ink.zinc200,
        )
        Select(
            filter.type, listOf<Pair<String?, String>>(null to t("Alle typen")) + types.map { type ->
                type.code to "${type.code} - ${type.name} (${stories.count { it.storyTypeCode.equals(type.code, ignoreCase = true) }})"
            },
            { onChange(filter.copy(type = it)) }, t("Story Type"), showLabel = false, color = ink.zinc200,
        )
        Select(
            filter.status, listOf<Pair<StoryStatus?, String>>(null to t("Alle Statussen")) + StoryStatus.entries.map { it to t(it.text) },
            { onChange(filter.copy(status = it)) }, t("Status"), showLabel = false, color = ink.zinc200,
        )
        Line()
        Flow {
            Text(t("Leeruitkomst:"), Modifier.padding(end = 4.dp), style = type(11, 600), color = ink.zinc500)
            OutcomeChoice(t("Alle"), filter.outcome == null) { onChange(filter.copy(outcome = null)) }
            for (number in LEARNING_OUTCOMES) OutcomeChoice("LU $number", filter.outcome == number) {
                onChange(filter.copy(outcome = if (filter.outcome == number) null else number))
            }
            if (filter.isActive) TextButton(t("Filters resetten"), null, { onChange(StoryFilter()) }, ink.zinc500)
        }
    }
}

@Composable
private fun OutcomeChoice(text: String, isOn: Boolean, onClick: () -> Unit) {
    val ink = LocalInk.current
    Box(
        Modifier.tap(shape = Control, role = Role.RadioButton, onTap = onClick).semantics { selected = isOn }
            .background((if (isOn) ink.brand.copy(alpha = 0.2f) else ink.zinc950).eased(), Control)
            .border(1.dp, (if (isOn) ink.brand.copy(alpha = 0.4f) else ink.faint).eased(), Control).heightIn(min = 44.dp).padding(horizontal = 10.dp),
        Alignment.Center,
    ) { Text(text, style = mono(11, 600), color = (if (isOn) ink.brand else ink.zinc400).eased()) }
}

/** `story-card.tsx`: a story that can show its criteria and evidence without opening it. */
@Composable
internal fun StoryCard(story: Story, type: StoryType, sprint: Sprint?, isOpen: Boolean, onToggle: () -> Unit, onSprint: (Long) -> Unit, onView: () -> Unit) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    val done = story.criteria.count { it.isCompleted }
    val all = story.criteria.size
    Panel(gap = 12.dp, onClick = onView) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Flow(Modifier.weight(1f), 8.dp, 4.dp) {
                TypeBadge(type)
                story.storyNumber?.takeIf { it.isNotEmpty() }?.let { NumberBadge(it) }
                if (sprint == null) Tag(t("Concept"), color = ink.amber400, edge = Tw.amber500.copy(alpha = 0.2f), size = 12, weight = 600)
                else Row(
                    Modifier.tap(shape = Small, label = sprintName(sprint)) { onSprint(sprint.id) }.heightIn(min = 44.dp).background(ink.zinc950, Small).border(1.dp, ink.edge, Small)
                        .padding(horizontal = 8.dp),
                    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                ) {
                    Text(sprint.sprintNumber, style = mono(12, 600), color = ink.zinc400)
                    Icon(Lucide.ExternalLink, null, Modifier.size(10.dp), tint = ink.zinc400.copy(alpha = 0.6f))
                }
            }
            StatusSelect(story.status, { minor.setStatus(story, it) }, title = story.title)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(story.title, style = type(16, 700, spacing = -0.025f), color = ink.white)
            if (story.learningOutcomes.isNotEmpty()) Flow(gap = 4.dp) {
                for (number in story.learningOutcomes) Tag("LU $number", color = ink.zinc300, fill = ink.zinc800, size = 11)
            }
        }
        if (story.hasNarrative) Well(gap = 4.dp) { Narrative(story) }
        Column {
            Line()
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Flow(Modifier.weight(1f), 12.dp, 4.dp) {
                    if (all == 0) Text(t("Geen criteria"), style = type(12).copy(fontStyle = FontStyle.Italic), color = ink.zinc500)
                    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("$done/$all ${t("criteria")}", style = type(12, 600), color = ink.zinc300)
                        Bar(done.toFloat() / all, Modifier.width(64.dp), if (done == all) ink.emerald400 else ink.brand, ink.zinc800, 6.dp, 150)
                    }
                    if (story.evidence.isNotEmpty()) Text(
                        "${story.evidence.size} ${t(if (story.evidence.size == 1) "bewijsstuk" else "bewijsstukken")}", style = type(12), color = ink.zinc400,
                    )
                }
                if (all > 0 || story.evidence.isNotEmpty()) Row(
                    Modifier.tap(shape = Small, label = t(if (isOpen) "Criteria verbergen" else "Criteria bekijken"), onTap = onToggle).heightIn(min = 44.dp),
                    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                ) {
                    Text(t("Criteria"), style = type(12, 500), color = ink.zinc400)
                    Icon(if (isOpen) Lucide.ChevronUp else Lucide.ChevronDown, null, Modifier.size(16.dp), tint = ink.zinc400)
                }
            }
        }
        if (isOpen) Well(Modifier.enter(Entrance.Fade)) {
            val parts = CRITERION_TYPES.filter { story.criteriaOf(it).isNotEmpty() }
            parts.forEachIndexed { index, part ->
                if (index > 0) Line(Modifier.padding(vertical = 16.dp))
                PartTitle(t(criteriaTitle(part)))
                CriteriaList(story.criteriaOf(part)) { item, on -> minor.submit(MinorChanges.toggleCriterion(item, on)) }
            }
            if (story.evidence.isNotEmpty()) {
                if (parts.isNotEmpty()) Line(Modifier.padding(vertical = 16.dp))
                PartTitle(t("Bewijsstukken & resultaten"))
                EvidenceLinks(story.evidence) { minor.open(it.url, it.title) }
            }
        }
    }
}

@Composable
private fun PartTitle(text: String) = Text(text.uppercase(), Modifier.padding(bottom = 10.dp), style = type(12, 700, spacing = 0.05f), color = LocalInk.current.zinc200)
