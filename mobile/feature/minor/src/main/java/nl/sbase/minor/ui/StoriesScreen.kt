package nl.sbase.minor.ui

import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Sprint
import nl.sbase.minor.Story
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.storyType

/** [sprint]: null for all, 0 for the concepts. */
data class StoryFilter(
    val query: String = "", val sprint: Long? = null, val type: String? = null, val status: StoryStatus? = null, val outcome: Int? = null,
) {
    val isActive get() = query.isNotEmpty() || listOfNotNull(sprint, type, status, outcome).isNotEmpty()

    fun matches(story: Story): Boolean {
        val wanted = query.trim()
        return (sprint == null || (story.sprintId ?: 0) == sprint) &&
            (type == null || story.storyTypeCode.equals(type, ignoreCase = true)) &&
            (status == null || story.status == status) &&
            (outcome == null || outcome in story.learningOutcomes) &&
            (wanted.isEmpty() || (listOf(story.title, story.storyNumber, story.storyTypeCode, story.asA, story.iWant, story.soThat) + story.criteria.map { it.text })
                .any { it?.contains(wanted, ignoreCase = true) == true })
    }
}

/** Concepts first, then the sprints from new to old. */
internal fun grouped(stories: List<Story>, sprints: List<Sprint>): List<Pair<Sprint?, List<Story>>> {
    val bySprint = stories.groupBy { it.sprintId }
    val known = sprints.map { it.id }.toSet()
    val loose = bySprint.filterKeys { it == null || it !in known }.values.flatten()
    return listOf<Pair<Sprint?, List<Story>>>(null to loose).filter { it.second.isNotEmpty() } + sprints.reversed().mapNotNull { sprint -> bySprint[sprint.id]?.let { sprint to it } }
}

@Composable
fun StoriesScreen() {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val state by rememberDoc(MinorDocs.stories)
    val sprintState by rememberDoc(MinorDocs.sprints)
    val typeState by rememberDoc(MinorDocs.types)
    val sprints = sprintState.data.orEmpty()
    val types = typeState.data ?: DEFAULT_STORY_TYPES
    var query by rememberSaveable { mutableStateOf("") }
    var sprint by rememberSaveable { mutableStateOf<Long?>(null) }
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    var status by rememberSaveable { mutableStateOf<StoryStatus?>(null) }
    var outcome by rememberSaveable { mutableStateOf<Int?>(null) }
    var bySprint by rememberSaveable { mutableStateOf(true) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf<Long?>(null) }
    var window by rememberSaveable { mutableStateOf<StoryWindow?>(null) }
    var open by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    val filter = StoryFilter(query, sprint, type, status, outcome)
    val all = state.data.orEmpty()
    val found = remember(all, filter) { all.filter(filter::matches) }
    val change = { next: StoryFilter ->
        query = next.query
        sprint = next.sprint
        type = next.type
        status = next.status
        outcome = next.outcome
    }

    MinorPage(
        t("User Stories Overzicht"), Place.Stories, state.refreshing && !state.isLoading, { actions.refresh(MinorDocs.stories, MinorDocs.sprints) },
    ) {
        block("lead", 32.dp) {
            val ink = LocalInk.current
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Lead(t("Volledig overzicht van alle user stories, research stories, concepten en backlog items."))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Push(
                        t(if (bySprint) "Gegroepeerd" else "Lijst"), { bySprint = !bySprint }, icon = Lucide.Layers, radius = 12.dp, padding = 12.dp,
                        label = t(if (bySprint) "Gegroepeerd per sprint" else "Vlakke lijst"), color = if (bySprint) ink.white else ink.zinc400,
                        fill = if (bySprint) ink.zinc800 else ink.zinc900.copy(alpha = 0.6f),
                    )
                    Push(null, { adding = true }, look = Look.Brand, icon = Lucide.Plus, label = t("Nieuwe Story"), radius = 12.dp)
                }
            }
        }
        if (state.data == null) {
            block("wait", wide = true) { Waiting(state) { actions.refresh(MinorDocs.stories) } }
            return@MinorPage
        }
        block("metrics", 32.dp) { StoryMetrics(all) }
        block("filters", 32.dp) { StoryFilters(filter, change, all, sprints, types) }
        if (found.isEmpty()) block("empty", 32.dp) {
            Panel(padding = PaddingValues(48.dp), shape = RoundedCornerShape(24.dp), fill = LocalInk.current.zinc900.copy(alpha = 0.4f)) {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Icon(Lucide.ListChecks, null, Modifier.size(40.dp), tint = LocalInk.current.zinc600)
                    Text(t("Geen user stories gevonden"), style = type(16, 700), color = LocalInk.current.white, textAlign = TextAlign.Center)
                    Text(
                        t("Er zijn geen stories die voldoen aan de geselecteerde zoekcriteria of filters."), style = type(12), color = LocalInk.current.zinc400,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        val groups = if (bySprint) grouped(found, sprints) else listOf(null to found)
        for ((group, stories) in groups) {
            if (stories.isEmpty()) continue
            if (bySprint) block("group:${group?.id ?: 0}", 32.dp) { GroupHead(group, stories.size) { group?.let { navigate("/minor/sprints/${it.id}") } } }
            blocks(stories, { it.id }, 16.dp, if (bySprint) 16.dp else 32.dp, "story") { _, story ->
                StoryCard(
                    story, storyType(story.storyTypeCode, types), sprints.firstOrNull { it.id == story.sprintId }, story.id in open,
                    { open = if (story.id in open) open - story.id else open + story.id },
                    { navigate("/minor/sprints/$it") },
                ) {
                    viewing = story.id
                    window = StoryWindow.View
                }
            }
        }
    }
    if (adding) StoryEditor(
        null, sprint?.takeIf { it != 0L }, { adding = false }, chooseSprint = true, count = all.count { it.sprintId == (sprint?.takeIf { id -> id != 0L }) },
    ) { change(StoryFilter()) }
    val story = viewing?.let { wanted -> all.firstOrNull { it.id == core.store.currentId(wanted) } }
    val shown = window
    if (story != null && shown != null) StoryWindows(story, shown, { window = it }) { navigate("/minor/sprints/$it") }
}

@Composable
private fun GroupHead(sprint: Sprint?, count: Int, onOpen: () -> Unit) {
    val ink = LocalInk.current
    Column(if (sprint != null) Modifier.tap(shape = Small, scale = 1f, onTap = onOpen) else Modifier) {
        Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Tag(
                sprint?.sprintNumber ?: t("Concept"), color = if (sprint == null) ink.amber400 else ink.white,
                fill = if (sprint == null) Tw.amber500.copy(alpha = 0.1f) else ink.zinc800, edge = if (sprint == null) Tw.amber500.copy(alpha = 0.3f) else ink.edge,
                size = 12, horizontal = 10.dp, vertical = 4.dp,
            )
            Text(sprint?.let(::sprintName) ?: t("Concept Stories / Backlog"), Modifier.weight(1f, fill = false), style = type(16, 700), color = ink.white)
            Text("($count ${t(if (count == 1) "story" else "stories")})", style = type(12), color = ink.zinc500)
            if (sprint != null) {
                Spacer(Modifier.weight(0.01f))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Bekijk sprint"), style = type(12, 600), color = ink.brand)
                    Icon(Lucide.ArrowRight, null, Modifier.size(14.dp), tint = ink.brand)
                }
            }
        }
        Line(color = ink.edge)
    }
}
