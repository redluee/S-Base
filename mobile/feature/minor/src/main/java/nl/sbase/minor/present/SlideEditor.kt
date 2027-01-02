package nl.sbase.minor.present

import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.SquareArrowOutUpRight
import com.composables.icons.lucide.StickyNote
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import kotlinx.coroutines.flow.map
import kotlinx.serialization.serializer
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.Story
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.ui.Control
import nl.sbase.minor.ui.Field
import nl.sbase.minor.ui.Flow
import nl.sbase.minor.ui.FormButtons
import nl.sbase.minor.ui.Glyph
import nl.sbase.minor.ui.Inner
import nl.sbase.minor.ui.Line
import nl.sbase.minor.ui.LocalInk
import nl.sbase.minor.ui.Panel
import nl.sbase.minor.ui.Push
import nl.sbase.minor.ui.Select
import nl.sbase.minor.ui.Small
import nl.sbase.minor.ui.TextButton
import nl.sbase.minor.ui.Well
import nl.sbase.minor.ui.Window
import nl.sbase.minor.ui.eased
import nl.sbase.minor.ui.mono
import nl.sbase.minor.ui.type

private val DraftSaver = Saver<MutableState<SlideDraft>, String>(
    { AppJson.encodeToString(SlideDraft.serializer(), it.value) }, { mutableStateOf(AppJson.decodeFromString(SlideDraft.serializer(), it)) },
)

/** What a story shows in the Show & Grow presentation: `presentation-story-editor.tsx`, with the notes for the speaker. */
@Composable
internal fun SlideEditor(story: Story, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    val first = remember { draftOf(story.presentationData) }
    var draft by rememberSaveable(saver = DraftSaver) { mutableStateOf(first) }
    val changed = presentationData(story.presentationData, draft) != presentationData(story.presentationData, first)
    Window(
        onClose, t("Show & Tell Presentatie Content"), Lucide.Presentation, unsaved = changed,
        extra = { Toggle(t("minor.slideIncluded"), draft.enabled) { draft = draft.copy(enabled = it) } },
        footer = {
            FormButtons(onClose, t("Opslaan"), {
                if (changed) minor.submit(MinorChanges.setPresentation(story, presentationData(story.presentationData, draft)))
                onClose()
            })
        },
    ) {
        Well(padding = 12.dp) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(color = ink.zinc200, fontWeight = FontWeight.Bold)) { append("${story.storyNumber?.ifEmpty { null } ?: "Story"}: ") }
                append(story.title)
            }, style = type(12), color = ink.zinc400)
        }
        Well(padding = 14.dp, gap = 12.dp) {
            Column {
                Text(t("Dia layout"), Modifier.clearAndSetSemantics { }, style = type(12, 600), color = ink.zinc200)
                Text(t("Bepaalt de visuele verdeling van de inhoud op de dia"), style = type(11), color = ink.zinc500)
            }
            Select(draft.layout, LAYOUTS.map { it.first to t(it.second) }, { draft = draft.copy(layout = it) }, t("Dia layout"), showLabel = false, fill = ink.zinc900)
        }
        Block(t("Bulletpoints of genummerde punten"), Lucide.ListChecks, draft.bullets.count { it.isNotBlank() }, true) {
            PointsEditor(draft.bullets, draft.steps, { draft = draft.copy(steps = it) }) { draft = draft.copy(bullets = it) }
        }
        Block(t("Websites"), Lucide.Globe, draft.websites.size, draft.websites.isNotEmpty()) {
            LinksEditor(
                draft.websites, { draft = draft.copy(websites = it(draft.websites)) },
                t("Voeg interactieve websites, webpagina's of live applicaties toe met een weergavenaam en URL."), t("Geen websites toegevoegd."),
                t("Weergavenaam (bijv. Live Applicatie, Staging Omgeving)"),
            ) { AddButton(t("Website toevoegen"), Lucide.Plus) { draft = draft.copy(websites = draft.websites + SlideLink()) } }
        }
        val pdf = rememberFilePicker { file ->
            minor.submit(MinorChanges.upload(file))
            draft = draft.copy(documents = draft.documents + SlideLink(file.name.substringBeforeLast('.'), file.url))
        }
        Block(t("Documenten (PDF of URL)"), Lucide.FileText, draft.documents.size, draft.documents.isNotEmpty()) {
            LinksEditor(
                draft.documents, { draft = draft.copy(documents = it(draft.documents)) },
                t("Toont in presentatie uitsluitend de titel met link-icoon naar een nieuw tabblad."), t("Geen documenten of PDF's/URL's toegevoegd."),
                t("Titel (bijv. Onderzoeksrapport, Figma, Live Link)"),
            ) {
                AddButton(t("PDF uploaden"), Lucide.Upload) { pdf.file(arrayOf("application/pdf")) }
                AddButton(t("URL toevoegen"), Lucide.Plus) { draft = draft.copy(documents = draft.documents + SlideLink()) }
            }
        }
        var choosing by remember { mutableStateOf(false) }
        val image = rememberFilePicker { file ->
            minor.submit(MinorChanges.upload(file))
            draft = draft.copy(images = draft.images + SlideLink(file.name.substringBeforeLast('.'), file.url))
        }
        Block(t("Afbeeldingen"), Lucide.Image, draft.images.size, draft.images.isNotEmpty()) {
            LinksEditor(
                draft.images, { draft = draft.copy(images = it(draft.images)) }, t("Beeldverhouding blijft intact (geen crop) en kan worden vergroot."),
                t("Geen afbeeldingen toegevoegd."), t("Onderschrift (optioneel)"), pictures = true,
            ) {
                AddButton(t("Afbeelding uploaden"), Lucide.Upload) { choosing = true }
                AddButton(t("URL toevoegen"), Lucide.Plus) { draft = draft.copy(images = draft.images + SlideLink()) }
            }
        }
        if (choosing) FileSourceSheet(image, { choosing = false })
        Block(t("Presentator notities"), Lucide.StickyNote, null, draft.notes.isNotEmpty()) {
            Field(draft.notes, { draft = draft.copy(notes = it) }, t("minor.notes"), showLabel = false, hint = t("minor.notesHint"), lines = 3, maxLines = 8, fill = ink.zinc900)
        }
    }
}

/** A switch without a text of its own. */
@Composable
private fun Toggle(label: String, isOn: Boolean, onChange: (Boolean) -> Unit) {
    val ink = LocalInk.current
    val haptics = rememberHaptics()
    val at by animateFloatAsState(if (isOn) 1f else 0f, tween(if (Sb.reducedMotion) 0 else 150, easing = Motion.InOut), label = "switch")
    Box(
        Modifier.size(44.dp).toggleable(isOn, remember { MutableInteractionSource() }, null, role = Role.Switch) { haptics.tick(); onChange(it) }.semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Box(Modifier.size(36.dp, 20.dp).background((if (isOn) ink.brand else ink.zinc600).eased(), CircleShape).padding(2.dp)) {
            Box(Modifier.size(16.dp).graphicsLayer { translationX = at * 16.dp.toPx() }.background(if (isOn) ink.zinc950 else ink.white, CircleShape))
        }
    }
}

/** A part of the editor that folds away. */
@Composable
private fun Block(title: String, icon: ImageVector, count: Int?, startsOpen: Boolean, content: @Composable () -> Unit) {
    val ink = LocalInk.current
    var open by rememberSaveable { mutableStateOf(startsOpen) }
    val turn by animateFloatAsState(if (open) 0f else -90f, tween(if (Sb.reducedMotion) 0 else 200, easing = Motion.InOut), label = "turn")
    Panel(padding = PaddingValues(0.dp), shape = Inner, fill = ink.zinc950, edge = ink.faint) {
        Row(
            Modifier.fillMaxWidth().tap(shape = Inner, scale = 1f) { open = !open }.heightIn(min = 44.dp).padding(14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Icon(Lucide.ChevronDown, null, Modifier.size(16.dp).graphicsLayer { rotationZ = turn }, tint = ink.zinc400)
            Icon(icon, null, Modifier.size(16.dp), tint = ink.brand)
            Text(title, Modifier.weight(1f), style = type(12, 600), color = ink.zinc200)
            if (count != null && count > 0) Text("$count", Modifier.background(ink.zinc800, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp), style = mono(10, 700), color = ink.zinc400)
            Text(t(if (open) "Inklappen" else "Uitklappen"), style = type(11, 500), color = ink.zinc500)
        }
        if (open) Column {
            Line()
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}

@Composable
private fun AddButton(text: String, icon: ImageVector, onClick: () -> Unit) =
    Push(text, onClick, icon = icon, color = LocalInk.current.brand, fill = LocalInk.current.zinc900, padding = 10.dp)

@Composable
private fun PointsEditor(items: List<String>, steps: Boolean, onSteps: (Boolean) -> Unit, onChange: (List<String>) -> Unit) {
    val focus = LocalFocusManager.current
    val ink = LocalInk.current
    Flow(gap = 8.dp) {
        Row(Modifier.background(ink.zinc900, Control).border(1.dp, ink.edge, Control).padding(2.dp)) {
            for ((option, text) in listOf(false to "Bulletpoints (•)", true to "Stappen (1, 2, 3)")) Box(
                Modifier.tap(shape = Small, role = Role.RadioButton) { onSteps(option) }.semantics { selected = steps == option }
                    .background((if (steps == option) ink.zinc800 else Color.Transparent).eased(), Small).heightIn(min = 44.dp).padding(horizontal = 10.dp),
                Alignment.Center,
            ) { Text(t(text), style = type(11, if (steps == option) 600 else 400), color = (if (steps == option) ink.white else ink.zinc400).eased()) }
        }
        TextButton(t("Punt toevoegen"), Lucide.Plus, { onChange(items + "") }, size = 14.dp)
    }
    items.forEachIndexed { index, text ->
        key(index) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (steps) "${index + 1}." else "•", Modifier.width(20.dp), style = mono(12), color = ink.zinc500, textAlign = TextAlign.Center)
                Field(
                    text, { next -> onChange(items.mapIndexed { at, one -> if (at == index) next.replace('\n', ' ') else one }) },
                    t("bijv. API endpoints gerealiseerd volgens specificatie..."), Modifier.weight(1f), placeholder = t("bijv. API endpoints gerealiseerd volgens specificatie..."),
                    maxLines = 4, showLabel = false, fill = ink.zinc900, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    actions = KeyboardActions(onNext = {
                        if (index == items.lastIndex && text.isNotBlank()) onChange(items + "") else focus.moveFocus(FocusDirection.Down)
                    }),
                )
                Glyph(Lucide.Trash2, t("Verwijderen"), { onChange(items.filterIndexed { at, _ -> at != index }) }, tint = ink.zinc500, size = 14.dp)
            }
        }
    }
    if (items.isEmpty()) Text(t("Geen punten toegevoegd."), style = type(12).copy(fontStyle = FontStyle.Italic), color = ink.zinc500)
}

@Composable
private fun LinksEditor(
    items: List<SlideLink>,
    onChange: ((List<SlideLink>) -> List<SlideLink>) -> Unit,
    explanation: String,
    nothing: String,
    nameLabel: String,
    pictures: Boolean = false,
    buttons: @Composable () -> Unit,
) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    Text(explanation, style = type(11), color = ink.zinc500)
    Flow(gap = 8.dp) { buttons() }
    items.forEachIndexed { index, item ->
        key(index) {
            fun edit(next: SlideLink) = onChange { list -> list.mapIndexed { at, one -> if (at == index) next else one } }
            val isFile = item.url.startsWith(LocalFile.PREFIX) || item.url.startsWith("/api/")
            Panel(padding = PaddingValues(10.dp), shape = Inner, fill = ink.zinc900.copy(alpha = 0.9f), gap = 8.dp) {
                if (pictures && item.url.isNotBlank()) SbImage(item.url, null, Modifier.size(64.dp).background(ink.zinc950, Control).border(1.dp, ink.edge, Control).clip(Control))
                Field(
                    item.title, { edit(item.copy(title = it)) }, nameLabel, placeholder = nameLabel, showLabel = false,
                    keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                )
                if (!isFile) Field(
                    item.url, { edit(item.copy(url = it)) }, t("Link"), placeholder = "https://", showLabel = false, isMono = true,
                    keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                )
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp, Alignment.End)) {
                    if (item.url.isNotBlank()) Glyph(Lucide.SquareArrowOutUpRight, t("minor.tryLink"), { minor.open(item.url, item.title) }, size = 14.dp)
                    Glyph(Lucide.Trash2, t("Verwijderen"), { onChange { list -> list.filterIndexed { at, _ -> at != index } } }, tint = ink.zinc500, size = 14.dp)
                }
            }
        }
    }
    if (items.isEmpty()) Text(nothing, Modifier.fillMaxWidth(), style = type(12).copy(fontStyle = FontStyle.Italic, textAlign = TextAlign.Center), color = ink.zinc500)
}
