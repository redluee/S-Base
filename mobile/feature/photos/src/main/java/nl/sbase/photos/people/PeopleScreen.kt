package nl.sbase.photos.people

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Numbers
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.LoadFailed
import nl.sbase.photos.Loading
import nl.sbase.photos.Person
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.PhotosPage
import nl.sbase.photos.PhotosTab
import nl.sbase.photos.SectionHeading
import nl.sbase.photos.TextLink
import nl.sbase.photos.faceUrl

@Composable
fun PeopleScreen() {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val state = rememberDoc(PhotoDocs.people).value
    val status = rememberDoc(PhotoDocs.status).value.data
    var showHidden by rememberSaveable { mutableStateOf(false) }
    val busy = status?.jobs.orEmpty().filter { (it.status == "queued" || it.status == "running") && (it.type == "derive" || it.type == "faces") }.sumOf { it.count }
    PhotosPage(t("photos.people.title"), PhotosTab.People) { padding, nav ->
        PullRefresh(state.refreshing, { actions.refresh(PhotoDocs.people, PhotoDocs.reviews, PhotoDocs.status) }) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val columns = if (maxWidth < 640.dp) 3 else if (maxWidth < 768.dp) 4 else 6
                val people = state.data
                val (hidden, shown) = people.orEmpty().partition { it.hidden }
                val (named, unnamed) = shown.sortedByDescending { it.count }.partition { it.name != null }
                fun open(person: Person) = navigate("/photos/people/${person.id}")
                LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                    item("nav") { nav() }
                    if (busy > 0) item("busy") { Text(t("photos.people.processing", "count" to Numbers.plain(busy)), Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), style = Sb.type.text, color = Sb.colors.muted) }
                    item("review") { FaceReview(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) }
                    when {
                        people == null && state.isLoading -> item("loading") { Loading() }
                        people == null -> item("failed") { LoadFailed(state.error, { actions.refresh(PhotoDocs.people) }, Modifier.padding(horizontal = 16.dp)) }
                        people.isEmpty() -> item("empty") {
                            val reason = if (busy > 0) "photos.people.emptyBusy" else if (status != null && status.workerSeenAt == null) "photos.people.emptyNoWorker" else "photos.people.empty"
                            Text(t(reason), Modifier.padding(horizontal = 16.dp), style = Sb.type.text, color = Sb.colors.muted)
                        }
                    }
                    cards(named, columns, "named", onOpen = ::open)
                    if (unnamed.isNotEmpty()) {
                        item("unnamed") { SectionHeading(t("photos.people.unnamed"), Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) }
                        cards(unnamed, columns, "unnamed", onOpen = ::open)
                    }
                    if (!people.isNullOrEmpty()) item("hidden") {
                        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                            when {
                                !showHidden -> TextLink(t("photos.people.showHidden"), { showHidden = true }, color = Sb.colors.muted)
                                hidden.isEmpty() -> Text(t("photos.people.noHidden"), style = Sb.type.text, color = Sb.colors.muted)
                                else -> SectionHeading(t("photos.people.hidden"))
                            }
                        }
                    }
                    if (showHidden) cards(hidden, columns, "hidden", 0.7f, ::open)
                    item("server") { TextLink(t("photos.people.serverLink"), { navigate("/photos/devices") }, Modifier.padding(start = 16.dp, top = 24.dp), Sb.colors.muted) }
                }
            }
        }
    }
}

private fun LazyListScope.cards(people: List<Person>, columns: Int, name: String, alpha: Float = 1f, onOpen: (Person) -> Unit) {
    val rows = people.chunked(columns)
    items(rows.size, { "$name:${rows[it].first().id}" }, { "people" }) { index ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 8.dp).alpha(alpha), Arrangement.spacedBy(12.dp)) {
            for (person in rows[index]) PersonCard(person, Modifier.weight(1f)) { onOpen(person) }
            repeat(columns - rows[index].size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PersonCard(person: Person, modifier: Modifier, onOpen: () -> Unit) = Column(
    modifier.tap(shape = RoundedCornerShape(14.dp), scale = 1f, onTap = onOpen).padding(4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
) {
    Box(Modifier.widthIn(max = 112.dp).fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(Sb.colors.raised)) {
        if (person.faceId != null) SbImage(faceUrl(person.faceId), null, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape))
    }
    Text(person.name ?: t("photos.people.who"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(PhotoText.count(person.count), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1)
}
