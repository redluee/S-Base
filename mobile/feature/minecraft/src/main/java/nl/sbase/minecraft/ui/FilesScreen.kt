package nl.sbase.minecraft.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.FileArchive
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.userMessage
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.SelectField
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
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
    var copying by remember { mutableStateOf(false) }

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

    SbScreen(
        t("File Manager"),
        actions = { SbIconButton(Lucide.Copy, t("Copy from server"), { copying = true }, enabled = online) },
        fab = if (online && progress == null) ({ SbFab(Lucide.Upload, t("Upload files"), pick) }) else null,
    ) { room ->
        Column {
            Segmented(Folder.entries.map { it to it.title }, folder, { folder = it }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            progress?.let { UploadCard(it) }
            PullRefresh(files.refreshing, { actions.refresh(doc) }) {
                Loaded(files, { actions.refresh(doc) }) { rows ->
                    LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = room, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        item("age") { LastKnown(files, Modifier.padding(vertical = 8.dp)) }
                        if (rows.isEmpty()) item("empty") { EmptyState(t("No files yet."), text = t("minecraft.app.fileTypes"), icon = Lucide.FileArchive) }
                        items(rows, { it.name }) { file ->
                            SwipeRow(
                                Modifier.animateItem(),
                                toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("Delete"), leaves = false) { remove(file) }.takeIf { online },
                            ) {
                                SbRow(
                                    file.name, detail = "${fileSize(file.size)} · ${stamp(file.modified)}",
                                    trailing = { SbIconButton(Lucide.Trash2, "${t("Delete")}: ${file.name}", { remove(file) }, tint = Sb.colors.muted, enabled = online, iconSize = 18.dp) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (picked.isNotEmpty()) DuplicateSheet(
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
    if (copying) CopySheet(slug, folder) { copying = false }
}

@Composable
private fun UploadCard(progress: Progress) = SbCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
    Text("${t("Uploading files...")} (${progress.index}/${progress.total})", style = Sb.type.label)
    Text(progress.name, Modifier.padding(bottom = 8.dp), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1)
    ProgressBar(progress.part)
}

@Composable
private fun DuplicateSheet(double: List<LocalFile>, onClose: () -> Unit, onSkip: () -> Unit, onReplace: () -> Unit) {
    val one = double.size == 1
    SbSheet(onClose, title = t(if (one) "Duplicate file detected" else "Duplicate files detected")) {
        Text(
            t(if (one) "The following file already exists on the server. What would you like to do?" else "The following files already exist on the server. What would you like to do?"),
            style = Sb.type.text, color = Sb.colors.subtle,
        )
        Text(double.joinToString("\n") { it.name }, style = Sb.type.label)
        SbButton(t("Replace existing"), onReplace, Modifier.fillMaxWidth(), ButtonKind.Primary)
        SbButton(t(if (one) "Skip duplicate" else "Skip duplicates"), onSkip, Modifier.fillMaxWidth(), ButtonKind.Outline)
    }
}

/** Takes a file from another server, without sending it through the phone. */
@Composable
private fun CopySheet(slug: String, folder: Folder, onClose: () -> Unit) {
    val api = rememberApi()
    val actions = rememberActions()
    val servers by rememberDoc(MinecraftDocs.servers)
    val others = servers.data.orEmpty().filter { it.slug != slug }
    var source by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    SbSheet(onClose, title = t("Copy from server")) {
        if (others.isEmpty()) Text(t("minecraft.app.noOtherServer"), style = Sb.type.text, color = Sb.colors.muted)
        else SelectField(source, others.map { it.slug to it.displayName }, { source = it }, t("minecraft.app.server"))
        source?.let { from ->
            val files by rememberDoc(MinecraftDocs.files(from, folder))
            Column {
                if (files.data?.isEmpty() == true) Text(t("No files yet."), style = Sb.type.text, color = Sb.colors.muted)
                for (file in files.data.orEmpty()) SbRow(file.name, detail = fileSize(file.size), trailing = {
                    SbButton(t("Copy"), {
                        busy = file.name
                        actions.live({ busy = null }) { api.copyFile(slug, folder, from, file.name) }
                    }, icon = Lucide.Copy, compact = true, busy = busy == file.name, enabled = busy == null)
                })
            }
        }
    }
}
