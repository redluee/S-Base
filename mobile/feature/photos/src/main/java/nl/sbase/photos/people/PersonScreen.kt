package nl.sbase.photos.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleUserRound
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Merge
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.UserRound
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.Collection
import nl.sbase.photos.Detail
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.Person
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.Selection
import nl.sbase.photos.SelectionExtra
import nl.sbase.photos.TextSheet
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
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }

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

    SbScreen(
        person?.name ?: t("photos.people.who"), maxWidth = 1100.dp,
        actions = {
            if (person != null) OverflowMenu(
                listOf(
                    MenuItem(t("photos.people.name"), Lucide.Pencil) { sheet = "name" },
                    MenuItem(t("photos.people.mergeWith"), Lucide.Merge) { sheet = "merge" },
                    MenuItem(t(if (person.hidden) "photos.people.unhide" else "photos.people.hide"), if (person.hidden) Lucide.Eye else Lucide.EyeOff) {
                        actions.submit(PhotoChanges.hidePerson(id, !person.hidden))
                    },
                ),
                t("photos.more"),
            )
        },
    ) { padding ->
        if (person == null && state.data != null) return@SbScreen EmptyState(t("photos.people.gone"), icon = Lucide.UserRound)
        val single = selection.assets.singleOrNull()
        Collection(
            AssetQuery(personId = id), padding, selection,
            extra = if (single == null) emptyList() else listOf(SelectionExtra(t("photos.people.useAsCover"), Lucide.CircleUserRound) { cover(it.first().id) }),
            empty = { EmptyState(t("photos.people.noPhotos"), icon = Lucide.UserRound) },
            header = {
                if (person != null) Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    FaceAvatar(person.faceId, person.name, 92.dp)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                        Text(PhotoText.count(person.count), color = Sb.colors.muted)
                        if (person.name == null) SbButton(t("photos.whoIsThis"), { sheet = "name" }, kind = ButtonKind.Primary, icon = Lucide.Pencil)
                        else Text(t("app.photos.coverHint"), style = Sb.type.small, color = Sb.colors.subtle)
                    }
                }
            },
        )
    }
    if (person != null && sheet == "name") TextSheet(t("photos.whoIsThis"), t("photos.people.name"), person.name.orEmpty(), { sheet = null }, words = true) { typed ->
        val twin = people.firstOrNull { it.id != id && sameName(it.name, typed) }
        if (twin != null) mergeInto(twin) else {
            actions.submit(PhotoChanges.namePerson(id, typed))
            notices.say(t("photos.people.nameSaved"))
        }
    }
    if (person != null && sheet == "merge") MergeSheet(person, people, { sheet = null }, ::mergeInto)
}

@Composable
private fun MergeSheet(person: Person, people: List<Person>, onClose: () -> Unit, onPick: (Person) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val others = matchPeople(people, query).filter { it.id != person.id }
    SbSheet(onClose, title = t("photos.people.mergeWith"), scrolls = false) { close ->
        SearchField(query, { query = it }, t("photos.people.name"))
        LazyColumn(Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 460.dp)) {
            if (others.isEmpty()) item { Text(t("photos.people.noOthers"), Modifier.padding(vertical = 16.dp), color = Sb.colors.muted) }
            items(others, { it.id }) { other ->
                SbRow(other.name.orEmpty(), detail = PhotoText.count(other.count), leading = { FaceAvatar(other.faceId, other.name, 44.dp) }, onClick = {
                    close()
                    onPick(other)
                })
            }
        }
    }
}
