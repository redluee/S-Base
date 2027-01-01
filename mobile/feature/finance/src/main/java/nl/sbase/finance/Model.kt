package nl.sbase.finance

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** The answers of `/api/finance`, see `backend/src/types/finance.ts`. Amounts are whole cents. */
@Serializable
@Immutable
data class FinanceData(
    val monthlyBudgetCents: Long? = null,
    val accounts: List<Account> = emptyList(),
    val observations: List<Observation> = emptyList(),
    val today: String = "",
)

@Serializable
@Immutable
data class Account(
    val id: Long,
    val name: String = "",
    val originalName: String? = null,
    val icon: String? = null,
    val color: String? = null,
    val bank: String? = null,
    /** `current`, `savings`, or `untracked` for one that the server derives from transfers. */
    val type: String = "current",
    val openingDate: String = "",
    val archived: Boolean = false,
    val inferred: Boolean = false,
)

@Serializable
data class Observation(val accountId: Long, val date: String, val balanceCents: Long)

@Serializable
@Immutable
data class Transaction(
    val id: Long,
    val accountId: Long,
    val date: String,
    val amountCents: Long,
    val name: String = "",
    val description: String = "",
    val internalTransfer: Boolean = false,
    val counterpartyAccountId: Long? = null,
    val method: String? = null,
)

@Serializable
@Immutable
data class TransactionPage(
    val entries: List<Transaction> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val pageSize: Int = 50,
)

@Serializable
@Immutable
data class Subscription(
    val id: String,
    val sourceKeys: List<String> = emptyList(),
    val accountIds: List<Long> = emptyList(),
    val accountId: Long = 0,
    val name: String = "",
    val cadence: String = "monthly",
    val paymentCents: Long = 0,
    val monthlyCents: Long = 0,
    val yearlyCents: Long = 0,
    val totalCents: Long = 0,
    val paymentCount: Int = 0,
    val firstDate: String = "",
    val lastDate: String = "",
    val active: Boolean = true,
    val inactive: Boolean = false,
)

@Serializable
@Immutable
data class Subscriptions(
    val entries: List<Subscription> = emptyList(),
    val monthlyCents: Long = 0,
    val yearlyCents: Long = 0,
    val totalCents: Long = 0,
    val asOf: String = "",
    val lastImportedDate: String? = null,
)

@Serializable
data class MonthBudget(val month: String, val limitCents: Long, val spendingCents: Long)

@Serializable
data class MonthReport(val budget: MonthBudget? = null)

@Serializable
@Immutable
data class Breakdown(val totalCents: Long = 0, val transactionCount: Int = 0, val groups: List<BreakdownGroup> = emptyList())

@Serializable
data class BreakdownGroup(val key: String, val name: String = "", val iban: String? = null, val totalCents: Long = 0, val count: Int = 0)

@Serializable
private data class SnapshotAccount(
    val id: Long,
    val name: String = "",
    val originalName: String? = null,
    val icon: String? = null,
    val color: String? = null,
    val bank: String? = null,
    val type: String = "current",
    val openingDate: String = "",
    val archived: Boolean = false,
    val inferred: Boolean = false,
    val balanceCents: Long? = null,
    val lastDate: String? = null,
)

@Serializable
private data class Snapshot(val date: String, val accounts: List<SnapshotAccount> = emptyList())

@Serializable
private data class AllTimeReport(val startDate: String, val endDate: String, val history: List<Snapshot> = emptyList())

/**
 * The balance of every account on every day, from `GET /finance/dashboard?period=all`. The answer repeats each account
 * for each day; only the numbers are kept, because years of it have to fit in memory and be searched while scrubbing.
 */
@Serializable(with = HistorySerializer::class)
class History(val start: LocalDate, val days: Int, val tracks: List<Track>) {
    val end: LocalDate get() = start.plusDays(days - 1L)

    /** Days after the last known one have the same balances: nothing was imported for them. */
    fun indexOf(date: LocalDate): Int = ChronoUnit.DAYS.between(start, date).coerceIn(-1L, days - 1L).toInt()
}

class Track(val account: Account, val balances: LongArray, val lastSeen: IntArray) {
    val openingDay: LocalDate? = runCatching { LocalDate.parse(account.openingDate) }.getOrNull()
    fun balanceAt(index: Int): Long? = balances.getOrNull(index)?.takeIf { it != UNKNOWN }
    fun lastDateAt(index: Int): LocalDate? = lastSeen.getOrNull(index)?.takeIf { it != NEVER }?.let { LocalDate.ofEpochDay(it.toLong()) }

    companion object {
        const val UNKNOWN = Long.MIN_VALUE
        const val NEVER = Int.MIN_VALUE
    }
}

object HistorySerializer : KSerializer<History> {
    private val answer = AllTimeReport.serializer()
    override val descriptor = SerialDescriptor("nl.sbase.finance.History", answer.descriptor)

    override fun deserialize(decoder: Decoder): History {
        val report = decoder.decodeSerializableValue(answer)
        val days = report.history.size
        val accounts = LinkedHashMap<Long, SnapshotAccount>()
        for (point in report.history) for (account in point.accounts) accounts.putIfAbsent(account.id, account)
        val balances = accounts.keys.associateWith { LongArray(days) { Track.UNKNOWN } }
        val seen = accounts.keys.associateWith { IntArray(days) { Track.NEVER } }
        val parsed = HashMap<String, Int>()
        report.history.forEachIndexed { index, point ->
            for (account in point.accounts) {
                account.balanceCents?.let { balances.getValue(account.id)[index] = it }
                account.lastDate?.let { date ->
                    seen.getValue(account.id)[index] = parsed.getOrPut(date) { LocalDate.parse(date).toEpochDay().toInt() }
                }
            }
        }
        return History(LocalDate.parse(report.startDate), days, accounts.values.map { it.track(balances.getValue(it.id), seen.getValue(it.id)) })
    }

    private fun SnapshotAccount.track(balances: LongArray, seen: IntArray) =
        Track(Account(id, name, originalName, icon, color, bank, type, openingDate, archived, inferred), balances, seen)

    override fun serialize(encoder: Encoder, value: History) {
        val history = List(value.days) { index ->
            val day = value.start.plusDays(index.toLong())
            Snapshot(
                day.toString(),
                value.tracks.filter { it.openingDay == null || it.openingDay <= day }.map { track ->
                    with(track.account) {
                        SnapshotAccount(
                            id, name, originalName, icon, color, bank, type, openingDate, archived, inferred,
                            track.balanceAt(index), track.lastDateAt(index)?.toString(),
                        )
                    }
                },
            )
        }
        encoder.encodeSerializableValue(answer, AllTimeReport(value.start.toString(), value.end.toString(), history))
    }
}

@Serializable
data class ImportBalance(val date: String, val balanceCents: Long)

@Serializable
@Immutable
data class ImportSource(
    val sourceKey: String,
    val label: String = "",
    val bank: String? = null,
    val suggestedType: String? = null,
    val suggestedName: String? = null,
    val reconstructedRowCount: Int = 0,
    val matchedAccountId: Long? = null,
    val needsBalance: Boolean = false,
    val firstDate: String? = null,
    val lastDate: String? = null,
    val rowCount: Int = 0,
    val balances: List<ImportBalance> = emptyList(),
)

@Serializable
@Immutable
data class ImportPreview(val format: String, val sources: List<ImportSource> = emptyList(), val rowCount: Int = 0)

@Serializable
@Immutable
data class ImportResult(
    val createdAccounts: Int = 0,
    val inserted: Int = 0,
    val updated: Int = 0,
    val unchanged: Int = 0,
    val transactionsInserted: Int = 0,
    val transactionsRemoved: Int = 0,
)
