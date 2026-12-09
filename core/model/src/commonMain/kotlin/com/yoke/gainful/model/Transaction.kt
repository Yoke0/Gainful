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
