package nl.sbase.minecraft.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import java.io.File
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.userMessage
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap
import nl.sbase.minecraft.Folder
import nl.sbase.minecraft.McFile
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.fileSize
import nl.sbase.minecraft.isUploadable

private data class Progress(val name: String, val index: Int, val total: Int, val part: Float)

/** Lets the user pick several files at once and copies them into the app, so they can be sent. Other types are refused. */
@Composable
internal fun rememberPicker(onPicked: suspend (List<LocalFile>) -> Unit): () -> Unit {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val actions = rememberActions()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        val (fitting, others) = uris.partition { isUploadable(core.files.nameOf(it).orEmpty()) }
        if (others.isNotEmpty()) notices.error(t("minecraft.invalidFileExtension"))
        if (fitting.isNotEmpty()) actions.live { onPicked(fitting.map { core.files.take(it, maxSide = null) }) }
    }
    return { runCatching { launcher.launch(arrayOf("*/*")) }.onFailure { notices.error(t("app.noApp")) } }
}

@Composable
fun FilesScreen(slug: String) {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val api = rememberApi()
    val online = rememberOnline()
    var folder by rememberSaveable { mutableStateOf(Folder.Mods) }
    val doc = MinecraftDocs.files(slug, folder)
    val files by rememberDoc(doc)
    var progress by remember { mutableStateOf<Progress?>(null) }
    var picked by remember { mutableStateOf<List<LocalFile>>(emptyList()) }

    fun upload(chosen: List<LocalFile>) {
        if (chosen.isEmpty()) return notices.say(t("No new files to upload."))
        val target = folder
        actions.live({ progress = null }) {
            val failed = mutableListOf<String>()
            chosen.forEachIndexed { index, file ->
                progress = Progress(file.name, index + 1, chosen.size, 0f)
                try {
                    api.upload("servers/$slug", target, file) { progress = Progress(file.name, index + 1, chosen.size, it) }
                } catch (error: ApiException) {
                    failed += "${file.name}: ${error.userMessage()}"
                    api.forget(file)
                }
            }
            if (failed.isNotEmpty()) notices.error("${t("Uploaded")} ${chosen.size - failed.size}/${chosen.size}. " + failed.joinToString(", "))
            else notices.say(t("minecraft.app.uploaded", "count" to chosen.size))
        }
    }
    val existing = files.data.orEmpty().map { it.name.lowercase() }.toSet()
    val pick = rememberPicker { chosen -> if (chosen.any { it.name.lowercase() in existing }) picked = chosen else upload(chosen) }
    fun remove(file: McFile) = confirm(t("minecraft.app.deleteFile", "name" to file.name)) { actions.live { api.deleteFile(slug, folder, file.name) } }

    SbScreen(t("File Manager")) { room ->
        PullRefresh(files.refreshing, { actions.refresh(doc) }) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(top = 16.dp, bottom = room.calculateBottomPadding())) {
                item("head") {
                    Column(Modifier.padding(bottom = 24.dp), Arrangement.spacedBy(24.dp)) {
                        Text(slug, style = Sb.type.text, color = Tw.zinc400)
                        FolderTabs(folder) { folder = it }
                        LastKnown(files)
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            McButton(
                                progress?.let { "${t("Uploading files...")} (${it.index}/${it.total})" } ?: t("Upload files"), pick,
                                look = Look.Raised, icon = Lucide.Upload, enabled = online, busy = progress != null,
                            )
                            progress?.let {
                                Text(it.name, style = Sb.type.small, color = Tw.zinc400, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                ProgressBar(it.part)
                            }
                            CopyRow(slug, folder, online)
                        }
                    }
                }
                item("table") {
                    Box(Modifier.slice(first = true, last = false).fillMaxWidth().background(Tw.zinc950.copy(alpha = 0.5f)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(t("Name"), style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold), color = Tw.zinc400)
                    }
                }
                val rows = files.data
                if (rows.isNullOrEmpty()) item("empty") {
                    Column(Modifier.slice(first = false, last = true).fillMaxWidth().padding(48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                        when {
                            rows != null -> Text(t("No files yet."), style = Sb.type.text, color = Tw.zinc500)
                            files.isLoading -> Spin(20.dp, Tw.zinc500)
                            else -> FailureState(files.error, { actions.refresh(doc) })
                        }
                    }
                }
                itemsIndexed(rows.orEmpty(), { _, file -> file.name }) { index, file ->
                    SwipeRow(
                        Modifier.animateItem().slice(first = false, last = index == rows!!.lastIndex),
                        toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("Delete"), leaves = false) { remove(file) }.takeIf { online },
                    ) { FileRow(file, index > 0, online) { remove(file) } }
                }
            }
        }
    }
    if (picked.isNotEmpty()) DuplicateDialog(
        picked.filter { it.name.lowercase() in existing }, { picked.forEach(api::forget); picked = emptyList() },
        onSkip = {
            val (double, fresh) = picked.partition { it.name.lowercase() in existing }
            double.forEach(api::forget)
            picked = emptyList()
            upload(fresh)
        },
        onReplace = {
            val all = picked
            picked = emptyList()
            upload(all)
        },
    )
}

/** A part of one card whose rows are made one by one, with the border of the whole card. */
@Composable
private fun Modifier.slice(first: Boolean, last: Boolean): Modifier {
    val top = if (first) 18.dp else 0.dp
    val bottom = if (last) 18.dp else 0.dp
    return clip(RoundedCornerShape(top, top, bottom, bottom)).background(Tw.zinc900).drawWithContent {
        drawContent()
        val line = 1.dp.toPx()
        val room = 24.dp.toPx()
        val start = if (first) line / 2 else -room
        val end = if (last) size.height - line / 2 else size.height + room
        drawRoundRect(Mc.edge, Offset(line / 2, start), Size(size.width - line, end - start), CornerRadius(17.5.dp.toPx()), Stroke(line))
    }
}

@Composable
private fun FolderTabs(folder: Folder, onPick: (Folder) -> Unit) = Column {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
        for (one in Folder.entries) {
            val chosen = one == folder
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).background(if (chosen) Sb.colors.accent else Tw.zinc900).tap(role = Role.Tab, scale = 1f) { onPick(one) }
                    .semantics { selected = chosen }.heightIn(min = 44.dp).padding(horizontal = 16.dp),
                Alignment.Center,
            ) { Text(one.title, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), color = if (chosen) Tw.zinc950 else Tw.zinc400, maxLines = 1) }
        }
    }
    Line(Mc.edge)
}

@Composable
private fun FileRow(file: McFile, line: Boolean, online: Boolean, onRemove: () -> Unit) = Column(Modifier.background(Tw.zinc900)) {
    if (line) Line()
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(file.name, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Tw.zinc200)
            Text("${fileSize(file.size)} • ${stamp(file.modified)}", style = Sb.type.small, color = Tw.zinc400)
        }
        SbIconButton(Lucide.Trash2, "${t("Delete")}: ${file.name}", onRemove, tint = Tw.red400, enabled = online, size = 44.dp, iconSize = 16.dp)
    }
}

@Composable
private fun DuplicateDialog(double: List<LocalFile>, onClose: () -> Unit, onSkip: () -> Unit, onReplace: () -> Unit) {
    val core = LocalCore.current
    val one = double.size == 1
    McDialog(t(if (one) "Duplicate file detected" else "Duplicate files detected"), onClose) {
        Text(
            t(if (one) "The following file already exists on the server. What would you like to do?" else "The following files already exist on the server. What would you like to do?"),
            style = Sb.type.text, color = Tw.zinc400,
        )
        val shape = RoundedCornerShape(10.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(max = 192.dp).clip(shape).background(Color.Black.copy(alpha = 0.4f)).border(1.dp, Mc.edge, shape).verticalScroll(rememberScrollState()).padding(12.dp),
            Arrangement.spacedBy(6.dp),
        ) {
            for (file in double) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(file.name, Modifier.weight(1f), style = monoText(12), color = Tw.zinc300)
                Text(fileSize(File(core.store.uploads, file.token).length()), style = monoText(12), color = Tw.zinc500)
            }
        }
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Arrangement.spacedBy(8.dp)) {
            SbButton(t("Cancel"), onClose, kind = ButtonKind.Ghost)
            SbButton(t(if (one) "Skip duplicate" else "Skip duplicates"), onSkip, kind = ButtonKind.Outline)
            McButton(t("Replace existing"), onReplace)
        }
    }
}

/** Takes a file from another server, without sending it through the phone. */
@Composable
private fun CopyRow(slug: String, folder: Folder, online: Boolean) {
    val api = rememberApi()
    val actions = rememberActions()
    val servers by rememberDoc(MinecraftDocs.servers)
    val others = servers.data.orEmpty().filter { it.slug != slug }
    var source by remember { mutableStateOf<String?>(null) }
    var name by remember(source, folder) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    if (others.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Choose(source, others.map { it.slug to it.displayName }, { source = it }, t("Copy from server"), Modifier.width(180.dp), online)
        source?.let { from ->
            val files by rememberDoc(MinecraftDocs.files(from, folder))
            val rows = files.data.orEmpty()
            Choose(name, rows.map { it.name to it.name }, { name = it }, if (files.data?.isEmpty() == true) t("No files yet.") else t("Select file"), Modifier.width(200.dp), online && rows.isNotEmpty())
            McButton(t("Copy"), {
                busy = true
                actions.live({ busy = false }) { api.copyFile(slug, folder, from, name!!) }
            }, enabled = online && name != null, busy = busy)
        }
    }
}

/** A choice without a label above it: its [empty] text tells what it is for. */
@Composable
private fun Choose(value: String?, options: List<Pair<String, String>>, onPick: (String) -> Unit, empty: String, modifier: Modifier, enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.5f }.clip(shape).background(Sb.colors.inset).border(1.dp, Sb.colors.field, shape)
                .tap(enabled, empty, Role.DropdownList, scale = 1f) { open = true }.heightIn(min = 44.dp).padding(horizontal = 12.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Text(options.firstOrNull { it.first == value }?.second ?: empty, Modifier.weight(1f), style = Sb.type.text, color = if (value == null) Sb.colors.muted else Sb.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Lucide.ChevronDown, null, Modifier.size(16.dp), tint = Sb.colors.muted.copy(alpha = 0.7f))
        }
        SbMenu(open, { open = false }, options.map { (key, text) -> MenuItem(text, selected = key == value) { onPick(key) } })
    }
}
