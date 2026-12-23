package com.yoke.gainful.domain.usecase.transaction

import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionSyncRepository
import com.yoke.gainful.data.repository.isSessionExpiryFailure
import com.yoke.gainful.data.repository.isStaleSessionFailure
import com.yoke.gainful.data.repository.sessionExpiryRefreshToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class DeleteTransactionUseCase(
    private val transactionRepository: TransactionRepository,
    private val syncQueueRepository: SyncQueueRepository,
    private val transactionSyncRepository: TransactionSyncRepository,
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(id: String) {
        val authState = authRepository.authState.first()
        val sessionEpoch = (authState as? AuthState.Authenticated)?.sessionEpoch
        val dataGeneration = authRepository.accountDataGeneration
        try {
            transactionRepository.deleteTransaction(id)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                if (transactionRepository.getTransactionById(id) == null) {
                    enqueueIfAccountCurrent(id, dataGeneration)
                }
            }
            throw e
        }
        // Try delete on server immediately
        if (authState is AuthState.Authenticated && authRepository.accountDataGeneration == dataGeneration) {
            try {
                transactionSyncRepository.deleteTransaction(id)
                return
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    enqueueIfAccountCurrent(id, dataGeneration)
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

    private suspend fun enqueueIfAccountCurrent(
        id: String,
        dataGeneration: Long,
    ) {
        // A confirmed account-data clear advances the generation; do not recreate old-account work.
        if (authRepository.accountDataGeneration != dataGeneration) return
        syncQueueRepository.enqueue("transaction", id, "DELETE")
    }
}
