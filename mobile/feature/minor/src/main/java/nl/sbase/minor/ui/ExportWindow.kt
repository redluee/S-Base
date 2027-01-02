package nl.sbase.minor.ui

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.error
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.TriangleAlert
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.minor.ExportIssue
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.SprintFull
import nl.sbase.minor.SprintTab
import nl.sbase.minor.export.EXCEL_FEEDBACK
import nl.sbase.minor.export.EXCEL_STORIES
import nl.sbase.minor.export.ExportFormat
import nl.sbase.minor.export.export
import nl.sbase.minor.exportIssues

/**
 * Says what is missing, makes the file and hands it over. The logbook of more sprints only warns for Excel, which has
 * to be complete; a single sprint warns for the PDF too. [onFix] goes to the tab where something is missing.
 */
@Composable
internal fun ExportWindow(
    sprints: List<SprintFull>,
    format: ExportFormat,
    name: String?,
    onClose: () -> Unit,
    title: String,
    onFix: (Long, SprintTab) -> Unit,
    onBusy: (Boolean) -> Unit = {},
) {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val settings by rememberDoc(MinorDocs.settings)
    val isSingle = name == null
    val issues = remember(sprints) { sprints.associateWith { exportIssues(it) }.filterValues { it.isNotEmpty() } }
    val isFull = format == ExportFormat.Excel && sprints.any { it.stories.size > EXCEL_STORIES || it.feedback.size > EXCEL_FEEDBACK }
    val warns = format == ExportFormat.Excel || (isSingle && format == ExportFormat.Pdf)
    var agreed by remember { mutableStateOf(!warns || (issues.isEmpty() && !isFull)) }
    var made by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(agreed) {
        if (!agreed) return@LaunchedEffect
        onBusy(true)
        try {
            made = export(core, format, sprints, settings.data, name.orEmpty())
        } catch (_: IOException) {
            notices.error(t("minor.exportFailed"))
            onClose()
        }
        onBusy(false)
    }
    val file = made
    if (file != null) return Ready(format, file, onClose)
    if (!agreed) Warnings(sprints, issues, isFull, isSingle, title, onClose, { sprint, tab -> onClose(); onFix(sprint, tab) }) { agreed = true }
}

@Composable
private fun Warnings(
    sprints: List<SprintFull>,
    issues: Map<SprintFull, List<ExportIssue>>,
    isFull: Boolean,
    isSingle: Boolean,
    title: String,
    onClose: () -> Unit,
    onFix: (Long, SprintTab) -> Unit,
    onMake: () -> Unit,
) {
    val ink = LocalInk.current
    Window(
        onClose, title, Lucide.TriangleAlert, ink.amber400, width = if (isSingle) 512.dp else 576.dp, padding = 24.dp, fixed = true,
        footer = {
            val first = issues.values.firstOrNull()?.firstOrNull()
            if (isSingle && first != null) Push(t("Sprint bewerken"), { onFix(sprints.first().id, first.tab) }, Modifier.fillMaxWidth(), Look.Brand)
            if (isSingle) Push(t("Negeren en downloaden"), onMake, Modifier.fillMaxWidth()) else {
                Push(t("Annuleren"), onClose, Modifier.fillMaxWidth())
                Push(t("Negeren en downloaden"), onMake, Modifier.fillMaxWidth(), Look.Brand)
            }
        },
    ) {
        Text(
            t(if (isSingle) "De volgende aandachtspunten zijn gevonden voor deze sprint:" else "Bij één of meerdere geselecteerde sprints zijn onderdelen nog niet volledig afgerond volgens de specificaties:"),
            style = type(12, line = 19.5), color = ink.zinc300,
        )
        for ((sprint, list) in issues) Well(padding = 12.dp) {
            if (!isSingle) Row(Modifier.padding(bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
                Text("[${sprint.sprintNumber}]", style = mono(12, 700), color = ink.zinc400)
                Text(sprintName(sprint.head), style = type(12, 700), color = ink.zinc200)
            }
            for (issue in list) Row(
                Modifier.fillMaxWidth().tap(label = t(issue.tab.text), shape = Small) { onFix(sprint.id, issue.tab) }.heightIn(min = 36.dp), Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                Text("•", style = type(12), color = ink.amber400)
                Text(t(issue.text), Modifier.weight(1f), style = type(12), color = if (isSingle) ink.zinc300 else ink.zinc400)
                Icon(Lucide.ChevronRight, null, Modifier.size(14.dp), tint = ink.zinc500)
            }
        }
        if (isFull) Warning(null) { Text(t("minor.excelRoom", "stories" to EXCEL_STORIES, "feedback" to EXCEL_FEEDBACK), style = type(12)) }
    }
}

@Composable
private fun Ready(format: ExportFormat, file: File, onClose: () -> Unit) {
    val core = LocalCore.current
    val context = LocalContext.current
    val notices = LocalNotices.current
    val ink = LocalInk.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) { uri: Uri? ->
        if (uri != null) core.scope.launch {
            val done = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> file.inputStream().use { it.copyTo(out) } } }.isSuccess
            }
            if (done) notices.say(t("minor.saved")) else notices.error(t("minor.exportFailed"))
            if (done) onClose()
        }
    }
    Window(onClose, t("minor.exportReady"), Lucide.CircleCheck, width = 448.dp) {
        Well(padding = 14.dp, gap = 2.dp) {
            Text(file.name, style = type(12, 600), color = ink.white)
            Text(Formatter.formatShortFileSize(context, file.length()), style = mono(11), color = ink.zinc400)
        }
        Push(t("app.share"), { core.files.share(context, file, format.mime) }, Modifier.fillMaxWidth(), Look.Brand, Lucide.Share2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Push(t("minor.open"), { if (!core.files.open(context, file, format.mime)) notices.error(t("app.noApp")) }, Modifier.weight(1f), icon = Lucide.ExternalLink)
            Push(t("minor.saveAs"), { runCatching { save.launch(file.name) }.onFailure { notices.error(t("app.noApp")) } }, Modifier.weight(1f), icon = Lucide.Download)
        }
    }
}
