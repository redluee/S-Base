package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.FileCode
import com.composables.icons.lucide.FilePen
import com.composables.icons.lucide.FileSpreadsheet
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquareCheckBig
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.minor.Feedback
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Sprint
import nl.sbase.minor.export.ExportFormat
import nl.sbase.minor.export.logbookName

@Composable
fun ExportScreen() {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val state by rememberDoc(MinorDocs.sprints)
    val settings by rememberDoc(MinorDocs.settings)
    val sprints = state.data.orEmpty()
    val details = rememberDetails(sprints)
    var without by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var typed by rememberSaveable { mutableStateOf<String?>(null) }
    var format by rememberSaveable { mutableStateOf<ExportFormat?>(null) }
    var busy by remember { mutableStateOf(false) }
    val name = typed ?: logbookName(core.session.account?.username, settings.data?.lastName)
    val chosen = sprints.filter { it.id !in without }
    val ready = chosen.mapNotNull { details[it.id] }

    MinorPage(t("Verzamelexport Portfolio"), Place.Export, state.refreshing && !state.isLoading, { actions.refresh(MinorDocs.sprints) }) {
        block("lead", 32.dp) { Lead(t("Genereer met één klik een compleet verzamelbestand van alle gewenste sprints voor je eindbeoordeling.")) }
        block("name", 32.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Heading(t("Bestandsnaam"), icon = Lucide.FilePen, size = 16)
                Field(
                    name, { typed = it }, t("Bestandsnaam zonder extensie"), placeholder = t("Bestandsnaam zonder extensie"), showLabel = false, radius = 12.dp,
                    fill = LocalInk.current.zinc900.copy(alpha = 0.8f),
                    hint = t("Deze naam wordt gebruikt voor het gedownloade bestand (de extensie wordt automatisch toegevoegd)."),
                    keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                )
            }
        }
        for (option in ExportFormat.entries) block("format:${option.name}", if (option == ExportFormat.Pdf) 32.dp else 16.dp) {
            FormatCard(option, ready.isNotEmpty() && !busy, busy && format == option) { format = option }
        }
        if (ready.size < chosen.size) block("waiting", 12.dp) { Text(t("minor.notAllOnPhone"), style = type(12), color = LocalInk.current.amber400) }
        block("choose", 32.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Heading("${t("Selecteer Sprints")} (${chosen.size}/${sprints.size})", Modifier.weight(1f), Lucide.Layers, 16)
                if (sprints.isNotEmpty()) More(
                    t(if (chosen.size == sprints.size) "Niets selecteren" else "Alles selecteren"),
                    { without = if (chosen.size == sprints.size) sprints.map { it.id } else emptyList() }, arrow = false,
                )
            }
        }
        if (sprints.isEmpty() && !state.isLoading) block("none", 12.dp) { NoRows(t("Geen sprints beschikbaar om te exporteren.")) }
        blocks(sprints, { it.id }, 0.dp, 12.dp, "sprint") { index, sprint ->
            Choose(sprint, sprint.id !in without, Modifier.slice(index == 0, index == sprints.lastIndex)) { on -> without = if (on) without - sprint.id else without + sprint.id }
        }
    }
    format?.let { wanted ->
        ExportWindow(ready, wanted, name, { format = null; busy = false }, t("Aandachtspunten voor Excel export"), { sprint, tab -> navigate("/minor/sprints/$sprint?tab=${tab.ordinal}") }, { busy = it })
    }
}

@Composable
private fun FormatCard(format: ExportFormat, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val ink = LocalInk.current
    val (icon, color, tint) = when (format) {
        ExportFormat.Pdf -> Triple(Lucide.FileText, ink.red400, Tw.red500)
        ExportFormat.Excel -> Triple(Lucide.FileSpreadsheet, ink.emerald400, Tw.emerald500)
        ExportFormat.Json -> Triple(Lucide.FileCode, ink.brand, ink.brand)
    }
    Panel(padding = PaddingValues(24.dp), gap = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(40.dp).background(tint.copy(alpha = 0.1f), Inner).border(1.dp, tint.copy(alpha = 0.2f), Inner), Alignment.Center) {
                Icon(icon, null, Modifier.size(20.dp), tint = color)
            }
            Heading(t(when (format) {
                ExportFormat.Pdf -> "Verzamel PDF Document"
                ExportFormat.Excel -> "Integraal Sprint Logboek (Excel)"
                ExportFormat.Json -> "JSON Portfolio Archief"
            }), size = 16)
            Text(t(when (format) {
                ExportFormat.Pdf -> "Bundelt alle geselecteerde sprints in één doorlopend PDF-document. Elke sprint start op een eigen pagina en bevat de 4 vereiste secties (Planning, Feedback, Zelfevaluatie, Reflectie)."
                ExportFormat.Excel -> "Genereert het officiële beoordelingsdocument (Dashboard met voortgangsmatrix, Logboek voor Sprints 1 t/m 8 met alle 4 secties, en Lijsten met drop-downs)."
                ExportFormat.Json -> "Exporteert alle geselecteerde sprints als gestructureerde JSON-data. Ideaal voor back-ups, data-overdracht of herimport naar een ander profiel."
            }), style = type(12, line = 19.5), color = ink.zinc400)
        }
        Push(
            t(if (busy) "${format.title} genereren..." else "Download ${format.title}"), onClick, Modifier.fillMaxWidth(), if (format == ExportFormat.Pdf) Look.Brand else Look.Grey,
            Lucide.Download, enabled = enabled, iconTint = if (format == ExportFormat.Pdf) null else ink.zinc400, iconSize = 16.dp, radius = 12.dp,
        )
    }
}

@Composable
private fun Choose(sprint: Sprint, isOn: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val ink = LocalInk.current
    val haptics = rememberHaptics()
    Row(
        modifier.tap(shape = RectangleShape, role = Role.Checkbox, scale = 1f) { haptics.tick(); onChange(!isOn) }
            .semantics { toggleableState = if (isOn) ToggleableState.On else ToggleableState.Off }.padding(16.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Icon(if (isOn) Lucide.SquareCheckBig else Lucide.Square, null, Modifier.size(16.dp), tint = (if (isOn) ink.brand else ink.zinc600).eased())
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("[${sprint.sprintNumber}]", style = mono(12, 700), color = ink.zinc400)
                Text(sprintName(sprint), style = type(12, 700), color = ink.white, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                "${sprint.startDate} t/m ${sprint.endDate} · Show & Grow: ${sprint.showAndGrowDate}", Modifier.padding(top = 2.dp), style = type(11), color = ink.zinc400,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        SprintBadge(sprint.status)
    }
}
