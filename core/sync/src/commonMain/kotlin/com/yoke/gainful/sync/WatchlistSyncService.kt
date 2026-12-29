package com.yoke.gainful.sync

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.PutWatchlistRequest
import com.yoke.gainful.api.rest.WatchlistItemDto
import com.yoke.gainful.api.rest.WatchlistResponse
import com.yoke.gainful.api.rest.WatchlistRules
import com.yoke.gainful.common.Logger
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.SyncLifecycle
import com.yoke.gainful.data.repository.WatchlistSyncScopeProvider
import com.yoke.gainful.data.repository.WatchlistSyncStore
import com.yoke.gainful.data.repository.canStartSync
import com.yoke.gainful.data.repository.isSessionExpiryFailure
import com.yoke.gainful.data.repository.isStaleSessionFailure
import com.yoke.gainful.data.repository.sessionExpiryRefreshToken
import com.yoke.gainful.model.WatchlistEntry
import com.yoke.gainful.model.WatchlistSyncState
import com.yoke.gainful.model.mergeWatchlist
import com.yoke.gainful.network.server.WatchlistApi
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * Syncs the account-scoped watchlist as a whole snapshot. The server version is the only sync
 * boundary; local list/time changes are detected by comparing against the last confirmed base.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WatchlistSyncService(
    private val watchlistApi: WatchlistApi,
    private val authRepository: AuthRepository,
    private val scopeProvider: WatchlistSyncScopeProvider,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val periodicInterval: Duration = 5.minutes,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : SyncLifecycle, WatchlistSyncEngine {
    private val syncMutex = Mutex()
    private val triggerChannel = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    private var periodicJob: Job? = null

    @Volatile
    private var triggerJob: Job? = null

    @Volatile
    private var dirtyJob: Job? = null

    @Volatile
    private var serverUnsupported = false

    @Volatile
    private var failureReported = false

    private val _syncErrors = MutableSharedFlow<Failure?>(extraBufferCapacity = 16)
    val syncErrors: SharedFlow<Failure?> = _syncErrors.asSharedFlow()

    override fun startPeriodicSync() {
        stopPeriodicSync()
        periodicJob =
            scope.launch {
                while (isActive) {
                    if (!authRepository.authState.first().canStartSync || serverUnsupported) break
                    sync()
                    delay(periodicInterval)
                }
            }
        triggerJob =
            scope.launch {
                while (isActive) {
                    triggerChannel.receive()
                    if (!serverUnsupported) sync()
                }
            }
        dirtyJob =
            scope.launch {
                scopeProvider.current
                    .flatMapLatest { accountScope ->
                        accountScope?.watchlistSync?.state ?: flowOf<WatchlistSyncState?>(null)
                    }.collectLatest { state ->
                        if (
                            state == null ||
                            !state.hasPendingChanges ||
                            state.localQuoteIds.size > WatchlistRules.MAX_ITEMS
                        ) {
                            return@collectLatest
                        }
                        delay(DEBOUNCE_MS.milliseconds)
                        if (authRepository.authState.value.canStartSync && !serverUnsupported) {
                            triggerSync()
                        }
                    }
            }
    }

    override fun stopPeriodicSync() {
        pausePeriodicSync()
    }

    fun pausePeriodicSync() {
        periodicJob?.cancel()
        periodicJob = null
        triggerJob?.cancel()
        triggerJob = null
        dirtyJob?.cancel()
        dirtyJob = null
    }

    override suspend fun stopAndAwait() {
        stopPeriodicSync()
        syncMutex.withLock { }
    }

    fun triggerSync() {
        triggerChannel.trySend(Unit)
    }

    fun retrySync() {
        failureReported = false
        if (serverUnsupported) {
            serverUnsupported = false
            startPeriodicSync()
        } else {
            triggerSync()
        }
    }

    override suspend fun sync() {
        syncMutex.withLock {
            if (serverUnsupported) return
            val authState = authRepository.authState.first()
            if (!authState.canStartSync) return
            val authenticated = authState as AuthState.Authenticated
            val ownerUserId = authenticated.profile?.id ?: return
            val sessionEpoch = authenticated.sessionEpoch
            val dataGeneration = authRepository.accountDataGeneration
            val accountScope =
                scopeProvider.current.value
                    ?.takeIf { it.accountId == ownerUserId }
                    ?: return
            try {
                performSync(accountScope.watchlistSync, ownerUserId, sessionEpoch, dataGeneration)
                failureReported = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: SyncAborted) {
                // The session or account scope changed; discard the result without an error.
            } catch (e: Throwable) {
                handleFailure(e, sessionEpoch)
            }
        }
    }

    override suspend fun currentBaseVersion(): Long =
        scopeProvider.current.value?.watchlistSync?.readSyncState()?.baseVersion ?: 0L

    override suspend fun hasPendingChanges(): Boolean =
        scopeProvider.current.value?.watchlistSync?.readSyncState()?.hasPendingChanges == true

    override suspend fun isStale(maxAge: Duration): Boolean {
        val state = scopeProvider.current.value?.watchlistSync?.readSyncState() ?: return false
        if (state.hasPendingChanges) return true
        if (state.lastSyncedAt <= 0L) return true
        return now() - state.lastSyncedAt >= maxAge.inWholeMilliseconds
    }

    private suspend fun performSync(
        store: WatchlistSyncStore,
        ownerUserId: String,
        sessionEpoch: Long,
        dataGeneration: Long,
    ) {
        val state = store.readSyncState()
        if (state.localQuoteIds.size > WatchlistRules.MAX_ITEMS) {
            // A merge can temporarily exceed the product limit. Keep pulling so the base stays
            // current, but never push an over-limit list; the UI asks the user to trim it.
            pull(store, ownerUserId, sessionEpoch, dataGeneration)
            return
        }
        if (state.hasPendingChanges) {
            push(store, ownerUserId, sessionEpoch, dataGeneration)
        } else {
            pull(store, ownerUserId, sessionEpoch, dataGeneration)
        }
    }

    private suspend fun pull(
        store: WatchlistSyncStore,
        ownerUserId: String,
        sessionEpoch: Long,
        dataGeneration: Long,
    ) {
        val response = watchlistApi.getWatchlist()
        ensureSessionCurrent(ownerUserId, sessionEpoch, dataGeneration)
        val serverItems = response.toEntries()
        val state = store.readSyncState()
        if (response.version < state.baseVersion) {
            store.clearSyncState()
            return
        }
        store.applyServerSnapshot(serverItems, response.version, now())
    }

    private suspend fun push(
        store: WatchlistSyncStore,
        ownerUserId: String,
        sessionEpoch: Long,
        dataGeneration: Long,
    ) {
        var candidate: List<WatchlistEntry>? = null
        var candidateBaseVersion: Long? = null
        repeat(MAX_CONFLICT_ATTEMPTS) {
            ensureSessionCurrent(ownerUserId, sessionEpoch, dataGeneration)
            val state = store.readSyncState()
            if (state.localQuoteIds.size > WatchlistRules.MAX_ITEMS) {
                pull(store, ownerUserId, sessionEpoch, dataGeneration)
                return
            }
            val items = candidate ?: state.localEntries()
            val baseVersion = candidateBaseVersion ?: state.baseVersion
            val response =
                try {
                    watchlistApi.putWatchlist(
                        PutWatchlistRequest(baseVersion = baseVersion, items = items.toDtos()),
                    )
                } catch (e: Failure.Http) {
                    if (e.status != HttpStatusCode.Conflict) throw e
                    val server = watchlistApi.getWatchlist()
                    ensureSessionCurrent(ownerUserId, sessionEpoch, dataGeneration)
                    val serverItems = server.toEntries()
                    if (server.version < state.baseVersion) {
                        store.clearSyncState()
                        return
                    }
                    val latest = store.readSyncState()
                    val merged =
                        mergeWatchlist(
                            base = latest.baseEntries(),
                            local = latest.localEntries(),
                            server = serverItems,
                        )
                    if (merged.size > WatchlistRules.MAX_ITEMS || merged == serverItems) {
                        store.applyServerSnapshot(serverItems, server.version, now())
                        return
                    }
                    candidate = merged
                    candidateBaseVersion = server.version
                    return@repeat
                }
            ensureSessionCurrent(ownerUserId, sessionEpoch, dataGeneration)
            val serverItems = response.toEntries()
            if (response.version < state.baseVersion) {
                store.clearSyncState()
                return
            }
            store.applyServerSnapshot(serverItems, response.version, now())
            return
        }
        throw IllegalStateException("Watchlist sync conflict retries exhausted")
    }

    private suspend fun ensureSessionCurrent(
        ownerUserId: String,
        sessionEpoch: Long,
        dataGeneration: Long,
    ) {
        val state = authRepository.authState.first()
        if (state !is AuthState.Authenticated || state.sessionEpoch != sessionEpoch) {
            throw SyncAborted()
        }
        if (authRepository.accountDataGeneration != dataGeneration) {
            throw SyncAborted()
        }
        if (scopeProvider.current.value?.accountId != ownerUserId) {
            throw SyncAborted()
        }
    }

    private suspend fun handleFailure(
        e: Throwable,
        sessionEpoch: Long,
    ) {
        if (e is CancellationException) throw e
        if (e is SyncAborted) return
        if (e.isStaleSessionFailure()) return
        if (e.isSessionExpiryFailure()) {
            withContext(NonCancellable) {
                authRepository.notifySessionExpired(
                    failedRefreshToken = e.sessionExpiryRefreshToken(),
                    expectedSessionEpoch = sessionEpoch,
                )
            }
            return
        }
        val failure = e as? Failure ?: Failure.Transport.Unknown(e)
        if (failure is Failure.Http && failure.status == HttpStatusCode.NotFound) {
            serverUnsupported = true
            Logger.warn(TAG, "Watchlist sync endpoint is unavailable")
            return
        }
        Logger.warn(TAG, "Watchlist sync failed: ${failure.message}")
        if (!failureReported) {
            _syncErrors.tryEmit(failure)
            failureReported = true
        }
    }

    private fun WatchlistResponse.toEntries(): List<WatchlistEntry> {
        if (items.size > WatchlistRules.MAX_ITEMS) {
            throw Failure.Transport.Serialization(
                IllegalArgumentException("Watchlist response has too many items"),
            )
        }
        if (items.any { !WatchlistRules.isValidQuoteId(it.quoteId) || it.followedAt < 0L }) {
            throw Failure.Transport.Serialization(
                IllegalArgumentException("Watchlist response contains an invalid item"),
            )
        }
        if (items.map { it.quoteId }.toSet().size != items.size) {
            throw Failure.Transport.Serialization(
                IllegalArgumentException("Watchlist response contains duplicate quote ids"),
            )
        }
        return items.map { WatchlistEntry(quoteId = it.quoteId, followedAt = it.followedAt) }
    }

    private fun WatchlistSyncState.localEntries(): List<WatchlistEntry> =
        localQuoteIds.map { quoteId ->
            WatchlistEntry(quoteId = quoteId, followedAt = localFollowedAt[quoteId] ?: 0L)
        }

    private fun WatchlistSyncState.baseEntries(): List<WatchlistEntry> =
        baseQuoteIds.map { quoteId ->
            WatchlistEntry(quoteId = quoteId, followedAt = baseFollowedAt[quoteId] ?: 0L)
        }

    private fun List<WatchlistEntry>.toDtos(): List<WatchlistItemDto> =
        map { WatchlistItemDto(quoteId = it.quoteId, followedAt = it.followedAt) }

    private class SyncAborted : Exception()

    private companion object {
        const val TAG = "WatchlistSync"
        const val MAX_CONFLICT_ATTEMPTS = 3
        const val DEBOUNCE_MS = 500L
    }
}
