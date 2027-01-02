package nl.sbase.photos.viewer

import java.time.LocalTime
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.X
import java.time.LocalDate
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.DayDialog
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbDialog
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.photos.ActionButton
import nl.sbase.photos.Asset
import nl.sbase.photos.Detail
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.FaceBox
import nl.sbase.photos.Person
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.PlaceSheet
import nl.sbase.photos.TextLink
import nl.sbase.photos.faceUrl
import nl.sbase.photos.matchPeople
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.sameName
import nl.sbase.photos.urlPart
import nl.sbase.photos.wallTime

/** `viewer/details-panel.tsx`: what is known about the photo, below it. */
@Composable
internal fun DetailsPanel(asset: Asset, onClose: () -> Unit, onGo: (String) -> Unit) {
    val state = rememberDoc(PhotoDocs.detail(asset.id)).value
    val most = LocalConfiguration.current.screenHeightDp.dp * 0.55f
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxWidth().heightIn(max = most).background(Color.Black)) {
        HairLine()
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)) {
            SbIconButton(Lucide.X, t("photos.close"), onClose, Modifier.align(Alignment.End), tint = Color.White, size = 44.dp, iconSize = 20.dp)
            Gap(20.dp)
            DetailsBody(asset, state.data, onGo)
        }
    }
}

@Composable
private fun Part(title: String, room: Dp, content: @Composable ColumnScope.() -> Unit) = Column {
    Text(title, Modifier.padding(bottom = room).semantics { heading() }, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
    content()
}

@Composable
internal fun DetailsBody(asset: Asset, detail: Detail?, onGo: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
    val photos = rememberPhotoActions()
    var placing by remember { mutableStateOf(false) }
    var dating by remember { mutableStateOf(false) }
    var open by remember(asset.id) { mutableStateOf<String?>(null) }
    val taken = detail?.takenAt ?: asset.takenAt
    val place = if (detail != null) detail.place else asset.place

    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(PhotoText.shortDay(taken), Modifier.semantics { heading() }, style = Sb.type.heading.copy(fontSize = 18.sp), color = Color.White)
            Text(t("photos.atTime", "time" to PhotoText.time(taken)), style = Sb.type.text, color = Tw.zinc400)
        }
        SbIconButton(Lucide.Pencil, t("photos.editDate"), { dating = true }, tint = Color.White, size = 44.dp, iconSize = 16.dp)
    }
    Part(t("photos.place"), 6.dp) {
        Text(place?.name ?: t("photos.noPlaceYet"), Modifier.padding(bottom = 8.dp), style = Sb.type.text, color = Tw.zinc300)
        ActionButton(t(if (place != null) "photos.changePlace" else "photos.addPlace"), { placing = true }, icon = Lucide.MapPin)
    }
    if (!detail?.faces.isNullOrEmpty()) Part(t("photos.peopleInPhoto"), 8.dp) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (box in detail.faces) FaceChip(box.id, box.person?.name ?: t("photos.whoIsThis"), unsure = box.person?.name != null && !box.confirmed, selected = open == box.id) {
                open = if (open == box.id) null else box.id
            }
        }
        detail.faces.firstOrNull { it.id == open }?.let { face -> FaceNamer(face, Modifier.padding(top = 12.dp)) { open = null } }
    }
    val eventId = if (detail != null) detail.eventId else asset.eventId
    if (eventId != null) Part(t("photos.event"), 4.dp) { TextLink(detail?.event?.title?.ifBlank { null } ?: t("photos.viewEvent"), { onGo("/photos/event/$eventId") }) }
    if (!detail?.labels.isNullOrEmpty()) Part(t("photos.recognised"), 8.dp) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (label in detail.labels) Box(
                Modifier.heightIn(min = 44.dp).clip(CircleShape).background(Sb.colors.raised).tap(shape = CircleShape, scale = 1f) { onGo("/photos/search?q=${urlPart(label.nl)}") }.padding(horizontal = 14.dp), Alignment.Center,
            ) { Text(label.nl, style = Sb.type.text, color = Color.White) }
        }
    }
    Column {
        val about = listOfNotNull(detail?.camera, "${asset.width} × ${asset.height}".takeIf { asset.isReady }, detail?.size?.let(PhotoText::bytes)).joinToString(" · ")
        for (line in listOfNotNull(detail?.name ?: asset.name, about, asset.guestName?.let { t("photos.addedBy", "name" to it) })) Text(line, style = Sb.type.small.copy(lineHeight = 1.625.em), color = Tw.zinc400)
    }

    if (placing) PlaceSheet({ placing = false }) { photos.place(listOf(asset.copy(place = place)), it) }
    if (dating) DateTimeDialog(taken, { dating = false }) { photos.actions.submit(PhotoChanges.date(asset.copy(takenAt = taken), it)) }
}

@Composable
private fun FaceChip(faceId: String?, name: String, unsure: Boolean = false, selected: Boolean = false, onClick: () -> Unit) = Row(
    Modifier.heightIn(min = 44.dp).clip(CircleShape).background(Sb.colors.raised).then(if (selected) Modifier.border(2.dp, Sb.colors.accent, CircleShape) else Modifier)
        .tap(shape = CircleShape, scale = 1f, onTap = onClick).padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    FaceAvatar(faceId, null, 36.dp)
    Text(name, style = Sb.type.text, color = Color.White)
    if (unsure) Text("?", style = Sb.type.text, color = Tw.zinc400)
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

/** `people/face-namer.tsx`: says who a face is, an existing person, a new name or nobody. */
@Composable
internal fun FaceNamer(face: FaceBox, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val people = rememberDoc(PhotoDocs.people).value.data.orEmpty()
    val actions = rememberActions()
    var name by rememberSaveable(face.id) { mutableStateOf("") }
    fun assign(person: Person?, typed: String? = null) {
        actions.submit(if (typed != null) PhotoChanges.assignFace(face.id, person, typed) else PhotoChanges.assignFace(face.id, person))
        onDone()
    }
    fun save() {
        val typed = name.trim().ifEmpty { return }
        assign(people.firstOrNull { sameName(it.name, typed) }, typed)
    }
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(Sb.colors.surface).border(1.dp, Color.White.copy(alpha = 0.1f), shape).padding(12.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            SbImage(faceUrl(face.id), null, Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(Sb.colors.raised))
            SbField(
                name, { name = it.take(100) }, t("photos.face.title"), Modifier.weight(1f), placeholder = t("photos.people.name"),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { save() }),
            )
            SbButton(t("photos.save"), ::save, kind = ButtonKind.Primary, enabled = name.isNotBlank(), compact = true)
        }
        FlowRow(
            Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp),
        ) {
            for (person in matchPeople(people, name)) Row(
                Modifier.heightIn(min = 44.dp).border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape).tap(shape = CircleShape, scale = 1f) { assign(person) }.padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                FaceAvatar(person.faceId, person.name, 36.dp)
                Text(person.name.orEmpty(), style = Sb.type.text)
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            SbButton(t("photos.face.nobody"), { assign(null) }, kind = ButtonKind.Ghost)
            SbButton(t("photos.close"), onDone, kind = ButtonKind.Ghost)
        }
    }
}
