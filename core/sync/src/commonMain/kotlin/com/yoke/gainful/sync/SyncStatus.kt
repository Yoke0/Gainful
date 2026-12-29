package com.yoke.gainful.sync

import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.WatchlistSyncScopeProvider
import com.yoke.gainful.datastore.TransactionSyncDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Durable sync state for the active account plus the latest in-memory connection metrics.
 * Pending/failed counts come from the local outbox queue; last sync times come from the account
 * store, so the status survives app restarts.
 */
data class SyncStatusSnapshot(
    val pendingUploads: Int = 0,
    val failedUploads: Int = 0,
    val watchlistPending: Boolean = false,
    val lastTransactionSyncAt: Long = 0L,
    val lastWatchlistSyncAt: Long = 0L,
    val oldestPendingUploadAt: Long? = null,
    val oldestPendingUploadAgeMs: Long? = null,
    val pushState: PushConnectionState = PushConnectionState.Disconnected,
    val lastHeartbeatAtMillis: Long? = null,
    val lastHeartbeatAgeMs: Long? = null,
    val transactionWatermarkMatches: Boolean? = null,
    val watchlistWatermarkLag: Long? = null,
    val metrics: SyncMetricsSnapshot = SyncMetricsSnapshot(),
) {
    val lastSuccessfulSyncAt: Long
        get() = maxOf(lastTransactionSyncAt, lastWatchlistSyncAt)
}

interface SyncStatusSource {
    fun observe(): Flow<SyncStatusSnapshot>
}

class SyncStatusService(
    private val authState: StateFlow<AuthState>,
    private val scopeProvider: WatchlistSyncScopeProvider,
    private val syncQueueRepository: SyncQueueRepository,
    private val transactionSyncDataSource: TransactionSyncDataSource,
    private val pushState: StateFlow<PushConnectionState>,
    private val metrics: SyncMetrics,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val refreshInterval: Duration = 2.seconds,
) : SyncStatusSource {
    override fun observe(): Flow<SyncStatusSnapshot> {
        val ticker =
            flow {
                while (true) {
                    emit(Unit)
                    delay(refreshInterval)
                }
            }
        return combine(
            authState,
            scopeProvider.current,
            pushState,
            metrics.state,
            ticker,
        ) { authState, scope, push, metricsSnapshot, _ ->
            val now = nowMillis()
            val heartbeatAge = metricsSnapshot.lastHeartbeatAtMillis?.let { (now - it).coerceAtLeast(0L) }
            if (authState !is AuthState.Authenticated || scope == null) {
                SyncStatusSnapshot(
                    pushState = push,
                    lastHeartbeatAtMillis = metricsSnapshot.lastHeartbeatAtMillis,
                    lastHeartbeatAgeMs = heartbeatAge,
                    transactionWatermarkMatches = metricsSnapshot.lastTransactionWatermarkMatches,
                    watchlistWatermarkLag = metricsSnapshot.lastWatchlistWatermarkLag,
                    metrics = metricsSnapshot,
                )
            } else {
                val items =
                    try {
                        syncQueueRepository.getAll()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                val lastTransactionSyncAt =
                    try {
                        transactionSyncDataSource.getLastSyncAt()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        0L
                    }
                val watchlist =
                    try {
                        scope.watchlistSync.readSyncState()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                val oldestPendingUploadAt =
                    items
                        .filter { it.failedAt == null }
                        .minOfOrNull { it.createdAt }
                SyncStatusSnapshot(
                    pendingUploads = items.count { it.failedAt == null },
                    failedUploads = items.count { it.failedAt != null },
                    watchlistPending = watchlist?.hasPendingChanges == true,
                    lastTransactionSyncAt = lastTransactionSyncAt,
                    lastWatchlistSyncAt = watchlist?.lastSyncedAt ?: 0L,
                    oldestPendingUploadAt = oldestPendingUploadAt,
                    oldestPendingUploadAgeMs =
                        oldestPendingUploadAt?.let { (now - it).coerceAtLeast(0L) },
                    pushState = push,
                    lastHeartbeatAtMillis = metricsSnapshot.lastHeartbeatAtMillis,
                    lastHeartbeatAgeMs = heartbeatAge,
                    transactionWatermarkMatches = metricsSnapshot.lastTransactionWatermarkMatches,
                    watchlistWatermarkLag = metricsSnapshot.lastWatchlistWatermarkLag,
                    metrics = metricsSnapshot,
                )
            }
        }.distinctUntilChanged()
    }
}
