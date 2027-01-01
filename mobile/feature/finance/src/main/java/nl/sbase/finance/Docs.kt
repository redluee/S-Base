package nl.sbase.finance

import java.time.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.net.encode
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.bool
import nl.sbase.core.store.doc
import nl.sbase.core.store.long
import nl.sbase.core.store.string
import nl.sbase.core.text.t

private const val MODULE = "finance"

/** For what only an import or a wipe changes, so that renaming a subscription does not load years of data again. */
const val LEDGER = "finance.ledger"

object FinanceDocs {
    val data: Doc<FinanceData> = doc("/finance/", MODULE, reduce = ::reduceData)
    val subscriptions: Doc<Subscriptions> = doc("/finance/subscriptions", MODULE, reduce = ::reduceSubscriptions)

    /** Without a date the server takes today, so the address stays the same and yesterday's answer still works offline. */
    val history: Doc<History> = doc("/finance/dashboard?period=all", LEDGER, freshForMs = LEDGER_FRESH_MS)

    fun transactions(page: Int): Doc<TransactionPage> =
        doc("/finance/transactions?page=$page&pageSize=$PAGE_SIZE", LEDGER, freshForMs = LEDGER_FRESH_MS)

    /** Only for the budget of a month that has passed, which depends on the subscriptions of then. */
    fun month(end: LocalDate): Doc<MonthReport> = doc("/finance/dashboard?period=month&date=$end", MODULE)
    fun budgetRows(end: LocalDate, page: Int): Doc<TransactionPage> = doc("/finance/budget/transactions?date=$end&page=$page", MODULE)
    fun breakdown(income: Boolean, start: LocalDate, end: LocalDate): Doc<Breakdown> =
        doc("/finance/breakdown?direction=${if (income) "income" else "spending"}&start=$start&end=$end", LEDGER)

    val needed: List<Doc<*>> get() = listOf(data, subscriptions, history, transactions(1))

    private const val LEDGER_FRESH_MS = 10 * 60_000L
}

object FinanceChanges {
    fun budget(cents: Long?) = Change(
        MODULE, "finance.budget", "PUT", "/finance/settings/budget", body("monthlyBudgetCents" to cents),
        merge = "finance.budget",
        label = if (cents == null) t("finance.settings.budget.cleared") else t("finance.settings.budget.savedTo", "amount" to Money.exact(cents)),
    )

    fun appearance(id: Long, name: String, icon: String?, color: String?) = Change(
        MODULE, "finance.account.appearance", "PUT", "/finance/accounts/$id/appearance",
        body("name" to name, "icon" to icon, "color" to color),
        merge = "finance.account.$id",
        label = t("finance.accounts.saved", "name" to name),
    )

    fun rename(entry: Subscription, name: String) = Change(
        MODULE, "finance.subscription.rename", "PUT", "/finance/subscriptions/name", body("id" to entry.id, "name" to name),
        label = t("finance.subs.renamed", "name" to name),
    )

    fun setInactive(entry: Subscription, inactive: Boolean) = Change(
        MODULE, "finance.subscription.inactive", "PUT", "/finance/subscriptions/inactive",
        body("id" to entry.id, "inactive" to inactive),
        label = t(if (inactive) "finance.subs.nowInactive" else "finance.subs.nowActive", "name" to entry.name),
    )

    fun remove(entry: Subscription) = Change(
        MODULE, "finance.subscription.remove", "DELETE", "/finance/subscriptions", body("id" to entry.id),
        label = t("finance.subs.deleted", "name" to entry.name),
    )

    /** [lastImported] is the last known transaction day per account, needed for the average of irregular payments. */
    fun merge(ids: List<String>, name: String, lastImported: Map<Long, String>) = Change(
        MODULE, "finance.subscription.merge", "POST", "/finance/subscriptions/merge-many", body("ids" to ids, "name" to name),
        args = body("lastImported" to lastImported),
        label = t("finance.subs.merged", "name" to name),
    )

    fun add(row: Transaction, cadence: Cadence, expected: Subscription?) = Change(
        MODULE, "finance.subscription.add", "POST", "/finance/subscriptions",
        body("transactionId" to row.id, "cadence" to cadence.key),
        args = expected?.let { body("entry" to Subscription.serializer().encode(it)) },
        label = t("finance.subs.added", "name" to row.name.trim()),
    )
}

internal fun reduceData(value: FinanceData?, change: Change): FinanceData? {
    if (value == null) return null
    return when (change.kind) {
        "finance.budget" -> value.copy(monthlyBudgetCents = change.body?.long("monthlyBudgetCents"))
        "finance.account.appearance" -> {
            val id = change.id("accounts")
            val fields = change.body ?: return value
            value.copy(
                accounts = value.accounts.map { account ->
                    if (account.id != id) account
                    else account.copy(
                        name = fields.string("name")?.trim()?.ifEmpty { null } ?: account.originalName ?: account.name,
                        icon = fields.string("icon"),
                        color = fields.string("color"),
                    )
                },
            )
        }
        else -> value
    }
}

internal fun reduceSubscriptions(value: Subscriptions?, change: Change): Subscriptions? {
    if (value == null || !change.kind.startsWith("finance.subscription.")) return value
    val id = change.body?.string("id")
    fun changed(update: (Subscription) -> Subscription?) =
        value.withEntries(value.entries.mapNotNull { if (it.id == id) update(it) else it })
    return when (change.kind.substringAfterLast('.')) {
        "rename" -> changed { it.copy(name = change.body?.string("name")?.trim() ?: it.name) }
        "inactive" -> changed {
            val inactive = change.body?.bool("inactive") ?: it.inactive
            it.copy(inactive = inactive, active = !inactive && isCurrent(it.cadence, it.lastDate, value.asOf))
        }
        "remove" -> changed { null }
        "merge" -> merged(value, change)
        "add" -> added(value, change)
        else -> value
    }
}

private fun merged(value: Subscriptions, change: Change): Subscriptions {
    val ids = (change.body?.get("ids") as? kotlinx.serialization.json.JsonArray)
        ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } ?: return value
    val chosen = ids.mapNotNull { id -> value.entries.firstOrNull { it.id == id } }
    if (chosen.size < 2) return value
    val imported = (change.args?.get("lastImported") as? JsonObject).orEmpty()
    val name = change.body?.string("name")?.trim()?.ifEmpty { null } ?: chosen.first().name
    val one = mergeSubscriptions(chosen, name, imported.keys.associate { it.toLong() to JsonObject(imported).string(it).orEmpty() }, value.asOf)
    return value.withEntries(value.entries.filter { it.id !in ids } + one)
}

private fun added(value: Subscriptions, change: Change): Subscriptions {
    val entry = change.args?.get("entry")?.jsonObject?.let { AppJson.decodeFromJsonElement(Subscription.serializer(), it) } ?: return value
    val existing = value.entries.firstOrNull { entry.id in it.sourceKeys }
    return when {
        existing == null -> value.withEntries(value.entries + entry)
        // Part of a merged one: how that turns out depends on the others, so that waits for the server.
        existing.sourceKeys.size > 1 -> value
        else -> value.withEntries(
            value.entries.map {
                if (it.id == existing.id) entry.copy(name = it.name, inactive = it.inactive, active = entry.active && !it.inactive) else it
            },
        )
    }
}
