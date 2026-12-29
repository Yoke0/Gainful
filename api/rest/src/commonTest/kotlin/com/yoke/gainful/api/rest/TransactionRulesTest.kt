package com.yoke.gainful.api.rest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TransactionRulesTest {
    @Test
    fun `transaction type codes match the wire contract`() {
        assertEquals(0, TransactionTypeCode.BUY)
        assertEquals(1, TransactionTypeCode.SELL)
        assertEquals(2, TransactionTypeCode.DIVIDEND)
        assertTrue(TransactionRules.isValidType(TransactionTypeCode.BUY))
        assertTrue(TransactionRules.isValidType(TransactionTypeCode.SELL))
        assertTrue(TransactionRules.isValidType(TransactionTypeCode.DIVIDEND))
        assertFalse(TransactionRules.isValidType(-1))
        assertFalse(TransactionRules.isValidType(3))
    }

    @Test
    fun `asset code and name enforce database column limits`() {
        assertTrue(TransactionRules.isValidAssetCode("600519"))
        assertTrue(TransactionRules.isValidAssetCode("a".repeat(20)))
        assertFalse(TransactionRules.isValidAssetCode(""))
        assertFalse(TransactionRules.isValidAssetCode(" "))
        assertFalse(TransactionRules.isValidAssetCode("a".repeat(21)))

        assertTrue(TransactionRules.isValidAssetName(null))
        assertTrue(TransactionRules.isValidAssetName(""))
        assertTrue(TransactionRules.isValidAssetName("a".repeat(100)))
        assertFalse(TransactionRules.isValidAssetName("a".repeat(101)))
    }

    @Test
    fun `buy and sell require positive whole quantities`() {
        listOf(TransactionTypeCode.BUY, TransactionTypeCode.SELL).forEach { type ->
            assertTrue(TransactionRules.isValidQuantity(type, 1.0))
            assertTrue(TransactionRules.isValidQuantity(type, 100.0))
            assertTrue(TransactionRules.isValidQuantity(type, 1e18))
            assertFalse(TransactionRules.isValidQuantity(type, 0.0))
            assertFalse(TransactionRules.isValidQuantity(type, -1.0))
            assertFalse(TransactionRules.isValidQuantity(type, 1.5))
            assertFalse(TransactionRules.isValidQuantity(type, Double.NaN))
            assertFalse(TransactionRules.isValidQuantity(type, Double.POSITIVE_INFINITY))
            assertFalse(TransactionRules.isValidQuantity(type, Long.MAX_VALUE.toDouble()))
        }
    }

    @Test
    fun `dividend requires zero quantity and price`() {
        assertTrue(TransactionRules.isValidQuantity(TransactionTypeCode.DIVIDEND, 0.0))
        assertTrue(TransactionRules.isValidQuantity(TransactionTypeCode.DIVIDEND, -0.0))
        assertFalse(TransactionRules.isValidQuantity(TransactionTypeCode.DIVIDEND, 1.0))
        assertFalse(TransactionRules.isValidQuantity(TransactionTypeCode.DIVIDEND, Double.NaN))
        assertFalse(TransactionRules.isValidQuantity(TransactionTypeCode.DIVIDEND, Double.POSITIVE_INFINITY))

        assertTrue(TransactionRules.isValidPrice(TransactionTypeCode.DIVIDEND, 0.0))
        assertTrue(TransactionRules.isValidPrice(TransactionTypeCode.DIVIDEND, -0.0))
        assertFalse(TransactionRules.isValidPrice(TransactionTypeCode.DIVIDEND, 0.01))
        assertFalse(TransactionRules.isValidPrice(TransactionTypeCode.DIVIDEND, Double.NaN))
    }

    @Test
    fun `buy and sell require positive prices and amounts`() {
        listOf(TransactionTypeCode.BUY, TransactionTypeCode.SELL).forEach { type ->
            assertTrue(TransactionRules.isValidPrice(type, 0.01))
            assertTrue(TransactionRules.isValidPrice(type, 1800.0))
            assertFalse(TransactionRules.isValidPrice(type, 0.0))
            assertFalse(TransactionRules.isValidPrice(type, -1.0))
            assertFalse(TransactionRules.isValidPrice(type, Double.NaN))
            assertFalse(TransactionRules.isValidPrice(type, Double.POSITIVE_INFINITY))
        }

        assertTrue(TransactionRules.isValidAmount(0.01))
        assertFalse(TransactionRules.isValidAmount(0.0))
        assertFalse(TransactionRules.isValidAmount(-1.0))
        assertFalse(TransactionRules.isValidAmount(Double.NaN))
        assertFalse(TransactionRules.isValidAmount(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `market value must remain finite for buy and sell`() {
        assertTrue(TransactionRules.isValidMarketValue(TransactionTypeCode.BUY, 2.0, 1.0))
        assertFalse(TransactionRules.isValidMarketValue(TransactionTypeCode.BUY, 2.0, Double.MAX_VALUE))
        assertTrue(TransactionRules.isValidMarketValue(TransactionTypeCode.DIVIDEND, 0.0, 0.0))
        assertFalse(TransactionRules.isValidMarketValue(3, 2.0, 1.0))
    }

    @Test
    fun `record validation combines all field rules`() {
        assertTrue(
            TransactionRules.isValidRecord(
                assetCode = "600519",
                assetName = "贵州茅台",
                type = TransactionTypeCode.BUY,
                quantity = 100.0,
                price = 1800.0,
                amount = 180000.0,
            ),
        )
        assertTrue(
            TransactionRules.isValidRecord(
                assetCode = "510300",
                assetName = null,
                type = TransactionTypeCode.DIVIDEND,
                quantity = 0.0,
                price = 0.0,
                amount = 128.5,
            ),
        )
        assertFalse(
            TransactionRules.isValidRecord(
                assetCode = "600519",
                assetName = "贵州茅台",
                type = TransactionTypeCode.BUY,
                quantity = 0.0,
                price = 1800.0,
                amount = 180000.0,
            ),
        )
        assertFalse(
            TransactionRules.isValidRecord(
                assetCode = "600519",
                assetName = "a".repeat(101),
                type = TransactionTypeCode.BUY,
                quantity = 100.0,
                price = 1800.0,
                amount = 180000.0,
            ),
        )
    }
}
