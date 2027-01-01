package nl.sbase.minor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.List
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.minor.CRITERION_TYPES
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.LEARNING_OUTCOMES
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Sprint
import nl.sbase.minor.Story
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.rememberMinorActions

/** [sprint]: null for all, 0 for the concepts. */
data class StoryFilter(
    val query: String = "", val sprint: Long? = null, val type: String? = null, val status: StoryStatus? = null, val outcome: Int? = null,
) {
    val active get() = listOfNotNull(sprint, type, status, outcome).size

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
    val filter = StoryFilter(query, sprint, type, status, outcome)
    val all = state.data.orEmpty()
    val found = remember(all, filter) { all.filter(filter::matches) }
    val reset = {
        query = ""
        sprint = null
        type = null
        status = null
        outcome = null
    }
    val open = { id: Long, which: StoryWindow ->
        viewing = id
        window = which
    }

    SbScreen(
        t("User Stories"),
        actions = {
            SbIconButton(if (bySprint) Lucide.Layers else Lucide.List, t(if (bySprint) "Gegroepeerd per sprint" else "Vlakke lijst"), { bySprint = !bySprint })
        },
        fab = { SbFab(Lucide.Plus, t("Nieuwe Story"), { adding = true }, color = Violet) },
    ) { padding ->
        PullRefresh(state.refreshing && !state.isLoading, { actions.refresh(MinorDocs.stories, MinorDocs.sprints) }) {
            Loaded(state, { actions.refresh(MinorDocs.stories) }) {
                LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, padding.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item("search") { SearchField(query, { query = it }, t("Zoek op titel, nummer, criterium, rol..."), Modifier.fillMaxWidth()) }
                    item("filters") {
                        ChipRow(padding = PaddingValues(0.dp)) {
                            if (filter.active > 0) SbChip(t("minor.reset"), false, reset, icon = Lucide.X)
                            Filter(
                                t("Sprint"), sprint, listOf(0L to t("minor.concepts")) + sprints.reversed().map { it.id to sprintName(it) }, { sprint = it },
                            )
                            Filter(t("Status"), status, StoryStatus.entries.map { it to t(it.text) }, { status = it })
                            Filter(t("Type"), type, types.map { it.code to "${it.code} · ${it.name}" }, { type = it }, short = { it })
                            Filter("LU", outcome, LEARNING_OUTCOMES.map { it to "LU $it · ${t(nl.sbase.minor.outcomeShort(it))}" }, { outcome = it }, short = { "LU $it" })
                        }
                    }
                    if (all.isNotEmpty()) item("counts") { Counts(all) }
                    if (found.isEmpty()) item("empty") {
                        EmptyState(
                            t("Geen user stories gevonden"), icon = Lucide.ListChecks,
                            text = if (all.isEmpty()) null else t("Er zijn geen stories die voldoen aan de geselecteerde zoekcriteria of filters."),
                        ) {
                            if (all.isEmpty()) SbButton(t("Nieuwe Story"), { adding = true }, kind = ButtonKind.Primary, icon = Lucide.Plus)
                            else SbButton(t("Filters resetten"), reset)
                        }
                    }
                    val groups = if (bySprint) grouped(found, sprints) else listOf(null to found)
                    for ((group, stories) in groups) {
                        if (bySprint) item("group:${group?.id ?: 0}", "group") { GroupHead(group, stories.size) { group?.let { navigate("/minor/sprints/${it.id}") } } }
                        items(stories, { it.id }, { "story" }) { story ->
                            Expandable(story) { below, modifier ->
                                StoryCard(
                                    story, types, { open(story.id, StoryWindow.View) }, modifier.then(Modifier.animateItem()),
                                    sprint = if (bySprint) null else sprints.firstOrNull { it.id == story.sprintId }?.let(::sprintName) ?: t("Concept Story"),
                                    below = below,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (adding) StoryEditor(null, sprint?.takeIf { it != 0L }, { adding = false }, chooseSprint = true, count = all.count { it.sprintId == (sprint ?: 0) }) {
        reset()
        open(it, StoryWindow.View)
    }
    val story = viewing?.let { wanted -> all.firstOrNull { it.id == core.store.currentId(wanted) } }
    val shown = window
    if (story != null && shown != null) StoryWindows(story, shown, { window = it }) { navigate("/minor/sprints/$it") }
}

@Composable
private fun <T : Any> Filter(name: String, value: T?, options: List<Pair<T, String>>, onPick: (T?) -> Unit, short: (T) -> String = { wanted -> options.firstOrNull { it.first == wanted }?.second ?: name }) {
    var open by remember { mutableStateOf(false) }
    Box {
        SbChip(value?.let(short) ?: name, value != null, { open = true }, icon = Lucide.ChevronDown, color = Violet)
        SbMenu(open, { open = false }, listOf(MenuItem(t("Alle"), if (value == null) Lucide.Check else null) { onPick(null) }) + options.map { (option, text) ->
            MenuItem(text, if (option == value) Lucide.Check else null) { onPick(option) }
        })
    }
}

@Composable
private fun Counts(stories: List<Story>) {
    val done = stories.count { it.status == StoryStatus.Done }
    val concepts = stories.count { it.sprintId == null }
    val types = stories.groupingBy { it.storyTypeCode }.eachCount().entries.sortedByDescending { it.value }.joinToString(" · ") { "${it.key} ${it.value}" }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            listOfNotNull(
                "${stories.size} ${t("stories")}", "$done ${t("Voltooid").lowercase()} (${done * 100 / stories.size}%)",
                stories.count { it.status == StoryStatus.InProgress }.takeIf { it > 0 }?.let { "$it ${t("Bezig").lowercase()}" },
                concepts.takeIf { it > 0 }?.let { "$it ${t("concept")}" },
            ).joinToString(" · "),
            style = Sb.type.small, color = Sb.colors.muted,
        )
        Text(types, style = Sb.type.small, color = Sb.colors.subtle)
    }
}

@Composable
private fun GroupHead(sprint: Sprint?, count: Int, onOpen: () -> Unit) = Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(
        "${sprint?.let(::sprintName) ?: t("Concept Stories / Backlog")} ($count)", Modifier.weight(1f), style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    if (sprint != null) SbButton(t("Bekijk sprint"), onOpen, kind = ButtonKind.Ghost, compact = true)
}

/** A card that can show its criteria and evidence without opening the story. */
@Composable
private fun Expandable(story: Story, card: @Composable (below: @Composable () -> Unit, modifier: Modifier) -> Unit) {
    val minor = rememberMinorActions()
    var open by rememberSaveable(story.id) { mutableStateOf(false) }
    val content = @Composable {
        if (story.criteria.isNotEmpty() || story.evidence.isNotEmpty()) Column {
            SbButton(
                t(if (open) "Inklappen" else "minor.showParts"), { open = !open }, kind = ButtonKind.Ghost, compact = true, icon = if (open) Lucide.ChevronUp else Lucide.ChevronDown,
            )
            if (open) {
                for (type in CRITERION_TYPES) {
                    val items = story.criteriaOf(type)
                    if (items.isEmpty()) continue
                    CountTitle(t(criteriaTitle(type)), items.count { it.isCompleted }, items.size)
                    items.forEachIndexed { index, item -> CriterionRow(item, index + 1, { minor.submit(MinorChanges.toggleCriterion(item, it)) }) }
                }
                for (item in story.evidence) EvidenceRow(item, { minor.open(item.url, item.title) })
            }
        }
    }
    card(content, Modifier)
}
