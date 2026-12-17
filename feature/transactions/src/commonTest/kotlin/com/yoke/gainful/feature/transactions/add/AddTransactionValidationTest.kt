package com.yoke.gainful.feature.transactions.add

import com.yoke.gainful.common.time.TimeSnapshot
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.TransactionType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AddTransactionValidationTest {
    @Test
    fun validBuy_allowsSave() {
        val state = state(amount = "32518", price = "325", quantity = "100")

        assertNull(state.hint)
        assertTrue(state.canSave)
        assertEquals(18.0, state.feeValue)
        assertEquals(32500.0, state.grossValue)
        assertEquals(32518.0, state.totalValue)
    }

    @Test
    fun validSell_allowsSave() {
        val state =
            state(
                type = TransactionType.SELL,
                amount = "19985",
                price = "200",
                quantity = "100",
            )

        assertNull(state.hint)
        assertTrue(state.canSave)
        assertEquals(15.0, state.feeValue)
        assertEquals(20000.0, state.grossValue)
    }

    @Test
    fun validDividend_allowsSave() {
        val state =
            state(
                type = TransactionType.DIVIDEND,
                amount = "2300",
            )

        assertNull(state.hint)
        assertTrue(state.canSave)
        assertEquals(0.0, state.feeValue)
        assertEquals(2300.0, state.grossValue)
        assertEquals(2300.0, state.totalValue)
    }

    @Test
    fun missingAsset_reportsSelectAsset() {
        val state =
            state(
                asset = null,
                amount = "100",
                price = "10",
                quantity = "10",
            )

        assertEquals(AddTransactionHint.SELECT_ASSET, state.hint)
        assertFalse(state.canSave)
    }

    @Test
    fun missingHoldingForSell_reportsSelectHolding() {
        val state =
            state(
                type = TransactionType.SELL,
                asset = asset(code = "000001", name = "Ping An Bank"),
                amount = "100",
                price = "10",
                quantity = "10",
            )

        assertEquals(AddTransactionHint.SELECT_HOLDING, state.hint)
        assertFalse(state.canSave)
    }

    @Test
    fun sellOverHolding_blocksSave() {
        val state =
            state(
                type = TransactionType.SELL,
                holdings = listOf(holding(quantity = 100.0)),
                amount = "1500",
                price = "10",
                quantity = "150",
            )

        assertEquals(AddTransactionHint.OVER_SELL, state.hint)
        assertFalse(state.canSave)
        assertTrue(state.sellQuantityExceedsHolding)
    }

    @Test
    fun overSell_takesPriorityOverFeeError() {
        val state =
            state(
                type = TransactionType.SELL,
                holdings = listOf(holding(quantity = 100.0)),
                amount = "2000",
                price = "10",
                quantity = "150",
            )

        assertEquals(AddTransactionHint.OVER_SELL, state.hint)
        assertEquals(FieldError.FEE, state.computeFieldError())
        assertFalse(state.canSave)
    }

    @Test
    fun buyBelowMarketValue_reportsFeeError() {
        val state = state(amount = "90", price = "10", quantity = "10")

        assertEquals(AddTransactionHint.FEE_NEGATIVE_BUY, state.hint)
        assertEquals(FieldError.FEE, state.computeFieldError())
        assertFalse(state.canSave)
    }

    @Test
    fun sellAboveMarketValue_reportsFeeError() {
        val state =
            state(
                type = TransactionType.SELL,
                amount = "110",
                price = "10",
                quantity = "10",
            )

        assertEquals(AddTransactionHint.FEE_NEGATIVE_SELL, state.hint)
        assertEquals(FieldError.FEE, state.computeFieldError())
        assertFalse(state.canSave)
    }

    @Test
    fun fractionalQuantity_reportsQuantityError() {
        val state = state(amount = "10", price = "10", quantity = "1.5")

        assertEquals(AddTransactionHint.QUANTITY, state.hint)
        assertEquals(FieldError.QUANTITY, state.computeFieldError())
        assertFalse(state.canSave)
    }

    @Test
    fun blankFields_haveNoFieldError() {
        val state = state(price = "10")

        assertEquals(AddTransactionHint.QUANTITY, state.hint)
        assertNull(state.computeFieldError())
        assertFalse(state.canSave)
    }

    @Test
    fun blankDividendAmount_reportsDividendAmount() {
        val state = state(type = TransactionType.DIVIDEND)

        assertEquals(AddTransactionHint.DIVIDEND_AMOUNT, state.hint)
        assertNull(state.computeFieldError())
        assertFalse(state.canSave)
    }

    @Test
    fun selectedHolding_rejectsMatchingTickerWithDifferentCanonicalId() {
        val selected = asset(code = "002594").copy(unifiedCode = "other-id")
        val state =
            state(
                type = TransactionType.SELL,
                asset = selected,
                holdings = listOf(holding(code = "002594", quantity = 200.0)),
                amount = "100",
                price = "10",
                quantity = "10",
            )

        assertNull(state.selectedHolding)
        assertEquals(AddTransactionHint.SELECT_HOLDING, state.hint)
        assertFalse(state.canSave)
    }

    @Test
    fun selectedHolding_matchesCodeOnlyWhenUnifiedCodeIsBlank() {
        val state =
            state(
                asset = asset(code = "002594").copy(unifiedCode = ""),
                holdings = listOf(holding(code = "002594", quantity = 200.0)),
            )

        assertNotNull(state.selectedHolding)
        assertEquals(200.0, state.selectedHolding?.quantity)
    }

    @Test
    fun sameCanonicalIdWithDifferentQuoteMarket_doesNotMatchOrAllowSave() {
        val bank = holding(code = "000001").copy(quoteId = "0.000001")
        for (type in TransactionType.entries) {
            val state =
                state(
                    type = type,
                    asset = asset(code = "000001").copy(quoteId = "1.000001"),
                    holdings = listOf(bank),
                    amount = "100",
                    price = "10",
                    quantity = "10",
                )
            assertNull(state.selectedHolding)
            assertFalse(state.canSave)
        }
        assertTrue(asset(code = "000001").copy(quoteId = "0.000001").matchesHolding(bank))
        assertTrue(asset(code = "000001").copy(quoteId = "").matchesHolding(bank))
    }

    @Test
    fun nonfiniteNumbers_blockSaveAndHighlightField() {
        for (value in listOf("NaN", "Infinity", "-Infinity", "1e309")) {
            val amount = state(amount = value, price = "10", quantity = "10")
            assertFalse(amount.canSave)
            assertEquals(FieldError.AMOUNT, amount.computeFieldError())
            val price = state(amount = "100", price = value, quantity = "10")
            assertFalse(price.canSave)
            assertEquals(FieldError.PRICE, price.computeFieldError())
            val quantity = state(amount = "100", price = "10", quantity = value)
            assertFalse(quantity.canSave)
            assertEquals(FieldError.QUANTITY, quantity.computeFieldError())
            val dividend = state(type = TransactionType.DIVIDEND, amount = value)
            assertFalse(dividend.canSave)
            assertEquals(FieldError.AMOUNT, dividend.computeFieldError())
        }
    }

    @Test
    fun overflowingMarketValue_blocksSell() {
        val state = state(type = TransactionType.SELL, amount = "100", price = "1e308", quantity = "10")
        assertFalse(state.canSave)
        assertEquals(FieldError.PRICE, state.computeFieldError())
        assertNull(state.grossValue)
        assertNull(state.feeValue)
    }

    @Test
    fun quantityOutsideLongRange_blocksSave() {
        val state = state(amount = "1e20", price = "1", quantity = "9223372036854775808")
        assertFalse(state.canSave)
        assertEquals(FieldError.QUANTITY, state.computeFieldError())
    }

    @Test
    fun roundoffOnlyNegativeFee_isZeroForBuyAndSell() {
        for (type in listOf(TransactionType.BUY, TransactionType.SELL)) {
            val state = state(type = type, amount = "0.3", price = "0.1", quantity = "3")
            assertTrue(state.canSave)
            assertEquals(0.0, state.feeValue)
            assertNull(state.computeFieldError())
        }
        assertFalse(state(amount = "0.2999", price = "0.1", quantity = "3").canSave)
        assertFalse(state(amount = "999999999999.99", price = "1000000000000", quantity = "1").canSave)
        assertFalse(state(type = TransactionType.SELL, amount = "1000000000000.01", price = "1000000000000", quantity = "1").canSave)
    }

    @Test
    fun savingAndSuccessfulState_disableSave() {
        val state = state(amount = "100", price = "10", quantity = "10")
        assertFalse(state.copy(isSaving = true).canSave)
        assertFalse(state.copy(saveSuccess = true).canSave)
    }

    private fun state(
        type: TransactionType = TransactionType.BUY,
        asset: Asset? = asset(),
        holdings: List<HoldingDisplay> = listOf(holding()),
        amount: String = "",
        price: String = "",
        quantity: String = "",
    ) = AddTransactionUiState(
        type = type,
        selectedAsset = asset,
        holdings = holdings,
        amount = amount,
        price = price,
        quantity = quantity,
        dateTimeMillis = 0L,
        time = TimeSnapshot(today = LocalDate(2026, 12, 10), timeZone = TimeZone.UTC),
        nowMillis = 0L,
    )

    private fun asset(
        code: String = "002594",
        name: String = "BYD",
        pinYin: String = "BYD",
    ) = Asset(
        innerCode = code,
        code = code,
        name = name,
        pinYin = pinYin,
        id = code,
        jys = "",
        classify = "",
        marketType = "",
        typeName = "A股",
        securityType = "",
        market = 0,
        typeUS = "",
        quoteId = "",
        unifiedCode = code,
    )

    private fun holding(
        code: String = "002594",
        quantity: Double = 200.0,
    ) = HoldingDisplay(
        id = code,
        assetId = code,
        code = code,
        name = "BYD",
        pinYin = "BYD",
        quantity = quantity,
        averageCost = 0.0,
        currentPrice = 0.0,
        preClose = 0.0,
        changePercent = 0.0,
        changeAmount = 0.0,
    )
}
