package com.yoke.gainful.feature.transactions.add

import com.yoke.gainful.model.TransactionType

enum class FieldError {
    AMOUNT,
    PRICE,
    QUANTITY,
    FEE,
}

enum class AddTransactionHint {
    SELECT_ASSET,
    SELECT_HOLDING,
    DIVIDEND_AMOUNT,
    PRICE,
    QUANTITY,
    AMOUNT,
    OVER_SELL,
    FEE_NEGATIVE_BUY,
    FEE_NEGATIVE_SELL,
}

val AddTransactionHint.isError: Boolean
    get() =
        when (this) {
            AddTransactionHint.OVER_SELL,
            AddTransactionHint.FEE_NEGATIVE_BUY,
            AddTransactionHint.FEE_NEGATIVE_SELL,
            -> true

            else -> false
        }

/**
 * Field borders only highlight values the user has already entered. Missing fields are surfaced by
 * [AddTransactionUiState.hint] instead of painting every empty field red.
 */
internal fun AddTransactionUiState.computeFieldError(): FieldError? {
    val fee = feeValue
    return when {
        type == TransactionType.DIVIDEND -> {
            if (amount.isNotBlank() && !amountIsValid) FieldError.AMOUNT else null
        }

        amount.isNotBlank() && !amountIsValid -> {
            FieldError.AMOUNT
        }

        price.isNotBlank() && !priceIsValid -> {
            FieldError.PRICE
        }

        quantity.isNotBlank() && !quantityIsValid -> {
            FieldError.QUANTITY
        }

        priceIsValid && quantityIsValid && !marketValueIsValid -> {
            FieldError.PRICE
        }

        fee != null && fee < 0 -> {
            FieldError.FEE
        }

        else -> {
            null
        }
    }
}
