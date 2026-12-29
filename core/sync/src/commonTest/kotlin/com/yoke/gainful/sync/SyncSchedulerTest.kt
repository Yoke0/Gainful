package com.yoke.gainful.sync

import com.yoke.gainful.data.repository.AccountSwitchCancelResult
import com.yoke.gainful.data.repository.AccountSwitchResult
import com.yoke.gainful.data.repository.AuthActionResult
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.data.repository.SyncQueueItem
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.WatchlistSyncScope
import com.yoke.gainful.data.repository.WatchlistSyncScopeProvider
import com.yoke.gainful.model.RecentAccount
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import com.yoke.gainful.model.UserState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class SyncSchedulerTest {
    @Test
    fun `heartbeat-capable push skips the remote fallback tick`() =
        runTest {
            val transaction = FakeTransactionEngine()
            val watchlist = FakeWatchlistEngine()
            val queue = FakeQueueRepository()
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val scheduler = scheduler(transaction, watchlist, queue, pushState)

            scheduler.start()
            runCurrent()
            transaction.syncCalls = 0
            watchlist.syncCalls = 0

            advanceTimeBy(15.seconds)
            runCurrent()

            assertEquals(0, transaction.syncCalls)
            assertEquals(0, watchlist.syncCalls)
            scheduler.stop()
        }

    @Test
    fun `legacy or disconnected push runs the five-minute fallback`() =
        runTest {
            val transaction = FakeTransactionEngine()
            val watchlist = FakeWatchlistEngine()
            val queue = FakeQueueRepository()
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = false))
            val scheduler = scheduler(transaction, watchlist, queue, pushState)

            scheduler.start()
            runCurrent()
            transaction.syncCalls = 0
            watchlist.syncCalls = 0

            advanceTimeBy(5.seconds)
            runCurrent()
            assertEquals(1, transaction.syncCalls)
            assertEquals(1, watchlist.syncCalls)
            scheduler.stop()
        }

    @Test
    fun `a request during a sync produces one trailing run and does not cancel the active run`() =
        runTest {
            val transaction = FakeTransactionEngine()
            val watchlist = FakeWatchlistEngine()
            val queue = FakeQueueRepository()
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val gate = CompletableDeferred<Unit>()
            transaction.gate = gate
            val scheduler = scheduler(transaction, watchlist, queue, pushState)

            scheduler.start()
            runCurrent()
            assertEquals(1, transaction.syncCalls)

            scheduler.requestTransactions(force = true)
            scheduler.requestTransactions(force = true)
            runCurrent()
            assertEquals(1, transaction.syncCalls)

            gate.complete(Unit)
            runCurrent()
            assertEquals(2, transaction.syncCalls)
            scheduler.stop()
        }

    @Test
    fun `heartbeat with matching watermarks does not request a sync`() =
        runTest {
            val transaction = FakeTransactionEngine(cursor = "cursor-1")
            val watchlist = FakeWatchlistEngine(baseVersion = 4L)
            val queue = FakeQueueRepository()
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val scheduler = scheduler(transaction, watchlist, queue, pushState)

            scheduler.start()
            runCurrent()
            transaction.syncCalls = 0
            watchlist.syncCalls = 0

            scheduler.onHeartbeat(transactionCursor = "cursor-1", watchlistVersion = 4L)
            runCurrent()

            assertEquals(0, transaction.syncCalls)
            assertEquals(0, watchlist.syncCalls)
            scheduler.stop()
        }

    @Test
    fun `heartbeat with newer watermarks requests only the lagging domains`() =
        runTest {
            val transaction = FakeTransactionEngine(cursor = "cursor-1")
            val watchlist = FakeWatchlistEngine(baseVersion = 4L)
            val queue = FakeQueueRepository()
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val scheduler = scheduler(transaction, watchlist, queue, pushState)

            scheduler.start()
            runCurrent()
            transaction.syncCalls = 0
            watchlist.syncCalls = 0

            scheduler.onHeartbeat(transactionCursor = "cursor-2", watchlistVersion = 4L)
            runCurrent()
            assertEquals(1, transaction.syncCalls)
            assertEquals(0, watchlist.syncCalls)

            transaction.syncCalls = 0
            transaction.cursor = "cursor-2"
            scheduler.onHeartbeat(transactionCursor = "cursor-2", watchlistVersion = 5L)
            runCurrent()
            assertEquals(0, transaction.syncCalls)
            assertEquals(1, watchlist.syncCalls)
            watchlist.baseVersion = 5L
            scheduler.stop()
        }

    @Test
    fun `watchlist hint ignores an old version but requests a newer or pending one`() =
        runTest {
            val transaction = FakeTransactionEngine()
            val watchlist = FakeWatchlistEngine(baseVersion = 5L)
            val queue = FakeQueueRepository()
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val scheduler = scheduler(transaction, watchlist, queue, pushState)

            scheduler.start()
            runCurrent()
            watchlist.syncCalls = 0

            scheduler.onWatchlistHint(5L)
            advanceTimeBy(20.milliseconds)
            runCurrent()
            assertEquals(0, watchlist.syncCalls)

            scheduler.onWatchlistHint(6L)
            advanceTimeBy(20.milliseconds)
            runCurrent()
            assertEquals(1, watchlist.syncCalls)

            watchlist.syncCalls = 0
            watchlist.pending = true
            scheduler.onWatchlistHint(5L)
            advanceTimeBy(20.milliseconds)
            runCurrent()
            assertEquals(1, watchlist.syncCalls)
            scheduler.stop()
        }

    @Test
    fun `outbox timer flushes due local work independently of push`() =
        runTest {
            val transaction = FakeTransactionEngine()
            val watchlist = FakeWatchlistEngine()
            val queue = FakeQueueRepository().apply { items += queueItem(id = 1, entityId = "tx-1") }
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val scheduler = scheduler(transaction, watchlist, queue, pushState)

            scheduler.start()
            runCurrent()
            advanceTimeBy(1.seconds)
            runCurrent()

            assertTrue(transaction.outboxCalls >= 1)
            scheduler.stop()
        }

    @Test
    fun `paused transaction session does not spin outbox retries`() =
        runTest {
            val transaction = FakeTransactionEngine().apply { paused = true }
            val watchlist = FakeWatchlistEngine()
            val queue = FakeQueueRepository().apply { items += queueItem(id = 1, entityId = "tx-1") }
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val scheduler = scheduler(transaction, watchlist, queue, pushState)

            scheduler.start()
            runCurrent()
            advanceTimeBy(3.seconds)
            runCurrent()

            assertEquals(0, transaction.outboxCalls)
            scheduler.stop()
        }

    @Test
    fun `reconnect resets transient retries and requests both domains`() =
        runTest {
            val transaction = FakeTransactionEngine()
            val watchlist = FakeWatchlistEngine()
            val queue = FakeQueueRepository()
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Disconnected)
            val scheduler = scheduler(transaction, watchlist, queue, pushState)

            scheduler.start()
            runCurrent()
            transaction.syncCalls = 0
            watchlist.syncCalls = 0
            queue.resetTransientCalls = 0
            scheduler.onReconnected()
            runCurrent()

            assertEquals(1, queue.resetTransientCalls)
            assertEquals(1, transaction.syncCalls)
            assertEquals(1, watchlist.syncCalls)
        }

    @Test
    fun `metrics record triggers coalescing trailing runs and duration`() =
        runTest {
            val transaction = FakeTransactionEngine()
            val watchlist = FakeWatchlistEngine()
            val queue = FakeQueueRepository()
            val metrics = SyncMetrics()
            val gate = CompletableDeferred<Unit>()
            transaction.gate = gate
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val scheduler = scheduler(transaction, watchlist, queue, pushState, metrics = metrics)

            scheduler.start()
            runCurrent()
            val initial = metrics.state.value
            assertEquals(1L, initial.transactionTriggers)
            assertEquals(1L, initial.transactionRuns)
            assertEquals(1L, initial.watchlistRuns)

            scheduler.requestTransactions(force = true)
            scheduler.requestTransactions(force = true)
            runCurrent()
            assertEquals(3L, metrics.state.value.transactionTriggers)
            assertEquals(1L, metrics.state.value.transactionCoalesced)

            gate.complete(Unit)
            runCurrent()
            val after = metrics.state.value
            assertEquals(2L, after.transactionRuns)
            assertEquals(1L, after.transactionTrailingRuns)
            assertTrue(after.lastTransactionDurationMs != null)
            scheduler.stop()
        }

    @Test
    fun `metrics record heartbeat watermark comparisons`() =
        runTest {
            val transaction = FakeTransactionEngine(cursor = "cursor-1")
            val watchlist = FakeWatchlistEngine(baseVersion = 4L)
            val queue = FakeQueueRepository()
            val metrics = SyncMetrics()
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val scheduler = scheduler(transaction, watchlist, queue, pushState, metrics = metrics)

            scheduler.start()
            runCurrent()

            scheduler.onHeartbeat(transactionCursor = "cursor-1", watchlistVersion = 4L)
            runCurrent()
            val matching = metrics.state.value
            assertEquals(1L, matching.heartbeatCount)
            assertEquals(true, matching.lastTransactionWatermarkMatches)
            assertEquals(0L, matching.lastWatchlistWatermarkLag)

            scheduler.onHeartbeat(transactionCursor = "cursor-2", watchlistVersion = 6L)
            runCurrent()
            val lagging = metrics.state.value
            assertEquals(2L, lagging.heartbeatCount)
            assertEquals(false, lagging.lastTransactionWatermarkMatches)
            assertEquals(2L, lagging.lastWatchlistWatermarkLag)
            scheduler.stop()
        }

    @Test
    fun `metrics record outbox flush runs`() =
        runTest {
            val transaction = FakeTransactionEngine()
            val watchlist = FakeWatchlistEngine()
            val queue = FakeQueueRepository().apply { items += queueItem(id = 1, entityId = "tx-1") }
            val metrics = SyncMetrics()
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val scheduler = scheduler(transaction, watchlist, queue, pushState, metrics = metrics)

            scheduler.start()
            runCurrent()

            assertTrue(metrics.state.value.outboxRuns >= 1L)
            assertTrue(metrics.state.value.lastOutboxDurationMs != null)
            scheduler.stop()
        }

    private fun TestScope.scheduler(
        transaction: FakeTransactionEngine,
        watchlist: FakeWatchlistEngine,
        queue: FakeQueueRepository,
        pushState: StateFlow<PushConnectionState>,
        metrics: SyncMetrics = SyncMetrics(),
    ): SyncScheduler =
        SyncScheduler(
            transactionSync = transaction,
            watchlistSync = watchlist,
            authRepository = FakeAuthRepository(),
            scopeProvider = FakeScopeProvider(),
            syncQueueRepository = queue,
            pushState = pushState,
            scope = backgroundScope,
            fallbackInterval = 5.seconds,
            foregroundStaleAfter = 1.seconds,
            pushDebounce = 10.milliseconds,
            watchlistDebounce = 10.milliseconds,
            outboxIdlePoll = 10.seconds,
            nowMillis = { 1_000L },
            metrics = metrics,
        )

    private fun queueItem(
        id: Int,
        entityId: String,
        nextAttemptAt: Long = 0L,
        failedAt: Long? = null,
    ) = SyncQueueItem(
        id = id,
        entityType = "transaction",
        entityId = entityId,
        operation = "CREATE",
        createdAt = 0L,
        nextAttemptAt = nextAttemptAt,
        failedAt = failedAt,
    )

    private class FakeTransactionEngine(
        override val syncPrompt: MutableStateFlow<TransactionSyncPrompt?> = MutableStateFlow(null),
        var cursor: String? = null,
    ) : TransactionSyncEngine {
        var syncCalls = 0
        var outboxCalls = 0
        var stale = true
        var gate: CompletableDeferred<Unit>? = null
        var paused = false

        override suspend fun sync() {
            syncCalls++
            gate?.await()
        }

        override suspend fun syncOutbox() {
            outboxCalls++
        }

        override suspend fun isStale(maxAge: Duration): Boolean = stale

        override suspend fun currentCursor(): String? = cursor

        override fun isPausedForCurrentSession(): Boolean = paused
    }

    private class FakeWatchlistEngine(
        var baseVersion: Long = 0L,
    ) : WatchlistSyncEngine {
        var syncCalls = 0
        var stale = true
        var pending = false

        override suspend fun sync() {
            syncCalls++
        }

        override suspend fun isStale(maxAge: Duration): Boolean = stale

        override suspend fun currentBaseVersion(): Long = baseVersion

        override suspend fun hasPendingChanges(): Boolean = pending
    }

    private class FakeQueueRepository : SyncQueueRepository {
        val items = mutableListOf<SyncQueueItem>()
        var resetTransientCalls = 0

        override suspend fun getAll(): List<SyncQueueItem> = items

        override suspend fun enqueue(
            entityType: String,
            entityId: String,
            operation: String,
        ) = Unit

        override suspend fun remove(id: Int) = Unit

        override suspend fun removeByEntityId(
            entityType: String,
            entityId: String,
        ) = Unit

        override suspend fun deleteAll() = Unit

        override suspend fun recordRetry(
            id: Int,
            retryCount: Int,
            nextAttemptAt: Long,
            failedAt: Long?,
        ) = Unit

        override suspend fun resetRetries() = Unit

        override suspend fun resetTransientRetries() {
            resetTransientCalls++
        }
    }

    private class FakeScopeProvider : WatchlistSyncScopeProvider {
        override val current = MutableStateFlow<WatchlistSyncScope?>(null)
    }

    private class FakeAuthRepository : AuthRepository {
        override val authState =
            MutableStateFlow<AuthState>(
                AuthState.Authenticated(
                    profile =
                        UserProfile(
                            id = "user-1",
                            username = "sync-user",
                            email = "sync@test.com",
                        ),
                ),
            )
        override val userState = MutableStateFlow(UserState())
        override val userProfile = MutableStateFlow<UserProfile?>(null)
        override val notice = MutableStateFlow<AuthNotice?>(null)
        override val recentAccounts = MutableStateFlow<List<RecentAccount>>(emptyList())
        override var accountDataGeneration: Long = 0L
        override val isSessionRestored = true

        override suspend fun restoreSession() = Unit

        override suspend fun login(
            identifier: String,
            password: String,
        ): AuthActionResult = AuthActionResult.Success

        override suspend fun register(
            username: String,
            email: String,
            password: String,
        ): AuthActionResult = AuthActionResult.Success

        override suspend fun confirmAccountSwitch(clearLocalData: Boolean): AccountSwitchResult =
            AccountSwitchResult.Confirmed

        override suspend fun cancelAccountSwitch(): AccountSwitchCancelResult =
            AccountSwitchCancelResult(serverRevoked = true)

        override suspend fun logout(clearLocalData: Boolean): LogoutResult =
            LogoutResult(serverRevoked = true, localDataCleared = false)

        override suspend fun refreshProfile() = Unit

        override suspend fun refreshProfileIfStale() = Unit

        override suspend fun updateProfile(nickname: String): Result<Unit> = Result.success(Unit)

        override suspend fun notifySessionExpired(
            failedRefreshToken: String?,
            expectedSessionEpoch: Long?,
        ) = Unit

        override suspend fun currentSessionId(): String = "session-1"

        override suspend fun uploadAvatar(
            imageBytes: ByteArray,
            fileName: String,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun getSessions(): Result<List<UserSession>> = Result.success(emptyList())

        override suspend fun revokeSession(sessionId: String): Result<Unit> = Result.success(Unit)

        override fun consumeNotice(noticeId: Long?) = Unit
    }
}
