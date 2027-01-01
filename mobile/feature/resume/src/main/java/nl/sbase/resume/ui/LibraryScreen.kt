package nl.sbase.resume.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Briefcase
import com.composables.icons.lucide.GraduationCap
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.SelectField
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.resume.Kind
import nl.sbase.resume.LibraryItem
import nl.sbase.resume.MONTHS
import nl.sbase.resume.ResumeChanges
import nl.sbase.resume.ResumeDocs
import nl.sbase.resume.formatPeriod
import nl.sbase.resume.periodProblem

/** All jobs or all studies. A CV shows a choice of these. */
@Composable
fun LibraryScreen(kind: Kind) {
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val haptics = rememberHaptics()
    val doc = ResumeDocs.library(kind)
    val state by rememberDoc(doc)
    var editing by remember { mutableStateOf<LibraryItem?>(null) }
    val add = {
        val year = Dates.today().year
        editing = LibraryItem(Ids.next(), startYear = year, endMonth = 12, endYear = year)
    }
    fun remove(item: LibraryItem) = confirm(t("resume.app.deleteItem", "name" to item.title(kind)), t("resume.app.deleteItemText")) {
        actions.submit(ResumeChanges.removeItem(kind, item))
        editing = null
    }
    SbScreen(
        t(if (kind == Kind.Experience) "Ervaring" else "Opleidingen"),
        fab = { SbFab(Lucide.Plus, t("Toevoegen"), add) },
    ) { room ->
        PullRefresh(state.refreshing, { actions.refresh(doc) }) {
            Loaded(state, { actions.refresh(doc) }) { rows ->
                LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = room, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rows.isEmpty()) item("empty") {
                        EmptyState(
                            t("Nog niets toegevoegd."), Modifier.animateItem(), t("Je bibliotheek. Per CV kies je welke items je toont."),
                            if (kind == Kind.Experience) Lucide.Briefcase else Lucide.GraduationCap,
                        ) { SbButton(t("Toevoegen"), add, kind = ButtonKind.Primary, icon = Lucide.Plus) }
                    }
                    items(rows, { it.id }, { "item" }) { item ->
                        SwipeRow(
                            Modifier.animateItem(),
                            toRight = SwipeAction(Lucide.Pencil, Sb.colors.raised, t("Bewerken"), leaves = false) { editing = item },
                            toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("Verwijderen"), leaves = false) { remove(item) },
                        ) { LibraryCard(item, kind) { editing = item } }
                    }
                }
            }
        }
    }
    editing?.let { item ->
        val isNew = state.data.orEmpty().none { it.id == item.id }
        ItemSheet(item, kind, isNew, { editing = null }, { remove(item) }) { saved ->
            haptics.confirm()
            actions.submit(if (isNew) ResumeChanges.createItem(kind, saved) else ResumeChanges.editItem(kind, saved))
            editing = null
        }
    }
}

@Composable
private fun LibraryCard(item: LibraryItem, kind: Kind, onClick: () -> Unit) {
    SbCard(onClick = onClick) {
        Text(item.title(kind), style = Sb.type.title)
        Text(item.whereabouts(kind), Modifier.padding(top = 2.dp), style = Sb.type.text, color = Sb.colors.subtle)
        Text(formatPeriod(item), Modifier.padding(top = 2.dp), style = Sb.type.small, color = Sb.colors.muted)
        if (item.description.isNotEmpty()) Text(
            item.description, Modifier.padding(top = 8.dp), style = Sb.type.small, color = Sb.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ItemSheet(
    item: LibraryItem,
    kind: Kind,
    isNew: Boolean,
    onClose: () -> Unit,
    onRemove: () -> Unit,
    onSave: (LibraryItem) -> Unit,
) {
    val isJob = kind == Kind.Experience
    var title by remember { mutableStateOf(item.title(kind)) }
    var organization by remember { mutableStateOf(item.organization(kind)) }
    var place by remember { mutableStateOf(item.place) }
    var startMonth by remember { mutableIntStateOf(item.startMonth) }
    var startYear by remember { mutableStateOf(item.startYear.toString()) }
    var endMonth by remember { mutableIntStateOf(item.endMonth ?: 12) }
    var endYear by remember { mutableStateOf((item.endYear ?: Dates.today().year).toString()) }
    var isCurrent by remember { mutableStateOf(item.isCurrent) }
    var description by remember { mutableStateOf(item.description) }
    var tried by remember { mutableStateOf(false) }

    val result = item.copy(
        jobTitle = if (isJob) title.trim() else "", company = if (isJob) organization.trim() else "",
        degree = if (isJob) "" else title.trim(), institution = if (isJob) "" else organization.trim(),
        place = place.trim(), startMonth = startMonth, startYear = startYear.toIntOrNull() ?: 0,
        endMonth = endMonth.takeUnless { isCurrent }, endYear = if (isCurrent) null else endYear.toIntOrNull() ?: 0,
        isCurrent = isCurrent, description = description.trim(),
    )
    val problem = periodProblem(result)
    val original = remember { result }
    val required = t("resume.app.required")

    SbSheet(onClose, title = t(if (isNew) "Toevoegen" else "Bewerken"), unsaved = result != original) {
        val words = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
        SbField(
            title, { title = it.take(200) }, t(if (isJob) "Functie" else "Opleiding"), error = required.takeIf { tried && title.isBlank() }, keyboard = words,
        )
        SbField(
            organization, { organization = it.take(200) }, t(if (isJob) "Bedrijf" else "Instelling"),
            error = required.takeIf { tried && organization.isBlank() }, keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        SbField(place, { place = it.take(120) }, t("Plaats"), keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next))
        MonthYear(t("Startmaand"), t("Startjaar"), startMonth, { startMonth = it }, startYear) { startYear = it }
        SbSwitch(t("Loopt nog (toon HEDEN)"), isCurrent, { isCurrent = it })
        if (!isCurrent) MonthYear(t("Eindmaand"), t("Eindjaar"), endMonth, { endMonth = it }, endYear) { endYear = it }
        if (problem != null && (tried || problem == "resume.endBeforeStart")) Text(t(problem), style = Sb.type.small, color = Sb.colors.danger)
        DescriptionField(description, { description = it }, t("Omschrijving"))
        SbButton(t("app.save"), {
            tried = true
            if (title.isNotBlank() && organization.isNotBlank() && problem == null) onSave(result)
        }, Modifier.fillMaxWidth(), ButtonKind.Primary)
        if (!isNew) SbButton(t("Verwijderen"), onRemove, Modifier.fillMaxWidth(), ButtonKind.Danger, Lucide.Trash2)
    }
}

@Composable
private fun MonthYear(monthLabel: String, yearLabel: String, month: Int, onMonth: (Int) -> Unit, year: String, onYear: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SelectField(month, MONTHS.mapIndexed { index, name -> index + 1 to name }, onMonth, monthLabel, Modifier.weight(1.3f))
        SbField(
            year, { onYear(it.filter(Char::isDigit).take(4)) }, yearLabel, Modifier.weight(1f),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        )
    }
}
