package nl.sbase.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.AlignLeft
import com.composables.icons.lucide.Building2
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.ScrollText
import com.composables.icons.lucide.Timer
import kotlinx.serialization.KSerializer
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Change
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics

/** Keeps what was typed when Android takes the app away for a while. */
fun <T> saver(serializer: KSerializer<T>): Saver<T, String> =
    Saver({ AppJson.encodeToString(serializer, it) }, { AppJson.decodeFromString(serializer, it) })

private fun String.orNull() = trim().ifEmpty { null }

/** The buttons under a form: one to save. */
@Composable
fun SaveButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    SbButton(text, onClick, modifier.fillMaxWidth().padding(top = 4.dp), ButtonKind.Primary, enabled = enabled)

/** Adds or changes a client, on the page with clients and from inside an invoice or a project. */
@Composable
fun ClientSheet(client: Client?, onClose: () -> Unit, name: String = "", onSaved: (Client) -> Unit) {
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val start = (client ?: Client(0, name)).let { if (it.contractPdfPath != null && it.contractPdfName == null) it.copy(contractPdfName = t("Contract.pdf")) else it }
    var typed by rememberSaveable(stateSaver = saver(Client.serializer())) { mutableStateOf(start) }
    var rate by rememberSaveable { mutableStateOf(amountText(start.standardRate)) }
    var term by rememberSaveable { mutableStateOf(start.paymentTermDays.toString()) }
    var contract by rememberSaveable(stateSaver = saver(ContractHolder.serializer())) {
        mutableStateOf(ContractHolder(start.contractPdfPath?.let { Attached(it, start.contractPdfName!!) }))
    }
    var checked by rememberSaveable { mutableStateOf(false) }

    val days = term.toIntOrNull()
    val wrongName = typed.name.isBlank()
    val wrongEmail = !typed.email.isNullOrBlank() && readRecipients(typed.email!!) == null
    val wrongTerm = days == null || days !in 1..MAX_TERM_DAYS
    val wrongRate = rate.isNotBlank() && parseAmount(rate) == null
    // An invoice has no copy of the client's name and address, so an old one shows the new text as well.
    val onInvoices = client != null && client.invoiceCount > 0
    val newAddress = onInvoices && client?.address != null && typed.address.orEmpty().trim() != client.address
    val newName = onInvoices && typed.name.trim() != client?.name
    val changed = typed != start || rate != amountText(start.standardRate) || term != start.paymentTermDays.toString() || contract.file?.url != start.contractPdfPath

    SbSheet(onClose, title = t(if (client == null) "Nieuwe klant" else "Klant bewerken"), unsaved = changed) { _ ->
        SbField(
            typed.name, { typed = typed.copy(name = it) }, t("cashflow.name"), placeholder = t("Bedrijfsnaam of naam"), keyboard = Keys.name,
            error = if (checked && wrongName) t("Klantnaam is verplicht.") else null, hint = if (newName && !newAddress) t("cashflow.alsoOnInvoices") else null,
        )
        SbField(
            typed.email.orEmpty(), { typed = typed.copy(email = it) }, optional(t("cashflow.email")), placeholder = t("naam@bedrijf.nl"),
            keyboard = Keys.email, error = if (checked && wrongEmail) t("Vul een geldig e-mailadres in") else null, hint = t("cashflow.emailHint"),
        )
        SbField(
            typed.address.orEmpty(), { typed = typed.copy(address = it) }, optional(t("Adres")), placeholder = t("Straatnaam 1, 1234 AB Stad"),
            keyboard = Keys.name, hint = if (newAddress) t("cashflow.alsoOnInvoices") else null,
        )
        Group(fill = Sb.colors.inset) {
            Disclosure(
                t("cashflow.rateAndTerm"), Look(Lucide.Timer, Hue.Violet),
                joined(parseAmount(rate)?.let(::rateText) ?: t("cashflow.noRate"), days?.let(::termText)), force = checked && (wrongTerm || wrongRate),
            ) {
                AmountField(rate, { rate = it }, optional(t("cashflow.hourlyRate")), unit = t("per uur"))
                SbField(
                    term, { term = it.filter(Char::isDigit).take(3) }, t("cashflow.paymentTerm"), keyboard = Keys.digits, hint = t("cashflow.paymentTermHint"),
                    error = if (checked && wrongTerm) t("cashflow.paymentTermInvalid") else null,
                )
            }
            Disclosure(t("KVK-nummer"), Look(Lucide.Hash, Hue.Cyan), typed.kvkNumber.orEmpty()) {
                SbField(typed.kvkNumber.orEmpty(), { typed = typed.copy(kvkNumber = it) }, t("KVK-nummer"), keyboard = Keys.digits)
            }
            Disclosure(t("Contract"), Look(Lucide.ScrollText, Hue.Sand), contract.file?.name.orEmpty()) {
                AttachmentField(contract.file, { contract = ContractHolder(it) }, t("Contract"), t("Contract.pdf"), onlyPdf = true)
            }
        }
        SaveButton(t(if (client == null) "Klant toevoegen" else "Opslaan")) {
            checked = true
            if (wrongName || wrongEmail || wrongTerm || wrongRate) return@SaveButton haptics.reject()
            val file = contract.file
            val after = typed.copy(
                id = client?.id ?: newRowId(), createdAt = client?.createdAt ?: nowText(), name = typed.name.trim(),
                email = typed.email.orEmpty().orNull(), address = typed.address.orEmpty().orNull(), kvkNumber = typed.kvkNumber.orEmpty().orNull(),
                standardRate = parseAmount(rate), paymentTermDays = days!!, contractPdfPath = file?.url, contractPdfName = file?.name,
            )
            actions.submit(*withUpload(file, CashflowChanges.saveClient(after, client)))
            haptics.confirm()
            onSaved(after)
        }
    }
}

@kotlinx.serialization.Serializable
internal data class ContractHolder(val file: Attached? = null)

/** A new file goes ahead of the change that names it. */
fun withUpload(file: Attached?, change: Change): Array<Change> =
    listOfNotNull(file?.local?.let(CashflowChanges::upload), change).toTypedArray()

@Composable
fun TradeNameSheet(tradeName: TradeName?, onClose: () -> Unit, onSaved: (TradeName) -> Unit) {
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val start = tradeName ?: TradeName(0, "")
    var typed by rememberSaveable(stateSaver = saver(TradeName.serializer())) { mutableStateOf(start) }
    var checked by rememberSaveable { mutableStateOf(false) }
    val wrong = typed.displayName.isBlank()
    SbSheet(onClose, title = t(if (tradeName == null) "Nieuwe handelsnaam" else "Handelsnaam bewerken"), unsaved = typed != start) { _ ->
        SbField(
            typed.displayName, { typed = typed.copy(displayName = it) }, t("cashflow.name"), placeholder = t("bijv. Mijn Bedrijf"), keyboard = Keys.name,
            error = if (checked && wrong) t("Handelsnaam is verplicht.") else null,
        )
        SbField(
            typed.address.orEmpty(), { typed = typed.copy(address = it) }, optional(t("Adres")), placeholder = t("Straatnaam 1, 1234 AB Stad"),
            keyboard = Keys.name,
        )
        SbField(
            typed.iban.orEmpty(), { typed = typed.copy(iban = it) }, t("IBAN"), placeholder = t("NL00 BANK 0000 0000 00"), keyboard = Keys.code,
            hint = t("cashflow.ibanHint"),
        )
        SbField(typed.kvkNumber.orEmpty(), { typed = typed.copy(kvkNumber = it) }, optional(t("KVK-nummer")), keyboard = Keys.digits)
        SbField(typed.vatNumber.orEmpty(), { typed = typed.copy(vatNumber = it) }, optional(t("BTW-nummer")), keyboard = Keys.code)
        SaveButton(t(if (tradeName == null) "Handelsnaam toevoegen" else "Opslaan")) {
            checked = true
            if (wrong) return@SaveButton haptics.reject()
            val after = TradeName(
                tradeName?.id ?: newRowId(), typed.displayName.trim(), typed.address.orEmpty().orNull(), typed.iban.orEmpty().orNull(),
                typed.kvkNumber.orEmpty().orNull(), typed.vatNumber.orEmpty().orNull(), tradeName?.createdAt ?: nowText(), tradeName?.invoiceCount ?: 0,
            )
            actions.submit(CashflowChanges.saveTradeName(after, tradeName))
            haptics.confirm()
            onSaved(after)
        }
    }
}

@Composable
fun ProjectSheet(
    project: Project?,
    clients: List<Client>,
    tradeNames: List<TradeName>,
    onClose: () -> Unit,
    clientId: Long? = null,
    onSaved: (Project) -> Unit,
) {
    val store = LocalCore.current.store
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val start = project ?: Project(0, "", clientId = clientId ?: 0, tradeNameId = tradeNames.singleOrNull()?.id)
    var typed by rememberSaveable(stateSaver = saver(Project.serializer())) { mutableStateOf(start) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var newClient by rememberSaveable { mutableStateOf<String?>(null) }
    val client = clients.firstOrNull { it.id == store.currentId(typed.clientId) }
    val tradeName = tradeNames.firstOrNull { it.id == typed.tradeNameId }
    val isFixed = project != null && project.invoiceCount > 0
    SbSheet(onClose, title = t(if (project == null) "Nieuw project" else "Project bewerken"), unsaved = typed != start) { _ ->
        SbField(
            typed.name, { typed = typed.copy(name = it) }, t("cashflow.name"), placeholder = t("cashflow.projectExample"), keyboard = Keys.last,
            error = if (checked && typed.name.isBlank()) t("Projectnaam is verplicht.") else null,
        )
        if (isFixed) SbField(project!!.clientName, {}, t("Klant"), readOnly = true, hint = t("cashflow.projectClientFixed"))
        else ClientPick(clients, client, if (checked && typed.clientId == 0L) t("Selecteer een klant.") else null, { newClient = it }) { typed = typed.copy(clientId = it.id) }
        Group(fill = Sb.colors.inset) {
            if (tradeNames.isNotEmpty()) Disclosure(t("Handelsnaam"), Look(Lucide.Building2, Hue.Sand), tradeName?.displayName ?: t("cashflow.noTradeName")) {
                PickField(
                    t("Handelsnaam"), typed.tradeNameId?.toString().orEmpty(),
                    listOf(Option("", t("cashflow.noTradeName"))) + tradeNames.map { Option(it.id.toString(), it.displayName) },
                    hint = t("cashflow.projectTradeNameHint"),
                ) { typed = typed.copy(tradeNameId = it.toLongOrNull()) }
            }
            Disclosure(t("Locatie"), Look(Lucide.MapPin, Hue.Cyan), typed.location.orEmpty()) {
                SbField(typed.location.orEmpty(), { typed = typed.copy(location = it) }, t("Locatie"), keyboard = Keys.last)
            }
            Disclosure(t("Omschrijving"), Look(Lucide.AlignLeft, Hue.Violet), typed.description.orEmpty()) {
                SbField(typed.description.orEmpty(), { typed = typed.copy(description = it) }, t("Omschrijving"), singleLine = false, minLines = 3, keyboard = Keys.long)
            }
        }
        SaveButton(t(if (project == null) "Project toevoegen" else "Opslaan")) {
            checked = true
            if (typed.name.isBlank() || typed.clientId == 0L) return@SaveButton haptics.reject()
            val after = typed.copy(
                id = project?.id ?: newRowId(), name = typed.name.trim(), createdAt = project?.createdAt ?: nowText(),
                description = typed.description.orEmpty().orNull(), location = typed.location.orEmpty().orNull(),
                clientId = store.currentId(typed.clientId), clientName = client?.name ?: typed.clientName, clientEmail = client?.email,
                tradeNameDisplay = tradeName?.displayName,
            )
            actions.submit(CashflowChanges.saveProject(after, project))
            haptics.confirm()
            onSaved(after)
        }
    }
    newClient?.let { name ->
        ClientSheet(null, { newClient = null }, name) {
            newClient = null
            typed = typed.copy(clientId = it.id, clientName = it.name)
        }
    }
}

/** Chooses a client by searching, or makes the one that is not there yet. */
@Composable
fun ClientPick(clients: List<Client>, chosen: Client?, error: String?, onCreate: (String) -> Unit, onPick: (Client) -> Unit) = PickField(
    t("Klant"), chosen?.id?.toString().orEmpty(), byRelevance(clients).map { Option(it.id.toString(), it.name, detail = it.address) },
    error = error, createLabel = { if (it.isEmpty()) t("Nieuwe klant") else t("cashflow.addClientNamed", "name" to it) }, onCreate = onCreate,
) { id -> clients.firstOrNull { it.id.toString() == id }?.let(onPick) }

/** Two buttons next to each other under a question. */
@Composable
fun TwoButtons(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        first(Modifier.weight(1f))
        second(Modifier.weight(1f))
    }
