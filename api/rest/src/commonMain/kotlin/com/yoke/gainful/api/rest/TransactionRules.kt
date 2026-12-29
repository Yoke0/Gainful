package com.yoke.gainful.api.rest

object TransactionTypeCode {
    const val BUY = 0
    const val SELL = 1
    const val DIVIDEND = 2
}

/**
 * Shared transaction validation rules used by the server, sync, CSV import, and transaction forms.
 */
object TransactionRules {
    const val ASSET_CODE_MAX_LENGTH = 20
    const val ASSET_NAME_MAX_LENGTH = 100

    fun isValidType(type: Int): Boolean =
        when (type) {
            TransactionTypeCode.BUY, TransactionTypeCode.SELL, TransactionTypeCode.DIVIDEND -> true
            else -> false
        }

    fun isValidAssetCode(assetCode: String): Boolean =
        assetCode.isNotBlank() && assetCode.length <= ASSET_CODE_MAX_LENGTH

    fun isValidAssetName(assetName: String?): Boolean =
        assetName == null || assetName.length <= ASSET_NAME_MAX_LENGTH

    fun isValidQuantity(type: Int, quantity: Double): Boolean =
        when (type) {
            TransactionTypeCode.BUY, TransactionTypeCode.SELL -> {
                quantity.isFinite() &&
                    quantity > 0 &&
                    quantity < Long.MAX_VALUE.toDouble() &&
                    quantity == quantity.toLong().toDouble()
            }

            TransactionTypeCode.DIVIDEND -> {
                quantity == 0.0
            }

            else -> {
                false
            }
        }

    fun isValidPrice(type: Int, price: Double): Boolean =
        when (type) {
            TransactionTypeCode.BUY, TransactionTypeCode.SELL -> price.isFinite() && price > 0
            TransactionTypeCode.DIVIDEND -> price == 0.0
            else -> false
        }

    fun isValidAmount(amount: Double): Boolean = amount.isFinite() && amount > 0

    fun isValidMarketValue(type: Int, quantity: Double, price: Double): Boolean =
        when (type) {
            TransactionTypeCode.BUY, TransactionTypeCode.SELL -> (quantity * price).isFinite()
            TransactionTypeCode.DIVIDEND -> true
            else -> false
        }

    fun isValidRecord(
        assetCode: String,
        assetName: String?,
        type: Int,
        quantity: Double,
        price: Double,
        amount: Double,
    ): Boolean =
        isValidAssetCode(assetCode) &&
            isValidAssetName(assetName) &&
            isValidType(type) &&
            isValidQuantity(type, quantity) &&
            isValidPrice(type, price) &&
            isValidAmount(amount) &&
            isValidMarketValue(type, quantity, price)
}
