package nl.sbase.finance

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.listSaver
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import nl.sbase.core.text.t

/** Ported from `frontend/src/app/finance/lib/finance-period.ts` and `backend/src/shared/finance.ts`. */
enum class PeriodMode { Month, Year, All, Custom }

const val CUSTOM_PERIOD_MIN_DAYS = 7

@Immutable
data class Period(
    val mode: PeriodMode,
    /** The first day of the selected month or year. */
    val anchor: LocalDate,
    val from: LocalDate,
    val to: LocalDate,
) {
    fun start(earliest: LocalDate): LocalDate = when (mode) {
        PeriodMode.Month -> anchor.withDayOfMonth(1)
        PeriodMode.Year -> anchor.withDayOfYear(1)
        PeriodMode.All -> earliest
        PeriodMode.Custom -> from
    }

    fun end(today: LocalDate): LocalDate = when (mode) {
        PeriodMode.Month -> YearMonth.from(anchor).atEndOfMonth()
        PeriodMode.Year -> LocalDate.of(anchor.year, 12, 31)
        PeriodMode.All -> today
        PeriodMode.Custom -> to
    }.coerceAtMost(today)

    fun canStep(delta: Int, today: LocalDate, earliest: LocalDate): Boolean {
        val bound = if (delta < 0) earliest else today
        val side = when (mode) {
            PeriodMode.Month -> YearMonth.from(bound).compareTo(YearMonth.from(anchor))
            PeriodMode.Year -> bound.year.compareTo(anchor.year)
            else -> 0
        }
        return if (delta < 0) side < 0 else side > 0
    }

    fun step(delta: Int): Period = when (mode) {
        PeriodMode.Month -> copy(anchor = anchor.withDayOfMonth(1).plusMonths(delta.toLong()))
        PeriodMode.Year -> copy(anchor = LocalDate.of(anchor.year + delta, 1, 1))
        else -> this
    }

    /** "december 2026", "2026", "jan 2023 – vandaag", "3 – 9 okt 2026". */
    fun label(earliest: LocalDate): String = when (mode) {
        PeriodMode.Month -> Days.month(anchor)
        PeriodMode.Year -> anchor.year.toString()
        PeriodMode.All -> "${Days.shortMonth(earliest)} – ${t("finance.period.today")}"
        PeriodMode.Custom -> Days.range(from, to)
    }

    companion object {
        fun initial(today: LocalDate): Period {
            val month = today.withDayOfMonth(1)
            return Period(PeriodMode.Month, month, month.minusMonths(5), today)
        }

        val Saver = listSaver<Period, Any>(
            save = { listOf(it.mode.ordinal, it.anchor.toEpochDay(), it.from.toEpochDay(), it.to.toEpochDay()) },
            restore = {
                Period(
                    PeriodMode.entries[it[0] as Int], LocalDate.ofEpochDay(it[1] as Long),
                    LocalDate.ofEpochDay(it[2] as Long), LocalDate.ofEpochDay(it[3] as Long),
                )
            },
        )
    }
}

/** What is wrong with a range that someone chose, as a text key. */
fun customRangeError(from: LocalDate?, to: LocalDate?, today: LocalDate): String? = when {
    from == null || to == null -> "finance.range.invalid"
    to > today -> "finance.range.future"
    from > to -> "finance.range.reversed"
    ChronoUnit.DAYS.between(from, to) + 1 < CUSTOM_PERIOD_MIN_DAYS -> "finance.customPeriodTooShort"
    else -> null
}

fun earliestDate(data: FinanceData, today: LocalDate): LocalDate {
    val first = (data.accounts.asSequence().map { it.openingDate } + data.observations.asSequence().map { it.date })
        .filter { it.isNotEmpty() }.minOrNull()
    return Days.parse(first)?.coerceAtMost(today) ?: today
}
