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

class DeleteTransactionUseCaseTest {
    @Test
    fun `invoke deletes locally and uploads immediately when authenticated`() =
        runTest {
            val fixture = Fixture()

            fixture.useCase("tx-1")

            assertEquals(listOf("tx-1"), fixture.transactionRepository.deleted)
            assertEquals(listOf("tx-1"), fixture.transactionSyncRepository.deleted)
            assertTrue(fixture.syncQueueRepository.enqueued.isEmpty())
            assertEquals(listOf("transaction" to "tx-1"), fixture.syncQueueRepository.removedEntities)
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
        }

    @Test
    fun `successful delete clears queued create and delete work for the id`() =
        runTest {
            val fixture = Fixture()
            fixture.syncQueueRepository.enqueued += EnqueuedOperation("transaction", "tx-1", "CREATE")
            fixture.syncQueueRepository.enqueued += EnqueuedOperation("transaction", "tx-1", "DELETE")

            fixture.useCase("tx-1")

            assertTrue(fixture.syncQueueRepository.enqueued.isEmpty())
            assertEquals(listOf("transaction" to "tx-1"), fixture.syncQueueRepository.removedEntities)
        }

    @Test
    fun `missing server record is treated as already deleted and clears queued work`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.deleteFailure =
                Failure.Http(HttpStatusCode.NotFound, "Transaction not found")
            fixture.syncQueueRepository.enqueued += EnqueuedOperation("transaction", "tx-1", "DELETE")

            fixture.useCase("tx-1")

            assertTrue(fixture.syncQueueRepository.enqueued.isEmpty())
            assertEquals(listOf("transaction" to "tx-1"), fixture.syncQueueRepository.removedEntities)
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
        }

    @Test
    fun `invoke enqueues without uploading when logged out`() =
        runTest {
            val fixture = Fixture(authState = AuthState.LoggedOut)

            fixture.useCase("tx-1")

            assertEquals(listOf("tx-1"), fixture.transactionRepository.deleted)
            assertTrue(fixture.transactionSyncRepository.deleted.isEmpty())
            assertEquals(
                listOf(EnqueuedOperation("transaction", "tx-1", "DELETE")),
                fixture.syncQueueRepository.enqueued,
            )
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
        }

    @Test
    fun `invoke enqueues without uploading when session is expired`() =
        runTest {
            val fixture = Fixture(authState = AuthState.Expired(lastUsername = "alice"))

            fixture.useCase("tx-1")

            assertTrue(fixture.transactionSyncRepository.deleted.isEmpty())
            assertEquals(
                listOf(EnqueuedOperation("transaction", "tx-1", "DELETE")),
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
                fixture.transactionSyncRepository.deleteFailure = failure

                fixture.useCase("tx-1")

                assertEquals(1, fixture.authRepository.notifySessionExpiredCalls)
                assertEquals(
                    listOf(EnqueuedOperation("transaction", "tx-1", "DELETE")),
                    fixture.syncQueueRepository.enqueued,
                )
                assertEquals(listOf("tx-1"), fixture.transactionRepository.deleted)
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
                fixture.transactionSyncRepository.deleteFailure = failure

                fixture.useCase("tx-1")

                assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
                assertEquals(
                    listOf(EnqueuedOperation("transaction", "tx-1", "DELETE")),
                    fixture.syncQueueRepository.enqueued,
                )
                assertEquals(listOf("tx-1"), fixture.transactionRepository.deleted)
            }
        }

    @Test
    fun `invoke rethrows cancellation after enqueueing the committed local delete`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.deleteFailure = CancellationException("cancelled")

            assertFailsWith<CancellationException> {
                fixture.useCase("tx-1")
            }

            assertEquals(listOf("tx-1"), fixture.transactionRepository.deleted)
            assertEquals(
                listOf(EnqueuedOperation("transaction", "tx-1", "DELETE")),
                fixture.syncQueueRepository.enqueued,
            )
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
        }

    @Test
    fun `stale refresh failure enqueues without expiring the newer session`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.deleteFailure = StaleSessionRefreshException("old-refresh")

            fixture.useCase("tx-1")

            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertEquals(
                listOf(EnqueuedOperation("transaction", "tx-1", "DELETE")),
                fixture.syncQueueRepository.enqueued,
            )
        }

    @Test
    fun `cleared account data is not re-enqueued after delete failure`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionSyncRepository.onDelete = {
                fixture.authRepository.accountDataGeneration = 1L
            }
            fixture.transactionSyncRepository.deleteFailure = Failure.Transport.Network()

            fixture.useCase("tx-1")

            assertTrue(fixture.syncQueueRepository.enqueued.isEmpty())
        }

    @Test
    fun `delete that lands during account clear is not uploaded or enqueued`() =
        runTest {
            val fixture = Fixture()
            fixture.transactionRepository.inserted += sampleTransaction()
            fixture.transactionRepository.onDelete = {
                fixture.authRepository.accountDataGeneration = 1L
            }

            fixture.useCase("tx-1")

            assertTrue(fixture.transactionRepository.inserted.isEmpty())
            assertTrue(fixture.transactionSyncRepository.deleted.isEmpty())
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
            DeleteTransactionUseCase(
                transactionRepository = transactionRepository,
                syncQueueRepository = syncQueueRepository,
                transactionSyncRepository = transactionSyncRepository,
                authRepository = authRepository,
            )
    }
}
