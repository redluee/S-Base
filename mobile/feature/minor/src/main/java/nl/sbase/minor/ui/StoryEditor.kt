package nl.sbase.minor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CornerDownRight
import com.composables.icons.lucide.FileUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.X
import java.util.Locale
import nl.sbase.core.net.AppJson
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.SelectField
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.minor.CriterionInput
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.EVIDENCE_TYPES
import nl.sbase.minor.EvidenceInput
import nl.sbase.minor.LEARNING_OUTCOMES
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Story
import nl.sbase.minor.StoryInput
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.StoryType
import nl.sbase.minor.outcomeShort
import nl.sbase.minor.rememberMinorActions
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
 * pick. [onSaved] gets the id.
 */
@Composable
internal fun StoryEditor(story: Story?, sprintId: Long?, onClose: () -> Unit, chooseSprint: Boolean = false, count: Int = 0, onSaved: (Long) -> Unit = {}) {
    val minor = rememberMinorActions()
    val typeState by rememberDoc(MinorDocs.types)
    val sprints by rememberDoc(MinorDocs.sprints)
    val types = typeState.data ?: DEFAULT_STORY_TYPES
    val first = remember { story?.toInput() ?: newStory(count, types) }
    var draft by rememberSaveable(saver = DraftSaver) { mutableStateOf(first) }
    var target by rememberSaveable { mutableStateOf(sprintId) }
    var missing by rememberSaveable { mutableStateOf(false) }

    SbSheet(onClose, title = t(if (story == null) "Nieuwe Story Aanmaken" else "Story Bewerken"), unsaved = draft != first) { close ->
        ChipRow(padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            for (type in types) SbChip(
                "${type.code} · ${type.name}", type.code == draft.type,
                { draft = if (story == null) draft.withType(type.code, types) else draft.copy(type = type.code) }, color = typeColor(type),
            )
            if (types.none { it.code == draft.type }) SbChip(draft.type, true, {})
        }
        SbField(
            draft.title, { draft = draft.copy(title = it); missing = false }, t("Titel"), Modifier.fillMaxWidth(), placeholder = t("Korte omschrijving"),
            error = if (missing) t("minor.storyTitleRequired") else null, singleLine = false, maxLines = 4,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            SbField(
                draft.number.orEmpty(), { draft = draft.copy(number = it) }, t("Story nummer"), Modifier.weight(1f), placeholder = t("bijv. US 1.1"),
                keyboard = KeyboardOptions(KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
            )
            if (chooseSprint) SelectField(
                target, listOf<Pair<Long?, String>>(null to t("minor.concept")) + sprints.data.orEmpty().reversed().map { it.id to sprintName(it) },
                { target = it }, t("Sprint Koppeling"), Modifier.weight(1f),
            )
        }
        Segmented(StoryStatus.entries.map { it to t(it.text) }, draft.status, { draft = draft.copy(status = it) }, Modifier.fillMaxWidth())

        Label(t("User Story Template"))
        Template(draft.asA, { draft = draft.copy(asA = it) }, "Als [rol]", "bijv. beheerder, gebruiker...")
        Template(draft.iWant, { draft = draft.copy(iWant = it) }, "wil ik [wens]", "bijv. kunnen inloggen met wachtwoord...")
        Template(draft.soThat, { draft = draft.copy(soThat = it) }, "zodat [doel]", "bijv. alleen geautoriseerde personen toegang hebben...")

        OutcomePicker(draft.learningOutcomes) { draft = draft.copy(learningOutcomes = it) }
        HairLine()
        CriteriaEditor(t("Acceptatiecriteria"), draft.acceptance, { draft = draft.copy(acceptance = it) })
        HairLine()
        CriteriaEditor(t("Kwaliteitscriteria"), draft.quality, { draft = draft.copy(quality = it) }) {
            SbIconButton(Lucide.RotateCcw, t("Herlaad de standaard kwaliteitscriteria voor dit story type"), { draft = draft.copy(quality = defaultQuality(draft.type, types)) })
        }
        HairLine()
        EvidenceEditor(draft.evidence) { draft = it(draft.evidence).let { list -> draft.copy(evidence = list) } }

        SbButton(t(if (story == null) "Story Aanmaken" else "app.save"), {
            if (draft.title.isBlank()) missing = true else {
                val change = if (story == null) MinorChanges.createStory(target, draft) else MinorChanges.saveStory(story, draft)
                minor.submit(change)
                close()
                onSaved(story?.id ?: checkNotNull(change.newId))
            }
        }, Modifier.fillMaxWidth(), ButtonKind.Primary)
    }
}

@Composable
private fun Template(value: String?, onChange: (String) -> Unit, label: String, placeholder: String) = SbField(
    value.orEmpty(), onChange, t(label), Modifier.fillMaxWidth(), placeholder = t(placeholder), singleLine = false, maxLines = 5,
    keyboard = KeyboardOptions(KeyboardCapitalization.None, imeAction = ImeAction.Next),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutcomePicker(selected: List<Int>, onChange: (List<Int>) -> Unit) {
    Label(t("Gekoppelde Leeruitkomsten (1 t/m 5)"))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (number in LEARNING_OUTCOMES) SbChip(
            "LU $number · ${t(outcomeShort(number))}", number in selected,
            { onChange((if (number in selected) selected - number else selected + number).sorted()) }, color = Violet,
        )
    }
}

/** Lines of text with one level of indent. Enter goes on with the next line. */
@Composable
internal fun CriteriaEditor(title: String, items: List<CriterionInput>, onChange: (List<CriterionInput>) -> Unit, extra: @Composable () -> Unit = {}) {
    val haptics = rememberHaptics()
    var focusAt by remember { mutableIntStateOf(-1) }
    fun insert(at: Int, indent: Int) {
        onChange(items.take(at) + CriterionInput(indent = indent) + items.drop(at))
        focusAt = at
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = Sb.type.title)
            extra()
        }
        items.forEachIndexed { index, item ->
            key(index) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(focusAt) {
                    if (focusAt == index) {
                        runCatching { focus.requestFocus() }
                        focusAt = -1
                    }
                }
                val sub = item.indent > 0
                Row(Modifier.padding(start = if (sub) 20.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                    SbField(
                        item.text, { text -> onChange(items.mapIndexed { at, one -> if (at == index) one.copy(text = text.replace('\n', ' ')) else one }) },
                        if (sub) "↳" else "${index + 1}.", Modifier.weight(1f).focusRequester(focus),
                        placeholder = t(if (sub) "Subtaak omschrijving..." else "Criterium omschrijving..."), singleLine = false, maxLines = 5,
                        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        actions = KeyboardActions(onNext = { if (item.text.isNotBlank()) insert(index + 1, item.indent) else defaultKeyboardAction(ImeAction.Next) }),
                    )
                    SbIconButton(
                        Lucide.CornerDownRight, t(if (sub) "Terugspringen naar hoofdtaak" else "Inspringen als subtaak"),
                        { haptics.tick(); onChange(items.mapIndexed { at, one -> if (at == index) one.copy(indent = if (sub) 0 else 1) else one }) },
                        tint = if (sub) Violet else Sb.colors.subtle, iconSize = 18.dp,
                    )
                    SbIconButton(Lucide.X, t("app.delete"), { onChange(items.filterIndexed { at, _ -> at != index }) }, tint = Sb.colors.subtle, iconSize = 18.dp)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SbButton(t("Criterium"), { insert(items.size, 0) }, kind = ButtonKind.Ghost, icon = Lucide.Plus, compact = true)
            SbButton(t("Subtaak"), { insert(items.size, 1) }, kind = ButtonKind.Ghost, icon = Lucide.CornerDownRight, compact = true)
        }
    }
}

@Composable
private fun EvidenceEditor(items: List<EvidenceInput>, onChange: ((List<EvidenceInput>) -> List<EvidenceInput>) -> Unit) {
    val minor = rememberMinorActions()
    var adding by remember { mutableStateOf(false) }
    val picker = rememberFilePicker { file ->
        minor.submit(MinorChanges.upload(file))
        onChange { it + EvidenceInput("document", file.name, file.url) }
    }
    fun edit(index: Int, item: EvidenceInput) = onChange { list -> list.mapIndexed { at, one -> if (at == index) item else one } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("Bewijsstukken & resultaten"), style = Sb.type.title)
        items.forEachIndexed { index, item ->
            key(index) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ChipRow(Modifier.weight(1f), androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                            for (type in EVIDENCE_TYPES) SbChip(t(evidenceName(type)), item.type == type, { edit(index, item.copy(type = type)) }, icon = evidenceIcon(type), color = Violet)
                        }
                        SbIconButton(Lucide.X, t("app.delete"), { onChange { list -> list.filterIndexed { at, _ -> at != index } } }, tint = Sb.colors.subtle, iconSize = 18.dp)
                    }
                    SbField(
                        item.title, { edit(index, item.copy(title = it)) }, t("Titel"), Modifier.fillMaxWidth(),
                        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    )
                    if (item.url.startsWith("local-file:") || item.url.startsWith("/api/")) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(evidenceIcon("document"), null, Modifier.size(16.dp), tint = Sb.colors.muted)
                        Text(t("minor.fileAdded"), Modifier.padding(start = 8.dp), style = Sb.type.small, color = Sb.colors.muted)
                    } else SbField(
                        item.url, { edit(index, item.copy(url = it)) }, "URL", Modifier.fillMaxWidth(), placeholder = "https://",
                        keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SbButton("Link", { onChange { it + EvidenceInput("github") } }, kind = ButtonKind.Ghost, icon = Lucide.Plus, compact = true)
            SbButton(t("Document"), { adding = true }, kind = ButtonKind.Ghost, icon = Lucide.FileUp, compact = true)
        }
    }
    if (adding) FileSourceSheet(picker, { adding = false }, DOCUMENT_TYPES)
}
