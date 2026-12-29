package com.yoke.gainful.sync

import com.yoke.gainful.api.rest.WatchlistRules
import com.yoke.gainful.common.Logger
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.SyncRequestSink
import com.yoke.gainful.data.repository.WatchlistSyncScopeProvider
import com.yoke.gainful.data.repository.canStartSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private data class SyncRequest(
    val force: Boolean,
    val maxAge: Duration,
    val debounce: Boolean,
)

/**
 * Sole production trigger for remote sync and local outbox retries.
 *
 * Remote periodic polling only runs while push is not connected with heartbeat support. Local
 * outbox retries always run independently, even when push is healthy.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncScheduler(
    private val transactionSync: TransactionSyncEngine,
    private val watchlistSync: WatchlistSyncEngine,
    private val authRepository: AuthRepository,
    private val scopeProvider: WatchlistSyncScopeProvider,
    private val syncQueueRepository: SyncQueueRepository,
    private val pushState: StateFlow<PushConnectionState>,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val fallbackInterval: Duration = 5.minutes,
    private val foregroundStaleAfter: Duration = 30.seconds,
    private val pushDebounce: Duration = 200.milliseconds,
    private val watchlistDebounce: Duration = 500.milliseconds,
    private val outboxIdlePoll: Duration = 60.seconds,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val metrics: SyncMetrics = SyncMetrics(),
) : SyncRequestSink, SyncHintSink {
    private val outboxWake = Channel<Unit>(Channel.CONFLATED)

    private val transactionWorker =
        DomainWorker(
            name = "transaction",
            domain = SyncDomain.TRANSACTION,
            isStale = { maxAge -> transactionSync.isStale(maxAge) },
            sync = { transactionSync.sync() },
        )
    private val watchlistWorker =
        DomainWorker(
            name = "watchlist",
            domain = SyncDomain.WATCHLIST,
            isStale = { maxAge -> watchlistSync.isStale(maxAge) },
            sync = { watchlistSync.sync() },
        )

    @Volatile
    private var running = false

    @Volatile
    private var forceNextStart = true

    private var transactionJob: Job? = null
    private var watchlistJob: Job? = null
    private var fallbackJob: Job? = null
    private var outboxJob: Job? = null
    private var watchlistDirtyJob: Job? = null

    fun start() {
        if (running) return
        running = true
        val force = forceNextStart
        forceNextStart = false
        transactionJob = scope.launch { transactionWorker.run() }
        watchlistJob = scope.launch { watchlistWorker.run() }
        fallbackJob = scope.launch { fallbackLoop() }
        outboxJob = scope.launch { outboxLoop() }
        watchlistDirtyJob = scope.launch { watchlistDirtyLoop() }
        scope.launch { resetTransientRetries() }
        if (force) {
            requestTransactions(force = true)
            requestWatchlist(force = true)
        } else {
            requestTransactions(maxAge = foregroundStaleAfter)
            requestWatchlist(maxAge = foregroundStaleAfter)
        }
        requestOutbox()
    }

    fun pause() {
        running = false
        cancelJobs()
        drainRequests()
    }

    fun stop() {
        pause()
        forceNextStart = true
    }

    suspend fun stopAndAwait() {
        running = false
        val jobs =
            listOf(
                transactionJob,
                watchlistJob,
                fallbackJob,
                outboxJob,
                watchlistDirtyJob,
            )
        clearJobReferences()
        jobs.forEach { it?.cancel() }
        jobs.forEach { it?.join() }
        forceNextStart = true
        drainRequests()
    }

    override fun requestTransactions() {
        requestTransactions(maxAge = foregroundStaleAfter)
    }

    override fun requestWatchlist() {
        requestWatchlist(maxAge = foregroundStaleAfter)
    }

    override fun requestOutbox() {
        outboxWake.trySend(Unit)
    }

    fun requestTransactions(
        force: Boolean = false,
        maxAge: Duration = foregroundStaleAfter,
        debounce: Boolean = false,
    ) {
        transactionWorker.request(
            SyncRequest(
                force = force,
                maxAge = if (force) Duration.ZERO else maxAge,
                debounce = debounce,
            ),
        )
    }

    fun requestWatchlist(
        force: Boolean = false,
        maxAge: Duration = foregroundStaleAfter,
        debounce: Boolean = false,
    ) {
        watchlistWorker.request(
            SyncRequest(
                force = force,
                maxAge = if (force) Duration.ZERO else maxAge,
                debounce = debounce,
            ),
        )
    }

    fun requestTransactionsIfStale() {
        requestTransactions(maxAge = foregroundStaleAfter)
    }

    override suspend fun onTransactionHint() {
        requestTransactions(force = true, debounce = true)
    }

    override suspend fun onWatchlistHint(version: Long?) {
        if (version == null) {
            requestWatchlist(force = true, debounce = true)
            return
        }
        val current =
            try {
                watchlistSync.currentBaseVersion()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "Failed to read watchlist watermark: ${e.message}")
                requestWatchlist(force = true, debounce = true)
                return
            }
        val pending =
            try {
                watchlistSync.hasPendingChanges()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                true
            }
        if (version > current || (version == current && pending)) {
            requestWatchlist(force = true, debounce = true)
        }
    }

    override suspend fun onHeartbeat(
        transactionCursor: String?,
        watchlistVersion: Long,
    ) {
        var transactionMatches: Boolean? = null
        val currentCursor =
            try {
                transactionSync.currentCursor().also { transactionMatches = it == transactionCursor }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "Failed to read transaction watermark: ${e.message}")
                requestTransactions(force = true)
                null
            }
        if (currentCursor != transactionCursor) {
            requestTransactions(force = true)
        }

        val currentWatchlist =
            try {
                watchlistSync.currentBaseVersion()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "Failed to read watchlist watermark: ${e.message}")
                metrics.recordHeartbeat(
                    nowMillis = nowMillis(),
                    transactionWatermarkMatches = transactionMatches,
                    watchlistWatermarkLag = null,
                )
                requestWatchlist(force = true)
                return
            }
        val watchlistLag = watchlistVersion - currentWatchlist
        metrics.recordHeartbeat(
            nowMillis = nowMillis(),
            transactionWatermarkMatches = transactionMatches,
            watchlistWatermarkLag = watchlistLag,
        )
        if (watchlistVersion > currentWatchlist) {
            requestWatchlist(force = true)
        } else if (watchlistVersion < currentWatchlist) {
            requestWatchlist(force = true)
        }
        if (transactionMatches == false || watchlistLag > 0L) {
            Logger.info(
                TAG,
                "Heartbeat watermark lag detected (transactionMatches=$transactionMatches, watchlistLag=$watchlistLag)",
            )
        }
    }

    override suspend fun onReconnected() {
        resetTransientRetries()
        requestTransactions(force = true)
        requestWatchlist(force = true)
        requestOutbox()
        authRepository.refreshProfile()
    }

    suspend fun onForeground() {
        resetTransientRetries()
        requestTransactions(maxAge = foregroundStaleAfter)
        requestWatchlist(maxAge = foregroundStaleAfter)
        requestOutbox()
    }

    fun retryAll() {
        scope.launch {
            try {
                syncQueueRepository.resetRetries()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "Failed to reset sync retries: ${e.message}")
            }
            requestTransactions(force = true)
            requestWatchlist(force = true)
            requestOutbox()
        }
    }

    private suspend fun resetTransientRetries() {
        try {
            syncQueueRepository.resetTransientRetries()
            outboxWake.trySend(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warn(TAG, "Failed to reset transient sync retries: ${e.message}")
        }
    }

    private suspend fun fallbackLoop() {
        while (currentCoroutineContext().isActive) {
            delay(fallbackInterval)
            if (!running || !authRepository.authState.value.canStartSync) continue
            if (!isPushComplete()) {
                requestTransactions(maxAge = fallbackInterval)
                requestWatchlist(maxAge = fallbackInterval)
            }
        }
    }

    private suspend fun outboxLoop() {
        while (currentCoroutineContext().isActive) {
            if (
                !running ||
                !authRepository.authState.value.canStartSync ||
                transactionSync.syncPrompt.value != null ||
                transactionSync.isPausedForCurrentSession()
            ) {
                withTimeoutOrNull(outboxIdlePoll) { outboxWake.receive() }
                continue
            }
            val dueAt =
                try {
                    syncQueueRepository
                        .getAll()
                        .filter { it.failedAt == null }
                        .minOfOrNull { it.nextAttemptAt }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.warn(TAG, "Failed to inspect local outbox: ${e.message}")
                    null
                }
            if (dueAt == null) {
                withTimeoutOrNull(outboxIdlePoll) { outboxWake.receive() }
                continue
            }
            val waitMillis = dueAt - nowMillis()
            if (waitMillis > 0L) {
                withTimeoutOrNull(waitMillis.milliseconds) { outboxWake.receive() }
                continue
            }
            try {
                val mark = TimeSource.Monotonic.markNow()
                var success = false
                try {
                    transactionSync.syncOutbox()
                    success = true
                } finally {
                    metrics.recordOutboxRun(
                        durationMs = mark.elapsedNow().inWholeMilliseconds,
                        success = success,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "Failed to flush local outbox: ${e.message}")
            }
            // A failed item moves nextAttemptAt forward. If it could not move (prompt/session
            // guard), this small pause prevents a tight loop.
            delay(1.seconds)
        }
    }

    private suspend fun watchlistDirtyLoop() {
        scopeProvider.current
            .flatMapLatest { accountScope ->
                accountScope?.watchlistSync?.state ?: flowOf(null)
            }.collectLatest { state ->
                if (!running) return@collectLatest
                if (
                    state == null ||
                    !state.hasPendingChanges ||
                    state.localQuoteIds.size > WatchlistRules.MAX_ITEMS
                ) {
                    return@collectLatest
                }
                delay(watchlistDebounce)
                if (running && authRepository.authState.value.canStartSync) {
                    requestWatchlist(force = true)
                }
            }
    }

    private fun isPushComplete(): Boolean =
        (pushState.value as? PushConnectionState.Connected)?.heartbeatSupported == true

    private fun cancelJobs() {
        transactionJob?.cancel()
        watchlistJob?.cancel()
        fallbackJob?.cancel()
        outboxJob?.cancel()
        watchlistDirtyJob?.cancel()
        clearJobReferences()
    }

    private fun clearJobReferences() {
        transactionJob = null
        watchlistJob = null
        fallbackJob = null
        outboxJob = null
        watchlistDirtyJob = null
    }

    private fun drainRequests() {
        transactionWorker.clear()
        watchlistWorker.clear()
        while (outboxWake.tryReceive().isSuccess) {
            // Drain stale wakeups.
        }
    }

    private inner class DomainWorker(
        private val name: String,
        private val domain: SyncDomain,
        private val isStale: suspend (Duration) -> Boolean,
        private val sync: suspend () -> Unit,
    ) {
        private val pending = MutableStateFlow<SyncRequest?>(null)
        private val wake = Channel<Unit>(Channel.CONFLATED)

        fun request(request: SyncRequest) {
            metrics.recordTrigger(domain)
            while (true) {
                val current = pending.value
                if (current == null) {
                    if (pending.compareAndSet(null, request)) break
                } else {
                    val merged = mergeRequests(current, request)
                    if (pending.compareAndSet(current, merged)) {
                        metrics.recordCoalesced(domain)
                        break
                    }
                }
            }
            wake.trySend(Unit)
        }

        fun clear() {
            pending.value = null
            while (wake.tryReceive().isSuccess) {
                // Drain stale wakeups.
            }
        }

        suspend fun run() {
            for (ignored in wake) {
                var request = takePending() ?: continue
                if (request.debounce) {
                    delay(pushDebounce)
                }
                takePending()?.let { next -> request = mergeRequests(request, next) }
                try {
                    if (!request.force && !isStale(request.maxAge)) continue
                    metrics.recordRunStarted(domain)
                    val mark = TimeSource.Monotonic.markNow()
                    var cancelled = false
                    try {
                        sync()
                    } catch (e: CancellationException) {
                        cancelled = true
                        throw e
                    } catch (e: Exception) {
                        metrics.recordFailure(domain)
                        throw e
                    } finally {
                        metrics.recordRunFinished(domain, mark.elapsedNow().inWholeMilliseconds)
                        if (!cancelled && pending.value != null) {
                            metrics.recordTrailing(domain)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.warn(TAG, "$name sync request failed: ${e.message}")
                }
            }
        }

        private fun takePending(): SyncRequest? {
            while (true) {
                val current = pending.value ?: return null
                if (pending.compareAndSet(current, null)) return current
            }
        }
    }

    private companion object {
        const val TAG = "SyncScheduler"

        fun mergeRequests(
            current: SyncRequest,
            incoming: SyncRequest,
        ): SyncRequest =
            SyncRequest(
                force = current.force || incoming.force,
                maxAge =
                    when {
                        current.force || incoming.force -> Duration.ZERO
                        else -> minOf(current.maxAge, incoming.maxAge)
                    },
                debounce = current.debounce || incoming.debounce,
            )
    }
}
