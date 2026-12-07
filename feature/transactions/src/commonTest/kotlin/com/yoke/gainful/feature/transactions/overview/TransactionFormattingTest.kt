package com.yoke.gainful.feature.transactions.overview

import com.yoke.gainful.ui.formatShares
import kotlin.test.Test
import kotlin.test.assertEquals

class TransactionFormattingTest {
    @Test
    fun wholeShareCountsDoNotShowDecimalSuffix() {
        assertEquals("0", 0.0.formatShares())
        assertEquals("100", 100.0.formatShares())
    }

    @Test
    fun fractionalShareCountsAreNotTruncated() {
        assertEquals("0.125", 0.125.formatShares())
        assertEquals("100.5", 100.5.formatShares())
    }

    @Test
    fun shareCountsAboveIntRangeAreNotClamped() {
        assertEquals("3000000000", 3_000_000_000.0.formatShares())
    }
}
