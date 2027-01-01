package nl.sbase.photos.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.File
import com.composables.icons.lucide.Images
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Pencil
import java.time.LocalDate
import java.time.LocalTime
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.DayDialog
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbDialog
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.Asset
import nl.sbase.photos.Detail
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.FaceBox
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.PlaceSheet
import nl.sbase.photos.matchPeople
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.sameName
import nl.sbase.photos.urlPart
import nl.sbase.photos.wallTime

@Composable
fun DetailsSheet(asset: Asset, onClose: () -> Unit, onGo: (String) -> Unit) {
    val detail = rememberDoc(PhotoDocs.detail(asset.id)).value.data
    SbSheet(onClose) { DetailsBody(asset, detail, onGo) }
}

@Composable
internal fun DetailsBody(asset: Asset, detail: Detail?, onGo: (String) -> Unit) {
    val photos = rememberPhotoActions()
    var placing by remember { mutableStateOf(false) }
    var dating by remember { mutableStateOf(false) }
    var face by remember { mutableStateOf<FaceBox?>(null) }
    val taken = detail?.takenAt ?: asset.takenAt
    val place = if (detail != null) detail.place else asset.place

    SbRow(
        PhotoText.weekDay(taken).replaceFirstChar { it.uppercase() } + " " + taken.take(4), detail = t("photos.atTime", "time" to PhotoText.time(taken)),
        leading = { Icon(Lucide.CalendarClock, null, tint = Sb.colors.muted) }, onClick = { dating = true },
        trailing = { Icon(Lucide.Pencil, t("photos.editDate"), tint = Sb.colors.muted) },
    )
    SbRow(
        place?.name ?: t("photos.addPlace"), detail = if (place == null) t("photos.noPlaceYet") else t("photos.place"),
        leading = { Icon(Lucide.MapPin, null, tint = Sb.colors.muted) }, onClick = { placing = true },
        trailing = { Icon(Lucide.Pencil, t("photos.changePlace"), tint = Sb.colors.muted) },
    )
    val eventId = if (detail != null) detail.eventId else asset.eventId
    if (eventId != null) SbRow(
        detail?.event?.title?.ifBlank { null } ?: t("photos.viewEvent"), detail = t("photos.event"), leading = { Icon(Lucide.Images, null, tint = Sb.colors.muted) },
        onClick = { onGo("/photos/event/$eventId") }, trailing = { Icon(Lucide.ChevronRight, null, tint = Sb.colors.muted) },
    )
    if (!detail?.faces.isNullOrEmpty()) {
        SectionTitle(t("photos.peopleInPhoto"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (box in detail!!.faces) PersonChip(box.id, box.person?.name?.let { if (box.confirmed) it else "$it?" } ?: t("photos.whoIsThis")) { face = box }
        }
    }
    if (!detail?.labels.isNullOrEmpty()) {
        SectionTitle(t("photos.recognised"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (label in detail!!.labels!!) SbChip(label.nl, false, { onGo("/photos/search?q=${urlPart(label.nl)}") })
        }
    }
    Gap(8.dp)
    SbRow(
        detail?.name ?: asset.name,
        detail = listOfNotNull(
            detail?.camera, "${asset.width} × ${asset.height}".takeIf { asset.isReady }, detail?.size?.let(PhotoText::bytes),
            asset.guestName?.let { t("photos.addedBy", "name" to it) },
        ).joinToString(" · ").ifEmpty { null },
        leading = { Icon(Lucide.File, null, tint = Sb.colors.muted) },
    )

    if (placing) PlaceSheet({ placing = false }, current = place) { photos.place(listOf(asset.copy(place = place)), it) }
    if (dating) DateTimeDialog(taken, { dating = false }) { photos.actions.submit(PhotoChanges.date(asset.copy(takenAt = taken), it)) }
    face?.let { FaceSheet(it, { face = null }) }
}

@Composable
private fun PersonChip(faceId: String?, name: String, onClick: () -> Unit) = Row(
    Modifier.padding(vertical = 3.dp).heightIn(min = 46.dp).clip(CircleShape).background(Sb.colors.raised).tap(shape = CircleShape, onTap = onClick).padding(start = 5.dp, end = 14.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    FaceAvatar(faceId, null, 36.dp)
    Text(name, style = Sb.type.label)
}

/** First the day, then the time. Seconds stay as they were: they keep the photos of one minute in order. */
@Composable
private fun DateTimeDialog(value: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    val now = wallTime(value)
    var day by remember { mutableStateOf<LocalDate?>(null) }
    if (day == null) DayDialog(now?.toLocalDate(), onClose) { day = it } else {
        val state = rememberTimePickerState(now?.hour ?: 12, now?.minute ?: 0, true)
        SbDialog(t("photos.dateAndTime"), t("photos.save"), onClose, content = { TimePicker(state) }) {
            val time = LocalTime.of(state.hour, state.minute, now?.second ?: 0)
            onPick("$day" + "T" + "%02d:%02d:%02d".format(time.hour, time.minute, time.second))
            onClose()
        }
    }
}

/** Says who a face is: an existing person, a new name, or nobody. */
@Composable
fun FaceSheet(face: FaceBox, onClose: () -> Unit) {
    val people = rememberDoc(PhotoDocs.people).value.data.orEmpty()
    val actions = rememberActions()
    var name by rememberSaveable { mutableStateOf("") }
    SbSheet(onClose, title = t("photos.face.title"), scrolls = false) { close ->
        fun save() {
            val typed = name.trim().ifEmpty { return }
            val known = people.firstOrNull { sameName(it.name, typed) }
            actions.submit(PhotoChanges.assignFace(face.id, known, typed))
            close()
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            FaceAvatar(face.id, null, 64.dp)
            SbField(
                name, { name = it.take(100) }, t("photos.people.name"), Modifier.weight(1f), placeholder = face.person?.name,
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { save() }),
                trailing = { SbIconButton(Lucide.Check, t("photos.save"), ::save, enabled = name.isNotBlank(), tint = Sb.colors.accent) },
            )
        }
        Gap(8.dp)
        Column(Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (person in matchPeople(people, name)) PersonChip(person.faceId, person.name.orEmpty()) {
                    actions.submit(PhotoChanges.assignFace(face.id, person))
                    close()
                }
            }
        }
        SbButton(
            t("photos.face.nobody"),
            {
                actions.submit(PhotoChanges.assignFace(face.id, null))
                close()
            },
            Modifier.padding(top = 8.dp), ButtonKind.Ghost,
        )
    }
}
