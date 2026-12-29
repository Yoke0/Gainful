package com.yoke.gainful.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal enum class SyncDomain {
    TRANSACTION,
    WATCHLIST,
}

/**
 * In-memory counters for sync triggers and push connection behavior. Durable state (pending
 * uploads and last successful sync times) lives in the account store and is exposed separately by
 * [SyncStatusService].
 */
data class SyncMetricsSnapshot(
    val transactionTriggers: Long = 0,
    val watchlistTriggers: Long = 0,
    val transactionRuns: Long = 0,
    val watchlistRuns: Long = 0,
    val transactionCoalesced: Long = 0,
    val watchlistCoalesced: Long = 0,
    val transactionTrailingRuns: Long = 0,
    val watchlistTrailingRuns: Long = 0,
    val transactionFailures: Long = 0,
    val watchlistFailures: Long = 0,
    val outboxRuns: Long = 0,
    val outboxFailures: Long = 0,
    val lastTransactionDurationMs: Long? = null,
    val lastWatchlistDurationMs: Long? = null,
    val lastOutboxDurationMs: Long? = null,
    val heartbeatCount: Long = 0,
    val lastHeartbeatAtMillis: Long? = null,
    val lastTransactionWatermarkMatches: Boolean? = null,
    val lastWatchlistWatermarkLag: Long? = null,
    val pushConnectAttempts: Long = 0,
    val pushConnectedCount: Long = 0,
    val pushFailures: Long = 0,
    val pushReconnects: Long = 0,
    val pushCloseCodeCounts: Map<Int, Long> = emptyMap(),
)

class SyncMetrics {
    private val _state = MutableStateFlow(SyncMetricsSnapshot())
    val state: StateFlow<SyncMetricsSnapshot> = _state.asStateFlow()

    internal fun recordTrigger(domain: SyncDomain) {
        _state.update { current ->
            when (domain) {
                SyncDomain.TRANSACTION -> current.copy(transactionTriggers = current.transactionTriggers + 1)
                SyncDomain.WATCHLIST -> current.copy(watchlistTriggers = current.watchlistTriggers + 1)
            }
        }
    }

    internal fun recordCoalesced(domain: SyncDomain) {
        _state.update { current ->
            when (domain) {
                SyncDomain.TRANSACTION -> current.copy(transactionCoalesced = current.transactionCoalesced + 1)
                SyncDomain.WATCHLIST -> current.copy(watchlistCoalesced = current.watchlistCoalesced + 1)
            }
        }
    }

    internal fun recordRunStarted(domain: SyncDomain) {
        _state.update { current ->
            when (domain) {
                SyncDomain.TRANSACTION -> current.copy(transactionRuns = current.transactionRuns + 1)
                SyncDomain.WATCHLIST -> current.copy(watchlistRuns = current.watchlistRuns + 1)
            }
        }
    }

    internal fun recordRunFinished(
        domain: SyncDomain,
        durationMs: Long,
    ) {
        _state.update { current ->
            when (domain) {
                SyncDomain.TRANSACTION -> current.copy(lastTransactionDurationMs = durationMs)
                SyncDomain.WATCHLIST -> current.copy(lastWatchlistDurationMs = durationMs)
            }
        }
    }

    internal fun recordFailure(domain: SyncDomain) {
        _state.update { current ->
            when (domain) {
                SyncDomain.TRANSACTION -> current.copy(transactionFailures = current.transactionFailures + 1)
                SyncDomain.WATCHLIST -> current.copy(watchlistFailures = current.watchlistFailures + 1)
            }
        }
    }

    internal fun recordTrailing(domain: SyncDomain) {
        _state.update { current ->
            when (domain) {
                SyncDomain.TRANSACTION -> current.copy(transactionTrailingRuns = current.transactionTrailingRuns + 1)
                SyncDomain.WATCHLIST -> current.copy(watchlistTrailingRuns = current.watchlistTrailingRuns + 1)
            }
        }
    }

    internal fun recordOutboxRun(
        durationMs: Long,
        success: Boolean,
    ) {
        _state.update { current ->
            current.copy(
                outboxRuns = current.outboxRuns + 1,
                outboxFailures = current.outboxFailures + if (success) 0 else 1,
                lastOutboxDurationMs = durationMs,
            )
        }
    }

    internal fun recordHeartbeat(
        nowMillis: Long,
        transactionWatermarkMatches: Boolean?,
        watchlistWatermarkLag: Long?,
    ) {
        _state.update { current ->
            current.copy(
                heartbeatCount = current.heartbeatCount + 1,
                lastHeartbeatAtMillis = nowMillis,
                lastTransactionWatermarkMatches = transactionWatermarkMatches,
                lastWatchlistWatermarkLag = watchlistWatermarkLag,
            )
        }
    }

    internal fun recordPushConnectAttempt() {
        _state.update { it.copy(pushConnectAttempts = it.pushConnectAttempts + 1) }
    }

    internal fun recordPushConnected() {
        _state.update { it.copy(pushConnectedCount = it.pushConnectedCount + 1) }
    }

    internal fun recordPushFailure() {
        _state.update { it.copy(pushFailures = it.pushFailures + 1) }
    }

    internal fun recordPushReconnect() {
        _state.update { it.copy(pushReconnects = it.pushReconnects + 1) }
    }

    internal fun recordPushCloseCode(code: Int?) {
        if (code == null) return
        _state.update { current ->
            val counts = current.pushCloseCodeCounts.toMutableMap()
            counts[code] = (counts[code] ?: 0L) + 1
            current.copy(pushCloseCodeCounts = counts)
        }
    }
}
