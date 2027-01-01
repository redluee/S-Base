package nl.sbase.minor.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.FileCode
import com.composables.icons.lucide.FileSpreadsheet
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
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
import nl.sbase.minor.export.logbookName
import nl.sbase.minor.exportIssues

private fun icon(format: ExportFormat): ImageVector = when (format) {
    ExportFormat.Pdf -> Lucide.FileText
    ExportFormat.Excel -> Lucide.FileSpreadsheet
    ExportFormat.Json -> Lucide.FileCode
}

private fun explain(format: ExportFormat) = t(when (format) {
    ExportFormat.Pdf -> "minor.exportPdf"
    ExportFormat.Excel -> "minor.exportExcel"
    ExportFormat.Json -> "minor.exportJson"
})

@Composable
fun ExportScreen() {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val state by rememberDoc(MinorDocs.sprints)
    val settings by rememberDoc(MinorDocs.settings)
    val sprints = state.data.orEmpty()
    val details = rememberDetails(sprints)
    var without by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var typed by rememberSaveable { mutableStateOf<String?>(null) }
    var format by rememberSaveable { mutableStateOf<ExportFormat?>(null) }
    val name = typed ?: logbookName(core.session.account?.username, settings.data?.lastName)
    val chosen = sprints.filter { it.id !in without }
    val ready = chosen.mapNotNull { details[it.id] }

    SbScreen(t("Verzamelexport Portfolio")) { padding ->
        LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, padding.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("name") {
                SbField(
                    name, { typed = it }, t("Bestandsnaam"), Modifier.fillMaxWidth(), hint = t("minor.extensionHint"),
                    keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                )
            }
            item("formats") {
                Column {
                    for (option in ExportFormat.entries) SbRow(
                        option.title, detail = explain(option), onClick = { if (ready.isNotEmpty()) format = option },
                        leading = { Icon(icon(option), null, Modifier.size(22.dp), tint = Violet) },
                        trailing = { Icon(Lucide.Download, null, Modifier.size(18.dp), tint = if (ready.isEmpty()) Sb.colors.subtle else Sb.colors.text) },
                    )
                    if (ready.size < chosen.size) Text(t("minor.notAllOnPhone"), Modifier.padding(top = 6.dp), style = Sb.type.small, color = Sb.colors.warning)
                }
            }
            item("choose") {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${t("Selecteer Sprints")} (${chosen.size}/${sprints.size})", Modifier.weight(1f), style = Sb.type.title)
                    if (sprints.isNotEmpty()) SbButton(
                        t(if (without.isEmpty()) "Niets selecteren" else "Alles selecteren"), { without = if (without.isEmpty()) sprints.map { it.id } else emptyList() },
                        kind = ButtonKind.Ghost, compact = true,
                    )
                }
            }
            if (sprints.isEmpty() && !state.isLoading) item("none") {
                Text(t("Geen sprints beschikbaar om te exporteren."), style = Sb.type.text, color = Sb.colors.muted)
            }
            items(sprints, { it.id }) { sprint ->
                SbSwitch(
                    "${sprint.sprintNumber}. ${sprintName(sprint)}", sprint.id !in without,
                    { on -> without = if (on) without - sprint.id else without + sprint.id }, detail = period(sprint),
                )
            }
        }
    }
    format?.let { ExportSheet(ready, { format = null }, name, it) { sprint, tab -> navigate("/minor/sprints/$sprint?tab=${tab.ordinal}") } }
}

/** Picks a format, says what is missing, makes the file and hands it over. */
@Composable
internal fun ExportSheet(
    sprints: List<SprintFull>,
    onClose: () -> Unit,
    name: String = "",
    start: ExportFormat? = null,
    onFix: (Long, SprintTab) -> Unit,
) {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    val settings by rememberDoc(MinorDocs.settings)
    val issues = remember(sprints) { sprints.associateWith { exportIssues(it) }.filterValues { it.isNotEmpty() } }
    var asked by remember { mutableStateOf(start) }
    var busy by remember { mutableStateOf(false) }
    var made by remember { mutableStateOf<Pair<ExportFormat, File>?>(null) }
    fun make(format: ExportFormat) {
        busy = true
        scope.launch {
            try {
                made = format to export(core, format, sprints, settings.data, name)
            } catch (_: java.io.IOException) {
                notices.error(t("minor.exportFailed"))
            }
            busy = false
        }
    }
    val result = made
    SbSheet(onClose, title = if (result != null) t("minor.exportReady") else asked?.title?.let { "$it ${t("minor.export")}" } ?: t("Exporteren")) { close ->
        val format = asked
        when {
            result != null -> Ready(result.first, result.second, close)
            format == null -> Column {
                for (option in ExportFormat.entries) SbRow(
                    option.title, detail = explain(option), leading = { Icon(icon(option), null, Modifier.size(22.dp), tint = Violet) },
                    onClick = {
                        asked = option
                        if (option == ExportFormat.Json || issues.isEmpty()) make(option)
                    },
                )
            }
            else -> {
                if (format != ExportFormat.Json) {
                    if (issues.isNotEmpty()) Text(t("minor.exportIssues"), style = Sb.type.small, color = Sb.colors.muted)
                    for ((sprint, list) in issues) Issues(sprint, list, showName = sprints.size > 1) { tab ->
                        close()
                        onFix(sprint.id, tab)
                    }
                    if (format == ExportFormat.Excel && sprints.any { it.stories.size > EXCEL_STORIES || it.feedback.size > EXCEL_FEEDBACK }) Notice(Sb.colors.warning) {
                        Text(t("minor.excelRoom", "stories" to EXCEL_STORIES, "feedback" to EXCEL_FEEDBACK), style = Sb.type.small)
                    }
                }
                SbButton(
                    t(if (issues.isEmpty() || format == ExportFormat.Json) "minor.makeFile" else "Negeren en downloaden"), { make(format) },
                    Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Download, busy = busy, enabled = !busy,
                )
            }
        }
    }
}

@Composable
private fun Issues(sprint: SprintFull, issues: List<ExportIssue>, showName: Boolean, onFix: (SprintTab) -> Unit) = Column {
    if (showName) Text(sprintName(sprint.head), style = Sb.type.label, color = Violet)
    for (issue in issues) Row(
        Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(8.dp)) { onFix(issue.tab) }.heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(t(issue.text), Modifier.weight(1f), style = Sb.type.text)
        Text(t(issue.tab.text), style = Sb.type.small, color = Violet)
    }
}

@Composable
private fun Ready(format: ExportFormat, file: File, close: () -> Unit) {
    val core = LocalCore.current
    val context = LocalContext.current
    val notices = LocalNotices.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) { uri: Uri? ->
        if (uri != null) core.scope.launch {
            val done = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> file.inputStream().use { it.copyTo(out) } } }.isSuccess
            }
            if (done) notices.say(t("minor.saved")) else notices.error(t("minor.exportFailed"))
            if (done) close()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Lucide.CircleCheck, null, Modifier.size(24.dp), tint = Sb.colors.accent)
        Column(Modifier.weight(1f)) {
            Text(file.name, style = Sb.type.label)
            Text(android.text.format.Formatter.formatShortFileSize(context, file.length()), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
    SbButton(t("app.share"), { core.files.share(context, file, format.mime) }, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Share2)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SbButton(t("minor.open"), { if (!core.files.open(context, file, format.mime)) notices.error(t("app.noApp")) }, Modifier.weight(1f), icon = Lucide.ExternalLink)
        SbButton(t("minor.saveAs"), { runCatching { save.launch(file.name) }.onFailure { notices.error(t("app.noApp")) } }, Modifier.weight(1f), icon = Lucide.Download)
    }
}
