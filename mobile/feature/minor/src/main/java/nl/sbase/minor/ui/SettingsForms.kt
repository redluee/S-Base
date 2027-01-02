package nl.sbase.minor.ui

import nl.sbase.core.ui.Accents
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Tag
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.tap
import nl.sbase.minor.CriterionInput
import nl.sbase.minor.DefaultCriterion
import nl.sbase.minor.MAX_VACATION_DAYS
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.Story
import nl.sbase.minor.StoryType
import nl.sbase.minor.Vacation
import nl.sbase.minor.iso
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.vacationProblem

internal const val NEW_COLOR = "#00e3a4"
private val COLORS = listOf(NEW_COLOR, "#10b981", "#38bdf8", "#6366f1", "#a855f7", "#ec4899", "#ef4444", "#f97316", "#eab308", "#94a3b8")

@Composable
internal fun VacationForm(item: Vacation, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    var name by rememberSaveable { mutableStateOf(item.name) }
    var start: LocalDate? by rememberSaveable { mutableStateOf(Dates.day(item.startDate)) }
    var end: LocalDate? by rememberSaveable { mutableStateOf(Dates.day(item.endDate)) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val problem = vacationProblem(name, start, end)
    val dirty = name != item.name || start != Dates.day(item.startDate) || end != Dates.day(item.endDate)
    fun error(vararg keys: String) = if (tried && problem in keys) t(problem!!, "days" to MAX_VACATION_DAYS) else null
    Window(
        onClose, t(if (item.id == 0L) "Vakantie toevoegen" else "Vakantie bewerken"), Lucide.Calendar, unsaved = dirty, width = 448.dp,
        footer = {
            FormButtons(onClose, t("Opslaan"), {
                tried = true
                if (problem == null) {
                    val next = item.copy(name = name.trim(), startDate = iso(start!!), endDate = iso(end!!))
                    minor.submit(if (item.id == 0L) MinorChanges.createVacation(next) else MinorChanges.updateVacation(next))
                    onClose()
                }
            }, null) { if (item.id != 0L) Push(t("Verwijderen"), { minor.delete(item); onClose() }, look = Look.Red, padding = 4.dp) }
        },
    ) {
        Field(
            name, { name = it }, t("Vakantienaam"), placeholder = t("bijv. Herfstvakantie / Kerstvakantie"), error = error("minor.vacationNameRequired"),
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
        Day(start, { picked ->
            start = picked
            val last = end
            if (last == null || last < picked) end = picked.plusDays(6)
        }, t("Startdatum"), error = error("minor.vacationDatesRequired"))
        Day(end, { end = it }, t("Einddatum"), error = error("minor.vacationEndBeforeStart", "minor.vacationTooLong"))
    }
}

@Composable
internal fun TypeForm(type: StoryType, types: List<StoryType>, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    val isNew = type.id == 0L
    var code by rememberSaveable { mutableStateOf(type.code) }
    var name by rememberSaveable { mutableStateOf(type.name) }
    var text by rememberSaveable { mutableStateOf(type.description.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(type.color ?: NEW_COLOR) }
    var criteria by remember { mutableStateOf(type.defaultQualityCriteria.map { CriterionInput(it.text, false, it.indent) }) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val next = type.copy(
        code = code.trim().uppercase(), name = name.trim(), description = text.trim().ifEmpty { null }, color = color,
        defaultQualityCriteria = criteria.filter { it.text.isNotBlank() }.map { DefaultCriterion(it.text.trim(), it.indent) },
    )
    val taken = types.any { it.id != type.id && it.code.equals(next.code, ignoreCase = true) }
    Window(
        onClose, t(if (isNew) "Story Type toevoegen" else "Story Type bewerken"), Lucide.Tag, unsaved = next != type.copy(color = color) || color != (type.color ?: NEW_COLOR),
        width = 512.dp,
        footer = {
            FormButtons(onClose, t("Opslaan"), {
                tried = true
                if (next.code.isNotEmpty() && next.name.isNotEmpty() && !taken) {
                    minor.submit(if (isNew) MinorChanges.createType(next) else MinorChanges.updateType(next))
                    onClose()
                }
            }, null) { if (!isNew && !type.isDefault) Push(t("Verwijderen"), { minor.delete(type); onClose() }, look = Look.Red, padding = 4.dp) }
        },
    ) {
        Field(
            code, { code = it.take(6).uppercase() }, t("Type Code"), placeholder = t("bijv. TS of BUG"), enabled = !type.isDefault, isMono = true,
            error = if (tried && next.code.isEmpty()) t("minor.required") else if (taken) t("minor.codeTaken") else null,
            keyboard = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Next),
        )
        Field(
            name, { name = it }, t("Type Naam"), placeholder = t("bijv. Technical Story"), error = if (tried && next.name.isEmpty()) t("minor.required") else null,
            keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        Field(
            text, { text = it }, t("Omschrijving (optioneel)"), placeholder = t("Korte beschrijving van wanneer dit type gebruikt wordt"), maxLines = 4,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Caption(t("Kleur"))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).background(ink.zinc950, Control).border(1.dp, ink.edge, Control).padding(4.dp).background(ink.typeColor(type.copy(color = color)), Small))
                Text(color, style = mono(12), color = ink.zinc400)
            }
            Flow(gap = 0.dp) {
                for (option in (COLORS + color).distinctBy { it.lowercase() }) {
                    val isOn = option.equals(color, ignoreCase = true)
                    Box(
                        Modifier.size(44.dp).tap(label = "${t("Kleur")} $option", shape = Control) { color = option }.semantics { selected = isOn }.padding(6.dp)
                            .background(ink.typeColor(type.copy(color = option)), Control).border(2.dp, (if (isOn) ink.white else Color.Transparent).eased(), Control),
                        Alignment.Center,
                    ) { if (isOn) Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Accents.inkOn(ink.typeColor(type.copy(color = option)))) }
                }
            }
        }
        Line(color = ink.edge)
        CriteriaEditor(
            t("Standaard Kwaliteitscriteria"), criteria, { criteria = it },
            about = t("Deze kwaliteitscriteria worden automatisch klaargezet wanneer een gebruiker een story van dit type aanmaakt."),
        )
    }
}
