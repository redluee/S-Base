package nl.sbase.minor.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Users
import java.time.LocalDate
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayField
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
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.SelectField
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.MinorDocs
import nl.sbase.minor.PeerHelp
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

    SbScreen(t("Kennisdeling & Hulp"), fab = { SbFab(Lucide.Plus, t("Nieuwe hulp registratie"), { adding = true }, color = Violet) }) { padding ->
        PullRefresh(state.refreshing && !state.isLoading, { actions.refresh(MinorDocs.peerHelp) }) {
            Loaded(state, { actions.refresh(MinorDocs.peerHelp) }) { all ->
                val found = all.filter { entry -> listOf(entry.peerName, entry.description, entry.links.orEmpty()).any { it.contains(query.trim(), ignoreCase = true) } }
                LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, padding.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (all.size > 3 || query.isNotEmpty()) item("search") {
                        SearchField(query, { query = it }, t("Zoek op naam, omschrijving of link..."), Modifier.fillMaxWidth())
                    }
                    if (found.isEmpty()) item("empty") {
                        if (all.isNotEmpty()) EmptyState(t("minor.peerHelpNoMatch"), icon = Lucide.Users)
                        else EmptyState(
                            t("Geen kennisdeling geregistreerd."), icon = Lucide.Users,
                            text = t("Registreer ondersteuning aan medestudenten en kennisdelingsactiviteiten (LU 5)."),
                        ) { SbButton(t("Kennisdeling loggen"), { adding = true }, kind = ButtonKind.Primary, icon = Lucide.Plus) }
                    }
                    items(found, { it.id }) { entry ->
                        SwipeRow(Modifier.animateItem(), toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("app.delete")) { minor.delete(entry) }) {
                            SbCard(onClick = { editing = entry.id }) {
                                Row {
                                    Text(entry.peerName, Modifier.weight(1f), style = Sb.type.title)
                                    Text(day(entry.date), style = Sb.type.small, color = Sb.colors.muted)
                                }
                                sprints.data?.firstOrNull { it.id == entry.sprintId }?.let { Text(sprintName(it), style = Sb.type.small, color = Violet) }
                                Text(entry.description, Modifier.padding(top = 6.dp), style = Sb.type.text)
                                entry.links?.let { link ->
                                    SbButton(
                                        t("Link naar bewijs"), { minor.open(link.trim().substringBefore(' ').substringBefore('\n'), entry.peerName) },
                                        Modifier.padding(top = 4.dp), ButtonKind.Ghost, Lucide.ExternalLink, compact = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (adding) PeerHelpForm(null, null, { adding = false })
    state.data?.firstOrNull { it.id == editing }?.let { PeerHelpForm(it, null, { editing = null }) }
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
    SbSheet(onClose, title = t(if (entry == null) "Kennisdeling Registreren" else "Kennisdeling Bewerken"), unsaved = next != first) { close ->
        SbField(
            name, { name = it }, t("Naam medestudent"), Modifier.fillMaxWidth(), error = error(name),
            keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        SbField(
            text, { text = it }, t("Toelichting geboden hulp"), Modifier.fillMaxWidth(), error = error(text), singleLine = false, minLines = 3, maxLines = 10,
            placeholder = t("Wat heb je uitgelegd, gereviewed of opgelost?"), keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
        SbField(
            links, { links = it }, t("Links naar documentatie/code (optioneel)"), Modifier.fillMaxWidth(), placeholder = "https://",
            keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DayField(date, { if (it != null) date = it }, t("Datum"), Modifier.weight(1f))
            SelectField(
                sprint, listOf<Pair<Long?, String>>(null to t("Geen sprint")) + sprints.data.orEmpty().reversed().map { it.id to sprintName(it) },
                { sprint = it }, t("Sprint"), Modifier.weight(1f),
            )
        }
        SbButton(t("app.save"), {
            tried = true
            if (next.peerName.isNotEmpty() && next.description.isNotEmpty()) {
                minor.submit(if (entry == null) MinorChanges.createPeerHelp(next) else MinorChanges.updatePeerHelp(next))
                close()
            }
        }, Modifier.fillMaxWidth(), ButtonKind.Primary)
        if (entry != null) SbButton(t("app.delete"), { minor.delete(entry); close() }, Modifier.fillMaxWidth(), ButtonKind.Danger, Lucide.Trash2)
    }
}
