package com.yoke.gainful.domain.usecase.transaction

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AddTransactionUseCaseTest {
    @Test
    fun `invoke inserts locally and uploads immediately when authenticated`() =
        runTest {
            val fixture = Fixture()
            val transaction = sampleTransaction()

            fixture.useCase(transaction)

            assertEquals(1, fixture.transactionRepository.inserted.size)
            assertEquals(transaction.id, fixture.transactionRepository.inserted.single().id)
            assertEquals(transaction.assetId, fixture.transactionRepository.inserted.single().assetId)
            assertEquals(5_000L, fixture.transactionRepository.inserted.single().updatedAt)
            val request = fixture.transactionSyncRepository.created.single()
            assertEquals("tx-1", request.id)
            assertEquals("600519", request.assetCode)
            assertEquals(0, request.type)
            assertEquals(1.0, request.quantity)
            assertEquals(10.0, request.price)
            assertEquals(10.0, request.amount)
            assertEquals(1_000L, request.tradeDate)
            assertTrue(fixture.syncQueueRepository.enqueued.isEmpty())
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
        }

    @Test
    fun `successful upload writes back server updatedAt and clears queued work for the id`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.serverUpdatedAt = 7_777L
            fixture.syncQueueRepository.enqueued += EnqueuedOperation("transaction", "tx-1", "CREATE")

            fixture.useCase(sampleTransaction())

            assertEquals(listOf("tx-1" to 7_777L), fixture.transactionRepository.updatedAtWrites)
            assertEquals(7_777L, fixture.transactionRepository.inserted.single().updatedAt)
            assertTrue(fixture.syncQueueRepository.enqueued.isEmpty())
            assertEquals(listOf("transaction" to "tx-1"), fixture.syncQueueRepository.removedEntities)
        }

    @Test
    fun `completed upload does not clear queue work when the local row was deleted mid-flight`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.onCreate = {
                fixture.transactionRepository.inserted.clear()
                fixture.syncQueueRepository.enqueued += EnqueuedOperation("transaction", "tx-1", "DELETE")
            }

            fixture.useCase(sampleTransaction())

            assertTrue(fixture.transactionRepository.updatedAtWrites.isEmpty())
            assertTrue(fixture.syncQueueRepository.removedEntities.isEmpty())
            assertEquals(
                listOf(
                    EnqueuedOperation("transaction", "tx-1", "CREATE"),
                    EnqueuedOperation("transaction", "tx-1", "DELETE"),
                ),
                fixture.syncQueueRepository.enqueued,
            )
        }

    @Test
    fun `invoke enqueues without uploading when logged out`() =
        runTest {
            val fixture = Fixture(authState = AuthState.LoggedOut)
            val transaction = sampleTransaction()

            fixture.useCase(transaction)

            assertEquals(listOf(transaction), fixture.transactionRepository.inserted)
            assertTrue(fixture.transactionSyncRepository.created.isEmpty())
            assertEquals(
                listOf(EnqueuedOperation("transaction", "tx-1", "CREATE")),
                fixture.syncQueueRepository.enqueued,
            )
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
        }

    @Test
    fun `local insert never carries a device-clock updatedAt`() =
        runTest {
            val fixture = Fixture(authState = AuthState.LoggedOut)
            val transaction = sampleTransaction().copy(updatedAt = 9_999L)

            fixture.useCase(transaction)

            assertEquals(0L, fixture.transactionRepository.inserted.single().updatedAt)
            assertEquals(transaction.id, fixture.transactionRepository.inserted.single().id)
        }

    @Test
    fun `invoke enqueues without uploading when session is expired`() =
        runTest {
            val fixture = Fixture(authState = AuthState.Expired(lastUsername = "alice"))

            fixture.useCase(sampleTransaction())

            assertTrue(fixture.transactionSyncRepository.created.isEmpty())
            assertEquals(
                listOf(EnqueuedOperation("transaction", "tx-1", "CREATE")),
                fixture.syncQueueRepository.enqueued,
            )
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
        }

    @Test
    fun `invoke enqueues and notifies auth repository on session expiry failures`() =
        runTest {
            val failures =
                listOf(
                    RefreshTokenExpiredException(),
                    Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized"),
                    Failure.Http(HttpStatusCode.Forbidden, "Forbidden"),
                )
            for (failure in failures) {
                val fixture = Fixture()
                fixture.transactionSyncRepository.createFailure = failure

                fixture.useCase(sampleTransaction())

                assertEquals(1, fixture.authRepository.notifySessionExpiredCalls)
                assertEquals(
                    listOf(EnqueuedOperation("transaction", "tx-1", "CREATE")),
                    fixture.syncQueueRepository.enqueued,
                )
                assertEquals(listOf("tx-1"), fixture.transactionRepository.inserted.map { it.id })
            }
        }

    @Test
    fun `invoke enqueues without notifying on transient failures`() =
        runTest {
            val failures =
                listOf(
                    Failure.Transport.Network(),
                    Failure.Http(HttpStatusCode.InternalServerError, "Internal server error"),
                )
            for (failure in failures) {
                val fixture = Fixture()
                fixture.transactionSyncRepository.createFailure = failure

                fixture.useCase(sampleTransaction())

                assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
                assertEquals(
                    listOf(EnqueuedOperation("transaction", "tx-1", "CREATE")),
                    fixture.syncQueueRepository.enqueued,
                )
                assertEquals(listOf("tx-1"), fixture.transactionRepository.inserted.map { it.id })
            }
        }

    @Test
    fun `invoke rethrows cancellation after enqueueing the committed local row`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.createFailure = CancellationException("cancelled")

            assertFailsWith<CancellationException> {
                fixture.useCase(sampleTransaction())
            }

            assertEquals(listOf("tx-1"), fixture.transactionRepository.inserted.map { it.id })
            assertEquals(
                listOf(EnqueuedOperation("transaction", "tx-1", "CREATE")),
                fixture.syncQueueRepository.enqueued,
            )
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
        }

    @Test
    fun `stale refresh failure enqueues without expiring the newer session`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.createFailure = StaleSessionRefreshException("old-refresh")

            fixture.useCase(sampleTransaction())

            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertEquals(
                listOf(EnqueuedOperation("transaction", "tx-1", "CREATE")),
                fixture.syncQueueRepository.enqueued,
            )
        }

    @Test
    fun `cleared local row is not re-enqueued after upload failure`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.onCreate = {
                fixture.authRepository.accountDataGeneration = 1L
                fixture.transactionRepository.inserted.clear()
            }
            fixture.transactionSyncRepository.createFailure = Failure.Transport.Network()

            fixture.useCase(sampleTransaction())

            assertTrue(fixture.syncQueueRepository.enqueued.isEmpty())
        }

    @Test
    fun `row that lands after account clear is removed and not enqueued`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionRepository.onInsert = {
                fixture.authRepository.accountDataGeneration = 1L
            }

            fixture.useCase(sampleTransaction())

            assertTrue(fixture.transactionRepository.inserted.isEmpty())
            assertTrue(fixture.transactionSyncRepository.created.isEmpty())
            assertTrue(fixture.syncQueueRepository.enqueued.isEmpty())
        }

    @Test
    fun `successful upload after account clear removes the row without writeback`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.onCreate = {
                fixture.authRepository.accountDataGeneration = 1L
            }

            fixture.useCase(sampleTransaction())

            assertTrue(fixture.transactionRepository.inserted.isEmpty())
            assertTrue(fixture.transactionRepository.updatedAtWrites.isEmpty())
            assertEquals(listOf("transaction" to "tx-1"), fixture.syncQueueRepository.removedEntities)
            assertTrue(fixture.syncQueueRepository.enqueued.isEmpty())
        }

    @Test
    fun `row remaining after account clear during upload is removed instead of enqueued`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.onCreate = {
                fixture.authRepository.accountDataGeneration = 1L
            }
            fixture.transactionSyncRepository.createFailure = Failure.Transport.Network()

            fixture.useCase(sampleTransaction())

            assertTrue(fixture.transactionRepository.inserted.isEmpty())
            assertTrue(fixture.syncQueueRepository.enqueued.isEmpty())
        }

    private class Fixture(
        authState: AuthState = AuthState.Authenticated(profile = null),
    ) {
        val transactionRepository = FakeTransactionRepository()
        val syncQueueRepository = FakeSyncQueueRepository()
        val transactionSyncRepository = FakeTransactionSyncRepository()
        val authRepository = FakeAuthRepository(authState)
        val useCase =
            AddTransactionUseCase(
                transactionRepository = transactionRepository,
                syncQueueRepository = syncQueueRepository,
                transactionSyncRepository = transactionSyncRepository,
                authRepository = authRepository,
            )
    }
}
