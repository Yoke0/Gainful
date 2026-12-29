package com.yoke.gainful.sync

import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.SyncQueueItem
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.WatchlistSyncScope
import com.yoke.gainful.data.repository.WatchlistSyncScopeProvider
import com.yoke.gainful.data.repository.WatchlistSyncStore
import com.yoke.gainful.datastore.StoredTransactionCursor
import com.yoke.gainful.datastore.TransactionSyncDataSource
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.WatchlistEntry
import com.yoke.gainful.model.WatchlistSyncState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class SyncStatusServiceTest {
    @Test
    fun `status combines durable queue last sync times and heartbeat metrics`() =
        runTest {
            val authState = MutableStateFlow<AuthState>(AuthState.Authenticated(profile = profile))
            val watchlistState =
                MutableStateFlow(
                    WatchlistSyncState(
                        localQuoteIds = listOf("600519"),
                        localFollowedAt = mapOf("600519" to 1L),
                        baseQuoteIds = emptyList(),
                        baseFollowedAt = emptyMap(),
                        baseVersion = 3L,
                        lastSyncedAt = 1_800L,
                    ),
                )
            val scope = FakeWatchlistScope(FakeWatchlistStore(watchlistState))
            val queue =
                FakeQueueRepository(
                    listOf(
                        queueItem(id = 1, createdAt = 1_000L),
                        queueItem(id = 2, createdAt = 2_000L),
                        queueItem(id = 3, createdAt = 500L, failedAt = 9_000L),
                    ),
                )
            val metrics =
                SyncMetrics().apply {
                    recordHeartbeat(
                        nowMillis = 9_500L,
                        transactionWatermarkMatches = false,
                        watchlistWatermarkLag = 2L,
                    )
                }
            val pushState = MutableStateFlow<PushConnectionState>(PushConnectionState.Connected(heartbeatSupported = true))
            val service =
                SyncStatusService(
                    authState = authState,
                    scopeProvider = FakeScopeProvider(scope),
                    syncQueueRepository = queue,
                    transactionSyncDataSource = FakeTransactionSyncDataSource(lastSyncAt = 1_500L),
                    pushState = pushState,
                    metrics = metrics,
                    nowMillis = { 10_000L },
                    refreshInterval = 1.seconds,
                )

            val status = service.observe().first()

            assertEquals(2, status.pendingUploads)
            assertEquals(1, status.failedUploads)
            assertTrue(status.watchlistPending)
            assertEquals(1_500L, status.lastTransactionSyncAt)
            assertEquals(1_800L, status.lastWatchlistSyncAt)
            assertEquals(1_800L, status.lastSuccessfulSyncAt)
            assertEquals(1_000L, status.oldestPendingUploadAt)
            assertEquals(9_000L, status.oldestPendingUploadAgeMs)
            assertEquals(500L, status.lastHeartbeatAgeMs)
            assertEquals(false, status.transactionWatermarkMatches)
            assertEquals(2L, status.watchlistWatermarkLag)
            assertEquals(1L, status.metrics.heartbeatCount)
        }

    @Test
    fun `unauthenticated status hides account data`() =
        runTest {
            val service =
                SyncStatusService(
                    authState = MutableStateFlow(AuthState.LoggedOut),
                    scopeProvider = FakeScopeProvider(null),
                    syncQueueRepository = FakeQueueRepository(listOf(queueItem(id = 1, createdAt = 0L))),
                    transactionSyncDataSource = FakeTransactionSyncDataSource(lastSyncAt = 1_000L),
                    pushState = MutableStateFlow(PushConnectionState.Disconnected),
                    metrics = SyncMetrics(),
                    nowMillis = { 10_000L },
                )

            val status = service.observe().first()

            assertEquals(0, status.pendingUploads)
            assertEquals(0, status.failedUploads)
            assertEquals(0L, status.lastSuccessfulSyncAt)
            assertEquals(PushConnectionState.Disconnected, status.pushState)
        }

    private fun queueItem(
        id: Int,
        createdAt: Long,
        failedAt: Long? = null,
    ) = SyncQueueItem(
        id = id,
        entityType = "transaction",
        entityId = "tx-$id",
        operation = "CREATE",
        createdAt = createdAt,
        failedAt = failedAt,
    )

    private class FakeScopeProvider(
        scope: WatchlistSyncScope?,
    ) : WatchlistSyncScopeProvider {
        override val current: StateFlow<WatchlistSyncScope?> = MutableStateFlow(scope)
    }

    private class FakeWatchlistScope(
        override val watchlistSync: WatchlistSyncStore,
    ) : WatchlistSyncScope {
        override val accountId: String = "user-1"
    }

    private class FakeWatchlistStore(
        private val stateFlow: MutableStateFlow<WatchlistSyncState>,
    ) : WatchlistSyncStore {
        override val state: Flow<WatchlistSyncState> = stateFlow

        override suspend fun readSyncState(): WatchlistSyncState = stateFlow.value

        override suspend fun applyServerSnapshot(
            serverItems: List<WatchlistEntry>,
            serverVersion: Long,
            syncedAt: Long,
        ) = Unit

        override suspend fun setLastSyncedAt(time: Long) = Unit

        override suspend fun clearSyncState() = Unit
    }

    private class FakeQueueRepository(
        private val items: List<SyncQueueItem>,
    ) : SyncQueueRepository {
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

        override suspend fun resetTransientRetries() = Unit
    }

    private class FakeTransactionSyncDataSource(
        private val lastSyncAt: Long,
    ) : TransactionSyncDataSource {
        override fun isAccountActive(accountId: String): Boolean = true

        override suspend fun getTransactionCursor(): StoredTransactionCursor? = null

        override suspend fun setTransactionCursor(
            userId: String,
            cursor: String,
        ) = Unit

        override suspend fun clearTransactionCursor() = Unit

        override suspend fun getLegacyLastTransactionSyncTime(): Long = 0L

        override suspend fun clearLegacyLastTransactionSyncTime() = Unit

        override suspend fun getLastSyncAt(): Long = lastSyncAt

        override suspend fun setLastSyncAt(time: Long) = Unit
    }

    private companion object {
        val profile =
            UserProfile(
                id = "user-1",
                username = "alice",
                email = "alice@example.com",
                nickname = "Alice",
                avatarUrl = null,
            )
    }
}
