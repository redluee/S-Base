package nl.sbase.minor.present

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.SelectField
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.Story
import nl.sbase.minor.rememberMinorActions

private val DraftSaver = Saver<androidx.compose.runtime.MutableState<SlideDraft>, String>(
    { AppJson.encodeToString(SlideDraft.serializer(), it.value) }, { mutableStateOf(AppJson.decodeFromString(SlideDraft.serializer(), it)) },
)

/** What a story shows in the Show & Grow presentation. */
@Composable
internal fun SlideEditor(story: Story, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val first = remember { draftOf(story.presentationData) }
    var draft by rememberSaveable(saver = DraftSaver) { mutableStateOf(first) }
    val changed = presentationData(story.presentationData, draft) != presentationData(story.presentationData, first)
    SbSheet(onClose, title = t("minor.slide"), unsaved = changed) { close ->
        Text(listOfNotNull(story.storyNumber, story.title).joinToString(" · "), style = Sb.type.small, color = Sb.colors.muted)
        SbSwitch(t("minor.slideIncluded"), draft.enabled, { draft = draft.copy(enabled = it) })
        SelectField(draft.layout, LAYOUTS.map { it.first to t(it.second) }, { draft = draft.copy(layout = it) }, t("Dia layout"), Modifier.fillMaxWidth())

        HairLine()
        Text(t("minor.points"), style = Sb.type.title)
        Segmented(listOf(false to t("Bulletpoints (•)"), true to t("Stappen (1, 2, 3)")), draft.steps, { draft = draft.copy(steps = it) }, Modifier.fillMaxWidth())
        Points(draft.bullets, draft.steps) { draft = draft.copy(bullets = it) }

        HairLine()
        Links(
            t("Websites"), draft.websites, { draft = draft.copy(websites = it(draft.websites)) }, t("minor.siteName"),
            { SbButton(t("Website toevoegen"), { draft = draft.copy(websites = draft.websites + SlideLink()) }, kind = ButtonKind.Ghost, icon = Lucide.Plus, compact = true) },
        )
        HairLine()
        val pdf = rememberFilePicker { file ->
            minor.submit(MinorChanges.upload(file))
            draft = draft.copy(documents = draft.documents + SlideLink(file.name.substringBeforeLast('.'), file.url))
        }
        Links(t("Documenten (PDF of URL)"), draft.documents, { draft = draft.copy(documents = it(draft.documents)) }, t("Titel"), {
            SbButton(t("PDF uploaden"), { pdf.file(arrayOf("application/pdf")) }, kind = ButtonKind.Ghost, icon = Lucide.Upload, compact = true)
            SbButton(t("URL toevoegen"), { draft = draft.copy(documents = draft.documents + SlideLink()) }, kind = ButtonKind.Ghost, icon = Lucide.Plus, compact = true)
        })
        HairLine()
        var choosing by remember { mutableStateOf(false) }
        val image = rememberFilePicker { file ->
            minor.submit(MinorChanges.upload(file))
            draft = draft.copy(images = draft.images + SlideLink(file.name.substringBeforeLast('.'), file.url))
        }
        Links(t("Afbeeldingen"), draft.images, { draft = draft.copy(images = it(draft.images)) }, t("Onderschrift (optioneel)"), {
            SbButton(t("minor.picture"), { choosing = true }, kind = ButtonKind.Ghost, icon = Lucide.Upload, compact = true)
            SbButton(t("URL toevoegen"), { draft = draft.copy(images = draft.images + SlideLink()) }, kind = ButtonKind.Ghost, icon = Lucide.Plus, compact = true)
        }, pictures = true)
        if (choosing) FileSourceSheet(image, { choosing = false })
        HairLine()
        SbField(
            draft.notes, { draft = draft.copy(notes = it) }, t("minor.notes"), Modifier.fillMaxWidth(), hint = t("minor.notesHint"), singleLine = false,
            minLines = 2, maxLines = 8, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
        SbButton(t("app.save"), {
            if (changed) minor.submit(MinorChanges.setPresentation(story, presentationData(story.presentationData, draft)))
            close()
        }, Modifier.fillMaxWidth(), ButtonKind.Primary)
    }
}

@Composable
private fun Points(items: List<String>, steps: Boolean, onChange: (List<String>) -> Unit) {
    val focus = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { index, text ->
            key(index) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SbField(
                        text, { next -> onChange(items.mapIndexed { at, one -> if (at == index) next.replace('\n', ' ') else one }) },
                        if (steps) "${index + 1}." else "•", Modifier.weight(1f), singleLine = false, maxLines = 4,
                        placeholder = t("bijv. API endpoints gerealiseerd volgens specificatie..."),
                        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        actions = KeyboardActions(onNext = {
                            if (index == items.lastIndex && text.isNotBlank()) onChange(items + "") else focus.moveFocus(FocusDirection.Down)
                        }),
                    )
                    SbIconButton(Lucide.Trash2, t("app.delete"), { onChange(items.filterIndexed { at, _ -> at != index }) }, tint = Sb.colors.subtle, iconSize = 18.dp)
                }
            }
        }
        Row { SbButton(t("Punt toevoegen"), { onChange(items + "") }, kind = ButtonKind.Ghost, icon = Lucide.Plus, compact = true) }
    }
}

@Composable
private fun Links(
    title: String,
    items: List<SlideLink>,
    onChange: ((List<SlideLink>) -> List<SlideLink>) -> Unit,
    nameLabel: String,
    buttons: @Composable () -> Unit,
    pictures: Boolean = false,
) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val minor = rememberMinorActions()
    Text(title, style = Sb.type.title)
    items.forEachIndexed { index, item ->
        key(index) {
            fun edit(next: SlideLink) = onChange { list -> list.mapIndexed { at, one -> if (at == index) next else one } }
            val file = item.url.startsWith(LocalFile.PREFIX) || item.url.startsWith("/api/")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pictures && item.url.isNotBlank()) SbImage(item.url, null, Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SbField(
                        item.title, { edit(item.copy(title = it)) }, nameLabel, Modifier.fillMaxWidth(),
                        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    )
                    if (!file) SbField(
                        item.url, { edit(item.copy(url = it)) }, t("Link"), Modifier.fillMaxWidth(), placeholder = "https://",
                        keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    )
                }
                Column(Modifier.width(44.dp)) {
                    if (item.url.isNotBlank() && !pictures) SbIconButton(Lucide.ExternalLink, t("minor.tryLink"), { minor.open(item.url, item.title) }, tint = Sb.colors.muted, iconSize = 18.dp)
                    SbIconButton(Lucide.Trash2, t("app.delete"), { onChange { list -> list.filterIndexed { at, _ -> at != index } } }, tint = Sb.colors.subtle, iconSize = 18.dp)
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
}
