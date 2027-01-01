package nl.sbase.resume.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import java.util.UUID
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.tap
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
    val state by rememberDoc(ResumeDocs.profile)
    SbScreen(t("Profiel")) { room ->
        PullRefresh(state.refreshing, { actions.refresh(ResumeDocs.profile) }) {
            Loaded(state, { actions.refresh(ResumeDocs.profile) }) { profile ->
                Column(
                    Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(room),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val save: (Array<out Pair<String, Any?>>) -> Unit = { actions.submit(ResumeChanges.profile(*it)) }
                    PhotoCard(profile, { save(arrayOf("photoShape" to it)) }, { actions.submit(it) })
                    SectionTitle(t("Persoonsgegevens"))
                    PersonCard(profile) { field, value -> save(arrayOf(field to value)) }
                    SectionTitle(t("Online"))
                    LinksCard(profile) { links -> save(arrayOf("links" to links.map { mapOf("label" to it.label, "url" to it.url) })) }
                    SectionTitle(t("Secties"))
                    SectionsCard(profile) { sections ->
                        save(arrayOf("sections" to sections.map { mapOf("id" to it.id, "title" to it.title, "items" to it.items) }))
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoCard(profile: Profile, onShape: (String) -> Unit, submit: (nl.sbase.core.store.Change) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val picker = rememberFilePicker(1200) { submit(ResumeChanges.photo(it)) }
    SbCard {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Portrait(profile, 96.dp, Modifier.tap(label = t("Foto kiezen")) { choosing = true })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SbButton(t("Foto kiezen"), { choosing = true }, Modifier.weight(1f), icon = Lucide.Camera, compact = true)
                    if (profile.photoPath != null) SbIconButton(Lucide.Trash2, t("resume.app.removePhoto"), { submit(ResumeChanges.removePhoto()) }, tint = Sb.colors.danger)
                }
                Segmented(
                    listOf("circle" to t("Rond"), "square" to t("Vierkant")), profile.photoShape, { if (it != profile.photoShape) onShape(it) },
                )
            }
        }
    }
    if (choosing) FileSourceSheet(picker, { choosing = false })
}

@Composable
private fun PersonCard(profile: Profile, onSave: (String, String) -> Unit) {
    SbCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val words = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next)
            fun plain(type: KeyboardType) = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Next)

            @Composable
            fun line(field: String, label: String, value: String, max: Int, keyboard: KeyboardOptions = words, example: String? = null) {
                val draft = rememberDraft(value, field) { onSave(field, it.trim()) }
                SbField(draft.value, { draft.set(it.take(max)) }, label, placeholder = example, keyboard = keyboard)
            }
            line("fullName", t("Volledige naam"), profile.fullName, 120)
            line("headline", t("Ondertitel"), profile.headline, 200, KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next))
            line("residence", t("Woonplaats"), profile.residence, 120)
            line("phone", t("Telefoonnummer"), profile.phone, 40, plain(KeyboardType.Phone))
            line("email", t("Email"), profile.email, 200, plain(KeyboardType.Email))
            line("birthDate", t("Geboortedatum"), profile.birthDate, 60, plain(KeyboardType.Text), t("bijv. 1 januari 2000"))
            line("drivingLicense", t("Rijbewijs"), profile.drivingLicense, 40, KeyboardOptions(KeyboardCapitalization.Characters, imeAction = ImeAction.Done))
        }
    }
}

@Composable
private fun LinksCard(profile: Profile, onSave: (List<ResumeLink>) -> Unit) {
    // Only complete links are saved; a half one stays here until it is finished.
    val draft = rememberDraft(profile.links) { if (cleanLinks(it) != profile.links) onSave(cleanLinks(it)) }
    SbCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            draft.value.forEachIndexed { index, link ->
                fun change(next: ResumeLink) = draft.set(draft.value.mapIndexed { at, old -> if (at == index) next else old })
                Inset {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SbField(
                            link.label, { change(link.copy(label = it)) }, t("Label"), Modifier.weight(1f),
                            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        )
                        SbIconButton(Lucide.Trash2, t("Verwijderen"), { draft.set(draft.value.filterIndexed { at, _ -> at != index }) }, tint = Sb.colors.muted)
                    }
                    SbField(
                        link.url, { change(link.copy(url = it.trim())) }, t("URL"), placeholder = "https://",
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        hint = if (link.label.isBlank() != link.url.isBlank()) t("resume.app.linkIncomplete") else null,
                    )
                }
            }
            SbButton(
                t("Link toevoegen"), { draft.set(draft.value + ResumeLink()) }, Modifier.fillMaxWidth(), ButtonKind.Outline, Lucide.Plus,
                enabled = draft.value.none { it.label.isBlank() && it.url.isBlank() },
            )
        }
    }
}

/** The points are typed as lines of one text, so moving and pasting them is easy. */
private data class SectionText(val id: String, val title: String, val items: String)

@Composable
private fun SectionsCard(profile: Profile, onSave: (List<ResumeSection>) -> Unit) {
    val draft = rememberDraft(profile.sections.map { SectionText(it.id, it.title, it.items.joinToString("\n")) }) { sections ->
        onSave(sections.map { section -> ResumeSection(section.id, section.title.trim(), section.items.lines().map { it.trim() }.filter { it.isNotEmpty() }) })
    }
    SbCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Eén regel per item. Deze staan op elk CV. Maximaal {max} secties.", "max" to SECTIONS_MAX), style = Sb.type.small, color = Sb.colors.muted)
            for (section in draft.value) {
                fun change(next: SectionText) = draft.set(draft.value.map { if (it.id == section.id) next else it })
                Inset {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SbField(
                            section.title, { change(section.copy(title = it.take(60))) }, t("Titel van de sectie"), Modifier.weight(1f),
                            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        )
                        SbIconButton(
                            Lucide.Trash2, t("Sectie verwijderen"), { draft.set(draft.value.filterNot { it.id == section.id }) }, tint = Sb.colors.muted,
                        )
                    }
                    SbField(
                        section.items, { change(section.copy(items = it)) }, t("resume.sectionItems"), singleLine = false, minLines = 3, maxLines = 12,
                        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
                    )
                }
            }
            if (draft.value.size < SECTIONS_MAX) SbButton(
                t("Sectie toevoegen"), { draft.set(draft.value + SectionText(UUID.randomUUID().toString(), "", "")) }, Modifier.fillMaxWidth(),
                ButtonKind.Outline, Lucide.Plus,
            )
        }
    }
}
