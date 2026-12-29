package com.yoke.gainful.sync

import com.yoke.gainful.api.rest.Failure

/** Reason a stored transaction cursor cannot be used for incremental sync. */
enum class InvalidCursorReason {
    /** Stored cursor belongs to a different account than the current session. */
    ACCOUNT_MISMATCH,

    /** Server rejected the stored cursor with 400. */
    REJECTED_BY_SERVER,
}

/**
 * Decision the user must make before transaction sync can continue.
 *
 * Progress states are non-dismissible. Canceling a confirmation or failure prompt keeps all
 * local data and pauses sync for the current session; nothing is cleared without confirmation.
 */
sealed interface TransactionSyncPrompt {
    /** Legacy local data was detected; the user must explicitly confirm the one-time migration. */
    data class MigrationConfirm(
        val transactionCount: Int,
        val unmatchedDeleteCount: Int = 0,
    ) : TransactionSyncPrompt

    /** Migration is running; the dialog must not be dismissed. */
    data object MigrationInProgress : TransactionSyncPrompt

    /** Migration failed or is blocked by pending queue work; local data was preserved. */
    data class MigrationFailed(
        val failure: Failure?,
        val pendingQueueCount: Int = 0,
    ) : TransactionSyncPrompt

    /** Stored cursor is invalid or owned by another account; full resync needs confirmation. */
    data class InvalidCursorConfirm(
        val reason: InvalidCursorReason,
    ) : TransactionSyncPrompt

    /** Cursor reset + full resync is running; the dialog must not be dismissed. */
    data object InvalidCursorInProgress : TransactionSyncPrompt

    /** Cursor reset/full resync failed; local data is kept and the user can retry or cancel. */
    data class InvalidCursorFailed(
        val failure: Failure?,
    ) : TransactionSyncPrompt
}

/** Retry policy for queue items that fail with transient network or server errors. */
data class SyncRetryPolicy(
    val maxAttempts: Int = 5,
    val baseDelayMillis: Long = 30_000L,
    val maxDelayMillis: Long = 30 * 60_000L,
) {
    init {
        require(maxAttempts >= 1) { "maxAttempts must be at least 1" }
        require(baseDelayMillis > 0L) { "baseDelayMillis must be positive" }
        require(maxDelayMillis >= baseDelayMillis) { "maxDelayMillis must be >= baseDelayMillis" }
    }

    /** Exponential backoff for the given failed attempt count (1-based). */
    fun backoffDelayMillis(attempt: Int): Long {
        var delay = baseDelayMillis
        repeat((attempt - 1).coerceAtLeast(0)) {
            if (delay >= maxDelayMillis) return maxDelayMillis
            delay = (delay * 2).coerceAtMost(maxDelayMillis)
        }
        return delay.coerceAtMost(maxDelayMillis)
    }
}
