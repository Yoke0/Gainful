package com.yoke.gainful.sync

import com.yoke.gainful.api.CreateTransactionRequest
import com.yoke.gainful.api.TransactionResponse
import com.yoke.gainful.common.Logger
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.SyncLifecycle
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.canStartSync
import com.yoke.gainful.data.repository.isSessionExpiryFailure
import com.yoke.gainful.data.repository.isStaleSessionFailure
import com.yoke.gainful.data.repository.sessionExpiryRefreshToken
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.domain.usecase.asset.SearchAssetsUseCase
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.network.server.TransactionApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class TransactionSyncService(
    private val transactionApi: TransactionApi,
    private val transactionRepository: TransactionRepository,
    private val syncQueueRepository: SyncQueueRepository,
    private val syncDataSource: SyncDataSource,
    private val assetRepository: AssetRepository,
    private val searchAssetsUseCase: SearchAssetsUseCase,
    private val authRepository: AuthRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val periodicInterval: Duration = 5.minutes,
) : SyncLifecycle {
    private val syncMutex = Mutex()

    @Volatile
    private var periodicSyncJob: Job? = null

    @Volatile
    private var triggeredSyncJob: Job? = null

    @Volatile
    private var activeSyncJob: Job? = null

    private val _syncErrors = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val syncErrors: SharedFlow<String> = _syncErrors.asSharedFlow()

    override fun startPeriodicSync() {
        periodicSyncJob?.cancel()
        periodicSyncJob =
            scope.launch {
                while (isActive && authRepository.authState.first().canStartSync) {
                    // Run immediately so startup/login restores sync without waiting a full interval.
                    sync()
                    delay(periodicInterval)
                }
            }
    }

    override fun stopPeriodicSync() {
        periodicSyncJob?.cancel()
        periodicSyncJob = null
        triggeredSyncJob?.cancel()
        triggeredSyncJob = null
        activeSyncJob?.cancel()
        activeSyncJob = null
    }

    override suspend fun stopAndAwait() {
        stopPeriodicSync()
        // Wait for any sync that was already inside the critical section to finish unwinding.
        syncMutex.withLock { }
    }

    /**
     * Launches a one-shot sync in the service scope and returns its [Job]. A previous
     * one-shot sync is cancelled first; the periodic loop and other callers are serialized
     * through the same mutex.
     */
    fun triggerSync(): Job {
        triggeredSyncJob?.cancel()
        val job = scope.launch { sync() }
        triggeredSyncJob = job
        job.invokeOnCompletion {
            if (triggeredSyncJob === job) {
                triggeredSyncJob = null
            }
        }
        return job
    }

    suspend fun sync() {
        syncMutex.withLock {
            val authState = authRepository.authState.first()
            if (!authState.canStartSync) return
            val sessionEpoch = (authState as AuthState.Authenticated).sessionEpoch
            val dataGeneration = authRepository.accountDataGeneration
            val currentJob = currentCoroutineContext()[Job]
            activeSyncJob = currentJob
            try {
                performSync(sessionEpoch, dataGeneration)
            } catch (e: CancellationException) {
                throw e
            } catch (_: SyncAborted) {
                // The session or account-data generation changed; stop writing without an error.
            } catch (e: Throwable) {
                if (e.isStaleSessionFailure()) return@withLock
                if (e.isSessionExpiryFailure()) {
                    // Handling expiry stops the sync lifecycle, which cancels this job. Keep the
                    // state transition non-cancellable so the repository can finish switching to
                    // Expired before cancellation unwinds this coroutine.
                    withContext(NonCancellable) {
                        authRepository.notifySessionExpired(
                            failedRefreshToken = e.sessionExpiryRefreshToken(),
                            expectedSessionEpoch = sessionEpoch,
                        )
                    }
                } else {
                    _syncErrors.tryEmit(e.message ?: "Sync failed")
                }
            } finally {
                if (activeSyncJob === currentJob) {
                    activeSyncJob = null
                }
            }
        }
    }

    private suspend fun performSync(
        sessionEpoch: Long,
        dataGeneration: Long,
    ) {
        Logger.info(TAG, "Starting sync")

        // 1. PULL — fetch from server and merge into local DB
        val lastSyncTime = syncDataSource.getLastTransactionSyncTime()
        val serverTransactions =
            if (lastSyncTime > 0) {
                transactionApi.getTransactions(since = lastSyncTime)
            } else {
                transactionApi.getTransactions()
            }
        Logger.info(TAG, "Got ${serverTransactions.size} transactions from server, since=$lastSyncTime")

        ensureSessionCurrent(sessionEpoch, dataGeneration)
        val toMerge =
            serverTransactions
                .filter { it.deletedAt == null }
                .map { it.toDomain() }
        if (toMerge.isNotEmpty()) {
            transactionRepository.mergeServerTransactions(toMerge)
            enrichAssets(toMerge)
        }

        val toDeleteLocally =
            serverTransactions
                .filter { it.deletedAt != null }
                .map { it.id }
        if (toDeleteLocally.isNotEmpty()) {
            transactionRepository.deleteByIds(toDeleteLocally)
        }

        ensureSessionCurrent(sessionEpoch, dataGeneration)
        // Update timestamp ONLY after successful merge
        syncDataSource.setLastTransactionSyncTime(Clock.System.now().toEpochMilliseconds())

        // 2. PUSH — upload pending local operations
        processSyncQueue(sessionEpoch, dataGeneration)

        Logger.info(TAG, "Sync completed")
    }

    private suspend fun processSyncQueue(
        sessionEpoch: Long,
        dataGeneration: Long,
    ) {
        val pendingItems = syncQueueRepository.getAll()
        for (item in pendingItems) {
            ensureSessionCurrent(sessionEpoch, dataGeneration)
            try {
                when (item.operation) {
                    "CREATE" -> {
                        val tx = transactionRepository.getTransactionById(item.entityId)
                        if (tx != null) {
                            val result = transactionApi.createTransaction(tx.toCreateRequest())
                            ensureSessionCurrent(sessionEpoch, dataGeneration)
                            syncQueueRepository.remove(item.id)
                            // Update local ID to match server-assigned ID
                            transactionRepository.updateId(item.entityId, result.id)
                        } else {
                            syncQueueRepository.remove(item.id)
                        }
                    }

                    "DELETE" -> {
                        transactionApi.deleteTransaction(item.entityId)
                        ensureSessionCurrent(sessionEpoch, dataGeneration)
                        syncQueueRepository.remove(item.id)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SyncAborted) {
                throw e
            } catch (e: Throwable) {
                if (e.isStaleSessionFailure()) throw e
                // Session expiry aborts the whole sync so it is reported once to AuthRepository.
                if (e.isSessionExpiryFailure()) throw e
                // Keep the queue item so a later sync can retry it, and continue with the rest.
                _syncErrors.tryEmit(e.message ?: "Sync failed")
            }
        }
    }

    private suspend fun ensureSessionCurrent(
        sessionEpoch: Long,
        dataGeneration: Long,
    ) {
        val state = authRepository.authState.first()
        if (state !is AuthState.Authenticated || state.sessionEpoch != sessionEpoch) throw SyncAborted()
        if (authRepository.accountDataGeneration != dataGeneration) throw SyncAborted()
    }

    private fun TransactionResponse.toDomain() =
        Transaction(
            id = id,
            assetId = assetCode,
            type = TransactionType.fromCode(type),
            quantity = quantity,
            price = price,
            amount = amount,
            tradeDate = tradeDate,
            timestamp = createdAt,
            updatedAt = updatedAt,
        )

    private fun Transaction.toCreateRequest() =
        CreateTransactionRequest(
            assetCode = assetId,
            type = type.value,
            quantity = quantity,
            price = price,
            amount = amount,
            tradeDate = tradeDate,
        )

    private suspend fun enrichAssets(transactions: List<Transaction>) {
        val codes = transactions.map { it.assetId }.distinct()
        val dbAssets =
            codes.mapNotNull { code ->
                val assets = assetRepository.searchAssets(code)
                assets.find { it.innerCode == code || it.code == code }?.let { code to it }
            }.toMap()
        val codesToSearch = codes.filter { it !in dbAssets }
        val searchResults =
            coroutineScope {
                codesToSearch.map { code ->
                    async {
                        try {
                            val results = searchAssetsUseCase(code)
                            code to results.find { it.innerCode == code || it.code == code }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            code to null
                        }
                    }
                }.awaitAll().toMap()
            }
        searchResults.values.filterNotNull().forEach { asset ->
            assetRepository.insertAsset(asset)
        }
        Logger.info(TAG, "Enriched ${searchResults.values.count { it != null }} assets")
    }

    companion object {
        private const val TAG = "TransactionSync"
    }

    private class SyncAborted : Exception()
}
