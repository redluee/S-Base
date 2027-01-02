package nl.sbase.minor.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.error
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pen
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.minor.DEFAULT_SPRINT_DAYS
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Sprint
import nl.sbase.minor.SprintInfo
import nl.sbase.minor.SprintStatus
import nl.sbase.minor.defaultStart
import nl.sbase.minor.iso
import nl.sbase.minor.nextSprintNumber
import nl.sbase.minor.pretty
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.sprintDates
import nl.sbase.minor.sprintJson
import nl.sbase.minor.sprintStatus

@Composable
fun SprintsScreen() {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val minor = rememberMinorActions()
    val state by rememberDoc(MinorDocs.sprints)
    val details = rememberDetails(state.data.orEmpty())
    var filter by rememberSaveable { mutableStateOf<SprintStatus?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var importing by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val all = state.data
    val shown = all.orEmpty().filter { filter == null || it.status == filter }

    MinorPage(t("Sprintbeheer"), Place.Sprints, state.refreshing && !state.isLoading, { actions.refresh(MinorDocs.sprints) }) {
        block("lead") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Lead(t("Beheer je sprints, Show & Grow data en automatische vakantieverlengingen."))
                Flow(gap = 8.dp) {
                    Push(null, { importing = true }, icon = Lucide.Download, label = t("Sprint Importeren"))
                    Push(null, { adding = true }, look = Look.Brand, icon = Lucide.Plus, label = t("Nieuwe Sprint"), iconSize = 16.dp)
                }
            }
        }
        block("filters", wide = true) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                    for (status in listOf(null, SprintStatus.Active, SprintStatus.Planned, SprintStatus.Completed)) Choice(
                        if (status == null) t("Alle") else t("minor.sprintStatus.${status.key}"), filter == status, { filter = status },
                    )
                }
                Line(color = LocalInk.current.edge)
            }
        }
        if (all == null) block("wait", wide = true) { Waiting(state) { actions.refresh(MinorDocs.sprints) } }
        else if (shown.isEmpty()) block("empty") {
            Nothing(t(if (all.isEmpty()) "Nog geen sprints aangemaakt. Maak je eerste sprint aan." else "Geen sprints gevonden voor dit filter."), Lucide.Layers) {
                Push(t("Maak een nieuwe sprint aan"), { adding = true })
            }
        }
        blocks(shown, { it.id }, 12.dp, 24.dp, "sprint") { _, sprint ->
            SprintCard(sprint, { editing = sprint.id }, details[sprint.id]?.let { detail -> { minor.copy(pretty(sprintJson(detail))) } })
        }
    }
    if (adding) SprintForm(null, { adding = false }) { navigate("/minor/sprints/$it") }
    if (importing) SprintImport({ importing = false }) { navigate("/minor/sprints/$it") }
    all?.firstOrNull { it.id == editing }?.let { SprintForm(it, { editing = null }) }
}

/** What stands where the data comes: blocks that wait, or what went wrong. */
@Composable
internal fun Waiting(state: DocState<*>, onRetry: () -> Unit) =
    if (state.error != null && !state.refreshing) FailureState(state.error, onRetry) else ListSkeleton()

@Composable
private fun SprintCard(sprint: Sprint, onEdit: () -> Unit, onCopy: (() -> Unit)?) {
    val navigate = LocalNavigate.current
    val ink = LocalInk.current
    val open = { navigate("/minor/sprints/${sprint.id}") }
    Panel(onClick = open) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            NumberTile(sprint.sprintNumber, 40, ink.white)
            Column(Modifier.weight(1f)) {
                Flow(gap = 8.dp, row = 2.dp) {
                    Text(sprintName(sprint), style = type(16, 700), color = ink.white)
                    SprintBadge(sprint.status)
                }
                Text("${sprint.startDate} → ${sprint.endDate}", Modifier.padding(top = 2.dp), style = mono(12), color = ink.zinc400)
            }
        }
        Line(Modifier.padding(top = 12.dp, bottom = 10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Flow(Modifier.weight(1f), 12.dp, 4.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.Clock, null, Modifier.size(14.dp), tint = ink.brand)
                    Text(buildAnnotatedString {
                        append("Show & Grow: ")
                        withStyle(SpanStyle(color = ink.zinc200, fontWeight = FontWeight.Bold)) { append(sprint.showAndGrowDate) }
                    }, style = type(12), color = ink.zinc400)
                }
                if (sprint.extendedDays > 0) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.Calendar, null, Modifier.size(14.dp), tint = ink.emerald400)
                    Text("+${sprint.extendedDays}d", style = type(12), color = ink.emerald400)
                }
            }
            CopyButton(t("Sprint kopiëren naar klembord"), onCopy != null) { onCopy?.invoke() }
            Glyph(Lucide.Pen, t("Sprint Bewerken"), onEdit)
            Icon(Lucide.ChevronRight, null, Modifier.size(20.dp), tint = ink.zinc500)
        }
    }
}

/** Makes or changes a sprint; what follows from the dates shows while typing. [onMade] gets the id of a new one. */
@Composable
internal fun SprintForm(sprint: SprintInfo?, onClose: () -> Unit, onDeleted: () -> Unit = {}, onMade: (Long) -> Unit = {}) {
    val minor = rememberMinorActions()
    val confirm = rememberConfirm()
    val sprints by rememberDoc(MinorDocs.sprints)
    val vacations by rememberDoc(MinorDocs.vacations)
    val others = sprints.data.orEmpty()
    val firstNumber = sprint?.sprintNumber ?: nextSprintNumber(others).toString()
    val firstStart = sprint?.startDate?.let(Dates::day) ?: defaultStart(others)
    val firstDays = (sprint?.durationDays ?: DEFAULT_SPRINT_DAYS).toString()
    var number by rememberSaveable { mutableStateOf(firstNumber) }
    var start: LocalDate by rememberSaveable { mutableStateOf(firstStart) }
    var days by rememberSaveable { mutableStateOf(firstDays) }
    val dates = days.toIntOrNull()?.let { sprintDates(start, it, vacations.data.orEmpty()) }
    val dirty = number != firstNumber || start != firstStart || days != firstDays

    val ink = LocalInk.current
    fun save() {
        val made = dates ?: return
        val clean = number.trim().ifEmpty { firstNumber }
        val next = Sprint(
            sprint?.id ?: 0, clean, sprint?.name?.ifBlank { null } ?: "Sprint $clean", iso(start), made.endDate, made.durationDays,
            made.showAndGrowDate, made.extendedDays, made.extensionReason, sprintStatus(made.startDate, made.endDate),
        )
        val change = if (sprint == null) MinorChanges.createSprint(next) else MinorChanges.updateSprint(next)
        minor.submit(change)
        onClose()
        change.newId?.let(onMade)
    }
    Window(
        onClose, t(if (sprint == null) "Nieuwe Sprint Aanmaken" else "Sprint Bewerken"), Lucide.Sparkles, unsaved = dirty, width = 512.dp, size = 18,
        footer = {
            FormButtons(onClose, t("Opslaan"), ::save, null, dates != null) {
                if (sprint != null) Push(t("Verwijderen"), {
                    confirm(t("Sprint verwijderen"), t("minor.sprintDeleteText")) {
                        minor.submit(MinorChanges.deleteSprint(sprint))
                        onClose()
                        onDeleted()
                    }
                }, look = Look.Red, icon = Lucide.Trash2, padding = 12.dp)
            }
        },
    ) {
        Field(
            number, { number = it.take(20) }, t("Sprintnummer"), placeholder = t("bijv. 1 of 2b"), isMono = true,
            keyboard = KeyboardOptions(imeAction = ImeAction.Next),
        )
        Day(start, { start = it }, t("Startdatum"))
        Field(
            days, { days = it.filter(Char::isDigit).take(3) }, t("Sprintlengte (dagen)"), isMono = true,
            error = if (dates == null) t("minor.invalidDuration", "days" to 365) else null,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        )
        if (dates != null) Panel(padding = PaddingValues(14.dp), shape = Inner, fill = ink.zinc950.copy(alpha = 0.8f), gap = 8.dp) {
            Fact(t("Berekende Einddatum")) { Text(dates.endDate, style = mono(12, 700), color = ink.white) }
            Fact(t("Show & Grow Datum (woensdag)")) { Text(dates.showAndGrowDate, style = mono(12, 700), color = ink.brand) }
            Line()
            Fact(t("Automatische Status")) { SprintBadge(sprintStatus(dates.startDate, dates.endDate)) }
            if (dates.extendedDays > 0) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Calendar, null, Modifier.size(12.dp), tint = ink.emerald400)
                Text(extended(dates.extendedDays, dates.extensionReason), style = type(11), color = ink.emerald400)
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: @Composable () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Text("$label:", Modifier.weight(1f), style = type(12), color = LocalInk.current.zinc400)
    value()
}
