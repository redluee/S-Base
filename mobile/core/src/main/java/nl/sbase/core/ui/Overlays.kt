package nl.sbase.core.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import com.composables.icons.lucide.ChevronDown
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.File
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t

/** `val confirm = rememberConfirm()`, then `confirm(title, text, button) { … }` before anything that cannot be undone. */
@Stable
class Confirm {
    internal data class Question(val title: String, val text: String?, val button: String, val danger: Boolean, val action: () -> Unit)
    internal var question by mutableStateOf<Question?>(null)

    operator fun invoke(title: String, text: String? = null, button: String = t("app.delete"), danger: Boolean = true, action: () -> Unit) {
        question = Question(title, text, button, danger, action)
    }
}

@Composable
fun rememberConfirm(): Confirm {
    val confirm = remember { Confirm() }
    confirm.question?.let { asked ->
        SbDialog(asked.title, asked.button, { confirm.question = null }, asked.text, asked.danger) {
            confirm.question = null
            asked.action()
        }
    }
    return confirm
}

/** With [divided] there is a line above it. */
data class MenuItem(
    val text: String,
    val icon: ImageVector? = null,
    val danger: Boolean = false,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val divided: Boolean = false,
    val onClick: () -> Unit,
)

/** The ⋮ button with actions behind it. */
@Composable
fun OverflowMenu(items: List<MenuItem>, label: String = t("app.more"), icon: ImageVector = Lucide.EllipsisVertical, tint: Color = Sb.colors.text) {
    var open by remember { mutableStateOf(false) }
    Box {
        SbIconButton(icon, label, { open = true }, tint = tint)
        SbMenu(open, { open = false }, items)
    }
}

/** `cashflow/row-menu.tsx` in the modules with [FinPalette], the menus of lists and todo in the rest. */
@Composable
fun SbMenu(open: Boolean, onClose: () -> Unit, items: List<MenuItem>) {
    if (!open) return
    val fin = Sb.isFin
    Popover(
        t("app.more"), null, onClose, if (fin) MenuZoom else MenuRise, if (fin) Sb.colors.raised else Sb.colors.sheet,
        if (fin) Color.Transparent else Sb.colors.line, if (fin) 20.dp else 14.dp, gap = 4.dp,
    ) {
        Column(Modifier.widthIn(min = 224.dp).padding(horizontal = if (fin) 6.dp else 0.dp, vertical = if (fin) 6.dp else 4.dp)) {
            for (item in items) {
                if (item.divided) Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(Sb.colors.line))
                MenuRow(item, fin) {
                    onClose()
                    item.onClick()
                }
            }
        }
    }
}

private val MenuZoom = Entrance(100, Motion.Ease, scaleX = 0.95f, scaleY = 0.95f)
private val MenuRise = Entrance(160, Motion.EaseOut, y = 6.dp)

@Composable
private fun MenuRow(item: MenuItem, fin: Boolean, onPick: () -> Unit) {
    val color = if (item.danger) Sb.colors.danger else if (item.selected) Sb.colors.accent else Sb.colors.text
    val shape = RoundedCornerShape(if (fin) 12.dp else 0.dp)
    val source = remember { MutableInteractionSource() }
    val held by source.collectIsPressedAsState()
    val fill = when {
        held -> if (fin) Sb.colors.line else Sb.colors.text.copy(alpha = 0.06f)
        item.selected -> Sb.colors.accent.copy(alpha = 0.2f)
        else -> Color.Transparent
    }
    Row(
        Modifier.fillMaxWidth().clip(shape).background(fill)
            .clickable(source, null, item.enabled, role = Role.Button, onClick = onPick)
            .heightIn(min = 44.dp).alpha(if (item.enabled) 1f else 0.5f).padding(horizontal = if (fin) 12.dp else 16.dp),
        horizontalArrangement = Arrangement.spacedBy(if (fin) 10.dp else 12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.icon != null) Icon(item.icon, null, Modifier.size(16.dp), tint = if (item.danger || item.selected) color else Sb.colors.muted)
        Text(item.text, style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = if (fin) FontWeight.Medium else FontWeight.Normal), color = color)
    }
}

/** Picks a day. Gives null when the user clears it. */
@Composable
fun DayDialog(day: LocalDate?, onClose: () -> Unit, clearable: Boolean = false, onPick: (LocalDate?) -> Unit) {
    val state = rememberDatePickerState((day ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onClose,
        colors = DatePickerDefaults.colors(containerColor = Sb.colors.raised),
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onClose()
            }) { Text(t("app.choose"), style = Sb.type.title, color = Sb.colors.accent) }
        },
        dismissButton = {
            Row {
                if (clearable && day != null) {
                    TextButton({
                        onPick(null)
                        onClose()
                    }) { Text(t("app.clearDate"), style = Sb.type.title, color = Sb.colors.danger) }
                }
                TextButton(onClose) { Text(t("app.cancel"), style = Sb.type.title, color = Sb.colors.text) }
            }
        },
    ) { DatePicker(state, showModeToggle = false, title = null, colors = DatePickerDefaults.colors(containerColor = Sb.colors.raised)) }
}

/** A date as a field that opens the calendar. */
@Composable
fun DayField(day: LocalDate?, onPick: (LocalDate?) -> Unit, label: String, modifier: Modifier = Modifier, clearable: Boolean = false, error: String? = null) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier) {
        SbField(
            day?.let { Dates.medium(it) }.orEmpty(), {}, label, readOnly = true, error = error, placeholder = t("app.noDate"),
            trailing = { Icon(Lucide.Calendar, null, Modifier.size(18.dp), tint = Sb.colors.muted) },
        )
        Box(Modifier.matchParentSize().tap(label = label) { open = true })
    }
    if (open) DayDialog(day, { open = false }, clearable, onPick)
}

/** A choice from a list, shown as a field. */
@Composable
fun <T> SelectField(value: T, options: List<Pair<T, String>>, onSelect: (T) -> Unit, label: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        SbField(
            options.firstOrNull { it.first == value }?.second.orEmpty(), {}, label, readOnly = true, enabled = enabled,
            trailing = { Icon(com.composables.icons.lucide.Lucide.ChevronDown, null, Modifier.size(18.dp), tint = Sb.colors.muted) },
        )
        Box(Modifier.matchParentSize().tap(enabled = enabled, label = label) { open = true })
        SbMenu(open, { open = false }, options.map { (option, text) -> MenuItem(text, selected = option == value) { onSelect(option) } })
    }
}

/** Ways to get a file into the app. */
@Stable
class FilePicker internal constructor(
    val photo: () -> Unit,
    val camera: () -> Unit,
    /** Opens the file browser for these mime types. */
    val file: (Array<String>) -> Unit,
)

/**
 * Lets the user pick or take something. The result is a copy inside the app, ready for `Change.file`, so it also
 * works without a connection.
 */
@Composable
fun rememberFilePicker(maxSide: Int? = 2048, onPicked: suspend (LocalFile) -> Unit): FilePicker {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    var target by rememberSaveable { mutableStateOf<Uri?>(null) }
    val take: (Uri?) -> Unit = { uri ->
        if (uri != null) scope.launch {
            try {
                picked(core.files.take(uri, maxSide))
            } catch (error: ApiException) {
                notices.error(error.message.orEmpty())
            }
        }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), take)
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), take)
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { done -> if (done) take(target) }
    return remember(photos, documents, camera) {
        FilePicker(
            photo = { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            camera = {
                val uri = core.files.cameraTarget()
                target = uri
                runCatching { camera.launch(uri) }.onFailure { notices.error(t("app.noCamera")) }
            },
            file = { types -> runCatching { documents.launch(types) }.onFailure { notices.error(t("app.noApp")) } },
        )
    }
}

/** Asks where a file should come from. */
@Composable
fun FileSourceSheet(picker: FilePicker, onClose: () -> Unit, documents: Array<String>? = null) {
    SbSheet(onClose, title = t("app.addFile")) { close ->
        @Composable
        fun choice(text: String, icon: ImageVector, pick: () -> Unit) = SbRow(
            text, leading = { Icon(icon, null, Modifier.size(22.dp), tint = Sb.colors.muted) },
            onClick = {
                pick()
                close()
            },
        )
        Column {
            choice(t("app.takePhoto"), Lucide.Camera, picker.camera)
            choice(t("app.pickPhoto"), Lucide.Image, picker.photo)
            if (documents != null) choice(t("app.pickFile"), Lucide.File) { picker.file(documents) }
        }
    }
}
