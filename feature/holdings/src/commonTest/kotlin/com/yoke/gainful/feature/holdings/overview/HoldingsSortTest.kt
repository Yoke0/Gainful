package com.yoke.gainful.feature.holdings.overview

import com.yoke.gainful.model.HoldingDisplay
import kotlin.test.Test
import kotlin.test.assertEquals

class HoldingsSortTest {
    private val a = holding(name = "A", pinYin = "a", price = 10.0, quantity = 10.0, changeAmount = 1.0, changePercent = 1.0)
    private val b = holding(name = "B", pinYin = "b", price = 20.0, quantity = 10.0, changeAmount = 2.0, changePercent = 2.0)
    private val c = holding(name = "C", pinYin = "c", price = 30.0, quantity = 10.0, changeAmount = 3.0, changePercent = 3.0)

    @Test
    fun marketValueSortsDescending() {
        assertEquals(listOf(c, b, a), listOf(a, b, c).sortedBySort(HoldingsSort.MarketValue))
    }

    @Test
    fun dayPnlSortsDescending() {
        assertEquals(listOf(c, b, a), listOf(a, b, c).sortedBySort(HoldingsSort.DayPnl))
    }

    @Test
    fun changePercentSortsDescending() {
        assertEquals(listOf(c, b, a), listOf(a, b, c).sortedBySort(HoldingsSort.ChangePercent))
    }

    @Test
    fun quantitySortsDescending() {
        val low = holding(name = "A", pinYin = "a", price = 10.0, quantity = 10.0)
        val high = holding(name = "B", pinYin = "b", price = 10.0, quantity = 30.0)
        val middle = holding(name = "C", pinYin = "c", price = 10.0, quantity = 20.0)

        assertEquals(listOf(high, middle, low), listOf(low, high, middle).sortedBySort(HoldingsSort.Quantity))
    }

    @Test
    fun equalValuesFallBackToPinYin() {
        val first = holding(name = "B", pinYin = "b", price = 10.0, quantity = 10.0)
        val second = holding(name = "A", pinYin = "a", price = 10.0, quantity = 10.0)

        assertEquals(listOf(second, first), listOf(first, second).sortedBySort(HoldingsSort.MarketValue))
    }

    private fun holding(
        name: String,
        pinYin: String,
        price: Double,
        quantity: Double,
        changeAmount: Double = 0.0,
        changePercent: Double = 0.0,
    ) = HoldingDisplay(
        id = name,
        assetId = name,
        code = name,
        name = name,
        pinYin = pinYin,
        quantity = quantity,
        averageCost = price,
        currentPrice = price,
        preClose = price,
        changePercent = changePercent,
        changeAmount = changeAmount,
        quoteId = "q-$name",
    )
}
