package com.yoke.gainful.domain.usecase.transaction

import com.yoke.gainful.api.rest.CreateTransactionRequest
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
import com.yoke.gainful.model.Transaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class AddTransactionUseCase(
    private val transactionRepository: TransactionRepository,
    private val syncQueueRepository: SyncQueueRepository,
    private val transactionSyncRepository: TransactionSyncRepository,
    private val authRepository: AuthRepository,
    private val writeCoordinator: TransactionWriteCoordinator = TransactionWriteCoordinator(),
    private val syncRequests: SyncRequestSink = NoOpSyncRequestSink,
) {
    suspend operator fun invoke(transaction: Transaction) {
        val authState = authRepository.authState.first()
        val sessionEpoch = (authState as? AuthState.Authenticated)?.sessionEpoch
        val dataGeneration = authRepository.accountDataGeneration
        // New local rows never carry a device-clock merge boundary; the server-authoritative
        // updatedAt is written back once the upload succeeds.
        val localTransaction =
            if (transaction.updatedAt == 0L) transaction else transaction.copy(updatedAt = 0L)
        try {
            transactionRepository.insertTransactionWithCreateQueue(localTransaction)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                enqueueIfLocal(localTransaction.id, dataGeneration)
                syncRequests.requestOutbox()
            }
            throw e
        }
        if (authRepository.accountDataGeneration != dataGeneration) {
            deleteLocalIfPresent(localTransaction.id)
            syncQueueRepository.removeByEntityId("transaction", localTransaction.id)
            return
        }
        // Enqueue before the online upload so a crash during the request cannot leave an
        // unqueued local-only row. The queue item is removed once the server owns the record.
        val queued =
            withContext(NonCancellable) {
                enqueueIfLocal(localTransaction.id, dataGeneration)
            }
        // Try upload to server immediately using the same local id.
        if (authState is AuthState.Authenticated) {
            val uploaded =
                writeCoordinator.withEntityLock(localTransaction.id) {
                    try {
                        if (isLocalTransactionCurrent(localTransaction.id, dataGeneration)) {
                            val response = transactionSyncRepository.createTransaction(localTransaction.toCreateRequest())
                            completeUpload(localTransaction.id, response.updatedAt, dataGeneration)
                            true
                        } else {
                            false
                        }
                    } catch (e: CancellationException) {
                        if (!queued) {
                            withContext(NonCancellable) {
                                enqueueIfLocal(localTransaction.id, dataGeneration)
                                syncRequests.requestOutbox()
                            }
                        }
                        throw e
                    } catch (e: Throwable) {
                        if (!e.isStaleSessionFailure() && e.isSessionExpiryFailure()) {
                            try {
                                authRepository.notifySessionExpired(
                                    failedRefreshToken = e.sessionExpiryRefreshToken(),
                                    expectedSessionEpoch = sessionEpoch,
                                )
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (_: Exception) {
                                // The local fallback below must still preserve the mutation.
                            }
                        }
                        false
                    }
                }
            if (uploaded) return
        }
        if (authRepository.accountDataGeneration != dataGeneration) {
            deleteLocalIfPresent(localTransaction.id)
            syncQueueRepository.removeByEntityId("transaction", localTransaction.id)
            return
        }
        if (!queued) {
            // Fallback when the initial enqueue failed or the upload did not leave a queue item.
            withContext(NonCancellable) {
                enqueueIfLocal(localTransaction.id, dataGeneration)
            }
        }
        syncRequests.requestOutbox()
    }

    /**
     * Persists the server-authoritative updatedAt so the next incremental pull uses the server
     * boundary, and removes any queued upload for the id that the server now owns.
     */
    private suspend fun completeUpload(
        id: String,
        serverUpdatedAt: Long,
        dataGeneration: Long,
    ) {
        withContext(NonCancellable) {
            if (authRepository.accountDataGeneration != dataGeneration) {
                deleteLocalIfPresent(id)
                syncQueueRepository.removeByEntityId("transaction", id)
                return@withContext
            }
            // A local delete may have won the race while the upload was in flight; its DELETE
            // queue entry must not be removed by the completed CREATE.
            if (transactionRepository.getTransactionById(id) == null) return@withContext
            transactionRepository.updateServerUpdatedAt(id, serverUpdatedAt)
            syncQueueRepository.removeByEntityId("transaction", id)
        }
    }

    private suspend fun isLocalTransactionCurrent(
        id: String,
        dataGeneration: Long,
    ): Boolean = authRepository.accountDataGeneration == dataGeneration && transactionRepository.getTransactionById(id) != null

    private suspend fun enqueueIfLocal(
        id: String,
        dataGeneration: Long,
    ): Boolean {
        // A confirmed account-data clear must not leave a queue item or row from the old account.
        if (authRepository.accountDataGeneration != dataGeneration) {
            deleteLocalIfPresent(id)
            syncQueueRepository.removeByEntityId("transaction", id)
            return false
        }
        if (transactionRepository.getTransactionById(id) == null) return false
        syncQueueRepository.enqueue("transaction", id, "CREATE")
        // Account-data clear can advance the generation after the pre-check and before the
        // enqueue commits; remove the stale item instead of leaving it for the next account.
        if (authRepository.accountDataGeneration != dataGeneration) {
            syncQueueRepository.removeByEntityId("transaction", id)
            deleteLocalIfPresent(id)
            return false
        }
        return true
    }

    private suspend fun deleteLocalIfPresent(id: String) {
        withContext(NonCancellable) {
            if (transactionRepository.getTransactionById(id) != null) {
                transactionRepository.deleteTransaction(id)
            }
        }
    }
}

private fun Transaction.toCreateRequest() =
    CreateTransactionRequest(
        id = id,
        assetCode = assetId,
        type = type.value,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = tradeDate,
    )
