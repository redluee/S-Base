package nl.sbase.minor.ui

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Link2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pen
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.SquareCheckBig
import com.composables.icons.lucide.Tag
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.minor.DEFAULT_STORY_TYPES
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.Settings
import nl.sbase.minor.Story
import nl.sbase.minor.StoryType
import nl.sbase.minor.Vacation
import nl.sbase.minor.rememberMinorActions

@Composable
fun SettingsScreen() {
    val minor = rememberMinorActions()
    val actions = rememberActions()
    val settings by rememberDoc(MinorDocs.settings)
    val vacationState by rememberDoc(MinorDocs.vacations)
    val typeState by rememberDoc(MinorDocs.types)
    val vacations = vacationState.data.orEmpty()
    val types = typeState.data ?: DEFAULT_STORY_TYPES
    var vacation by remember { mutableStateOf<Vacation?>(null) }
    var type by remember { mutableStateOf<StoryType?>(null) }
    val unsaved = remember { Unsaved() }

    MinorPage(
        t("Minor Instellingen"), Place.Settings, typeState.refreshing && !typeState.isLoading,
        { actions.refresh(MinorDocs.settings, MinorDocs.vacations, MinorDocs.types) },
    ) {
        block("lead", 32.dp) { Lead(t("Configureer vakantieperiodes voor automatische sprintverlenging en beheer kwaliteitscriteria per story type.")) }
        block("export", 32.dp) { ExportSettings(settings.data, unsaved) }
        block("vacations", 32.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Heading(t("Vakantiebeheer & Automatische Verlenging"), Modifier.weight(1f), Lucide.Calendar)
                Push(null, { vacation = Vacation(0) }, look = Look.Brand, icon = Lucide.Plus, label = t("Vakantie toevoegen"))
            }
        }
        if (vacations.isEmpty() && vacationState.data != null) block("no-vacations", 16.dp) { NoRows(t("Geen vakanties geregistreerd.")) }
        blocks(vacations, { "vacation:${it.id}" }, 0.dp, 16.dp, "vacation") { index, item ->
            val ink = LocalInk.current
            SwipeRow(Modifier.animateItem(), toLeft = SwipeAction(Lucide.Trash2, ink.red400, t("app.delete")) { minor.delete(item) }, radius = 0.dp) {
                Column(Modifier.background(ink.background).slice(index == 0, index == vacations.lastIndex).padding(16.dp), Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.name, Modifier.weight(1f), style = type(14, 600), color = ink.white)
                        Glyph(Lucide.Pen, t("Bewerken"), { vacation = item }, size = 14.dp)
                        Glyph(Lucide.Trash2, t("Verwijderen"), { minor.delete(item) }, tint = ink.zinc500, size = 14.dp)
                    }
                    Text("${item.startDate} t/m ${item.endDate}", style = mono(11), color = ink.zinc400)
                }
            }
        }
        block("types", 32.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Heading(t("Story Typen & Kwaliteitscriteria (US, RS, LS & Custom)"), Modifier.weight(1f), Lucide.Tag)
                Push(t("Type toevoegen"), { type = StoryType(0, "", color = NEW_COLOR) }, icon = Lucide.Plus, label = t("Story Type toevoegen"), padding = 12.dp)
            }
        }
        blocks(types, { "type:${it.code}" }, 14.dp, 16.dp, "type") { _, item -> TypeCard(item, Modifier.animateItem(), { type = item }) { minor.delete(item) } }
    }
    vacation?.let { VacationForm(it) { vacation = null } }
    type?.let { TypeForm(it, typeState.data.orEmpty()) { type = null } }
}

/** The one row of a list that has none. */
@Composable
internal fun NoRows(text: String) = Box(Modifier.slice(true, true).padding(32.dp), Alignment.Center) {
    Text(text, style = type(12).copy(fontStyle = FontStyle.Italic, textAlign = TextAlign.Center), color = LocalInk.current.zinc500)
}

@Composable
private fun ExportSettings(settings: Settings?, unsaved: Unsaved) {
    val minor = rememberMinorActions()
    val focus = LocalFocusManager.current
    fun save(field: String, value: String) = minor.submit(MinorChanges.saveSettings(field to value.trim().ifEmpty { null }))
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Heading(t("Exportgegevens"), icon = Lucide.Link2)
        Panel(fill = LocalInk.current.zinc900.copy(alpha = 0.6f), gap = 16.dp) {
            Saved(
                settings?.lastName.orEmpty(), { save("lastName", it) }, t("Achternaam"), placeholder = t("vul hier je achternaam in"), strong = true, radius = 12.dp,
                hint = t("Wordt gebruikt in de standaard bestandsnaam van je export."), unsaved = unsaved,
                keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )
            Saved(
                settings?.portfolioUrl.orEmpty(), { save("portfolioUrl", it) }, t("Portfolio site URL"), placeholder = t("vul hier je portfolio site url in"), strong = true,
                radius = 12.dp, hint = t("Deze link wordt automatisch ingevuld op de eerste pagina van de PDF-export."), unsaved = unsaved,
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            )
            Push(t("Opslaan"), {
                unsaved.flush()
                focus.clearFocus()
                minor.notices.say(t("Opgeslagen"))
            }, look = Look.Brand, radius = 12.dp, padding = 16.dp)
        }
    }
}

@Composable
private fun TypeCard(type: StoryType, modifier: Modifier, onEdit: () -> Unit, onDelete: () -> Unit) {
    val ink = LocalInk.current
    Panel(modifier, shape = Inner, gap = 12.dp, onClick = onEdit) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val color = ink.typeColor(type)
                Tag(type.code, color = ink.readable(color), fill = color.copy(alpha = 0.125f), edge = color.copy(alpha = 0.25f), size = 12)
                Text(type.name, Modifier.weight(1f), style = type(12, 700), color = ink.white)
                Row {
                    Glyph(Lucide.Pen, t("Story type en kwaliteitscriteria bewerken"), onEdit, size = 14.dp)
                    if (!type.isDefault) Glyph(Lucide.Trash2, t("Verwijderen"), onDelete, tint = ink.zinc500, size = 14.dp)
                }
            }
            type.description?.takeIf { it.isNotEmpty() }?.let { Text(it, style = type(11, line = 17.875), color = ink.zinc400) }
        }
        val criteria = type.defaultQualityCriteria
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Line(Modifier.padding(bottom = 2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.SquareCheckBig, null, Modifier.size(14.dp), tint = ink.brand)
                Text("${t("Standaard kwaliteitscriteria")}:", Modifier.weight(1f), style = type(11, 500), color = ink.zinc400)
                Tag("${criteria.size}", size = 11, weight = 600, horizontal = 6.dp)
            }
            Column(Modifier.padding(start = 4.dp), Arrangement.spacedBy(4.dp)) {
                criteria.take(3).forEach { item ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (item.indent > 0) "↳" else "•", style = mono(10), color = ink.brand.copy(alpha = 0.7f))
                        Text(item.text, style = type(11), color = ink.zinc300, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val more = criteria.size - 3
                if (more > 0) Text(
                    t(if (more == 1) "minor.moreCriteriaOne" else "minor.moreCriteria", "count" to more), Modifier.padding(start = 8.dp),
                    style = type(10).copy(fontStyle = FontStyle.Italic), color = ink.zinc500,
                )
            }
        }
        if (type.isDefault) Text(t("Standaard type"), style = type(10).copy(fontStyle = FontStyle.Italic), color = ink.zinc500)
    }
}
