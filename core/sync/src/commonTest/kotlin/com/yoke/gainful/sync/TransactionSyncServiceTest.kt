package com.yoke.gainful.sync

import androidx.datastore.core.DataStore
import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.TransactionPageResponse
import com.yoke.gainful.api.rest.TransactionResponse
import com.yoke.gainful.data.account.TransactionMigrationState
import com.yoke.gainful.data.account.TransactionMigrationStatus
import com.yoke.gainful.data.account.TransactionMigrationStore
import com.yoke.gainful.data.repository.AccountSwitchCancelResult
import com.yoke.gainful.data.repository.AccountSwitchResult
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.AuthActionResult
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.SyncQueueItem
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.datastore.AccountDataStoreFactory
import com.yoke.gainful.datastore.AccountSyncDataSource
import com.yoke.gainful.datastore.StoredTransactionCursor
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.datastore.TransactionSyncDataSource
import com.yoke.gainful.domain.usecase.asset.SearchAssetsUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.RecentAccount
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import com.yoke.gainful.model.UserState
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import com.yoke.gainful.network.server.TransactionApi
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.SyncStateProto
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionSyncServiceTest {
    @Test
    fun `sync no-ops when logged out`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, authState = AuthState.LoggedOut)
            val errors = collectSyncErrors(fixture.service)

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `sync no-ops when session expired`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, authState = AuthState.Expired(lastUsername = "alice"))
            val errors = collectSyncErrors(fixture.service)

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `startPeriodicSync runs immediately and repeats on the configured interval until stopped`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, periodicInterval = 1.seconds)

            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(1_000.milliseconds)
            runCurrent()
            assertEquals(2, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(1_000.milliseconds)
            runCurrent()
            assertEquals(3, fixture.transactionApi.getTransactionsCalls)

            fixture.service.stopPeriodicSync()
            advanceTimeBy(5_000.milliseconds)
            runCurrent()
            assertEquals(3, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `startPeriodicSync does not sync while logged out`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, authState = AuthState.LoggedOut)

            fixture.service.startPeriodicSync()
            runCurrent()
            advanceTimeBy(5_000.milliseconds)
            runCurrent()

            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `startPeriodicSync skips a fresh initial sync and still repeats on the interval`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, periodicInterval = 1.seconds)
            fixture.syncDataSource.setLastSyncAt(fixture.now - 10_000L)

            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(1_000.milliseconds)
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `triggerSyncIfStale skips fresh data and runs when stale`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.syncDataSource.setLastSyncAt(fixture.now - 10_000L)

            fixture.service.triggerSyncIfStale()
            runCurrent()
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)

            fixture.syncDataSource.setLastSyncAt(fixture.now - 31_000L)
            fixture.service.triggerSyncIfStale()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `triggerSyncIfStale runs for pending queue work even when data is fresh`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.syncDataSource.setLastSyncAt(fixture.now)
            fixture.syncQueueRepository.seed(entityId = "tx-1", operation = "DELETE")

            fixture.service.triggerSyncIfStale()
            runCurrent()

            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `periodic sync retries pull failures with exponential backoff`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    periodicInterval = 5.minutes,
                    retryPolicy =
                        SyncRetryPolicy(
                            maxAttempts = 5,
                            baseDelayMillis = 30_000L,
                            maxDelayMillis = 5.minutes.inWholeMilliseconds,
                        ),
                )
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionApi.getFailure = Failure.Transport.Network()

            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(30_000.milliseconds)
            runCurrent()
            assertEquals(2, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(60_000.milliseconds)
            runCurrent()
            assertEquals(3, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(120_000.milliseconds)
            runCurrent()
            assertEquals(4, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(240_000.milliseconds)
            runCurrent()
            assertEquals(5, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(300_000.milliseconds)
            runCurrent()
            assertEquals(6, fixture.transactionApi.getTransactionsCalls)

            assertEquals(1, errors.size)
        }

    @Test
    fun `terminal sync failures are reported at most once per five minutes`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionApi.getFailure = Failure.Transport.Network()

            fixture.service.sync()
            runCurrent()
            assertEquals(1, errors.size)

            fixture.service.sync()
            runCurrent()
            assertEquals(1, errors.size)

            fixture.now += 5.minutes.inWholeMilliseconds
            fixture.service.sync()
            runCurrent()
            assertEquals(2, errors.size)
        }

    @Test
    fun `retrySync resets failure reporting`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionApi.getFailure = Failure.Transport.Network()

            fixture.service.sync()
            runCurrent()
            assertEquals(1, errors.size)

            fixture.service.retrySync()
            runCurrent()
            assertEquals(2, errors.size)
        }

    @Test
    fun `pausePeriodicSync stops polling but preserves a pending prompt`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            fixture.transactionRepository.insertTransaction(sampleTransaction("legacy-1"))

            fixture.service.startPeriodicSync()
            runCurrent()

            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            val callsBeforePause = fixture.transactionApi.getTransactionsCalls

            fixture.service.pausePeriodicSync()
            advanceTimeBy(5_000.milliseconds)
            runCurrent()

            assertEquals(callsBeforePause, fixture.transactionApi.getTransactionsCalls)
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)

            fixture.service.stopPeriodicSync()
            assertNull(fixture.service.syncPrompt.value)
        }

    @Test
    fun `resuming after pause respects data freshness`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, periodicInterval = 1.seconds)

            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            fixture.service.pausePeriodicSync()
            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(1_000.milliseconds)
            runCurrent()
            assertEquals(2, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `a trigger after stop consumes the forced initial sync`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, periodicInterval = 1.seconds)

            fixture.service.stopPeriodicSync()
            fixture.service.triggerSyncIfStale()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(1_000.milliseconds)
            runCurrent()
            assertEquals(2, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `stopPeriodicSync cancels an in-flight sync`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val started = CompletableDeferred<Unit>()
            var cancelled = false
            fixture.transactionApi.onGetTransactions = {
                started.complete(Unit)
                try {
                    awaitCancellation()
                } catch (e: CancellationException) {
                    cancelled = true
                    throw e
                }
            }

            fixture.service.startPeriodicSync()
            runCurrent()
            assertTrue(started.isCompleted)

            fixture.service.stopPeriodicSync()
            runCurrent()

            assertTrue(cancelled)
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
            advanceTimeBy(5_000.milliseconds)
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `triggerSync runs a one-shot sync that stopPeriodicSync can cancel`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)

            fixture.service.triggerSync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            val started = CompletableDeferred<Unit>()
            var cancelled = false
            fixture.transactionApi.onGetTransactions = {
                started.complete(Unit)
                try {
                    awaitCancellation()
                } catch (e: CancellationException) {
                    cancelled = true
                    throw e
                }
            }
            val job = fixture.service.triggerSync()
            runCurrent()
            assertTrue(started.isCompleted)

            fixture.service.stopPeriodicSync()
            runCurrent()

            assertTrue(cancelled)
            assertTrue(job.isCancelled)
            assertEquals(2, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `overlapping syncs are serialized`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val firstStarted = CompletableDeferred<Unit>()
            val releaseFirst = CompletableDeferred<Unit>()
            var calls = 0
            fixture.transactionApi.onGetTransactions = {
                calls++
                if (calls == 1) {
                    firstStarted.complete(Unit)
                    releaseFirst.await()
                }
            }

            val first = launch { fixture.service.sync() }
            runCurrent()
            assertTrue(firstStarted.isCompleted)

            val second = launch { fixture.service.sync() }
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            releaseFirst.complete(Unit)
            runCurrent()

            assertEquals(2, fixture.transactionApi.getTransactionsCalls)
            first.join()
            second.join()
        }

    @Test
    fun `session expiry failures notify the auth repository without emitting a sync error`() =
        runTest {
            val failures =
                listOf(
                    RefreshTokenExpiredException(),
                    Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized"),
                    Failure.Http(HttpStatusCode.Forbidden, "Forbidden"),
                )
            for (failure in failures) {
                val fixture = Fixture(scope = backgroundScope)
                val errors = collectSyncErrors(fixture.service)
                fixture.transactionApi.getFailure = failure

                fixture.service.sync()
                runCurrent()

                assertEquals(1, fixture.authRepository.notifySessionExpiredCalls)
                assertTrue(errors.isEmpty())
            }
        }

    @Test
    fun `queue push session expiry notifies the auth repository and keeps the queue item`() =
        runTest {
            val cases =
                listOf(
                    "CREATE" to RefreshTokenExpiredException(),
                    "DELETE" to Failure.Http(HttpStatusCode.Forbidden, "Forbidden"),
                )
            for ((operation, failure) in cases) {
                val fixture = Fixture(scope = backgroundScope)
                val errors = collectSyncErrors(fixture.service)
                val item = fixture.syncQueueRepository.seed(entityId = "tx-1", operation = operation)
                fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
                if (operation == "CREATE") {
                    fixture.transactionApi.createFailure = failure
                } else {
                    fixture.transactionApi.deleteFailure = failure
                }

                fixture.service.sync()
                runCurrent()

                assertEquals(1, fixture.authRepository.notifySessionExpiredCalls)
                assertTrue(errors.isEmpty())
                assertEquals(listOf(item), fixture.syncQueueRepository.items)
                assertTrue(fixture.transactionRepository.serverUpdatedAtUpdates.isEmpty())
            }
        }

    @Test
    fun `pull transient failure emits a sync error and does not push the queue`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            val item = fixture.syncQueueRepository.seed(entityId = "tx-1", operation = "DELETE")
            fixture.transactionApi.getFailure =
                Failure.Http(HttpStatusCode.InternalServerError, "Internal server error")

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertEquals(1, errors.size)
            val failure = assertIs<Failure.Http>(errors.single())
            assertEquals(HttpStatusCode.InternalServerError, failure.status)
            assertEquals(listOf(item), fixture.syncQueueRepository.items)
            assertTrue(fixture.transactionApi.deletedIds.isEmpty())
            assertNull(fixture.syncDataSource.getTransactionCursor())
            assertEquals(0L, fixture.syncDataSource.getLastSyncAt())
        }

    @Test
    fun `periodic sync stops when expiry handling stops the lifecycle`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, periodicInterval = 1.seconds)
            val errors = collectSyncErrors(fixture.service)
            fixture.authRepository.onNotifySessionExpired = {
                fixture.authRepository.authState.value = AuthState.Expired(lastUsername = "alice")
                fixture.service.stopPeriodicSync()
            }
            fixture.transactionApi.getFailure = Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized")

            fixture.service.startPeriodicSync()
            runCurrent()

            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
            assertEquals(1, fixture.authRepository.notifySessionExpiredCalls)
            assertTrue(errors.isEmpty())

            advanceTimeBy(5_000.milliseconds)
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `profile-less authenticated state does not start or run sync`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, authState = AuthState.Authenticated(profile = null))

            fixture.service.startPeriodicSync()
            runCurrent()
            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `stale refresh failure is ignored without notifying expiry or emitting an error`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionApi.getFailure = StaleSessionRefreshException("old-refresh")

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `session expiry failure passes the failed refresh token and session epoch`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.authRepository.authState.value =
                AuthState.Authenticated(profile = sampleProfile(), sessionEpoch = 7L)
            fixture.transactionApi.getFailure = RefreshTokenExpiredException("refresh-7")

            fixture.service.sync()
            runCurrent()

            assertEquals(1, fixture.authRepository.notifySessionExpiredCalls)
            assertEquals(listOf<String?>("refresh-7"), fixture.authRepository.notifySessionExpiredRefreshTokens)
            assertEquals(listOf<Long?>(7L), fixture.authRepository.notifySessionExpiredEpochs)
        }

    @Test
    fun `generation change during pull prevents local merge and cursor update`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.authRepository.accountDataGeneration = 0L
            fixture.transactionApi.pageResponses[null] = page(listOf(serverTransaction("s-1")), "c1")
            fixture.transactionApi.onGetTransactions = {
                fixture.authRepository.accountDataGeneration = 1L
            }

            fixture.service.sync()
            runCurrent()

            assertTrue(fixture.transactionRepository.merged.isEmpty())
            assertNull(fixture.syncDataSource.getTransactionCursor())
            assertEquals(0L, fixture.syncDataSource.getLastSyncAt())
        }

    @Test
    fun `generation change during queue push keeps the item and stops the upload`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.authRepository.accountDataGeneration = 0L
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            fixture.syncQueueRepository.seed("tx-1", "CREATE")
            fixture.transactionApi.onCreate = {
                fixture.authRepository.accountDataGeneration = 1L
            }

            fixture.service.sync()
            runCurrent()

            assertEquals(1, fixture.transactionApi.createRequests.size)
            assertEquals(1, fixture.syncQueueRepository.items.size)
            assertTrue(fixture.transactionRepository.serverUpdatedAtUpdates.isEmpty())
        }

    @Test
    fun `stopAndAwait waits for an in-flight sync to cancel`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val started = CompletableDeferred<Unit>()
            var cancelled = false
            fixture.transactionApi.onGetTransactions = {
                started.complete(Unit)
                try {
                    awaitCancellation()
                } catch (e: CancellationException) {
                    cancelled = true
                    throw e
                }
            }
            fixture.service.startPeriodicSync()
            runCurrent()
            assertTrue(started.isCompleted)

            val stopJob = launch { fixture.service.stopAndAwait() }
            runCurrent()

            assertTrue(stopJob.isCompleted)
            assertTrue(cancelled)
        }

    @Test
    fun `sync resumes after stop and re-authentication`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, periodicInterval = 1.seconds)
            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            fixture.service.stopPeriodicSync()
            fixture.authRepository.authState.value = AuthState.Expired(lastUsername = "alice")
            runCurrent()
            fixture.authRepository.authState.value = AuthState.Authenticated(profile = sampleProfile())
            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(2, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(1_000.milliseconds)
            runCurrent()
            assertEquals(3, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `sync rethrows cancellation`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.transactionApi.onGetTransactions = { throw CancellationException("cancelled") }

            assertFailsWith<CancellationException> {
                fixture.service.sync()
            }

            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
        }

    // ---- Cursor pagination and tombstones ----

    @Test
    fun `sync paginates with the server cursor and stores the continuation cursor for the account`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-1"), serverTransaction("s-2")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] =
                page(listOf(serverTransaction("s-3")), nextCursor = "c2")
            fixture.transactionApi.pageResponses["c2"] = emptyPage()

            fixture.service.sync()
            runCurrent()

            assertEquals(listOf(null, "c1", "c2"), fixture.transactionApi.cursorRequests)
            assertEquals(listOf("s-1", "s-2", "s-3"), fixture.transactionRepository.merged.map { it.id })
            assertEquals(
                StoredTransactionCursor(cursor = "c2", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
            assertEquals(fixture.now, fixture.syncDataSource.getLastSyncAt())

            // The next incremental sync starts from the stored cursor and preserves it on an empty page.
            fixture.transactionApi.cursorRequests.clear()
            fixture.service.sync()
            runCurrent()

            assertEquals(listOf<String?>("c2"), fixture.transactionApi.cursorRequests)
            assertEquals(
                StoredTransactionCursor(cursor = "c2", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
        }

    @Test
    fun `account cursor survives a cold start after the legacy sync state is cleared`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, useAccountCursor = true)
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-1")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()

            assertEquals(listOf(null, "c1"), fixture.transactionApi.cursorRequests)
            assertEquals(
                StoredTransactionCursor(cursor = "c1", userId = "user-1"),
                fixture.accountSyncDataSource.getTransactionCursor(),
            )

            // Simulate the next cold start: the legacy migrator clears the global sync state.
            fixture.legacySyncDataSource.clearSyncState()
            assertNull(fixture.legacySyncDataSource.getTransactionCursor())
            fixture.transactionApi.cursorRequests.clear()

            fixture.service.sync()
            runCurrent()

            assertEquals(listOf<String?>("c1"), fixture.transactionApi.cursorRequests)
            assertEquals(
                StoredTransactionCursor(cursor = "c1", userId = "user-1"),
                fixture.accountSyncDataSource.getTransactionCursor(),
            )
            assertNull(fixture.legacySyncDataSource.getTransactionCursor())
        }

    @Test
    fun `sync aborts before pull when the active account scope belongs to another account`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    useAccountCursor = true,
                    accountId = "user-2",
                )
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-1")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertTrue(fixture.transactionRepository.merged.isEmpty())
            assertNull(fixture.accountSyncDataSource.getTransactionCursor())
        }

    @Test
    fun `retrySync does not touch the queue when the active account scope belongs to another account`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    useAccountCursor = true,
                    accountId = "user-2",
                )
            fixture.syncQueueRepository.seed(
                entityId = "tx-1",
                operation = "CREATE",
                retryCount = 3,
                failedAt = fixture.now,
            )

            fixture.service.retrySync()
            runCurrent()

            assertEquals(0, fixture.syncQueueRepository.resetRetriesCalls)
            assertEquals(1, fixture.syncQueueRepository.items.size)
            assertEquals(3, fixture.syncQueueRepository.items.single().retryCount)
            assertEquals(0, fixture.transactionApi.createRequests.size)
        }

    @Test
    fun `tombstones delete local rows and drop queued work for the deleted entity`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("s-2"))
            fixture.syncQueueRepository.seed("s-2", "CREATE")
            fixture.syncQueueRepository.seed("s-2", "DELETE")
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-2", deletedAt = 10L)), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()

            assertEquals(listOf("s-2"), fixture.transactionRepository.deletedIds)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
            assertTrue(fixture.transactionApi.createRequests.isEmpty())
            assertTrue(fixture.transactionApi.deletedIds.isEmpty())
            assertTrue(errors.isEmpty())
            assertEquals(
                StoredTransactionCursor(cursor = "c1", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
        }

    @Test
    fun `unknown server transaction type fails the sync without merging or advancing the cursor`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-1").copy(type = 99)), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()

            assertTrue(fixture.transactionRepository.merged.isEmpty())
            assertNull(fixture.syncDataSource.getTransactionCursor())
            assertIs<Failure.Transport.Serialization>(errors.last())
        }

    @Test
    fun `invalid server transaction fields fail the sync without merging or advancing the cursor`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-1").copy(quantity = 1.5)), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()

            assertTrue(fixture.transactionRepository.merged.isEmpty())
            assertNull(fixture.syncDataSource.getTransactionCursor())
            assertIs<Failure.Transport.Serialization>(errors.last())
        }

    @Test
    fun `repeated server cursor fails the sync instead of ending pagination silently`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-1")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] =
                page(listOf(serverTransaction("s-2")), nextCursor = "c1")

            fixture.service.sync()
            runCurrent()

            val failure = assertIs<Failure.Transport.Unknown>(errors.single())
            assertNotNull(failure.message)
            assertEquals(listOf("s-1", "s-2"), fixture.transactionRepository.merged.map { it.id })
            assertNull(fixture.syncDataSource.getTransactionCursor())
            assertEquals(0L, fixture.syncDataSource.getLastSyncAt())
        }

    @Test
    fun `empty page with a continuation cursor fails the sync`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionApi.pageResponses[null] = page(emptyList(), nextCursor = "c1")

            fixture.service.sync()
            runCurrent()

            assertIs<Failure.Transport.Unknown>(errors.single())
            assertNull(fixture.syncDataSource.getTransactionCursor())
        }

    // ---- Invalid cursor prompts ----

    @Test
    fun `cursor owned by another account prompts invalid cursor and keeps data and cursor`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("local-1"))
            fixture.syncDataSource.setTransactionCursor(userId = "user-2", cursor = "c-old")

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.InvalidCursorConfirm>(fixture.service.syncPrompt.value)
            assertEquals(InvalidCursorReason.ACCOUNT_MISMATCH, prompt.reason)
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertEquals(
                StoredTransactionCursor(cursor = "c-old", userId = "user-2"),
                fixture.syncDataSource.getTransactionCursor(),
            )
            assertEquals(listOf("local-1"), fixture.transactionRepository.getAllTransactions().map { it.id })
            assertEquals(0L, fixture.syncDataSource.getLastSyncAt())
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `server 400 on a cursor pull prompts invalid cursor without clearing data or cursor`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("local-1"))
            fixture.syncDataSource.setTransactionCursor(userId = "user-1", cursor = "bad")
            fixture.transactionApi.getFailureByCursor = { cursor ->
                if (cursor == "bad") Failure.Http(HttpStatusCode.BadRequest, "Invalid cursor") else null
            }

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.InvalidCursorConfirm>(fixture.service.syncPrompt.value)
            assertEquals(InvalidCursorReason.REJECTED_BY_SERVER, prompt.reason)
            assertEquals(listOf<String?>("bad"), fixture.transactionApi.cursorRequests)
            assertEquals(
                StoredTransactionCursor(cursor = "bad", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
            assertEquals(listOf("local-1"), fixture.transactionRepository.getAllTransactions().map { it.id })
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `confirming invalid cursor resets the cursor and full pulls without clearing local data`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("local-1"))
            fixture.syncDataSource.setTransactionCursor(userId = "user-1", cursor = "bad")
            fixture.transactionApi.getFailureByCursor = { cursor ->
                if (cursor == "bad") Failure.Http(HttpStatusCode.BadRequest, "Invalid cursor") else null
            }
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-1")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()
            assertIs<TransactionSyncPrompt.InvalidCursorConfirm>(fixture.service.syncPrompt.value)
            fixture.transactionApi.cursorRequests.clear()

            fixture.service.confirmCursorResync()
            assertEquals(TransactionSyncPrompt.InvalidCursorInProgress, fixture.service.syncPrompt.value)
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(listOf(null, "c1"), fixture.transactionApi.cursorRequests)
            assertEquals(listOf("s-1"), fixture.transactionRepository.merged.map { it.id })
            assertEquals(
                setOf("local-1", "s-1"),
                fixture.transactionRepository.getAllTransactions().map { it.id }.toSet(),
            )
            assertEquals(
                StoredTransactionCursor(cursor = "c1", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
            assertEquals(fixture.now, fixture.syncDataSource.getLastSyncAt())
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `canceling invalid cursor keeps data and cursor and pauses sync for the session`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.transactionRepository.insertTransaction(sampleTransaction("local-1"))
            fixture.syncDataSource.setTransactionCursor(userId = "user-1", cursor = "bad")
            fixture.transactionApi.getFailureByCursor = { cursor ->
                if (cursor == "bad") Failure.Http(HttpStatusCode.BadRequest, "Invalid cursor") else null
            }

            fixture.service.startPeriodicSync()
            runCurrent()
            assertIs<TransactionSyncPrompt.InvalidCursorConfirm>(fixture.service.syncPrompt.value)

            fixture.service.cancelCursorResync()
            assertNull(fixture.service.syncPrompt.value)
            assertEquals(
                StoredTransactionCursor(cursor = "bad", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
            assertEquals(listOf("local-1"), fixture.transactionRepository.getAllTransactions().map { it.id })

            fixture.transactionApi.cursorRequests.clear()
            val callsBeforePausedSync = fixture.transactionApi.getTransactionsCalls
            fixture.service.sync()
            runCurrent()
            assertEquals(callsBeforePausedSync, fixture.transactionApi.getTransactionsCalls)

            // A new session is not paused and prompts again.
            fixture.authRepository.authState.value =
                AuthState.Authenticated(profile = sampleProfile(), sessionEpoch = 1L)
            fixture.service.startPeriodicSync()
            runCurrent()
            assertIs<TransactionSyncPrompt.InvalidCursorConfirm>(fixture.service.syncPrompt.value)
            assertEquals(listOf<String?>("bad"), fixture.transactionApi.cursorRequests)
            fixture.service.stopPeriodicSync()
        }

    @Test
    fun `invalid cursor resync failure keeps local data and allows retry`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.transactionRepository.insertTransaction(sampleTransaction("local-1"))
            fixture.syncDataSource.setTransactionCursor(userId = "user-1", cursor = "bad")
            var fullPullFails = true
            fixture.transactionApi.getFailureByCursor = { cursor ->
                when {
                    cursor == "bad" -> Failure.Http(HttpStatusCode.BadRequest, "Invalid cursor")
                    fullPullFails -> Failure.Http(HttpStatusCode.InternalServerError, "boom")
                    else -> null
                }
            }
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-1")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()
            assertIs<TransactionSyncPrompt.InvalidCursorConfirm>(fixture.service.syncPrompt.value)

            fixture.service.confirmCursorResync()
            runCurrent()

            val failed = assertIs<TransactionSyncPrompt.InvalidCursorFailed>(fixture.service.syncPrompt.value)
            assertEquals(HttpStatusCode.InternalServerError, assertIs<Failure.Http>(failed.failure).status)
            assertNull(fixture.syncDataSource.getTransactionCursor())
            assertEquals(listOf("local-1"), fixture.transactionRepository.getAllTransactions().map { it.id })

            fullPullFails = false
            fixture.transactionApi.cursorRequests.clear()
            fixture.service.retryCursorResync()
            assertEquals(TransactionSyncPrompt.InvalidCursorInProgress, fixture.service.syncPrompt.value)
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(listOf(null, "c1"), fixture.transactionApi.cursorRequests)
            assertEquals(
                StoredTransactionCursor(cursor = "c1", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
            assertEquals(
                setOf("local-1", "s-1"),
                fixture.transactionRepository.getAllTransactions().map { it.id }.toSet(),
            )
        }

    // ---- Local migration prompts ----

    @Test
    fun `no legacy data marks migration completed and performs a full pull`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-1")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertEquals(listOf("s-1"), fixture.transactionRepository.merged.map { it.id })
            assertEquals(
                StoredTransactionCursor(cursor = "c1", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
        }

    @Test
    fun `pending migration without legacy data completes instead of prompting`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                )

            fixture.service.sync()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `completed migration owned by another account is reset when there is no account data`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-old"),
                )

            fixture.service.sync()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `legacy local data prompts migration before any pull or clear`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("legacy-1"))
            fixture.seedLegacyCursor(500L)
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("s-1")), nextCursor = "c1")

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            assertEquals(1, prompt.transactionCount)
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                fixture.migrationStore.state,
            )
            assertEquals(listOf("legacy-1"), fixture.transactionRepository.getAllTransactions().map { it.id })
            assertEquals(500L, fixture.syncDataSource.getLegacyLastTransactionSyncTime())
            assertTrue(fixture.migrationStore.backup.isEmpty())
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `legacy cursor without local transactions still prompts migration`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            fixture.seedLegacyCursor(500L)

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            assertEquals(0, prompt.transactionCount)
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertEquals(500L, fixture.syncDataSource.getLegacyLastTransactionSyncTime())
        }

    @Test
    fun `account-scoped legacy boundary without local transactions still prompts migration`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    useAccountCursor = true,
                    migrationState = TransactionMigrationState(),
                )
            fixture.seedAccountBoundary(500L)

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            assertEquals(0, prompt.transactionCount)
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertEquals(500L, fixture.accountSyncDataSource.getLegacyLastTransactionSyncTime())
            assertEquals(0L, fixture.legacySyncDataSource.getLegacyLastTransactionSyncTime())
        }

    @Test
    fun `migration pre-uploads queued creates before prompting`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            fixture.syncQueueRepository.seed("tx-1", "CREATE")

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            assertEquals(1, prompt.transactionCount)
            assertEquals(1, fixture.transactionApi.createRequests.size)
            assertEquals("tx-1", fixture.transactionApi.createRequests.single().id)
            assertEquals(listOf("tx-1" to 9_000L), fixture.transactionRepository.serverUpdatedAtUpdates)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                fixture.migrationStore.state,
            )
        }

    @Test
    fun `migration pre-upload failure prompts migration failed and keeps data and queue`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            fixture.syncQueueRepository.seed("tx-1", "CREATE")
            fixture.transactionApi.createFailure = Failure.Transport.Network()

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.MigrationFailed>(fixture.service.syncPrompt.value)
            assertIs<Failure.Transport.Network>(prompt.failure)
            assertTrue(errors.isEmpty())
            assertEquals(listOf("tx-1"), fixture.transactionRepository.getAllTransactions().map { it.id })
            val item = fixture.syncQueueRepository.items.single()
            assertEquals(1, item.retryCount)
            assertEquals(fixture.now + 1_000L, item.nextAttemptAt)
            assertNull(item.failedAt)
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertTrue(fixture.migrationStore.backup.isEmpty())
        }

    @Test
    fun `migration pre-upload orphan create without delete prompts migration failed`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            fixture.syncQueueRepository.seed("missing-1", "CREATE")

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.MigrationFailed>(fixture.service.syncPrompt.value)
            assertIs<Failure.Transport.Unknown>(prompt.failure)
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            val item = fixture.syncQueueRepository.items.single()
            assertNotNull(item.failedAt)
            assertEquals(1, item.retryCount)
            assertTrue(fixture.migrationStore.backup.isEmpty())
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                fixture.migrationStore.state,
            )
        }

    @Test
    fun `migration pre-upload queue that fully drains completes without prompting`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            val errors = collectSyncErrors(fixture.service)
            fixture.syncQueueRepository.seed("missing-1", "CREATE")
            fixture.syncQueueRepository.seed("missing-1", "DELETE")
            fixture.transactionApi.deleteFailure = Failure.Http(HttpStatusCode.NotFound, "Not found")
            fixture.transactionApi.pageResponses[null] = emptyPage()

            fixture.service.sync()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
            assertEquals(listOf("missing-1"), fixture.transactionApi.deletedIds)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `migration pre-upload warns about unmatched legacy deletes and proceeds after confirmation`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            fixture.syncQueueRepository.seed("legacy-deleted-id", "DELETE")
            fixture.transactionApi.deleteFailure = Failure.Http(HttpStatusCode.NotFound, "Not found")
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("server-id", updatedAt = 7_000L)), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            assertEquals(0, prompt.transactionCount)
            assertEquals(1, prompt.unmatchedDeleteCount)
            assertEquals(1, fixture.syncQueueRepository.items.size)
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)

            fixture.service.confirmMigration()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
            // First call surfaced the unmatched delete; confirmation retries it and removes the item.
            assertEquals(listOf("legacy-deleted-id", "legacy-deleted-id"), fixture.transactionApi.deletedIds)
            assertEquals(listOf("server-id"), fixture.transactionRepository.getAllTransactions().map { it.id })
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
        }

    @Test
    fun `canceling unmatched legacy delete prompt keeps the queue and pauses sync`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            fixture.syncQueueRepository.seed("legacy-deleted-id", "DELETE")
            fixture.transactionApi.deleteFailure = Failure.Http(HttpStatusCode.NotFound, "Not found")

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            assertEquals(1, prompt.unmatchedDeleteCount)

            fixture.service.cancelMigration()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(1, fixture.syncQueueRepository.items.size)
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `retrying migration resets queue retries and completes the migration`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                )
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            fixture.syncQueueRepository.seed(
                entityId = "tx-1",
                operation = "CREATE",
                retryCount = 3,
                nextAttemptAt = 0L,
                failedAt = fixture.now,
            )
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("tx-1")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()

            val failed = assertIs<TransactionSyncPrompt.MigrationFailed>(fixture.service.syncPrompt.value)
            assertNull(failed.failure)
            assertEquals(0, fixture.syncQueueRepository.resetRetriesCalls)
            assertTrue(fixture.transactionApi.createRequests.isEmpty())

            fixture.service.retryMigration()
            assertEquals(TransactionSyncPrompt.MigrationInProgress, fixture.service.syncPrompt.value)
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(1, fixture.syncQueueRepository.resetRetriesCalls)
            assertEquals(1, fixture.transactionApi.createRequests.size)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertEquals(
                StoredTransactionCursor(cursor = "c1", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
        }

    @Test
    fun `confirming migration backs up clears pulls verifies and completes`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                )
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("legacy-1"))
            fixture.seedLegacyCursor(500L)
            fixture.transactionApi.pageResponses[null] =
                page(
                    listOf(
                        serverTransaction("legacy-1", updatedAt = 7_000L),
                        serverTransaction("server-2"),
                    ),
                    nextCursor = "c1",
                )
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            fixture.events.clear()

            fixture.service.confirmMigration()
            assertEquals(TransactionSyncPrompt.MigrationInProgress, fixture.service.syncPrompt.value)
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertTrue(errors.isEmpty())
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertTrue(fixture.migrationStore.backup.isEmpty())
            assertEquals(listOf("legacy-1"), fixture.migrationStore.lastBackup.map { it.id })
            assertEquals(
                setOf("legacy-1", "server-2"),
                fixture.transactionRepository.getAllTransactions().map { it.id }.toSet(),
            )
            assertEquals(
                7_000L,
                fixture.transactionRepository.getTransactionById("legacy-1")?.updatedAt,
            )
            assertEquals(
                StoredTransactionCursor(cursor = "c1", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
            assertEquals(fixture.now, fixture.syncDataSource.getLastSyncAt())
            assertEquals(0L, fixture.syncDataSource.getLegacyLastTransactionSyncTime())
            assertEquals(listOf(null, "c1"), fixture.transactionApi.cursorRequests)

            val backupIndex = fixture.events.indexOf("backupAndClear")
            val firstPullIndex = fixture.events.indexOf("get:null")
            val deleteBackupIndex = fixture.events.indexOf("deleteBackup")
            val completedIndex = fixture.events.indexOf("markCompleted")
            assertTrue(backupIndex >= 0 && backupIndex < firstPullIndex)
            assertTrue(firstPullIndex < deleteBackupIndex)
            assertTrue(deleteBackupIndex < completedIndex)
        }

    @Test
    fun `migration replaces legacy local ids with server ids without duplicating records`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                )
            // Old online creates kept the locally generated id even though the server assigned a
            // different one. Migration must clear that local copy and adopt the server record.
            fixture.transactionRepository.insertTransaction(sampleTransaction("legacy-local-id", updatedAt = 123L))
            fixture.seedLegacyCursor(500L)
            fixture.transactionApi.pageResponses[null] =
                page(
                    listOf(serverTransaction("server-id", updatedAt = 7_000L)),
                    nextCursor = "c1",
                )
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)

            fixture.service.confirmMigration()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertEquals(listOf("legacy-local-id"), fixture.migrationStore.lastBackup.map { it.id })
            assertEquals(
                listOf("server-id"),
                fixture.transactionRepository.getAllTransactions().map { it.id },
            )
            assertEquals(
                7_000L,
                fixture.transactionRepository.getTransactionById("server-id")?.updatedAt,
            )
            assertNull(fixture.transactionRepository.getTransactionById("legacy-local-id"))
        }

    @Test
    fun `migration restores and uploads local rows that are not on the server`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                )
            fixture.transactionRepository.insertTransaction(sampleTransaction("local-only-id", updatedAt = 123L))
            fixture.seedLegacyCursor(500L)
            fixture.transactionApi.pageResponses[null] = emptyPage()

            fixture.service.sync()
            runCurrent()
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)

            fixture.service.confirmMigration()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertEquals(
                listOf("local-only-id"),
                fixture.transactionRepository.getAllTransactions().map { it.id },
            )
            assertEquals(listOf("local-only-id"), fixture.transactionApi.createRequests.map { it.id })
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
            assertEquals(9_000L, fixture.transactionRepository.getTransactionById("local-only-id")?.updatedAt)
        }

    @Test
    fun `migration failure restores backup clears cursor marks pending and allows retry`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                )
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("legacy-1"))
            fixture.seedLegacyCursor(500L)
            fixture.transactionApi.getFailure = Failure.Http(HttpStatusCode.InternalServerError, "boom")

            fixture.service.sync()
            runCurrent()
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)

            fixture.service.confirmMigration()
            runCurrent()

            val failed = assertIs<TransactionSyncPrompt.MigrationFailed>(fixture.service.syncPrompt.value)
            assertEquals(HttpStatusCode.InternalServerError, assertIs<Failure.Http>(failed.failure).status)
            assertEquals(listOf("legacy-1"), fixture.transactionRepository.getAllTransactions().map { it.id })
            assertTrue(fixture.migrationStore.backup.isEmpty())
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                fixture.migrationStore.state,
            )
            assertNull(fixture.syncDataSource.getTransactionCursor())
            assertEquals(0L, fixture.syncDataSource.getLegacyLastTransactionSyncTime())
            assertTrue(errors.isEmpty())

            fixture.transactionApi.getFailure = null
            fixture.transactionApi.pageResponses[null] =
                page(
                    listOf(serverTransaction("legacy-1"), serverTransaction("server-2")),
                    nextCursor = "c1",
                )
            fixture.transactionApi.pageResponses["c1"] = emptyPage()
            fixture.service.retryMigration()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertEquals(
                setOf("legacy-1", "server-2"),
                fixture.transactionRepository.getAllTransactions().map { it.id }.toSet(),
            )
            assertEquals(
                StoredTransactionCursor(cursor = "c1", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
        }

    @Test
    fun `migration verification failure restores backup when fetched rows are missing locally`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                )
            fixture.transactionRepository.insertTransaction(sampleTransaction("legacy-1"))
            fixture.transactionRepository.dropMergedIds = setOf("server-2")
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("server-2")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)

            fixture.service.confirmMigration()
            runCurrent()

            val failed = assertIs<TransactionSyncPrompt.MigrationFailed>(fixture.service.syncPrompt.value)
            assertIs<Failure.Transport.Unknown>(failed.failure)
            assertEquals(listOf("legacy-1"), fixture.transactionRepository.getAllTransactions().map { it.id })
            assertTrue(fixture.migrationStore.backup.isEmpty())
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                fixture.migrationStore.state,
            )
            assertNull(fixture.syncDataSource.getTransactionCursor())
        }

    @Test
    fun `migration verification fails when a tombstoned transaction remains local`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                )
            fixture.transactionRepository.insertTransaction(sampleTransaction("legacy-1"))
            fixture.transactionRepository.preserveOnDelete = setOf("x-1")
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("x-1")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] =
                page(listOf(serverTransaction("x-1", deletedAt = 5_000L)), nextCursor = "c2")
            fixture.transactionApi.pageResponses["c2"] = emptyPage()

            fixture.service.sync()
            runCurrent()
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)

            fixture.service.confirmMigration()
            runCurrent()

            val failed = assertIs<TransactionSyncPrompt.MigrationFailed>(fixture.service.syncPrompt.value)
            assertIs<Failure.Transport.Unknown>(failed.failure)
            assertEquals(
                TransactionMigrationStatus.PENDING,
                fixture.migrationStore.state.status,
            )
            assertTrue(fixture.migrationStore.backup.isEmpty())
            assertNull(fixture.syncDataSource.getTransactionCursor())
            assertTrue(
                fixture.transactionRepository.getAllTransactions().any { it.id == "legacy-1" },
            )
        }

    @Test
    fun `migration verification accepts a row that is tombstoned later in the same pull`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                )
            fixture.transactionRepository.insertTransaction(sampleTransaction("legacy-1"))
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("x-1")), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] =
                page(listOf(serverTransaction("x-1", deletedAt = 5_000L)), nextCursor = "c2")
            fixture.transactionApi.pageResponses["c2"] = emptyPage()

            fixture.service.sync()
            runCurrent()
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)

            fixture.service.confirmMigration()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertTrue(fixture.migrationStore.backup.isEmpty())
            assertTrue(fixture.transactionRepository.getAllTransactions().isEmpty())
            assertEquals(
                StoredTransactionCursor(cursor = "c2", userId = "user-1"),
                fixture.syncDataSource.getTransactionCursor(),
            )
        }

    @Test
    fun `canceling migration keeps local data and pauses sync for the session`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, migrationState = TransactionMigrationState())
            fixture.transactionRepository.insertTransaction(sampleTransaction("legacy-1"))
            fixture.seedLegacyCursor(500L)

            fixture.service.startPeriodicSync()
            runCurrent()
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)

            fixture.service.cancelMigration()
            assertNull(fixture.service.syncPrompt.value)
            assertEquals(listOf("legacy-1"), fixture.transactionRepository.getAllTransactions().map { it.id })
            assertEquals(500L, fixture.syncDataSource.getLegacyLastTransactionSyncTime())
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                fixture.migrationStore.state,
            )
            assertTrue(fixture.migrationStore.backup.isEmpty())

            fixture.transactionApi.cursorRequests.clear()
            fixture.service.sync()
            runCurrent()
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)

            fixture.authRepository.authState.value =
                AuthState.Authenticated(profile = sampleProfile(), sessionEpoch = 1L)
            fixture.service.startPeriodicSync()
            runCurrent()
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            fixture.service.stopPeriodicSync()
        }

    @Test
    fun `interrupted migration with a backup restores data before prompting`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.MIGRATING, "user-1"),
                )
            val errors = collectSyncErrors(fixture.service)
            fixture.migrationStore.seedBackup(listOf(sampleTransaction("legacy-1")))
            fixture.seedLegacyCursor(500L)

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            assertEquals(1, prompt.transactionCount)
            assertEquals(listOf("legacy-1"), fixture.transactionRepository.getAllTransactions().map { it.id })
            assertTrue(fixture.migrationStore.backup.isEmpty())
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                fixture.migrationStore.state,
            )
            assertNull(fixture.syncDataSource.getTransactionCursor())
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `interrupted migration without a backup completes when no legacy data remains`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.MIGRATING, "user-1"),
                )

            fixture.service.sync()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
                fixture.migrationStore.state,
            )
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `interrupted migration without a backup prompts when a legacy cursor remains`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.MIGRATING, "user-1"),
                )
            fixture.seedLegacyCursor(500L)

            fixture.service.sync()
            runCurrent()

            val prompt = assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)
            assertEquals(0, prompt.transactionCount)
            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `canceling an in-flight migration restores the backup and clears the prompt`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    migrationState = TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                )
            fixture.transactionRepository.insertTransaction(sampleTransaction("legacy-1"))
            fixture.seedLegacyCursor(500L)
            val started = CompletableDeferred<Unit>()
            fixture.transactionApi.onGetTransactions = {
                started.complete(Unit)
                awaitCancellation()
            }

            fixture.service.sync()
            runCurrent()
            assertIs<TransactionSyncPrompt.MigrationConfirm>(fixture.service.syncPrompt.value)

            fixture.service.confirmMigration()
            runCurrent()
            assertTrue(started.isCompleted)
            assertTrue(fixture.transactionRepository.getAllTransactions().isEmpty())

            fixture.service.stopPeriodicSync()
            runCurrent()

            assertNull(fixture.service.syncPrompt.value)
            assertEquals(listOf("legacy-1"), fixture.transactionRepository.getAllTransactions().map { it.id })
            assertTrue(fixture.migrationStore.backup.isEmpty())
            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"),
                fixture.migrationStore.state,
            )
            assertNull(fixture.syncDataSource.getTransactionCursor())
        }

    // ---- Queue processing: retries, failures, cancellations ----

    @Test
    fun `queue push uploads create with the local id and writes back server updatedAt`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            fixture.syncQueueRepository.seed("tx-1", "CREATE")
            fixture.transactionApi.createUpdatedAt = 12_345L

            fixture.service.sync()
            runCurrent()

            val request = fixture.transactionApi.createRequests.single()
            assertEquals("tx-1", request.id)
            assertEquals(listOf("tx-1" to 12_345L), fixture.transactionRepository.serverUpdatedAtUpdates)
            assertEquals(12_345L, fixture.transactionRepository.getTransactionById("tx-1")?.updatedAt)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
        }

    @Test
    fun `queue push uploads create and delete then removes the items`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            fixture.syncQueueRepository.seed(entityId = "tx-1", operation = "CREATE")
            fixture.syncQueueRepository.seed(entityId = "tx-2", operation = "DELETE")

            fixture.service.sync()
            runCurrent()

            assertEquals(1, fixture.transactionApi.createRequests.size)
            assertEquals(listOf("tx-2"), fixture.transactionApi.deletedIds)
            assertEquals(listOf("tx-1" to 9_000L), fixture.transactionRepository.serverUpdatedAtUpdates)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
        }

    @Test
    fun `queue push transient failure emits a sync error and keeps the item and continues`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            val createItem = fixture.syncQueueRepository.seed(entityId = "tx-create", operation = "CREATE")
            fixture.syncQueueRepository.seed(entityId = "tx-delete", operation = "DELETE")
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-create"))
            fixture.transactionApi.createFailure = Failure.Transport.Network()

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertIs<Failure.Transport.Network>(errors.single())
            val remaining = fixture.syncQueueRepository.items.single()
            assertEquals(createItem.id, remaining.id)
            assertEquals(1, remaining.retryCount)
            assertEquals(fixture.now + 1_000L, remaining.nextAttemptAt)
            assertNull(remaining.failedAt)
            assertEquals(listOf("tx-delete"), fixture.transactionApi.deletedIds)
            assertEquals(listOf("tx-delete"), fixture.syncQueueRepository.removedByEntityIds)
        }

    @Test
    fun `transient queue failures keep backing off without becoming permanent`() =
        runTest {
            val fixture =
                Fixture(
                    scope = backgroundScope,
                    retryPolicy = SyncRetryPolicy(maxAttempts = 3, baseDelayMillis = 1_000L, maxDelayMillis = 4_000L),
                )
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            val item = fixture.syncQueueRepository.seed("tx-1", "CREATE")
            fixture.transactionApi.createFailure = Failure.Transport.Network()

            fixture.service.sync()
            runCurrent()
            assertEquals(1, errors.size)
            assertEquals(1, fixture.syncQueueRepository.items.single().retryCount)
            assertEquals(fixture.now + 1_000L, fixture.syncQueueRepository.items.single().nextAttemptAt)

            // Still inside the backoff window: no upload attempt.
            fixture.now += 500L
            fixture.service.sync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.createRequests.size)
            assertEquals(1, errors.size)

            fixture.now += 500L
            fixture.service.sync()
            runCurrent()
            assertEquals(2, fixture.transactionApi.createRequests.size)
            assertEquals(2, errors.size)
            assertEquals(2, fixture.syncQueueRepository.items.single().retryCount)
            assertEquals(fixture.now + 2_000L, fixture.syncQueueRepository.items.single().nextAttemptAt)

            fixture.now += 2_000L
            fixture.service.sync()
            runCurrent()
            assertEquals(3, fixture.transactionApi.createRequests.size)
            assertEquals(3, errors.size)
            val backedOffItem = fixture.syncQueueRepository.items.single()
            assertEquals(3, backedOffItem.retryCount)
            assertEquals(fixture.now + 4_000L, backedOffItem.nextAttemptAt)
            assertNull(backedOffItem.failedAt)

            // Transient failures never become permanent; they continue at the capped delay.
            fixture.now += 60_000L
            fixture.service.sync()
            runCurrent()
            assertEquals(4, fixture.transactionApi.createRequests.size)
            assertEquals(4, errors.size)
            val retriedItem = fixture.syncQueueRepository.items.single()
            assertEquals(4, retriedItem.retryCount)
            assertEquals(fixture.now + 4_000L, retriedItem.nextAttemptAt)
            assertNull(retriedItem.failedAt)

            assertEquals(
                listOf(
                    RetryRecord(item.id, 1, 1_001_000L, null),
                    RetryRecord(item.id, 2, 1_003_000L, null),
                    RetryRecord(item.id, 3, 1_007_000L, null),
                    RetryRecord(item.id, 4, 1_067_000L, null),
                ),
                fixture.syncQueueRepository.recordRetries,
            )
        }

    @Test
    fun `permanent 409 and 400 queue failures mark the item failed and expose an error`() =
        runTest {
            val failures =
                listOf(
                    Failure.Http(HttpStatusCode.Conflict, "Conflict"),
                    Failure.Http(HttpStatusCode.BadRequest, "Bad request"),
                )
            for (failure in failures) {
                val fixture = Fixture(scope = backgroundScope)
                val errors = collectSyncErrors(fixture.service)
                fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
                fixture.syncQueueRepository.seed("tx-1", "CREATE")
                fixture.transactionApi.createFailure = failure

                fixture.service.sync()
                runCurrent()

                assertSame(failure, errors.single())
                val item = fixture.syncQueueRepository.items.single()
                assertEquals(1, item.retryCount)
                assertEquals(0L, item.nextAttemptAt)
                assertEquals(fixture.now, item.failedAt)

                // Failed items are not retried automatically.
                fixture.service.sync()
                runCurrent()
                assertEquals(1, fixture.transactionApi.createRequests.size)
                assertEquals(1, errors.size)
            }
        }

    @Test
    fun `unexpected queue failure is wrapped as an unknown failure`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            fixture.syncQueueRepository.seed("tx-1", "CREATE")
            fixture.transactionApi.createFailure = IllegalStateException("boom")

            fixture.service.sync()
            runCurrent()

            assertIs<Failure.Transport.Unknown>(errors.single())
            assertNotNull(fixture.syncQueueRepository.items.single().failedAt)
        }

    @Test
    fun `retrySync resets retries and uploads previously failed items`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            fixture.syncQueueRepository.seed(
                entityId = "tx-1",
                operation = "CREATE",
                retryCount = 3,
                nextAttemptAt = 0L,
                failedAt = fixture.now,
            )

            fixture.service.sync()
            runCurrent()
            assertIs<Failure.Transport.Unknown>(errors.single())
            assertTrue(fixture.transactionApi.createRequests.isEmpty())

            // The same failed item is not re-emitted on every periodic sync.
            fixture.service.sync()
            runCurrent()
            assertEquals(1, errors.size)
            assertTrue(fixture.transactionApi.createRequests.isEmpty())

            fixture.service.retrySync()
            runCurrent()

            assertEquals(1, fixture.syncQueueRepository.resetRetriesCalls)
            assertEquals(1, fixture.transactionApi.createRequests.size)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
            assertEquals(listOf("tx-1" to 9_000L), fixture.transactionRepository.serverUpdatedAtUpdates)
        }

    @Test
    fun `orphan create without a queued delete is marked failed and exposed`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.syncQueueRepository.seed("missing-1", "CREATE")

            fixture.service.sync()
            runCurrent()

            assertIs<Failure.Transport.Unknown>(errors.single())
            val item = fixture.syncQueueRepository.items.single()
            assertEquals(1, item.retryCount)
            assertEquals(fixture.now, item.failedAt)
            assertTrue(fixture.transactionApi.createRequests.isEmpty())
        }

    @Test
    fun `create and delete for a deleted local row cancels create and treats delete 404 as success`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.syncQueueRepository.seed("tx-1", "CREATE")
            fixture.syncQueueRepository.seed("tx-1", "DELETE")
            fixture.transactionApi.deleteFailure = Failure.Http(HttpStatusCode.NotFound, "Not found")

            fixture.service.sync()
            runCurrent()

            assertTrue(errors.isEmpty())
            assertTrue(fixture.transactionApi.createRequests.isEmpty())
            assertEquals(listOf("tx-1"), fixture.transactionApi.deletedIds)
            assertEquals(listOf("tx-1"), fixture.transactionRepository.deletedIds)
            assertEquals(listOf("tx-1"), fixture.syncQueueRepository.removedByEntityIds)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
        }

    @Test
    fun `pull does not resurrect an active server row while its delete is queued`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.syncQueueRepository.seed("tx-1", "DELETE")
            fixture.transactionApi.deleteFailure = Failure.Transport.Network()
            fixture.transactionApi.pageResponses[null] =
                page(listOf(serverTransaction("tx-1", updatedAt = 5_000L)), nextCursor = "c1")
            fixture.transactionApi.pageResponses["c1"] = emptyPage()

            fixture.service.sync()
            runCurrent()

            assertNull(fixture.transactionRepository.getTransactionById("tx-1"))
            assertEquals(1, fixture.syncQueueRepository.items.size)
            assertTrue(fixture.transactionRepository.merged.isEmpty())
        }

    @Test
    fun `create and delete for an existing local row run in order`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            fixture.syncQueueRepository.seed("tx-1", "CREATE")
            fixture.syncQueueRepository.seed("tx-1", "DELETE")

            fixture.service.sync()
            runCurrent()

            assertEquals(1, fixture.transactionApi.createRequests.size)
            assertEquals(listOf("tx-1"), fixture.transactionApi.deletedIds)
            assertEquals(listOf("tx-1" to 9_000L), fixture.transactionRepository.serverUpdatedAtUpdates)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
            val createIndex = fixture.events.indexOf("create:tx-1")
            val deleteIndex = fixture.events.indexOf("delete:tx-1")
            assertTrue(createIndex >= 0 && createIndex < deleteIndex)
        }

    @Test
    fun `delete success clears a previously failed create item for the same entity`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.syncQueueRepository.seed(
                entityId = "tx-1",
                operation = "CREATE",
                retryCount = 2,
                failedAt = fixture.now,
            )
            fixture.syncQueueRepository.seed("tx-1", "DELETE")

            fixture.service.sync()
            runCurrent()

            assertTrue(errors.isEmpty())
            assertTrue(fixture.transactionApi.createRequests.isEmpty())
            assertEquals(listOf("tx-1"), fixture.transactionApi.deletedIds)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
            assertEquals(listOf("tx-1"), fixture.syncQueueRepository.removedByEntityIds)
        }

    @Test
    fun `delete 404 is treated as success and removes the queued item`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.syncQueueRepository.seed("tx-2", "DELETE")
            fixture.transactionApi.deleteFailure = Failure.Http(HttpStatusCode.NotFound, "Not found")

            fixture.service.sync()
            runCurrent()

            assertTrue(errors.isEmpty())
            assertEquals(listOf("tx-2"), fixture.transactionApi.deletedIds)
            assertEquals(listOf("tx-2"), fixture.transactionRepository.deletedIds)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
        }

    @Test
    fun `retry policy caps exponential backoff at the configured maximum`() {
        val policy = SyncRetryPolicy(maxAttempts = 6, baseDelayMillis = 1_000L, maxDelayMillis = 3_000L)

        assertEquals(1_000L, policy.backoffDelayMillis(1))
        assertEquals(2_000L, policy.backoffDelayMillis(2))
        assertEquals(3_000L, policy.backoffDelayMillis(3))
        assertEquals(3_000L, policy.backoffDelayMillis(8))
    }

    private fun TestScope.collectSyncErrors(service: TransactionSyncService): MutableList<Failure?> {
        val errors = mutableListOf<Failure?>()
        backgroundScope.launch {
            service.syncErrors.collect { errors += it }
        }
        runCurrent()
        return errors
    }

    private data class RetryRecord(
        val id: Int,
        val retryCount: Int,
        val nextAttemptAt: Long,
        val failedAt: Long?,
    )

    private class Fixture(
        scope: CoroutineScope,
        authState: AuthState = AuthState.Authenticated(profile = sampleProfile()),
        periodicInterval: Duration = 1.seconds,
        retryPolicy: SyncRetryPolicy =
            SyncRetryPolicy(maxAttempts = 5, baseDelayMillis = 1_000L, maxDelayMillis = 8_000L),
        migrationState: TransactionMigrationState =
            TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"),
        useAccountCursor: Boolean = false,
        private val accountId: String = "user-1",
    ) {
        val events = mutableListOf<String>()
        var now = 1_000_000L
        val authRepository = FakeAuthRepository(authState)
        val transactionApi = FakeTransactionApi(events)
        val transactionRepository = FakeTransactionRepository(events)
        val syncQueueRepository = FakeSyncQueueRepository(events)
        val dataStore = MemoryDataStore(GainfulDataProto())
        val legacySyncDataSource = SyncDataSource(dataStore)
        val accountSyncDataSource =
            AccountSyncDataSource(AccountDataStoreFactory(dataStore).forAccount(accountId))
        val syncDataSource: TransactionSyncDataSource =
            if (useAccountCursor) accountSyncDataSource else legacySyncDataSource
        val assetRepository = FakeAssetRepository()
        val migrationStore =
            FakeTransactionMigrationStore(transactionRepository, events).also {
                it.state = migrationState
            }
        val service =
            TransactionSyncService(
                transactionApi = transactionApi,
                transactionRepository = transactionRepository,
                syncQueueRepository = syncQueueRepository,
                syncDataSource = syncDataSource,
                assetRepository = assetRepository,
                searchAssetsUseCase = SearchAssetsUseCase(FakeMarketRepository()),
                authRepository = authRepository,
                transactionMigrationStore = migrationStore,
                scope = scope,
                periodicInterval = periodicInterval,
                nowMillis = { now },
                retryPolicy = retryPolicy,
            )

        suspend fun seedLegacyCursor(time: Long) {
            dataStore.updateData { data ->
                data.copy(
                    sync_state =
                        (data.sync_state ?: SyncStateProto()).copy(
                            last_transaction_sync_time = time,
                        ),
                )
            }
        }

        suspend fun seedAccountBoundary(time: Long) {
            AccountDataStoreFactory(dataStore).forAccount(accountId).update { data ->
                data.copy(
                    sync_state =
                        (data.sync_state ?: SyncStateProto()).copy(
                            last_transaction_sync_time = time,
                        ),
                )
            }
        }
    }

    private class FakeTransactionApi(
        private val events: MutableList<String>,
    ) : TransactionApi {
        val pageResponses = mutableMapOf<String?, TransactionPageResponse>()
        var defaultPage: TransactionPageResponse = emptyPage()
        var getFailure: Throwable? = null
        var getFailureByCursor: ((String?) -> Throwable?)? = null
        var createFailure: Throwable? = null
        var deleteFailure: Throwable? = null
        var onGetTransactions: suspend (String?) -> Unit = {}
        var onCreate: suspend () -> Unit = {}
        var createUpdatedAt: Long = 9_000L
        var getTransactionsCalls = 0
            private set
        val cursorRequests = mutableListOf<String?>()
        val createRequests = mutableListOf<CreateTransactionRequest>()
        val deletedIds = mutableListOf<String>()

        override suspend fun getTransactions(
            cursor: String?,
            limit: Int?,
        ): TransactionPageResponse {
            getTransactionsCalls++
            cursorRequests += cursor
            events += "get:${cursor ?: "null"}"
            onGetTransactions(cursor)
            getFailureByCursor?.invoke(cursor)?.let { throw it }
            getFailure?.let { throw it }
            return pageResponses[cursor] ?: defaultPage
        }

        override suspend fun createTransaction(request: CreateTransactionRequest): TransactionResponse {
            events += "create:${request.id}"
            createRequests += request
            onCreate()
            createFailure?.let { throw it }
            return TransactionResponse(
                id = request.id,
                assetCode = request.assetCode,
                type = request.type,
                quantity = request.quantity,
                price = request.price,
                amount = request.amount,
                tradeDate = request.tradeDate,
                createdAt = 0L,
                updatedAt = createUpdatedAt,
            )
        }

        override suspend fun deleteTransaction(id: String) {
            events += "delete:$id"
            deletedIds += id
            deleteFailure?.let { throw it }
        }
    }

    private class FakeTransactionRepository(
        private val events: MutableList<String>,
    ) : TransactionRepository {
        private val transactions = MutableStateFlow<List<Transaction>>(emptyList())
        val merged = mutableListOf<Transaction>()
        val deletedIds = mutableListOf<String>()
        val serverUpdatedAtUpdates = mutableListOf<Pair<String, Long>>()
        val restoredBatches = mutableListOf<List<Transaction>>()
        var dropMergedIds: Set<String> = emptySet()
        var preserveOnDelete: Set<String> = emptySet()

        override fun getTransactions(): Flow<List<Transaction>> = transactions

        override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> = transactions

        override suspend fun getAllTransactions(): List<Transaction> = transactions.value

        override suspend fun getTransactionsByDateRange(
            startDate: Long,
            endDate: Long,
        ): List<Transaction> = emptyList()

        override suspend fun getTransactionById(id: String): Transaction? =
            transactions.value.firstOrNull { it.id == id }

        override suspend fun insertTransaction(transaction: Transaction) {
            upsert(listOf(transaction))
        }

        override suspend fun insertTransactions(transactions: List<Transaction>) {
            restoredBatches += transactions
            events += "insert:${transactions.joinToString(",") { it.id }}"
            upsert(transactions)
        }

        override suspend fun deleteTransaction(id: String) {
            deletedIds += id
            events += "delete:$id"
            transactions.value = transactions.value.filterNot { it.id == id }
        }

        override suspend fun deleteByIds(ids: List<String>) {
            deletedIds += ids
            events += "deleteIds:${ids.joinToString(",")}"
            transactions.value =
                transactions.value.filterNot { it.id in ids && it.id !in preserveOnDelete }
        }

        override suspend fun mergeServerTransactions(transactions: List<Transaction>) {
            merged += transactions
            events += "merge:${transactions.joinToString(",") { it.id }}"
            upsert(transactions.filterNot { it.id in dropMergedIds })
        }

        override suspend fun updateServerUpdatedAt(
            id: String,
            updatedAt: Long,
        ) {
            serverUpdatedAtUpdates += id to updatedAt
            events += "updatedAt:$id"
            transactions.value =
                transactions.value.map { if (it.id == id) it.copy(updatedAt = updatedAt) else it }
        }

        fun clearAll() {
            transactions.value = emptyList()
        }

        private fun upsert(items: List<Transaction>) {
            val byId = transactions.value.associateBy { it.id }.toMutableMap()
            items.forEach { byId[it.id] = it }
            transactions.value = byId.values.toList()
        }
    }

    private class FakeSyncQueueRepository(
        private val events: MutableList<String>,
    ) : SyncQueueRepository {
        private var nextId = 1
        val items = mutableListOf<SyncQueueItem>()
        val removedIds = mutableListOf<Int>()
        val removedByEntityIds = mutableListOf<String>()
        val recordRetries = mutableListOf<RetryRecord>()
        var resetRetriesCalls = 0
            private set

        fun seed(
            entityId: String,
            operation: String,
            retryCount: Int = 0,
            nextAttemptAt: Long = 0L,
            failedAt: Long? = null,
        ): SyncQueueItem {
            val item =
                SyncQueueItem(
                    id = nextId++,
                    entityType = "transaction",
                    entityId = entityId,
                    operation = operation,
                    createdAt = 0L,
                    retryCount = retryCount,
                    nextAttemptAt = nextAttemptAt,
                    failedAt = failedAt,
                )
            items += item
            return item
        }

        override suspend fun getAll(): List<SyncQueueItem> = items.sortedBy { it.id }

        override suspend fun enqueue(
            entityType: String,
            entityId: String,
            operation: String,
        ) {
            val existing =
                items.firstOrNull {
                    it.entityType == entityType && it.entityId == entityId && it.operation == operation
                }
            if (existing != null) {
                items.remove(existing)
                items += existing.copy(retryCount = 0, nextAttemptAt = 0L, failedAt = null)
                return
            }
            items +=
                SyncQueueItem(
                    id = nextId++,
                    entityType = entityType,
                    entityId = entityId,
                    operation = operation,
                    createdAt = 0L,
                )
        }

        override suspend fun remove(id: Int) {
            removedIds += id
            items.removeAll { it.id == id }
        }

        override suspend fun removeByEntityId(
            entityType: String,
            entityId: String,
        ) {
            removedByEntityIds += entityId
            events += "removeByEntity:$entityId"
            items.removeAll { it.entityType == entityType && it.entityId == entityId }
        }

        override suspend fun deleteAll() {
            items.clear()
        }

        override suspend fun recordRetry(
            id: Int,
            retryCount: Int,
            nextAttemptAt: Long,
            failedAt: Long?,
        ) {
            recordRetries += RetryRecord(id, retryCount, nextAttemptAt, failedAt)
            val index = items.indexOfFirst { it.id == id }
            if (index >= 0) {
                items[index] =
                    items[index].copy(
                        retryCount = retryCount,
                        nextAttemptAt = nextAttemptAt,
                        failedAt = failedAt,
                    )
            }
        }

        override suspend fun resetRetries() {
            resetRetriesCalls++
            for (index in items.indices) {
                items[index] = items[index].copy(retryCount = 0, nextAttemptAt = 0L, failedAt = null)
            }
        }

        override suspend fun resetTransientRetries() {
            for (index in items.indices) {
                if (items[index].failedAt == null) {
                    items[index] = items[index].copy(retryCount = 0, nextAttemptAt = 0L)
                }
            }
        }
    }

    private class FakeTransactionMigrationStore(
        private val repository: FakeTransactionRepository,
        private val events: MutableList<String>,
    ) : TransactionMigrationStore {
        var state = TransactionMigrationState()
        var backup: List<Transaction> = emptyList()
        var lastBackup: List<Transaction> = emptyList()

        fun seedBackup(transactions: List<Transaction>) {
            backup = transactions
        }

        override suspend fun getState(): TransactionMigrationState = state

        override suspend fun markPending(ownerUserId: String) {
            events += "markPending"
            state = TransactionMigrationState(TransactionMigrationStatus.PENDING, ownerUserId)
        }

        override suspend fun markMigrating(ownerUserId: String) {
            events += "markMigrating"
            state = TransactionMigrationState(TransactionMigrationStatus.MIGRATING, ownerUserId)
        }

        override suspend fun markCompleted(ownerUserId: String) {
            events += "markCompleted"
            state = TransactionMigrationState(TransactionMigrationStatus.COMPLETED, ownerUserId)
        }

        override suspend fun hasBackup(): Boolean = backup.isNotEmpty()

        override suspend fun backupAndClearTransactions(): List<Transaction> {
            events += "backupAndClear"
            val local = repository.getAllTransactions()
            backup = local
            lastBackup = local
            repository.clearAll()
            return local
        }

        override suspend fun getBackup(): List<Transaction> {
            events += "getBackup"
            return backup
        }

        override suspend fun deleteBackup() {
            events += "deleteBackup"
            backup = emptyList()
        }

        override suspend fun hasMigrationData(): Boolean =
            backup.isNotEmpty() ||
                state.status == TransactionMigrationStatus.PENDING ||
                state.status == TransactionMigrationStatus.MIGRATING

        override suspend fun clearMigrationData() {
            state = TransactionMigrationState()
            backup = emptyList()
        }
    }

    private class FakeAssetRepository : AssetRepository {
        val inserted = mutableListOf<Asset>()

        override fun getAssets(): Flow<List<Asset>> = flowOf(emptyList())

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? = null

        override suspend fun searchAssets(keyword: String): List<Asset> = emptyList()

        override suspend fun insertAssets(assets: List<Asset>) {
            inserted += assets
        }

        override suspend fun insertAsset(asset: Asset) {
            inserted += asset
        }
    }

    private class FakeMarketRepository : MarketRepository {
        override suspend fun search(
            query: String,
            count: Int,
        ): List<Asset> = emptyList()

        override suspend fun getQuote(secId: String): StockQuote? = null

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> = emptyList()

        override suspend fun getTrends(secId: String): List<StockTrend> = emptyList()

        override suspend fun getKLines(
            secId: String,
            period: KLinePeriod,
            fqType: FqType,
            startDate: String,
            endDate: String,
        ): List<KLine> = emptyList()
    }

    private class FakeAuthRepository(
        initial: AuthState,
    ) : AuthRepository {
        override val authState = MutableStateFlow(initial)
        override val userState = MutableStateFlow(UserState())
        override val userProfile = MutableStateFlow<UserProfile?>(null)
        override val notice = MutableStateFlow<AuthNotice?>(null)
        override val recentAccounts = MutableStateFlow<List<RecentAccount>>(emptyList())
        override var accountDataGeneration: Long = 0L
        override val isSessionRestored = true
        var notifySessionExpiredCalls = 0
            private set
        val notifySessionExpiredRefreshTokens = mutableListOf<String?>()
        val notifySessionExpiredEpochs = mutableListOf<Long?>()
        var onNotifySessionExpired: () -> Unit = {}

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
        ) {
            notifySessionExpiredCalls++
            notifySessionExpiredRefreshTokens += failedRefreshToken
            notifySessionExpiredEpochs += expectedSessionEpoch
            onNotifySessionExpired()
        }

        override suspend fun uploadAvatar(
            imageBytes: ByteArray,
            fileName: String,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun getSessions(): Result<List<UserSession>> = Result.success(emptyList())

        override suspend fun revokeSession(sessionId: String): Result<Unit> = Result.success(Unit)

        override fun consumeNotice(noticeId: Long?) = Unit
    }

    private class MemoryDataStore(
        initial: GainfulDataProto,
    ) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto {
            val updated = transform(state.value)
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }

    private companion object {
        fun sampleProfile(): UserProfile =
            UserProfile(
                id = "user-1",
                username = "alice",
                email = "alice@example.com",
            )

        fun sampleTransaction(
            id: String,
            updatedAt: Long = 0L,
        ): Transaction =
            Transaction(
                id = id,
                assetId = "600519",
                type = TransactionType.BUY,
                quantity = 1.0,
                price = 10.0,
                amount = 10.0,
                tradeDate = 1_000L,
                timestamp = 2_000L,
                updatedAt = updatedAt,
            )

        fun serverTransaction(
            id: String,
            deletedAt: Long? = null,
            updatedAt: Long = 3_000L,
        ): TransactionResponse =
            TransactionResponse(
                id = id,
                assetCode = "600519",
                type = TransactionType.BUY.value,
                quantity = 1.0,
                price = 10.0,
                amount = 10.0,
                tradeDate = 1_000L,
                createdAt = 2_000L,
                updatedAt = updatedAt,
                deletedAt = deletedAt,
            )

        fun page(
            items: List<TransactionResponse>,
            nextCursor: String?,
        ): TransactionPageResponse = TransactionPageResponse(items = items, nextCursor = nextCursor)

        fun emptyPage(): TransactionPageResponse = TransactionPageResponse(emptyList(), nextCursor = null)
    }
}
