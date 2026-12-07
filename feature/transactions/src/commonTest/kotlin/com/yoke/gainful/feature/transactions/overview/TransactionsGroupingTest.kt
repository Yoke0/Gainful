package com.yoke.gainful.feature.transactions.overview

import com.yoke.gainful.model.TransactionType
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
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
        val pacificGroup = groupByMonth(items, TimeZone.of("UTC-08:00")).single()

        assertEquals(7, utcGroup.month)
        assertEquals(6, pacificGroup.month)
    }

    @Test
    fun matchesSearchCoversNameCodeAndPinyin() {
        val transaction =
            item(
                id = "byd",
                name = "比亚迪",
                code = "002594",
                pinYin = "BYD",
            )

        assertTrue(matchesSearch(transaction, "比亚迪"))
        assertTrue(matchesSearch(transaction, "0025"))
        assertTrue(matchesSearch(transaction, "byd"))
        assertTrue(matchesSearch(transaction, "  BYD  "))
        assertTrue(matchesSearch(transaction, ""))
        assertFalse(matchesSearch(transaction, "茅台"))
    }

    @Test
    fun filterTransactionsAppliesTypeAndQuery() {
        val items =
            listOf(
                item("buy", TransactionType.BUY, name = "比亚迪", code = "002594", pinYin = "BYD"),
                item("sell", TransactionType.SELL, name = "隆基绿能", code = "601012", pinYin = "LJLN"),
            )

        assertEquals(listOf("buy"), filterTransactions(items, TransactionType.BUY, "").map { it.id })
        assertEquals(listOf("sell"), filterTransactions(items, null, "ljln").map { it.id })
        assertEquals(listOf("buy"), filterTransactions(items, TransactionType.BUY, "byd").map { it.id })
        assertTrue(filterTransactions(items, TransactionType.DIVIDEND, "").isEmpty())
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
            tradeDate = LocalDateTime.parse(date).toInstant(utc).toEpochMilliseconds(),
            timestamp = 0L,
        )
}
