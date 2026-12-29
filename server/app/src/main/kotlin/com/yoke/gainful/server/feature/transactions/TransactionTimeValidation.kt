package com.yoke.gainful.server.feature.transactions

import com.yoke.gainful.server.infra.http.ValidationException

/**
 * Validates client-supplied transaction timestamps against the range that can be represented
 * as a local date-time and bound to the database safely (years 0001-9999).
 */
object TransactionTimeValidation {
    private const val MIN_EPOCH_MILLIS = -62_135_596_800_000L // 0001-01-01T00:00:00Z
    private const val MAX_EPOCH_MILLIS = 253_402_300_799_999L // 9999-12-31T23:59:59.999Z
    private const val MIN_EPOCH_SECONDS = MIN_EPOCH_MILLIS / 1_000
    private const val MAX_EPOCH_SECONDS = MAX_EPOCH_MILLIS / 1_000
    private const val MAX_NANOSECONDS = 999_999_999L

    fun validateTradeDate(tradeDate: Long) {
        if (tradeDate !in MIN_EPOCH_MILLIS..MAX_EPOCH_MILLIS) {
            throw ValidationException("Invalid trade date")
        }
    }

    fun validateCursorTimestamp(epochSeconds: Long, nanoseconds: Long) {
        if (epochSeconds !in MIN_EPOCH_SECONDS..MAX_EPOCH_SECONDS || nanoseconds !in 0L..MAX_NANOSECONDS) {
            throw ValidationException("Invalid cursor")
        }
    }
}
