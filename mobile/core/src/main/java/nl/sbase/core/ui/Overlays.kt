package nl.sbase.core.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.File
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t

/**
 * A sheet from the bottom. Put it in the composition only while it is open. With [unsaved] a swipe or a tap outside
 * asks first. Call the `close` that the content gets to slide it away before [onClose] runs.
 */
@Composable
fun SbSheet(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    unsaved: Boolean = false,
    scrolls: Boolean = true,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dirty by rememberUpdatedState(unsaved)
    var asking by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true) { target ->
        val allowed = target != androidx.compose.material3.SheetValue.Hidden || !dirty || leaving
        if (!allowed) asking = true
        allowed
    }
    val close: () -> Unit = {
        if (!leaving) {
            leaving = true
            scope.launch { state.hide() }.invokeOnCompletion { onClose() }
        }
    }
    ModalBottomSheet(
        onDismissRequest = { if (dirty && !leaving) asking = true else onClose() },
        sheetState = state,
        modifier = modifier,
        sheetMaxWidth = 640.dp,
        containerColor = Sb.colors.sheet,
        contentColor = Sb.colors.text,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = androidx.compose.ui.graphics.Color(0xB3000000),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).background(Sb.colors.line, CircleShape)) },
    ) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = Sb.type.heading)
                actions()
                SbIconButton(Lucide.X, t("app.close"), { if (dirty) asking = true else close() })
            }
        }
        Column(
            Modifier.fillMaxWidth().imePadding().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) { content(close) }
    }
    if (asking) {
        SbDialog(
            title = t("app.discardTitle"), text = t("app.discardText"), confirm = t("app.discard"), danger = true,
            onDismiss = { asking = false },
        ) {
            asking = false
            leaving = true
            onClose()
        }
    }
}

@Composable
fun SbDialog(
    title: String,
    confirm: String,
    onDismiss: () -> Unit,
    text: String? = null,
    danger: Boolean = false,
    content: (@Composable () -> Unit)? = null,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sb.colors.raised,
        titleContentColor = Sb.colors.text,
        textContentColor = Sb.colors.subtle,
        title = { Text(title, style = Sb.type.heading) },
        text = if (text == null && content == null) null else ({
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (text != null) Text(text, style = Sb.type.text)
                content?.invoke()
            }
        }),
        confirmButton = {
            TextButton(onConfirm) { Text(confirm, style = Sb.type.title, color = if (danger) Sb.colors.danger else Sb.colors.accent) }
        },
        dismissButton = { TextButton(onDismiss) { Text(t("app.cancel"), style = Sb.type.title, color = Sb.colors.text) } },
    )
}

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

data class MenuItem(val text: String, val icon: ImageVector? = null, val danger: Boolean = false, val enabled: Boolean = true, val onClick: () -> Unit)

/** The ⋮ button with actions behind it. */
@Composable
fun OverflowMenu(items: List<MenuItem>, label: String = t("app.more"), icon: ImageVector = Lucide.EllipsisVertical) {
    var open by remember { mutableStateOf(false) }
    Box {
        SbIconButton(icon, label, { open = true })
        SbMenu(open, { open = false }, items)
    }
}

@Composable
fun SbMenu(open: Boolean, onClose: () -> Unit, items: List<MenuItem>) {
    DropdownMenu(open, onClose, containerColor = Sb.colors.raised, shape = RoundedCornerShape(16.dp)) {
        for (item in items) {
            val color = if (item.danger) Sb.colors.danger else Sb.colors.text
            DropdownMenuItem(
                text = { Text(item.text, style = Sb.type.text, color = color) },
                onClick = {
                    onClose()
                    item.onClick()
                },
                leadingIcon = item.icon?.let { { Icon(it, null, Modifier.size(18.dp), tint = color) } },
                enabled = item.enabled,
                modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 200.dp),
            )
        }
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
            trailing = { Icon(com.composables.icons.lucide.Lucide.EllipsisVertical, null, Modifier.size(18.dp), tint = Sb.colors.muted) },
        )
        Box(Modifier.matchParentSize().tap(enabled = enabled, label = label) { open = true })
        SbMenu(open, { open = false }, options.map { (option, text) -> MenuItem(text) { onSelect(option) } })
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
