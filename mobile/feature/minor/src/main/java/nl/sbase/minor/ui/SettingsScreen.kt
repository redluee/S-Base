package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.TreePalm
import java.time.LocalDate
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.minor.CriterionInput
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.DefaultCriterion
import nl.sbase.minor.MAX_VACATION_DAYS
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.StoryType
import nl.sbase.minor.Vacation
import nl.sbase.minor.iso
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.vacationProblem

private val COLORS = listOf("#00e3a4", "#10b981", "#38bdf8", "#6366f1", "#a855f7", "#ec4899", "#ef4444", "#f97316", "#eab308", "#94a3b8")

@Composable
fun SettingsScreen() {
    val minor = rememberMinorActions()
    val actions = rememberActions()
    val settings by rememberDoc(MinorDocs.settings)
    val vacations by rememberDoc(MinorDocs.vacations)
    val types by rememberDoc(MinorDocs.types)
    var vacation by remember { mutableStateOf<Vacation?>(null) }
    var type by remember { mutableStateOf<StoryType?>(null) }

    SbScreen(t("Minor Instellingen")) { padding ->
        PullRefresh(types.refreshing && !types.isLoading, { actions.refresh(MinorDocs.settings, MinorDocs.vacations, MinorDocs.types) }) {
            LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, padding.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item("export") { SectionTitle(t("Exportgegevens")) }
                item("name") {
                    SavedField(
                        settings.data?.lastName.orEmpty(), { minor.submit(MinorChanges.saveSettings("lastName" to it.trim().ifEmpty { null })) }, t("Achternaam"),
                        Modifier.fillMaxWidth(), hint = t("Wordt gebruikt in de standaard bestandsnaam van je export."), singleLine = true,
                        keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    )
                }
                item("portfolio") {
                    SavedField(
                        settings.data?.portfolioUrl.orEmpty(), { minor.submit(MinorChanges.saveSettings("portfolioUrl" to it.trim().ifEmpty { null })) },
                        t("Portfolio site URL"), Modifier.fillMaxWidth(), hint = t("Deze link wordt automatisch ingevuld op de eerste pagina van de PDF-export."),
                        singleLine = true, keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    )
                }
                item("vacations") {
                    SectionTitle(t("Vakanties")) { SbIconButton(Lucide.Plus, t("Vakantie toevoegen"), { vacation = Vacation(0) }) }
                    Text(t("minor.vacationHint"), style = Sb.type.small, color = Sb.colors.muted)
                }
                if (vacations.data?.isEmpty() == true) item("none") { Text(t("Geen vakanties geregistreerd."), style = Sb.type.text, color = Sb.colors.muted) }
                items(vacations.data.orEmpty(), { "vacation:${it.id}" }) { item ->
                    SwipeRow(Modifier.animateItem(), toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("app.delete")) { minor.delete(item) }) {
                        SbRow(
                            item.name, detail = "${day(item.startDate)} t/m ${day(item.endDate)}", onClick = { vacation = item },
                            leading = { Icon(Lucide.TreePalm, null, Modifier.size(20.dp), tint = Violet) },
                        )
                    }
                }
                item("types") { SectionTitle(t("Story Types")) { SbIconButton(Lucide.Plus, t("Story Type toevoegen"), { type = StoryType(0, "", color = COLORS.first()) }) } }
                items(types.data ?: DEFAULT_STORY_TYPES, { "type:${it.code}" }) { item -> TypeCard(item, Modifier.animateItem()) { type = item } }
            }
        }
    }
    vacation?.let { VacationForm(it) { vacation = null } }
    type?.let { TypeForm(it, types.data.orEmpty()) { type = null } }
}

@Composable
private fun TypeCard(type: StoryType, modifier: Modifier, onOpen: () -> Unit) = SbCard(modifier, onClick = onOpen) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TypeBadge(type)
        Text(type.name, Modifier.weight(1f), style = Sb.type.title)
        if (type.isDefault) Text(t("Standaard type"), style = Sb.type.tiny, color = Sb.colors.subtle)
    }
    type.description?.let { Text(it, Modifier.padding(top = 6.dp), style = Sb.type.small, color = Sb.colors.muted) }
    for (item in type.defaultQualityCriteria.take(3)) Text(
        (if (item.indent > 0) "   ↳ " else "• ") + item.text, Modifier.padding(top = 4.dp), style = Sb.type.small,
    )
    val more = type.defaultQualityCriteria.size - 3
    if (more > 0) Text(t(if (more == 1) "minor.moreCriteriaOne" else "minor.moreCriteria", "count" to more), Modifier.padding(top = 4.dp), style = Sb.type.small, color = Sb.colors.subtle)
}

@Composable
private fun VacationForm(item: Vacation, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    var name by rememberSaveable { mutableStateOf(item.name) }
    var start: LocalDate? by rememberSaveable { mutableStateOf(Dates.day(item.startDate)) }
    var end: LocalDate? by rememberSaveable { mutableStateOf(Dates.day(item.endDate)) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val problem = vacationProblem(name, start, end)
    val dirty = name != item.name || start != Dates.day(item.startDate) || end != Dates.day(item.endDate)
    fun error(vararg keys: String) = if (tried && problem in keys) t(problem!!, "days" to MAX_VACATION_DAYS) else null
    SbSheet(onClose, title = t(if (item.id == 0L) "Vakantie toevoegen" else "Vakantie bewerken"), unsaved = dirty) { close ->
        SbField(
            name, { name = it }, t("Vakantienaam"), Modifier.fillMaxWidth(), error = error("minor.vacationNameRequired"),
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DayField(start, { picked ->
                start = picked
                val last = end
                if (picked != null && (last == null || last < picked)) end = picked.plusDays(6)
            }, t("Startdatum"), Modifier.weight(1f), error = error("minor.vacationDatesRequired"))
            DayField(end, { end = it }, t("Einddatum"), Modifier.weight(1f), error = error("minor.vacationEndBeforeStart", "minor.vacationTooLong"))
        }
        SbButton(t("app.save"), {
            tried = true
            if (problem == null) {
                val next = item.copy(name = name.trim(), startDate = iso(start!!), endDate = iso(end!!))
                minor.submit(if (item.id == 0L) MinorChanges.createVacation(next) else MinorChanges.updateVacation(next))
                close()
            }
        }, Modifier.fillMaxWidth(), ButtonKind.Primary)
        if (item.id != 0L) SbButton(t("app.delete"), { minor.delete(item); close() }, Modifier.fillMaxWidth(), ButtonKind.Danger, Lucide.Trash2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypeForm(type: StoryType, types: List<StoryType>, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val isNew = type.id == 0L
    var code by rememberSaveable { mutableStateOf(type.code) }
    var name by rememberSaveable { mutableStateOf(type.name) }
    var text by rememberSaveable { mutableStateOf(type.description.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(type.color ?: COLORS.first()) }
    var criteria by remember { mutableStateOf(type.defaultQualityCriteria.map { CriterionInput(it.text, false, it.indent) }) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val next = type.copy(
        code = code.trim().uppercase(), name = name.trim(), description = text.trim().ifEmpty { null }, color = color,
        defaultQualityCriteria = criteria.filter { it.text.isNotBlank() }.map { DefaultCriterion(it.text.trim(), it.indent) },
    )
    val taken = types.any { it.id != type.id && it.code.equals(next.code, ignoreCase = true) }
    SbSheet(onClose, title = t(if (isNew) "Story Type toevoegen" else "Story Type bewerken"), unsaved = next != type) { close ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SbField(
                code, { code = it.take(6).uppercase() }, t("Type Code"), Modifier.weight(0.7f), placeholder = "TS", enabled = !type.isDefault,
                error = if (tried && next.code.isEmpty()) t("minor.required") else if (taken) t("minor.codeTaken") else null,
                keyboard = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Next),
            )
            SbField(
                name, { name = it }, t("Type Naam"), Modifier.weight(1.3f), placeholder = t("bijv. Technical Story"),
                error = if (tried && next.name.isEmpty()) t("minor.required") else null,
                keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )
        }
        SbField(
            text, { text = it }, t("Omschrijving (optioneel)"), Modifier.fillMaxWidth(), singleLine = false, maxLines = 4,
            placeholder = t("Korte beschrijving van wanneer dit type gebruikt wordt"), keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
        Label(t("Kleur"))
        FlowRow {
            for (option in (COLORS + color).distinctBy { it.lowercase() }) {
                val on = option.equals(color, ignoreCase = true)
                Box(
                    Modifier.size(48.dp).tap(label = "${t("Kleur")} $option", shape = CircleShape) { color = option }.padding(8.dp).clip(CircleShape)
                        .background(typeColor(StoryType(0, "", color = option))).border(2.dp, if (on) Color.White else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (on) Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Color.Black) }
            }
        }
        Text(t("Deze kwaliteitscriteria worden automatisch klaargezet wanneer een gebruiker een story van dit type aanmaakt."), style = Sb.type.small, color = Sb.colors.muted)
        CriteriaEditor(t("Standaard Kwaliteitscriteria"), criteria, { criteria = it })
        SbButton(t("app.save"), {
            tried = true
            if (next.code.isNotEmpty() && next.name.isNotEmpty() && !taken) {
                minor.submit(if (isNew) MinorChanges.createType(next) else MinorChanges.updateType(next))
                close()
            }
        }, Modifier.fillMaxWidth(), ButtonKind.Primary)
        if (!isNew && !type.isDefault) SbButton(t("app.delete"), { minor.delete(type); close() }, Modifier.fillMaxWidth(), ButtonKind.Danger, Lucide.Trash2)
    }
}
