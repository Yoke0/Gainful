package com.yoke.gainful.feature.transactions.overview

import com.yoke.gainful.model.TransactionType
import kotlinx.datetime.TimeZone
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

internal fun matchesSearch(
    item: TransactionItem,
    query: String,
): Boolean {
    val normalized = query.trim().lowercase()
    if (normalized.isEmpty()) return true
    return item.name.lowercase().contains(normalized) ||
        item.code.lowercase().contains(normalized) ||
        item.pinYin.lowercase().contains(normalized)
}

internal fun filterTransactions(
    items: List<TransactionItem>,
    type: TransactionType?,
    query: String,
): List<TransactionItem> =
    items.filter { item ->
        (type == null || item.type == type) && matchesSearch(item, query)
    }
