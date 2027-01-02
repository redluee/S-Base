package nl.sbase.resume.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import java.util.UUID
import nl.sbase.core.store.Change
import nl.sbase.core.text.t
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.resume.Entry
import nl.sbase.resume.Profile
import nl.sbase.resume.ResumeChanges
import nl.sbase.resume.ResumeDocs
import nl.sbase.resume.ResumeLink
import nl.sbase.resume.ResumeSection
import nl.sbase.resume.SECTIONS_MAX
import nl.sbase.resume.cleanLinks

@Composable
fun ProfileScreen() {
    val actions = rememberActions()
    val focus = LocalFocusManager.current
    val state by rememberDoc(ResumeDocs.profile)
    val drafts = remember { Drafts() }
    CompositionLocalProvider(LocalDrafts provides drafts) {
        SbScreen(
            t("Profiel"),
            bottom = {
                if (state.data != null) SaveBar(drafts.status) {
                    focus.clearFocus()
                    drafts.flush()
                }
            },
        ) { room ->
            PullRefresh(state.refreshing, { actions.refresh(ResumeDocs.profile) }) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Subnav(Place.Profile)
                    Box(Modifier.padding(16.dp)) {
                        Loaded(state, { actions.refresh(ResumeDocs.profile) }) { profile ->
                            Column(Modifier.padding(room), Arrangement.spacedBy(20.dp)) {
                                val save: (Array<out Pair<String, Any?>>) -> Unit = {
                                    actions.submit(ResumeChanges.profile(*it))
                                    drafts.saved()
                                }
                                PhotoBlock(profile, { save(arrayOf("photoShape" to it)) }, { actions.submit(it) })
                                Block(title = t("Persoonsgegevens")) {
                                    Person(profile) { field, value -> save(arrayOf(field to value)) }
                                    Links(profile) { links -> save(arrayOf("links" to links.map { mapOf("label" to it.label, "url" to it.url) })) }
                                }
                                Sections(profile) { sections ->
                                    save(arrayOf("sections" to sections.map { mapOf("id" to it.id, "title" to it.title, "items" to it.items) }))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Everything is also saved while typing; the button does it right away. */
@Composable
private fun SaveBar(status: String, onSave: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(Sb.colors.background).imePadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
    Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    Row(Modifier.widthIn(max = 720.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        GreenButton(t("Opslaan"), onSave)
        Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Sb.type.small, color = Tw.zinc400)
    }
}

@Composable
private fun PhotoBlock(profile: Profile, onShape: (String) -> Unit, submit: (Change) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val picker = rememberFilePicker(1200) { submit(ResumeChanges.photo(it)) }
    Block(title = t("Profielfoto")) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            val shape = if (profile.photoShape == "square") RoundedCornerShape(8.dp) else CircleShape
            Box(Modifier.size(96.dp).clip(shape).background(Tw.zinc800).border(1.dp, Edge, shape), contentAlignment = Alignment.Center) {
                if (profile.photoPath == null) Text(t("Geen foto"), style = Sb.type.small, color = Tw.zinc300)
                else SbImage(profile.photoPath, t("Profielfoto"), Modifier.size(96.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EdgeButton(t("Foto kiezen"), { choosing = true }, icon = Lucide.Upload, ink = Tw.zinc200, style = Sb.type.text)
                    if (profile.photoPath != null) EdgeButton(t("Verwijderen"), { submit(ResumeChanges.removePhoto()) }, ink = Tw.zinc400, style = Sb.type.text)
                }
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((shape, text) in listOf("circle" to t("Rond"), "square" to t("Vierkant"))) {
                        Option(text, profile.photoShape == shape, { if (profile.photoShape != shape) onShape(shape) })
                    }
                }
            }
        }
    }
    if (choosing) FileSourceSheet(picker, { choosing = false })
}

@Composable
private fun Person(profile: Profile, onSave: (String, String) -> Unit) {
    val words = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next)
    fun plain(type: KeyboardType) = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Next)

    @Composable
    fun line(field: String, label: String, value: String, max: Int, keyboard: KeyboardOptions = words, example: String? = null) {
        val draft = rememberDraft(value, field) { onSave(field, it.trim()) }
        Entry(draft.value, { draft.set(it.take(max)) }, label, placeholder = example, keyboard = keyboard)
    }
    line("fullName", t("Volledige naam"), profile.fullName, 120)
    line("headline", t("Ondertitel"), profile.headline, 200, KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next))
    line("residence", t("Woonplaats"), profile.residence, 120)
    line("phone", t("Telefoonnummer"), profile.phone, 40, plain(KeyboardType.Phone))
    line("email", t("Email"), profile.email, 200, plain(KeyboardType.Email))
    line("birthDate", t("Geboortedatum"), profile.birthDate, 60, plain(KeyboardType.Text), t("bijv. 1 januari 2000"))
    line("drivingLicense", t("Rijbewijs"), profile.drivingLicense, 40, KeyboardOptions(KeyboardCapitalization.Characters, imeAction = ImeAction.Done))
}

@Composable
private fun Links(profile: Profile, onSave: (List<ResumeLink>) -> Unit) {
    // Only complete links are saved; a half one stays here until it is finished.
    val draft = rememberDraft(profile.links) { if (cleanLinks(it) != profile.links) onSave(cleanLinks(it)) }
    Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
        Label(t("Online"))
        draft.value.forEachIndexed { index, link ->
            fun change(next: ResumeLink) = draft.set(draft.value.mapIndexed { at, old -> if (at == index) next else old })
            Entry(
                link.label, { change(link.copy(label = it)) }, t("Label"), showLabel = false, placeholder = t("Label"),
                keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            Entry(
                link.url, { change(link.copy(url = it.trim())) }, t("URL"), showLabel = false, placeholder = "https://",
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                hint = if (link.label.isBlank() != link.url.isBlank()) t("resume.app.linkIncomplete") else null,
            )
            IconAction(Lucide.Trash2, t("Verwijderen"), { draft.set(draft.value.filterIndexed { at, _ -> at != index }) })
        }
        EdgeButton(t("Link toevoegen"), { draft.set(draft.value + ResumeLink()) }, icon = Lucide.Plus)
    }
}

/** The points are typed as lines of one text, so moving and pasting them is easy. */
private data class SectionText(val id: String, val title: String, val items: String)

@Composable
private fun Sections(profile: Profile, onSave: (List<ResumeSection>) -> Unit) {
    val draft = rememberDraft(profile.sections.map { SectionText(it.id, it.title, it.items.joinToString("\n")) }) { sections ->
        onSave(sections.map { section -> ResumeSection(section.id, section.title.trim(), section.items.lines().map { it.trim() }.filter { it.isNotEmpty() }) })
    }
    Block(title = t("Secties")) {
        Text(t("Eén regel per item. Deze staan op elk CV. Maximaal {max} secties.", "max" to SECTIONS_MAX), style = Sb.type.small, color = Tw.zinc500)
        for (section in draft.value) {
            fun change(next: SectionText) = draft.set(draft.value.map { if (it.id == section.id) next else it })
            Column(Modifier.border(1.dp, Edge, Rounded).padding(12.dp), Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Entry(
                        section.title, { change(section.copy(title = it.take(60))) }, t("Titel van de sectie"), Modifier.weight(1f), showLabel = false,
                        placeholder = t("Titel van de sectie"), keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    )
                    IconAction(Lucide.Trash2, t("Sectie verwijderen"), { draft.set(draft.value.filterNot { it.id == section.id }) })
                }
                Entry(
                    section.items, { change(section.copy(items = it)) }, section.title.ifBlank { t("resume.sectionItems") }, showLabel = false, lines = 4,
                    maxLines = 12, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
                )
            }
        }
        if (draft.value.size < SECTIONS_MAX) EdgeButton(
            t("Sectie toevoegen"), { draft.set(draft.value + SectionText(UUID.randomUUID().toString(), "", "")) }, icon = Lucide.Plus,
        )
    }
}
