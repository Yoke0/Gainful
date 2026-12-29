package com.yoke.gainful.domain.usecase.transaction

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.NoOpSyncRequestSink
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.SyncRequestSink
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionSyncRepository
import com.yoke.gainful.data.repository.TransactionWriteCoordinator
import com.yoke.gainful.data.repository.isSessionExpiryFailure
import com.yoke.gainful.data.repository.isStaleSessionFailure
import com.yoke.gainful.data.repository.sessionExpiryRefreshToken
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class DeleteTransactionUseCase(
    private val transactionRepository: TransactionRepository,
    private val syncQueueRepository: SyncQueueRepository,
    private val transactionSyncRepository: TransactionSyncRepository,
    private val authRepository: AuthRepository,
    private val writeCoordinator: TransactionWriteCoordinator = TransactionWriteCoordinator(),
    private val syncRequests: SyncRequestSink = NoOpSyncRequestSink,
) {
    suspend operator fun invoke(id: String) {
        val authState = authRepository.authState.first()
        val sessionEpoch = (authState as? AuthState.Authenticated)?.sessionEpoch
        val dataGeneration = authRepository.accountDataGeneration
        try {
            writeCoordinator.withEntityLock(id) {
                transactionRepository.deleteTransaction(id)
                deleteLocked(id, authState, sessionEpoch, dataGeneration)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                if (transactionRepository.getTransactionById(id) == null) {
                    enqueueIfAccountCurrent(id, dataGeneration)
                }
            }
            throw e
        }
    }

    private suspend fun deleteLocked(
        id: String,
        authState: AuthState,
        sessionEpoch: Long?,
        dataGeneration: Long,
    ) {
        // If a CREATE for this id is still queued (including an in-flight upload that will fall
        // back to the queue), let the queue process CREATE before DELETE instead of racing it.
        val hasQueuedCreate =
            syncQueueRepository.getAll().any {
                it.entityType == "transaction" && it.entityId == id && it.operation == "CREATE"
            }
        if (hasQueuedCreate) {
            withContext(NonCancellable) { enqueueIfAccountCurrent(id, dataGeneration) }
            return
        }

        // Try delete on server immediately
        if (authState is AuthState.Authenticated && authRepository.accountDataGeneration == dataGeneration) {
            try {
                transactionSyncRepository.deleteTransaction(id)
                completeDelete(id, dataGeneration)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // A missing server record is already deleted; clean up any queued work for the id.
                if (e.isAlreadyDeleted()) {
                    completeDelete(id, dataGeneration)
                    return
                }
                if (!e.isStaleSessionFailure() && e.isSessionExpiryFailure()) {
                    try {
                        authRepository.notifySessionExpired(
                            failedRefreshToken = e.sessionExpiryRefreshToken(),
                            expectedSessionEpoch = sessionEpoch,
                        )
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        // The local fallback below must still preserve the deletion.
                    }
                }
            }
        }
        // Fallback: enqueue for background sync
        withContext(NonCancellable) {
            enqueueIfAccountCurrent(id, dataGeneration)
        }
    }

    private suspend fun completeDelete(
        id: String,
        dataGeneration: Long,
    ) {
        withContext(NonCancellable) {
            if (authRepository.accountDataGeneration != dataGeneration) return@withContext
            syncQueueRepository.removeByEntityId("transaction", id)
        }
    }

    private suspend fun enqueueIfAccountCurrent(
        id: String,
        dataGeneration: Long,
    ) {
        // A confirmed account-data clear advances the generation; do not recreate old-account work.
        if (authRepository.accountDataGeneration != dataGeneration) return
        syncQueueRepository.enqueue("transaction", id, "DELETE")
        syncRequests.requestOutbox()
        // Close the check-then-enqueue race with a concurrent account-data clear.
        if (authRepository.accountDataGeneration != dataGeneration) {
            syncQueueRepository.removeByEntityId("transaction", id)
        }
    }
}

private fun Throwable.isAlreadyDeleted(): Boolean =
    this is Failure.Http && status == HttpStatusCode.NotFound
