package com.yoke.gainful.feature.transactions.overview

import com.yoke.gainful.model.TransactionType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TransactionsGroupingTest {
    private val utc = TimeZone.UTC

    @Test
    fun summarizeSplitsAmountsByTypeAndSumsFee() {
        val items =
            listOf(
                item("buy", TransactionType.BUY, amount = 1000.0, fee = 5.0, date = "2025-07-10T10:15:00"),
                item("sell", TransactionType.SELL, amount = 400.0, fee = 2.0, date = "2025-07-08T14:30:00"),
                item("dividend", TransactionType.DIVIDEND, amount = 25.0, fee = 0.0, date = "2025-06-18T13:55:00"),
            )

        val summary = summarize(items)

        assertEquals(1000.0, summary.buyAmount)
        assertEquals(400.0, summary.sellAmount)
        assertEquals(25.0, summary.dividendAmount)
        assertEquals(7.0, summary.fee)
        assertEquals(400.0 + 25.0 - 1000.0, summary.netFlow)
        assertFalse(summary.isNetInflow)
    }

    @Test
    fun netFlowUsesCashAmountsWithoutDeductingFeesTwice() {
        // Buy 100 shares at 10 plus a 5 fee; sell at 12 less a 3 fee.
        val items =
            listOf(
                item("buy", TransactionType.BUY, amount = 1005.0, fee = 5.0),
                item("sell", TransactionType.SELL, amount = 1197.0, fee = 3.0),
                item("dividend", TransactionType.DIVIDEND, amount = 25.0),
            )

        val summary = summarize(items)

        assertEquals(8.0, summary.fee)
        assertEquals(217.0, summary.netFlow)
        assertTrue(summary.isNetInflow)
        assertEquals(217.0, groupByMonth(items, utc).single().summary.netFlow)
    }

    @Test
    fun summarizeEmptyListIsZero() {
        val summary = summarize(emptyList())

        assertEquals(0.0, summary.buyAmount)
        assertEquals(0.0, summary.sellAmount)
        assertEquals(0.0, summary.dividendAmount)
        assertEquals(0.0, summary.fee)
        assertEquals(0.0, summary.netFlow)
        assertTrue(summary.isNetInflow)
    }

    @Test
    fun groupByMonthSortsNewestMonthFirstAndKeepsItemOrder() {
        val items =
            listOf(
                item("a", TransactionType.BUY, date = "2025-07-10T10:15:00"),
                item("b", TransactionType.SELL, date = "2025-07-08T14:30:00"),
                item("c", TransactionType.BUY, date = "2025-06-30T09:42:00"),
                item("d", TransactionType.BUY, date = "2025-01-06T09:35:00"),
            )

        val groups = groupByMonth(items, utc)

        assertEquals(listOf(2025 to 7, 2025 to 6, 2025 to 1), groups.map { it.year to it.month })
        assertEquals(listOf("a", "b"), groups[0].items.map { it.id })
        assertEquals(2, groups[0].count)
        assertEquals(listOf("c"), groups[1].items.map { it.id })
        assertEquals(listOf("d"), groups[2].items.map { it.id })
    }

    @Test
    fun groupByMonthUsesTheProvidedTimeZone() {
        // 2025-07-01T00:30Z is still 2025-06-30 in UTC-8.
        val items = listOf(item("edge", TransactionType.BUY, date = "2025-07-01T00:30:00"))

        val utcGroup = groupByMonth(items, TimeZone.UTC).single()
        val pacificGroup = groupByMonth(items, TimeZoneContext.System.get("UTC-08:00")).single()

        assertEquals(7, utcGroup.month)
        assertEquals(6, pacificGroup.month)
    }

    @Test
    fun filterTransactionsAppliesTypeAndAsset() {
        val items =
            listOf(
                item("buy", TransactionType.BUY, name = "比亚迪", code = "002594"),
                item("sell", TransactionType.SELL, name = "隆基绿能", code = "601012"),
            )
        val today = LocalDate(2025, 7, 10)

        assertEquals(
            listOf("buy"),
            filterTransactions(items, TransactionFilter(type = TransactionType.BUY), today, utc).map { it.id },
        )
        assertEquals(
            listOf("sell"),
            filterTransactions(items, TransactionFilter(assetId = "601012"), today, utc).map { it.id },
        )
        assertEquals(
            listOf("buy"),
            filterTransactions(
                items,
                TransactionFilter(type = TransactionType.BUY, assetId = "002594"),
                today,
                utc,
            ).map { it.id },
        )
        assertTrue(filterTransactions(items, TransactionFilter(type = TransactionType.DIVIDEND), today, utc).isEmpty())
    }

    @Test
    fun filterTransactionsAppliesRelativeDatePresets() {
        val items =
            listOf(
                item("current", TransactionType.BUY, date = "2025-07-10T10:15:00"),
                item("lastMonth", TransactionType.BUY, date = "2025-06-15T10:15:00"),
                item("threeMonths", TransactionType.BUY, date = "2025-05-01T10:15:00"),
                item("lastYear", TransactionType.BUY, date = "2024-12-31T10:15:00"),
            )
        val today = LocalDate(2025, 7, 10)

        assertEquals(
            listOf("current", "lastMonth"),
            filterTransactions(items, TransactionFilter(datePreset = TransactionDatePreset.LAST_MONTH), today, utc)
                .map { it.id },
        )
        assertEquals(
            listOf("current", "lastMonth", "threeMonths"),
            filterTransactions(items, TransactionFilter(datePreset = TransactionDatePreset.LAST_THREE_MONTHS), today, utc)
                .map { it.id },
        )
        assertEquals(
            listOf("current", "lastMonth", "threeMonths", "lastYear"),
            filterTransactions(items, TransactionFilter(datePreset = TransactionDatePreset.LAST_YEAR), today, utc)
                .map { it.id },
        )
    }

    @Test
    fun filterTransactionsAppliesCustomDateBoundsInclusively() {
        val items =
            listOf(
                item("start", TransactionType.BUY, date = "2025-06-01T00:00:00"),
                item("middle", TransactionType.BUY, date = "2025-06-15T10:15:00"),
                item("end", TransactionType.BUY, date = "2025-06-30T23:59:00"),
                item("outside", TransactionType.BUY, date = "2025-07-01T00:00:00"),
            )
        val today = LocalDate(2025, 7, 10)

        val custom =
            TransactionFilter(
                datePreset = TransactionDatePreset.CUSTOM,
                customStartDate = LocalDate(2025, 6, 1),
                customEndDate = LocalDate(2025, 6, 30),
            )
        assertEquals(
            listOf("start", "middle", "end"),
            filterTransactions(items, custom, today, utc).map { it.id },
        )
        assertEquals(
            listOf("end", "outside"),
            filterTransactions(
                items,
                TransactionFilter(
                    datePreset = TransactionDatePreset.CUSTOM,
                    customStartDate = LocalDate(2025, 6, 30),
                ),
                today,
                utc,
            ).map { it.id },
        )
        assertEquals(
            listOf("start", "middle"),
            filterTransactions(
                items,
                TransactionFilter(
                    datePreset = TransactionDatePreset.CUSTOM,
                    customEndDate = LocalDate(2025, 6, 15),
                ),
                today,
                utc,
            ).map { it.id },
        )
    }

    @Test
    fun filterCountsActiveDimensions() {
        assertFalse(TransactionFilter().isActive)
        assertEquals(0, TransactionFilter().activeCount)
        assertEquals(
            3,
            TransactionFilter(
                type = TransactionType.BUY,
                datePreset = TransactionDatePreset.CUSTOM,
                customStartDate = LocalDate(2025, 1, 1),
                assetId = "600036",
            ).activeCount,
        )
        assertEquals(
            0,
            TransactionFilter(
                datePreset = TransactionDatePreset.ALL,
                customStartDate = LocalDate(2025, 1, 1),
            ).activeCount,
        )
        assertEquals(0, TransactionFilter(datePreset = TransactionDatePreset.CUSTOM).activeCount)
        assertFalse(TransactionFilter(datePreset = TransactionDatePreset.CUSTOM).isDateFilterActive)
    }

    @Test
    fun normalizedDropsEmptyCustomDateRange() {
        val emptyCustom = TransactionFilter(type = TransactionType.BUY, datePreset = TransactionDatePreset.CUSTOM)

        val normalized = emptyCustom.normalized()

        assertEquals(TransactionDatePreset.ALL, normalized.datePreset)
        assertEquals(TransactionType.BUY, normalized.type)
        val customWithStart =
            TransactionFilter(
                datePreset = TransactionDatePreset.CUSTOM,
                customStartDate = LocalDate(2025, 1, 1),
            )
        assertEquals(customWithStart, customWithStart.normalized())
    }

    private fun item(
        id: String,
        type: TransactionType = TransactionType.BUY,
        name: String = id,
        code: String = id,
        pinYin: String = "",
        amount: Double = 0.0,
        fee: Double = 0.0,
        date: String = "2025-07-10T10:15:00",
    ): TransactionItem =
        TransactionItem(
            id = id,
            assetId = code,
            code = code,
            name = name,
            pinYin = pinYin,
            type = type,
            price = 0.0,
            quantity = 0.0,
            amount = amount,
            fee = fee,
            tradeDate = LocalDateTime.parse(date).toInstant(utc, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds(),
            timestamp = 0L,
        )
}
