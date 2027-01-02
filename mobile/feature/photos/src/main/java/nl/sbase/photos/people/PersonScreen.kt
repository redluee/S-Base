package nl.sbase.photos.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserRound
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.Collection
import nl.sbase.photos.Detail
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.Person
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDialog
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotosPage
import nl.sbase.photos.PhotosTab
import nl.sbase.photos.Pills
import nl.sbase.photos.QuietLabel
import nl.sbase.photos.Selection
import nl.sbase.photos.SelectionExtra
import nl.sbase.photos.matchPeople
import nl.sbase.photos.sameName

@Composable
fun PersonScreen(id: String) {
    val core = LocalCore.current
    val back = LocalBack.current
    val navigate = LocalNavigate.current
    val notices = LocalNotices.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val state = rememberDoc(PhotoDocs.people).value
    val people = state.data.orEmpty()
    val person = people.firstOrNull { it.id == id }
    val selection = remember { Selection() }
    var merging by rememberSaveable { mutableStateOf(false) }

    /** The other person stays; the faces of this one move over. */
    fun mergeInto(other: Person) {
        val own = person ?: return
        confirm(t("photos.people.mergeTitle", "name" to (other.name ?: t("photos.people.who"))), t("photos.people.mergeHint"), t("photos.people.merge")) {
            actions.submit(PhotoChanges.mergePeople(other, own))
            back()
            navigate("/photos/people/${other.id}")
        }
    }

    fun cover(assetId: String) = actions.live {
        val face = (core.store.peek(PhotoDocs.detail(assetId)) ?: core.api.get<Detail>("/photos/assets/$assetId")).faces.firstOrNull { it.person?.id == id }
        if (face == null) notices.error(t("photos.people.noFaceThere")) else {
            core.store.submit(PhotoChanges.personCover(id, face.id))
            notices.say(t("photos.people.coverSaved"))
        }
    }

    PhotosPage(t("photos.people.title"), PhotosTab.People, selecting = selection.isActive) { padding, nav ->
        val single = selection.assets.singleOrNull()
        Collection(
            AssetQuery(personId = id), padding, nav, selection,
            extra = if (single == null) emptyList() else listOf(SelectionExtra(t("photos.people.useAsCover"), Lucide.UserRound) { cover(it.first().id) }),
            empty = { Text(t("photos.people.noPhotos"), Modifier.padding(horizontal = 16.dp), style = Sb.type.text, color = Sb.colors.muted) },
            header = {
                when {
                    person != null -> PersonSettings(
                        person, { merging = true }, { actions.submit(PhotoChanges.hidePerson(id, !person.hidden)) },
                    ) { typed ->
                        val twin = people.firstOrNull { it.id != id && sameName(it.name, typed) }
                        if (twin != null) mergeInto(twin) else {
                            actions.submit(PhotoChanges.namePerson(id, typed))
                            notices.say(t("photos.people.nameSaved"))
                        }
                    }
                    state.data != null -> Text(t("photos.people.gone"), Modifier.padding(horizontal = 16.dp), style = Sb.type.text)
                }
            },
        )
    }
    if (person != null && merging) MergeSheet(person, people, { merging = false }, ::mergeInto)
}

/** `people/person-settings.tsx` */
@Composable
private fun PersonSettings(person: Person, onMerge: () -> Unit, onHide: () -> Unit, onName: (String) -> Unit) {
    var name by rememberSaveable(person.name) { mutableStateOf(person.name.orEmpty()) }
    val changed = name.isNotBlank() && name.trim() != person.name
    fun save() {
        if (changed) onName(name.trim())
    }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            FaceAvatar(person.faceId, person.name, 96.dp)
            Text(person.name ?: t("photos.people.who"), Modifier.weight(1f).semantics { heading() }, style = Sb.type.display.copy(fontSize = 30.sp, lineHeight = 1.2.em))
        }
        Column {
            QuietLabel(t("photos.people.name"))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                SbField(
                    name, { name = it.take(100) }, t("photos.people.name"), Modifier.weight(1f), showLabel = false,
                    keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { save() }),
                )
                SbButton(t("photos.save"), ::save, kind = ButtonKind.Primary, enabled = changed)
            }
        }
        Pills {
            SbButton(t("photos.people.merge"), onMerge)
            SbButton(t(if (person.hidden) "photos.people.unhide" else "photos.people.hide"), onHide, kind = ButtonKind.Outline)
        }
        Text(t("photos.people.coverHint"), style = Sb.type.small, color = Sb.colors.muted)
    }
}

@Composable
private fun MergeSheet(person: Person, people: List<Person>, onClose: () -> Unit, onPick: (Person) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val others = matchPeople(people, query).filter { it.id != person.id }
    PhotoDialog(onClose, t("photos.people.mergeWith"), scrolls = false) { close ->
        SbField(query, { query = it.take(100) }, t("photos.people.name"), Modifier.padding(bottom = 8.dp), placeholder = t("photos.people.name"), showLabel = false)
        LazyColumn(Modifier.fillMaxWidth()) {
            if (others.isEmpty()) item { Text(t("photos.people.noOthers"), Modifier.padding(vertical = 12.dp), style = Sb.type.text, color = Sb.colors.muted) }
            items(others, { it.id }) { other ->
                HairLine()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).tap(shape = RectangleShape, scale = 1f) {
                        close()
                        onPick(other)
                    }.padding(vertical = 8.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    FaceAvatar(other.faceId, other.name, 44.dp)
                    Text(other.name.orEmpty(), style = Sb.type.text.copy(fontWeight = FontWeight.Medium))
                }
            }
        }
    }
}
