package com.yoke.gainful.feature.transactions.overview

import com.yoke.gainful.model.TransactionType
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal data class TransactionSummary(
    val buyAmount: Double = 0.0,
    val sellAmount: Double = 0.0,
    val dividendAmount: Double = 0.0,
    val fee: Double = 0.0,
) {
    // BUY amount includes fees and SELL amount is already net of fees; do not deduct fee again.
    val netFlow: Double get() = sellAmount + dividendAmount - buyAmount
    val isNetInflow: Boolean get() = netFlow >= 0
}

internal fun summarize(items: List<TransactionItem>): TransactionSummary =
    items.fold(TransactionSummary()) { acc, item ->
        when (item.type) {
            TransactionType.BUY -> {
                acc.copy(
                    buyAmount = acc.buyAmount + item.amount,
                    fee = acc.fee + item.fee,
                )
            }

            TransactionType.SELL -> {
                acc.copy(
                    sellAmount = acc.sellAmount + item.amount,
                    fee = acc.fee + item.fee,
                )
            }

            TransactionType.DIVIDEND -> {
                acc.copy(
                    dividendAmount = acc.dividendAmount + item.amount,
                )
            }
        }
    }

internal data class MonthGroup(
    val year: Int,
    val month: Int,
    val items: List<TransactionItem>,
) {
    val count: Int get() = items.size
    val summary: TransactionSummary = summarize(items)
}

/** Groups transactions by local calendar month, newest month first; item order is preserved. */
internal fun groupByMonth(
    items: List<TransactionItem>,
    timeZone: TimeZone,
): List<MonthGroup> =
    items
        .groupBy { item ->
            val dateTime = Instant.fromEpochMilliseconds(item.tradeDate).toLocalDateTime(timeZone)
            dateTime.year to dateTime.month.number
        }.map { (key, groupItems) ->
            MonthGroup(year = key.first, month = key.second, items = groupItems)
        }.sortedWith(compareByDescending<MonthGroup> { it.year }.thenByDescending { it.month })

enum class TransactionDatePreset(
    internal val months: Int?,
) {
    ALL(null),
    LAST_MONTH(1),
    LAST_THREE_MONTHS(3),
    LAST_YEAR(12),
    CUSTOM(null),
}

data class TransactionFilter(
    val type: TransactionType? = null,
    val datePreset: TransactionDatePreset = TransactionDatePreset.ALL,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
    val assetId: String? = null,
) {
    val isDateFilterActive: Boolean
        get() =
            datePreset != TransactionDatePreset.ALL &&
                (datePreset != TransactionDatePreset.CUSTOM || customStartDate != null || customEndDate != null)

    val activeCount: Int
        get() =
            (if (type != null) 1 else 0) +
                (if (isDateFilterActive) 1 else 0) +
                (if (assetId != null) 1 else 0)

    val isActive: Boolean get() = activeCount > 0

    fun normalized(): TransactionFilter =
        if (datePreset == TransactionDatePreset.CUSTOM && customStartDate == null && customEndDate == null) {
            copy(datePreset = TransactionDatePreset.ALL)
        } else {
            this
        }
}

internal fun filterTransactions(
    items: List<TransactionItem>,
    filter: TransactionFilter,
    today: LocalDate,
    timeZone: TimeZone,
): List<TransactionItem> =
    items.filter { item ->
        if (filter.type != null && item.type != filter.type) return@filter false
        if (filter.assetId != null && item.assetId != filter.assetId) return@filter false

        val date = Instant.fromEpochMilliseconds(item.tradeDate).toLocalDateTime(timeZone).date
        when (filter.datePreset) {
            TransactionDatePreset.ALL -> {
                true
            }

            TransactionDatePreset.CUSTOM -> {
                (filter.customStartDate == null || date >= filter.customStartDate) &&
                    (filter.customEndDate == null || date <= filter.customEndDate)
            }

            else -> {
                val cutoff = today.minus(filter.datePreset.months ?: 0, DateTimeUnit.MONTH)
                date >= cutoff
            }
        }
    }
