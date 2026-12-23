package com.yoke.gainful.model

enum class TransactionType(val value: Int) {
    BUY(0),
    SELL(1),
    DIVIDEND(2),
    ;

    companion object {
        fun fromCodeOrNull(code: Int): TransactionType? = entries.firstOrNull { it.value == code }

        fun fromCode(code: Int): TransactionType =
            fromCodeOrNull(code) ?: throw IllegalArgumentException("Unknown transaction type code: $code")
    }
}
