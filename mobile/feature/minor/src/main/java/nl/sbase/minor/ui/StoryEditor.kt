package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquareCheckBig
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Unlink
import java.util.Locale
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.serialization.serializer
import nl.sbase.core.net.AppJson
import nl.sbase.core.text.t
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.minor.CriterionInput
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.LEARNING_OUTCOMES
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Sprint
import nl.sbase.minor.Story
import nl.sbase.minor.StoryInput
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.StoryType
import nl.sbase.minor.outcomeShort
import nl.sbase.minor.pretty
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.storyJson
import nl.sbase.minor.storyType
import nl.sbase.minor.toInput

internal val DOCUMENT_TYPES = arrayOf("application/pdf", "image/*", "text/*", "application/msword", "application/vnd.openxmlformats-officedocument.*", "application/zip")

internal fun defaultQuality(code: String, types: List<StoryType>): List<CriterionInput> =
    storyType(code, types).defaultQualityCriteria.map { CriterionInput(it.text, false, it.indent) }.ifEmpty { listOf(CriterionInput()) }

/** A new story, with the number that comes next. */
internal fun newStory(count: Int, types: List<StoryType>) = StoryInput(
    number = String.format(Locale.ROOT, "US %.1f", (count + 1).toDouble()), learningOutcomes = listOf(1, 2),
    acceptance = listOf(CriterionInput()), quality = defaultQuality("US", types),
)

/** Another type changes the number and the standard criteria, as long as those were not touched. */
internal fun StoryInput.withType(code: String, types: List<StoryType>): StoryInput {
    val before = defaultQuality(type, types)
    val untouched = quality.all { it.text.isBlank() } || quality.map { it.text.trim() to it.indent } == before.map { it.text.trim() to it.indent }
    return copy(
        type = code, number = number?.let { if (it.startsWith(type)) code + it.removePrefix(type) else it },
        quality = if (untouched) defaultQuality(code, types) else quality,
    )
}

private val DraftSaver = Saver<androidx.compose.runtime.MutableState<StoryInput>, String>(
    { AppJson.encodeToString(StoryInput.serializer(), it.value) }, { mutableStateOf(AppJson.decodeFromString(StoryInput.serializer(), it)) },
)

/**
 * Makes or changes a story. Without [story] it is new, in [sprintId] or as a concept; [chooseSprint] lets the user
 * pick. [onMove] takes a story out of its sprint. [onSaved] gets the id.
 */
@Composable
internal fun StoryEditor(
    story: Story?,
    sprintId: Long?,
    onClose: () -> Unit,
    chooseSprint: Boolean = false,
    count: Int = 0,
    onMove: () -> Unit = {},
    onSaved: (Long) -> Unit = {},
) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    val typeState by rememberDoc(MinorDocs.types)
    val sprints by rememberDoc(MinorDocs.sprints)
    val types = typeState.data ?: DEFAULT_STORY_TYPES
    val first = remember { story?.toInput() ?: newStory(count, types) }
    var draft by rememberSaveable(saver = DraftSaver) { mutableStateOf(first) }
    var target by rememberSaveable { mutableStateOf(sprintId) }
    var missing by rememberSaveable { mutableStateOf(false) }
    fun save() {
        if (draft.title.isBlank()) {
            missing = true
            return
        }
        val change = if (story == null) MinorChanges.createStory(target, draft) else MinorChanges.saveStory(story, draft)
        minor.submit(change)
        onClose()
        onSaved(story?.id ?: checkNotNull(change.newId))
    }

    Window(
        onClose, t(if (story == null) "Nieuwe Story Aanmaken" else "Story Bewerken"), Lucide.Sparkles, unsaved = draft != first, width = 768.dp, size = 18,
        gap = 20.dp,
        footer = {
            if (story != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(Lucide.Trash2, t("Verwijderen"), { minor.delete(story); onClose() }, tint = ink.red400)
                if (story.sprintId != null) Push(t("Loskoppelen"), onMove, look = Look.Plain, icon = Lucide.Unlink, iconTint = ink.amber400, iconSize = 16.dp, color = ink.amber400)
                CopyButton(t("Exporteer story als JSON naar klembord"), framed = true) { minor.copy(pretty(storyJson(story))) }
            }
            FormButtons(onClose, t(if (story == null) "Story Aanmaken" else "Opslaan"), ::save)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val names = types.map { it.code to "${it.code} - ${it.name}" }
            Select(
                draft.type, if (types.any { it.code == draft.type }) names else names + (draft.type to draft.type),
                { draft = if (story == null) draft.withType(it, types) else draft.copy(type = it) }, t("Story Type"), strong = true,
            )
            Field(
                draft.number.orEmpty(), { draft = draft.copy(number = it) }, t("Story nummer"), placeholder = t("bijv. US 1.1"), isMono = true, strong = true,
                keyboard = KeyboardOptions(KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
            )
            if (chooseSprint) Select(target, sprintOptions(sprints.data.orEmpty()), { target = it }, t("Sprint Koppeling"), strong = true)
            Field(
                draft.title, { draft = draft.copy(title = it); missing = false }, t("Titel"), placeholder = t("Korte omschrijving"), strong = true,
                error = if (missing) t("minor.storyTitleRequired") else null, maxLines = 4,
                keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
        }
        Well(gap = 12.dp) {
            TemplateTitle()
            Template(draft.asA, { draft = draft.copy(asA = it) }, "Als [rol]", "bijv. beheerder, gebruiker...")
            Template(draft.iWant, { draft = draft.copy(iWant = it) }, "Wil ik [wens]", "bijv. kunnen inloggen met wachtwoord...")
            Template(draft.soThat, { draft = draft.copy(soThat = it) }, "Zodat [doel]", "bijv. alleen geautoriseerde personen toegang hebben...")
        }
        OutcomePicker(draft.learningOutcomes) { draft = draft.copy(learningOutcomes = it) }
        Select(draft.status, StoryStatus.entries.map { it to t(it.text) }, { draft = draft.copy(status = it) }, t("Status"), strong = true)
        CriteriaEditor(t("Acceptatiecriteria"), draft.acceptance, { draft = draft.copy(acceptance = it) })
        CriteriaEditor(
            t("Kwaliteitscriteria"), draft.quality, { draft = draft.copy(quality = it) }, { draft = draft.copy(quality = defaultQuality(draft.type, types)) },
        )
        EvidenceEditor(draft.evidence) { draft = it(draft.evidence).let { list -> draft.copy(evidence = list) } }
    }
}

/** The sprints to put a story in, with the concepts first. */
@Composable
internal fun sprintOptions(sprints: List<Sprint>, without: Long? = null): List<Pair<Long?, String>> =
    listOf<Pair<Long?, String>>(null to t("Geen sprint (Concept / Backlog)")) + sprints.filter { it.id != without }.map { it.id to "${it.sprintNumber}: ${sprintName(it)}" }

@Composable
internal fun TemplateTitle() = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(Lucide.Sparkles, null, Modifier.size(16.dp), tint = LocalInk.current.brand)
    Text(t("User Story Template"), style = type(14, 700), color = LocalInk.current.zinc200)
}

/** A heading in small capitals. */
@Composable
internal fun Caps(text: String) = Text(text.uppercase(), style = type(12, 700, spacing = 0.05f), color = LocalInk.current.zinc400)

@Composable
private fun Template(value: String?, onChange: (String) -> Unit, label: String, placeholder: String) = Field(
    value.orEmpty(), onChange, t(label), placeholder = t(placeholder), maxLines = 5, fill = LocalInk.current.zinc900,
    keyboard = KeyboardOptions(KeyboardCapitalization.None, imeAction = ImeAction.Next),
)

@Composable
private fun OutcomePicker(selected: List<Int>, onChange: (List<Int>) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val ink = LocalInk.current
    Caps(t("Gekoppelde Leeruitkomsten (1 t/m 5)"))
    Flow(gap = 8.dp) {
        for (number in LEARNING_OUTCOMES) {
            val isOn = number in selected
            val color = (if (isOn) ink.brand else ink.zinc400).eased()
            Row(
                Modifier.tap(shape = Control, role = Role.Checkbox) { onChange((if (isOn) selected - number else selected + number).sorted()) }
                    .semantics { toggleableState = if (isOn) ToggleableState.On else ToggleableState.Off }
                    .background((if (isOn) ink.brand.copy(alpha = 0.15f) else ink.zinc950).eased(), Control)
                    .border(1.dp, (if (isOn) ink.brand.copy(alpha = 0.4f) else ink.edge).eased(), Control).heightIn(min = 44.dp).padding(horizontal = 12.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Icon(if (isOn) Lucide.SquareCheckBig else Lucide.Square, null, Modifier.size(16.dp), tint = color)
                Text("LU $number", style = mono(12, 700), color = color)
                Text("· ${t(outcomeShort(number))}", style = type(12, if (isOn) 500 else 400), color = color)
            }
        }
    }
}
