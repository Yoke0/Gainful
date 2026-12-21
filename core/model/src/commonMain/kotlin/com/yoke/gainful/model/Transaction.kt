package com.yoke.gainful.model

data class Transaction(
    val id: String,
    val assetId: String,
    val type: TransactionType,
    val quantity: Double = 0.0,
    val price: Double = 0.0,
    val amount: Double = 0.0,
    val tradeDate: Long,
    val timestamp: Long,
    val updatedAt: Long = timestamp,
) {
    val fee: Double get() =
        when (type) {
            TransactionType.BUY -> amount - price * quantity
            TransactionType.SELL -> price * quantity - amount
            TransactionType.DIVIDEND -> 0.0
        }
}

/**
 * Per-trade P&L measured against the current price, matching the stock detail trade list.
 *
 * BUY: profit if the current price is above the execution price.
 * SELL: "opportunity" P&L if the current price is below the execution price.
 * DIVIDEND: the received amount.
 */
fun Transaction.currentPricePnl(currentPrice: Double): Double =
    when (type) {
        TransactionType.BUY -> (currentPrice - price) * quantity - fee
        TransactionType.SELL -> (price - currentPrice) * quantity - fee
        TransactionType.DIVIDEND -> amount
    }

/**
 * Per-trade P&L as a percentage of the execution value, matching [currentPricePnl].
 *
 * Returns null for dividends and for trades without a positive execution value.
 */
fun Transaction.currentPricePnlPercent(currentPrice: Double): Double? {
    if (type == TransactionType.DIVIDEND) return null
    val executionValue = price * quantity
    if (!executionValue.isFinite() || executionValue <= 0.0) return null
    return currentPricePnl(currentPrice) / executionValue * 100.0
}
