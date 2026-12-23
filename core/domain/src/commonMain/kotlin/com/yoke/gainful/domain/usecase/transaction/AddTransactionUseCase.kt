package com.yoke.gainful.domain.usecase.transaction

import com.yoke.gainful.api.CreateTransactionRequest
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionSyncRepository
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
) {
    suspend operator fun invoke(transaction: Transaction) {
        val authState = authRepository.authState.first()
        val sessionEpoch = (authState as? AuthState.Authenticated)?.sessionEpoch
        val dataGeneration = authRepository.accountDataGeneration
        try {
            transactionRepository.insertTransaction(transaction)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { enqueueIfLocal(transaction.id, dataGeneration) }
            throw e
        }
        if (authRepository.accountDataGeneration != dataGeneration) {
            deleteLocalIfPresent(transaction.id)
            return
        }
        // Try upload to server immediately
        if (authState is AuthState.Authenticated) {
            try {
                if (isLocalTransactionCurrent(transaction.id, dataGeneration)) {
                    transactionSyncRepository.createTransaction(transaction.toCreateRequest())
                    return
                }
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    enqueueIfLocal(transaction.id, dataGeneration)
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
            }
        }
        // Fallback: enqueue for background sync
        withContext(NonCancellable) {
            enqueueIfLocal(transaction.id, dataGeneration)
        }
    }

    private suspend fun isLocalTransactionCurrent(
        id: String,
        dataGeneration: Long,
    ): Boolean = authRepository.accountDataGeneration == dataGeneration && transactionRepository.getTransactionById(id) != null

    private suspend fun enqueueIfLocal(
        id: String,
        dataGeneration: Long,
    ) {
        // A confirmed account-data clear must not leave a queue item or row from the old account.
        if (authRepository.accountDataGeneration != dataGeneration) {
            deleteLocalIfPresent(id)
            return
        }
        if (transactionRepository.getTransactionById(id) == null) return
        syncQueueRepository.enqueue("transaction", id, "CREATE")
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
        assetCode = assetId,
        type = type.value,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = tradeDate,
    )
