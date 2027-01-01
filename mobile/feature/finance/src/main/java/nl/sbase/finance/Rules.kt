package nl.sbase.finance

import java.security.MessageDigest
import java.text.Collator
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.roundToLong
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import nl.sbase.core.ui.Dates

/** Ported from `backend/src/shared/finance.ts` and `backend/src/modules/finance/subscriptions.ts`. */
const val ACCOUNT_NAME_MAX = 30
const val NAME_MAX = 120
const val PAGE_SIZE = 1000
const val IMPORT_MAX_BYTES = 2 * 1024 * 1024
const val BUDGET_STEP_CENTS = 5000L

val accountIcons = listOf("piggy", "cap", "coin", "note", "invoice", "hand", "wallet", "card", "house", "case")
val accountColors = listOf("green", "lime", "yellow", "orange", "pink", "violet", "blue", "cyan")
val transactionMethods = listOf(
    "transferForm", "terminal", "misc", "branchTransfer", "cashMachine", "ideal", "wero", "directDebit", "onlineBanking",
    "branchWithdrawal", "transfer", "deposit",
)

data class Appearance(val icon: String, val color: String)

fun appearanceOf(icon: String?, color: String?, type: String): Appearance {
    val (shape, tint) = when (type) {
        "savings" -> "piggy" to "violet"
        "current" -> "wallet" to "green"
        else -> "card" to "blue"
    }
    return Appearance(icon?.takeIf { it in accountIcons } ?: shape, color?.takeIf { it in accountColors } ?: tint)
}

fun appearanceOf(account: Account) = appearanceOf(account.icon, account.color, account.type)

private const val SPACE = "[\\s\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff]+"
private val SPACES = Regex(SPACE)
private val EDGES = Regex("^$SPACE|$SPACE$")

/** The same as in JavaScript, which counts more characters as white space than Kotlin does. */
fun counterpartyName(name: String): String = name.replace(EDGES, "").replace(SPACES, " ").lowercase()

/** Identifies a payee on an account; the id of a subscription is the key of its first one. */
fun sourceKey(accountId: Long, name: String): String {
    val text = JsonArray(listOf(JsonPrimitive(accountId), JsonPrimitive(counterpartyName(name)))).toString()
    return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}

enum class Cadence(val key: String, val days: Double, val tolerance: Int, val perYear: Int, val addDays: Long, val addMonths: Long) {
    Weekly("weekly", 7.0, 2, 52, 7, 0),
    Fortnightly("fortnightly", 14.0, 3, 26, 14, 0),
    FourWeekly("fourWeekly", 28.0, 2, 13, 28, 0),
    Monthly("monthly", 365.25 / 12, 6, 12, 0, 1),
    Quarterly("quarterly", 365.25 / 4, 8, 4, 0, 3),
    Yearly("yearly", 365.25, 15, 1, 0, 12),
    Irregular("irregular", 0.0, 0, 0, 0, 0);

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key }
    }
}

/** Whether payments are still coming in, apart from what the user said about it. */
fun isCurrent(cadence: String, lastDate: String, asOf: String): Boolean {
    if (cadence == Cadence.Irregular.key) return true
    val rule = Cadence.of(cadence) ?: return false
    val last = Days.parse(lastDate) ?: return false
    val now = Days.parse(asOf) ?: return false
    return ChronoUnit.DAYS.between(last, now) <= rule.days + max(7, rule.tolerance * 2)
}

fun monthlyAverage(totalCents: Long, firstDate: String, lastDate: String): Long {
    val first = Days.parse(firstDate) ?: return totalCents
    val last = Days.parse(lastDate) ?: return totalCents
    val months = (last.year * 12 + last.monthValue) - (first.year * 12 + first.monthValue) + 1
    return (totalCents.toDouble() / max(1, months)).roundToLong()
}

/** What the server will make of the payments to one payee once the user has said how often they come. */
fun subscriptionFrom(payments: List<Transaction>, cadence: Cadence, lastImported: String, asOf: String): Subscription? {
    val ordered = payments.filter { it.amountCents < 0 && !it.internalTransfer && it.date <= asOf }.sortedWith(compareBy({ it.date }, { it.id }))
    val last = ordered.lastOrNull() ?: return null
    val total = ordered.sumOf { -it.amountCents }
    val payment = -last.amountCents
    val irregular = cadence == Cadence.Irregular
    val monthly = if (irregular) monthlyAverage(total, ordered.first().date, lastImported)
    else (payment.toDouble() * cadence.perYear / 12).roundToLong()
    val id = sourceKey(last.accountId, last.name)
    return Subscription(
        id, listOf(id), listOf(last.accountId), last.accountId, last.name.trim(), cadence.key, payment, monthly,
        if (irregular) monthly * 12 else payment * cadence.perYear, total, ordered.size, ordered.first().date, last.date,
        isCurrent(cadence.key, last.date, asOf), false,
    )
}

/** The first [count] payment dates after [today]. Months keep the day of the last payment, or the end of the month. */
fun upcomingPayments(entry: Subscription, today: LocalDate, count: Int = 3): List<LocalDate> {
    val cadence = Cadence.of(entry.cadence)?.takeIf { it != Cadence.Irregular } ?: return emptyList()
    val last = Days.parse(entry.lastDate) ?: return emptyList()
    return generateSequence(1L) { it + 1 }.take(10_000).map { last.plusDays(cadence.addDays * it).plusMonths(cadence.addMonths * it) }
        .filter { it > today }.take(count).toList()
}

private val byName: Comparator<String> = Collator.getInstance(Dates.dutch).let { collator -> Comparator { a, b -> collator.compare(a, b) } }

/** Order and totals after the entries changed, as `FinanceSubscriptionService.list` gives them. */
fun Subscriptions.withEntries(changed: List<Subscription>): Subscriptions {
    val sorted = changed.sortedWith(compareByDescending<Subscription> { it.active }.thenByDescending { it.monthlyCents }.thenBy(byName) { it.name })
    val active = sorted.filter { it.active }
    return copy(
        entries = sorted,
        monthlyCents = active.sumOf { it.monthlyCents },
        yearlyCents = active.sumOf { it.yearlyCents },
        totalCents = sorted.sumOf { it.totalCents },
    )
}

/** One subscription out of several. The newest payment decides the amount and how often it comes. */
fun mergeSubscriptions(entries: List<Subscription>, name: String, lastImported: Map<Long, String>, asOf: String): Subscription {
    val ordered = entries.sortedWith(compareBy({ it.lastDate }, { it.id }))
    val latest = ordered.last()
    val total = ordered.sumOf { it.totalCents }
    val first = ordered.minOf { it.firstDate }
    val accounts = ordered.flatMap { it.accountIds }.distinct()
    val inactive = entries.any { it.inactive }
    val monthly = if (latest.cadence != Cadence.Irregular.key) latest.monthlyCents
    else monthlyAverage(total, first, accounts.mapNotNull { lastImported[it] }.maxOrNull() ?: latest.lastDate)
    return latest.copy(
        id = entries.first().id,
        name = name,
        sourceKeys = ordered.flatMap { it.sourceKeys },
        accountIds = accounts,
        inactive = inactive,
        active = !inactive && isCurrent(latest.cadence, latest.lastDate, asOf),
        monthlyCents = monthly,
        yearlyCents = if (latest.cadence == Cadence.Irregular.key) monthly * 12 else latest.yearlyCents,
        totalCents = total,
        paymentCount = ordered.sumOf { it.paymentCount },
        firstDate = first,
    )
}

fun budgetDaysLeft(month: LocalDate, today: LocalDate): Int? {
    val first = today.withDayOfMonth(1)
    return if (month.withDayOfMonth(1) < first) null else if (month.withDayOfMonth(1) > first) month.lengthOfMonth() else today.lengthOfMonth() - today.dayOfMonth
}
