package com.yoke.gainful.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TransactionPnlTest {
    @Test
    fun buyUsesCurrentMinusExecutionTimesQuantityMinusFee() {
        val trade = transaction(type = TransactionType.BUY, quantity = 40.0, price = 228.0, amount = 9122.74)
        assertEquals(-322.74, trade.currentPricePnl(220.0), 1e-9)
    }

    @Test
    fun sellUsesExecutionMinusCurrentTimesQuantityMinusFee() {
        val trade = transaction(type = TransactionType.SELL, quantity = 100.0, price = 265.0, amount = 26484.10)
        assertEquals(4484.10, trade.currentPricePnl(220.0), 1e-9)
    }

    @Test
    fun dividendReturnsAmount() {
        val trade = transaction(type = TransactionType.DIVIDEND, amount = 1096.0)
        assertEquals(1096.0, trade.currentPricePnl(0.0), 1e-9)
    }

    @Test
    fun sellCanBeNegativeWhenCurrentPriceIsAboveExecution() {
        val trade = transaction(type = TransactionType.SELL, quantity = 10.0, price = 10.0, amount = 99.5)
        assertEquals(-1.0, trade.currentPricePnl(10.05), 1e-9)
    }

    @Test
    fun buyPercentUsesPnlOverExecutionValue() {
        val trade = transaction(type = TransactionType.BUY, quantity = 40.0, price = 228.0, amount = 9122.74)
        assertEquals(-322.74 / 9120.0 * 100.0, requireNotNull(trade.currentPricePnlPercent(220.0)), 1e-9)
    }

    @Test
    fun sellPercentKeepsPnlDirection() {
        val trade = transaction(type = TransactionType.SELL, quantity = 100.0, price = 265.0, amount = 26484.10)
        assertEquals(4484.10 / 26500.0 * 100.0, requireNotNull(trade.currentPricePnlPercent(220.0)), 1e-9)
    }

    @Test
    fun dividendAndInvalidTradesHaveNoPercent() {
        assertNull(transaction(type = TransactionType.DIVIDEND, amount = 1096.0).currentPricePnlPercent(220.0))
        assertNull(transaction(type = TransactionType.BUY, quantity = 0.0, price = 10.0).currentPricePnlPercent(220.0))
        assertNull(transaction(type = TransactionType.BUY, quantity = 10.0, price = 0.0).currentPricePnlPercent(220.0))
    }

    private fun transaction(
        type: TransactionType,
        quantity: Double = 0.0,
        price: Double = 0.0,
        amount: Double = 0.0,
    ) = Transaction(
        id = "t",
        assetId = "a",
        type = type,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = 0L,
        timestamp = 0L,
    )
}
