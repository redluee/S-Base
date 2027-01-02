package nl.sbase.resume.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbModal
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.resume.DESCRIPTION_MAX
import nl.sbase.resume.Entry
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
    fun remove(item: LibraryItem) = confirm(t("Weet je zeker dat je dit item wilt verwijderen? Het verdwijnt ook uit je CV's.")) {
        actions.submit(ResumeChanges.removeItem(kind, item))
    }
    SbScreen(t(if (kind == Kind.Experience) "Ervaring" else "Opleidingen")) { room ->
        PullRefresh(state.refreshing, { actions.refresh(doc) }) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = room) {
                item("nav") { Subnav(if (kind == Kind.Experience) Place.Experience else Place.Education) }
                item("intro") {
                    Row(Modifier.padding(16.dp, 16.dp, 16.dp, 20.dp), Arrangement.spacedBy(12.dp), Alignment.Top) {
                        Text(t("Je bibliotheek. Per CV kies je welke items je toont."), Modifier.weight(1f), style = Sb.type.text, color = Tw.zinc400)
                        GreenButton(t("Toevoegen"), add, icon = Lucide.Plus)
                    }
                }
                item("state") {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        Loaded(state, { actions.refresh(doc) }) { rows ->
                            if (rows.isEmpty()) Text(t("Nog niets toegevoegd."), style = Sb.type.text, color = Tw.zinc500)
                        }
                    }
                }
                items(state.data.orEmpty(), { it.id }, { "item" }) { item ->
                    SwipeRow(
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        toRight = SwipeAction(Lucide.Pencil, Sb.colors.raised, t("Bewerken"), leaves = false) { editing = item },
                        toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("Verwijderen"), leaves = false) { remove(item) },
                        radius = 18.dp,
                    ) { LibraryCard(item, kind, { editing = item }, { remove(item) }) }
                }
            }
        }
    }
    editing?.let { item ->
        val isNew = state.data.orEmpty().none { it.id == item.id }
        ItemDialog(item, kind, isNew, { editing = null }) { saved ->
            haptics.confirm()
            actions.submit(if (isNew) ResumeChanges.createItem(kind, saved) else ResumeChanges.editItem(kind, saved))
            editing = null
        }
    }
}

@Composable
private fun LibraryCard(item: LibraryItem, kind: Kind, onEdit: () -> Unit, onDelete: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(Tw.zinc900, Panel).border(1.dp, Edge, Panel).padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
    Arrangement.spacedBy(8.dp),
) {
    Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
        Text(itemLine(item.title(kind), item.whereabouts(kind)), style = Sb.type.text)
        Text(formatPeriod(item), Modifier.padding(top = 2.dp), style = Sb.type.small, color = Tw.zinc500)
        if (item.description.isNotEmpty()) Text(
            item.description, Modifier.padding(top = 6.dp), style = Sb.type.small, color = Tw.zinc400, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
    IconAction(Lucide.Pencil, t("Bewerken"), onEdit)
    IconAction(Lucide.Trash2, t("Verwijderen"), onDelete)
}

@Composable
private fun ItemDialog(
    item: LibraryItem,
    kind: Kind,
    isNew: Boolean,
    onClose: () -> Unit,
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

    val confirm = rememberConfirm()
    val dismiss = {
        if (result == original) onClose()
        else confirm(t("common.discardTitle"), t("common.discardHint"), t("common.discardConfirm")) { onClose() }
    }
    val sentences = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
    val words = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next)

    SbModal(dismiss) {
        Column(
            Modifier.widthIn(max = 672.dp).fillMaxWidth().background(Tw.zinc900, Panel).border(1.dp, Tw.zinc800, Panel)
                .verticalScroll(rememberScrollState()).padding(16.dp).semantics { paneTitle = t(if (isNew) "Toevoegen" else "Bewerken") },
            Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(t(if (isNew) "Toevoegen" else "Bewerken"), style = Sb.type.title.copy(fontWeight = FontWeight.Bold), color = Color.White)
                Box(Modifier.border(1.dp, Color.White.copy(alpha = 0.1f), Small)) { IconAction(Lucide.X, t("Sluiten"), onClose) }
            }
            Entry(title, { title = it.take(200) }, t(if (isJob) "Functie" else "Opleiding"), error = required.takeIf { tried && title.isBlank() }, keyboard = sentences)
            Entry(
                organization, { organization = it.take(200) }, t(if (isJob) "Bedrijf" else "Instelling"),
                error = required.takeIf { tried && organization.isBlank() }, keyboard = words,
            )
            Entry(place, { place = it.take(120) }, t("Plaats"), keyboard = words)
            MonthYear(t("Start"), t("Startmaand"), t("Startjaar"), startMonth, { startMonth = it }, startYear) { startYear = it }
            MonthYear(t("Einde"), t("Eindmaand"), t("Eindjaar"), endMonth, { endMonth = it }, endYear, !isCurrent) { endYear = it }
            TickRow(t("Loopt nog (toon HEDEN)"), isCurrent, { isCurrent = it }, 16.dp, Sb.type.small, 8.dp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Entry(
                    description, { description = it.take(DESCRIPTION_MAX) }, t("Omschrijving"), lines = 10,
                    keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
                )
                Count(description)
            }
            if (problem != null && (tried || problem == "resume.endBeforeStart")) Text(t(problem), style = Sb.type.small, color = Tw.red400)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(8.dp, Alignment.End)) {
                EdgeButton(t("Annuleren"), onClose, style = Sb.type.text, shape = Rounded, side = 16.dp)
                GreenButton(t("Opslaan"), {
                    tried = true
                    if (title.isNotBlank() && organization.isNotBlank() && problem == null) onSave(result)
                })
            }
        }
    }
}

@Composable
private fun MonthYear(
    title: String,
    monthLabel: String,
    yearLabel: String,
    month: Int,
    onMonth: (Int) -> Unit,
    year: String,
    enabled: Boolean = true,
    onYear: (String) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Label(title)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Choice(month, MONTHS.mapIndexed { index, name -> index + 1 to name }, onMonth, monthLabel, Modifier.weight(1f), showLabel = false, enabled = enabled)
        Entry(
            year, { onYear(it.filter(Char::isDigit).take(4)) }, yearLabel, Modifier.weight(1f), showLabel = false, enabled = enabled,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        )
    }
}
