package com.yoke.gainful.server.feature.transactions

import com.yoke.gainful.api.rest.TransactionRules
import com.yoke.gainful.api.rest.TransactionTypeCode
import com.yoke.gainful.server.infra.http.ValidationException

object TransactionValidation {
    fun validate(
        assetCode: String,
        assetName: String?,
        type: Int,
        quantity: Double,
        price: Double,
        amount: Double,
    ) {
        if (!TransactionRules.isValidType(type)) {
            throw ValidationException("Invalid transaction type")
        }
        if (!TransactionRules.isValidAssetCode(assetCode)) {
            if (assetCode.isBlank()) throw ValidationException("Asset code is required")
            throw ValidationException("Asset code must be at most ${TransactionRules.ASSET_CODE_MAX_LENGTH} characters")
        }
        if (!TransactionRules.isValidAssetName(assetName)) {
            throw ValidationException("Asset name must be at most ${TransactionRules.ASSET_NAME_MAX_LENGTH} characters")
        }
        if (!TransactionRules.isValidQuantity(type, quantity)) {
            throw ValidationException(
                if (type == TransactionTypeCode.DIVIDEND) {
                    "Dividend quantity must be zero"
                } else {
                    "Quantity must be a positive integer"
                },
            )
        }
        if (!TransactionRules.isValidPrice(type, price)) {
            throw ValidationException(
                if (type == TransactionTypeCode.DIVIDEND) {
                    "Dividend price must be zero"
                } else {
                    "Price must be positive"
                },
            )
        }
        if (!TransactionRules.isValidAmount(amount)) {
            throw ValidationException("Amount must be positive")
        }
        if (!TransactionRules.isValidMarketValue(type, quantity, price)) {
            throw ValidationException("Transaction value is too large")
        }
    }
}
