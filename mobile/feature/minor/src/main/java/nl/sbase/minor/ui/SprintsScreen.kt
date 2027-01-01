package nl.sbase.minor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarRange
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.FileInput
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.Trash2
import java.time.LocalDate
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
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

    SbScreen(
        t("Sprintbeheer"),
        actions = { SbIconButton(Lucide.FileInput, t("Sprint Importeren (JSON)"), { importing = true }) },
        fab = { SbFab(Lucide.Plus, t("Nieuwe Sprint"), { adding = true }, color = Violet) },
    ) { padding ->
        PullRefresh(state.refreshing && !state.isLoading, { actions.refresh(MinorDocs.sprints) }) {
            Loaded(state, { actions.refresh(MinorDocs.sprints) }) { all ->
                val shown = all.filter { filter == null || it.status == filter }.reversed()
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, padding.calculateBottomPadding()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item("filters") {
                        ChipRow(padding = PaddingValues(0.dp)) {
                            SbChip("${t("Alle")} ${all.size}", filter == null, { filter = null }, color = Violet)
                            for (status in listOf(SprintStatus.Active, SprintStatus.Planned, SprintStatus.Completed)) SbChip(
                                "${t("minor.sprintStatus.${status.key}")} ${all.count { it.status == status }}", filter == status,
                                { filter = if (filter == status) null else status }, color = Violet,
                            )
                        }
                    }
                    if (shown.isEmpty()) item("empty") {
                        EmptyState(
                            if (all.isEmpty()) t("Nog geen sprints aangemaakt. Maak je eerste sprint aan.") else t("Geen sprints gevonden voor dit filter."),
                            icon = Lucide.CalendarRange,
                        ) { SbButton(t("Maak een nieuwe sprint aan"), { adding = true }, kind = ButtonKind.Primary) }
                    }
                    items(shown, { it.id }, { "sprint" }) { sprint ->
                        SprintCard(
                            sprint, Modifier.animateItem(), onEdit = { editing = sprint.id },
                            onCopy = details[sprint.id]?.let { detail -> { minor.copy(pretty(sprintJson(detail))) } },
                        )
                    }
                }
            }
        }
    }
    if (adding) SprintForm(null, { adding = false }) { navigate("/minor/sprints/$it") }
    if (importing) SprintImportSheet({ importing = false }) { navigate("/minor/sprints/$it") }
    state.data?.firstOrNull { it.id == editing }?.let { SprintForm(it, { editing = null }) }
}

@Composable
private fun SprintCard(sprint: Sprint, modifier: Modifier, onEdit: () -> Unit, onCopy: (() -> Unit)?) {
    val navigate = LocalNavigate.current
    SbCard(modifier, onClick = { navigate("/minor/sprints/${sprint.id}") }, onLongPress = onEdit, padding = PaddingValues(start = 16.dp, top = 12.dp, bottom = 14.dp, end = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sprint.sprintNumber, Modifier.padding(end = 14.dp), style = Sb.type.figure, color = Violet, maxLines = 1)
            Column(Modifier.weight(1f)) {
                Text(sprintName(sprint), style = Sb.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    period(sprint) + if (sprint.extendedDays > 0) " (+${sprint.extendedDays}d)" else "", style = Sb.type.small, color = Sb.colors.muted,
                )
                Text("Show & Grow ${day(sprint.showAndGrowDate)}", style = Sb.type.small, color = Sb.colors.muted)
            }
            SprintPill(sprint.status)
            OverflowMenu(
                listOf(
                    MenuItem(t("Presentatie"), Lucide.Presentation) { navigate("/minor/sprints/${sprint.id}/present") },
                    MenuItem(t("Sprint Bewerken"), Lucide.Pencil, onClick = onEdit),
                    MenuItem(t("Sprint kopiëren naar klembord"), Lucide.Copy, enabled = onCopy != null) { onCopy?.invoke() },
                ),
            )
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

    SbSheet(onClose, title = if (sprint == null) t("Nieuwe Sprint Aanmaken") else t("Sprint Bewerken"), unsaved = dirty) { close ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SbField(
                number, { number = it.take(20) }, t("Sprintnummer"), Modifier.weight(1f), placeholder = t("bijv. 1 of 2b"),
                keyboard = KeyboardOptions(imeAction = ImeAction.Next),
            )
            SbField(
                days, { days = it.filter(Char::isDigit).take(3) }, t("Sprintlengte (dagen)"), Modifier.weight(1f),
                error = if (dates == null) t("minor.invalidDuration", "days" to 365) else null,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            )
        }
        ChipRow(padding = PaddingValues(0.dp)) {
            for (weeks in 1..4) SbChip(t(if (weeks == 1) "minor.week" else "minor.weeks", "count" to weeks), days == "${weeks * 7}", { days = "${weeks * 7}" }, color = Violet)
        }
        DayField(start, { if (it != null) start = it }, t("Startdatum"), Modifier.fillMaxWidth())
        if (dates != null) Notice(Violet) {
            Fact(t("Berekende Einddatum"), day(dates.endDate))
            Fact(t("Show & Grow Datum (woensdag)"), day(dates.showAndGrowDate))
            Fact(t("Automatische Status"), t("minor.sprintStatus.${sprintStatus(dates.startDate, dates.endDate).key}"))
            if (dates.extendedDays > 0) Text(
                t("minor.longer", "days" to dates.extendedDays) + dates.extensionReason?.let { " ($it)" }.orEmpty(),
                style = Sb.type.small, color = Sb.colors.warning,
            )
        }
        SbButton(if (sprint == null) t("Sprint toevoegen") else t("app.save"), onClick = {
            val made = dates ?: return@SbButton
            val clean = number.trim().ifEmpty { firstNumber }
            val next = Sprint(
                sprint?.id ?: 0, clean, sprint?.name?.ifBlank { null } ?: "Sprint $clean", iso(start), made.endDate, made.durationDays,
                made.showAndGrowDate, made.extendedDays, made.extensionReason, sprintStatus(made.startDate, made.endDate),
            )
            val change = if (sprint == null) MinorChanges.createSprint(next) else MinorChanges.updateSprint(next)
            minor.submit(change)
            close()
            change.newId?.let(onMade)
        }, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = dates != null)
        if (sprint != null) SbButton(t("Sprint verwijderen"), {
            confirm(t("Sprint verwijderen"), t("minor.sprintDeleteText")) {
                minor.submit(MinorChanges.deleteSprint(sprint))
                onClose()
                onDeleted()
            }
        }, Modifier.fillMaxWidth(), ButtonKind.Danger, Lucide.Trash2)
    }
}

@Composable
private fun Fact(label: String, value: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(label, Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted)
    Text(value, style = Sb.type.label)
}
