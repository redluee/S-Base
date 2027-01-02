package nl.sbase.minor.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pen
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Users
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.PeerHelp
import nl.sbase.minor.Sprint
import nl.sbase.minor.iso
import nl.sbase.minor.rememberMinorActions

@Composable
fun PeerHelpScreen() {
    val minor = rememberMinorActions()
    val actions = rememberActions()
    val state by rememberDoc(MinorDocs.peerHelp)
    val sprints by rememberDoc(MinorDocs.sprints)
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val all = state.data
    val found = all.orEmpty().filter { entry -> listOf(entry.peerName, entry.description, entry.links.orEmpty()).any { it.contains(query.trim(), ignoreCase = true) } }

    MinorPage(t("Kennisdeling & Hulp"), Place.Help, state.refreshing && !state.isLoading, { actions.refresh(MinorDocs.peerHelp) }) {
        block("lead", 32.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.Start) {
                Lead(t("Registreer ondersteuning aan medestudenten en kennisdelingsactiviteiten (LU 5)."))
                Push(t("Nieuwe registratie"), { adding = true }, look = Look.Brand, icon = Lucide.Plus, iconSize = 16.dp, padding = 16.dp)
            }
        }
        block("search") { Search(query, { query = it }, t("Zoek op naam, omschrijving of link..."), fill = LocalInk.current.zinc900.copy(alpha = 0.8f)) }
        if (all == null) block("wait", wide = true) { Waiting(state) { actions.refresh(MinorDocs.peerHelp) } }
        else if (found.isEmpty()) block("empty") { NoRows(t(if (all.isEmpty()) "Geen kennisdeling geregistreerd." else "minor.peerHelpNoMatch")) }
        blocks(found, { it.id }, 0.dp, 24.dp, "help") { index, entry ->
            val ink = LocalInk.current
            SwipeRow(Modifier.animateItem(), toLeft = SwipeAction(Lucide.Trash2, ink.red400, t("app.delete")) { minor.delete(entry) }, radius = 0.dp) {
                Entry(
                    entry, sprints.data?.firstOrNull { it.id == entry.sprintId },
                    Modifier.background(ink.background).slice(index == 0, index == found.lastIndex).tap(scale = 1f) { editing = entry.id },
                    { editing = entry.id }, { minor.delete(entry) },
                )
            }
        }
    }
    if (adding) PeerHelpForm(null, null, { adding = false })
    all?.firstOrNull { it.id == editing }?.let { PeerHelpForm(it, null, { editing = null }) }
}

@Composable
private fun Entry(entry: PeerHelp, sprint: Sprint?, modifier: Modifier, onEdit: () -> Unit, onDelete: () -> Unit) {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    Column(modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Flow(Modifier.weight(1f), 8.dp, 4.dp) {
                Text(entry.peerName, style = type(14, 600), color = ink.white)
                if (sprint != null) Tag(sprintName(sprint), fill = ink.zinc800)
            }
            Text(entry.date, style = mono(11), color = ink.zinc400)
        }
        Text(entry.description, style = type(12, line = 19.5), color = ink.zinc300)
        Column {
            Line()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val link = entry.links
                if (link.isNullOrBlank()) Text(t("Geen link"), Modifier.weight(1f), style = type(11).copy(fontStyle = FontStyle.Italic), color = ink.zinc500)
                else Row(
                    Modifier.weight(1f).tap(shape = Small) { minor.open(firstLink(link), entry.peerName) }.heightIn(min = 44.dp), Arrangement.spacedBy(4.dp),
                    Alignment.CenterVertically,
                ) {
                    Icon(Lucide.ExternalLink, null, Modifier.size(12.dp), tint = ink.sky400)
                    Text(t("Link naar bewijs"), style = type(11), color = ink.sky400)
                }
                Glyph(Lucide.Pen, t("Bewerken"), onEdit, size = 14.dp)
                Glyph(Lucide.Trash2, t("Verwijderen"), onDelete, tint = ink.zinc500, size = 14.dp)
            }
        }
    }
}

@Composable
internal fun PeerHelpForm(entry: PeerHelp?, sprintId: Long?, onClose: () -> Unit) {
    val minor = rememberMinorActions()
    val sprints by rememberDoc(MinorDocs.sprints)
    val first = entry ?: PeerHelp(0, sprintId, iso())
    var date: LocalDate by rememberSaveable { mutableStateOf(Dates.day(first.date) ?: Dates.today()) }
    var sprint by rememberSaveable { mutableStateOf(first.sprintId) }
    var name by rememberSaveable { mutableStateOf(first.peerName) }
    var text by rememberSaveable { mutableStateOf(first.description) }
    var links by rememberSaveable { mutableStateOf(first.links.orEmpty()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val next = first.copy(sprintId = sprint, date = iso(date), peerName = name.trim(), description = text.trim(), links = links.trim().ifEmpty { null })
    fun error(value: String) = if (tried && value.isBlank()) t("minor.required") else null
    Window(
        onClose, t(if (entry == null) "Kennisdeling Registreren" else "Kennisdeling Bewerken"), Lucide.Users, unsaved = next != first, width = 512.dp,
        footer = {
            FormButtons(onClose, t("Opslaan"), {
                tried = true
                if (next.peerName.isNotEmpty() && next.description.isNotEmpty()) {
                    minor.submit(if (entry == null) MinorChanges.createPeerHelp(next) else MinorChanges.updatePeerHelp(next))
                    onClose()
                }
            }, null) { if (entry != null) Glyph(Lucide.Trash2, t("Verwijderen"), { minor.delete(entry); onClose() }, tint = LocalInk.current.red400) }
        },
    ) {
        Day(date, { date = it }, t("Datum"))
        Select(
            sprint, listOf<Pair<Long?, String>>(null to t("Geen sprint")) + sprints.data.orEmpty().map { it.id to "${it.sprintNumber}: ${sprintName(it)}" },
            { sprint = it }, t("Gekoppelde sprint (optioneel)"),
        )
        Field(
            name, { name = it }, t("Naam medestudent"), error = error(name), keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        Field(text, { text = it }, t("Toelichting geboden hulp"), placeholder = t("Wat heb je uitgelegd, gereviewed of opgelost?"), error = error(text), lines = 3, maxLines = 10)
        Field(
            links, { links = it }, t("Links naar documentatie/code (optioneel)"), placeholder = "https://",
            keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        )
    }
}
