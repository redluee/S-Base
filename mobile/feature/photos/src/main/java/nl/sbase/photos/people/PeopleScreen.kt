package nl.sbase.photos.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Server
import com.composables.icons.lucide.Users
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Numbers
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.Person
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText

@Composable
fun PeopleScreen() {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val state = rememberDoc(PhotoDocs.people).value
    val status = rememberDoc(PhotoDocs.status).value.data
    var showHidden by rememberSaveable { mutableStateOf(false) }
    val busy = status?.jobs.orEmpty().filter { (it.status == "queued" || it.status == "running") && (it.type == "derive" || it.type == "faces") }.sumOf { it.count }
    SbScreen(t("photos.people.title"), actions = { SbIconButton(Lucide.Server, t("photos.people.serverLink"), { navigate("/photos/devices") }) }, maxWidth = 1100.dp) { padding ->
        PullRefresh(state.refreshing, { actions.refresh(PhotoDocs.people, PhotoDocs.reviews, PhotoDocs.status) }) {
            Loaded(state, { actions.refresh(PhotoDocs.people) }, skeleton = { ListSkeleton(5, 96.dp) }) { people ->
                val (hidden, shown) = people.partition { it.hidden }
                val (named, unnamed) = shown.sortedByDescending { it.count }.partition { it.name != null }
                LazyVerticalGrid(
                    GridCells.Adaptive(104.dp), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, padding.calculateBottomPadding()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (busy > 0) full("busy") { Text(t("photos.people.processing", "count" to Numbers.plain(busy)), style = Sb.type.small, color = Sb.colors.muted) }
                    full("review") { FaceReview() }
                    if (people.isEmpty()) full("empty") {
                        EmptyState(
                            t("photos.people.title"), icon = Lucide.Users,
                            text = t(if (busy > 0) "photos.people.emptyBusy" else if (status != null && status.workerSeenAt == null) "photos.people.emptyNoWorker" else "photos.people.empty"),
                        )
                    }
                    cards(named) { navigate("/photos/people/${it.id}") }
                    if (unnamed.isNotEmpty()) {
                        full("unnamed") { Text(t("photos.people.unnamed"), Modifier.padding(top = 12.dp), style = Sb.type.title) }
                        cards(unnamed) { navigate("/photos/people/${it.id}") }
                    }
                    if (people.isNotEmpty()) full("hidden") {
                        if (!showHidden) SbButton(t("photos.people.showHidden"), { showHidden = true }, kind = ButtonKind.Ghost)
                        else Text(t(if (hidden.isEmpty()) "photos.people.noHidden" else "photos.people.hidden"), Modifier.padding(top = 12.dp), style = Sb.type.title)
                    }
                    if (showHidden) cards(hidden, 0.65f) { navigate("/photos/people/${it.id}") }
                }
            }
        }
    }
}

private fun LazyGridScope.full(key: String, content: @Composable () -> Unit) = item(key, span = { GridItemSpan(maxLineSpan) }) { content() }

private fun LazyGridScope.cards(people: List<Person>, alpha: Float = 1f, onOpen: (Person) -> Unit) = items(people, { it.id }) { person ->
    Column(
        Modifier.animateItem().alpha(alpha).tap(shape = RoundedCornerShape(18.dp)) { onOpen(person) }.padding(vertical = 6.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
    ) {
        FaceAvatar(person.faceId, person.name, 92.dp)
        Text(person.name ?: t("photos.people.who"), style = Sb.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(PhotoText.count(person.count), style = Sb.type.small, color = Sb.colors.muted)
    }
}
