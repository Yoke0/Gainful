package com.yoke.gainful.sync

import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.TransactionResponse
import com.yoke.gainful.api.rest.TransactionRules
import com.yoke.gainful.common.Logger
import com.yoke.gainful.data.account.TransactionMigrationStatus
import com.yoke.gainful.data.account.TransactionMigrationStore
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.SyncLifecycle
import com.yoke.gainful.data.repository.SyncQueueItem
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionWriteCoordinator
import com.yoke.gainful.data.repository.canStartSync
import com.yoke.gainful.data.repository.isSessionExpiryFailure
import com.yoke.gainful.data.repository.isStaleSessionFailure
import com.yoke.gainful.data.repository.sessionExpiryRefreshToken
import com.yoke.gainful.datastore.TransactionSyncDataSource
import com.yoke.gainful.domain.usecase.asset.SearchAssetsUseCase
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.network.server.TransactionApi
import io.ktor.http.HttpStatusCode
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Incremental transaction sync with cursor pagination, tombstones, and a local outbox.
 *
 * Pulls server pages with a per-account keyset cursor, applies tombstones, uploads the local
 * operation queue with bounded retries, and runs the one-time legacy local-data migration.
 * Device clocks are never used as a sync boundary; the stored last-sync time only decides
 * whether a foreground trigger should skip an already-fresh pull.
 */
class TransactionSyncService(
    private val transactionApi: TransactionApi,
    private val transactionRepository: TransactionRepository,
    private val syncQueueRepository: SyncQueueRepository,
    private val syncDataSource: TransactionSyncDataSource,
    private val assetRepository: AssetRepository,
    private val searchAssetsUseCase: SearchAssetsUseCase,
    private val authRepository: AuthRepository,
    private val transactionMigrationStore: TransactionMigrationStore,
    private val writeCoordinator: TransactionWriteCoordinator = TransactionWriteCoordinator(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val periodicInterval: Duration = 5.minutes,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val retryPolicy: SyncRetryPolicy = SyncRetryPolicy(),
) : SyncLifecycle, TransactionSyncEngine {
    private val syncMutex = Mutex()

    @Volatile
    private var periodicSyncJob: Job? = null

    @Volatile
    private var triggeredSyncJob: Job? = null

    @Volatile
    private var activeSyncJob: Job? = null

    @Volatile
    private var promptActionJob: Job? = null

    @Volatile
    private var pausedSessionEpoch: Long? = null

    @Volatile
    private var consecutiveSyncFailures = 0

    @Volatile
    private var lastSyncErrorAtMillis: Long? = null

    @Volatile
    private var forceInitialSync = false

    /** Failed queue items already surfaced through [syncErrors] for this service instance. */
    private val reportedFailedQueueItemIds = mutableSetOf<Int>()

    private val _syncErrors = MutableSharedFlow<Failure?>(extraBufferCapacity = 16)
    val syncErrors: SharedFlow<Failure?> = _syncErrors.asSharedFlow()

    private val _syncPrompt = MutableStateFlow<TransactionSyncPrompt?>(null)
    override val syncPrompt: StateFlow<TransactionSyncPrompt?> = _syncPrompt.asStateFlow()

    override fun startPeriodicSync() {
        periodicSyncJob?.cancel()
        periodicSyncJob =
            scope.launch {
                var firstIteration = true
                while (isActive && authRepository.authState.first().canStartSync) {
                    if (firstIteration) {
                        val forceSync = forceInitialSync
                        forceInitialSync = false
                        if (forceSync) {
                            if (triggeredSyncJob?.isActive == true) {
                                // Another trigger is already running; let it finish and only pull if stale.
                                syncLocked(resetRetries = false, onlyIfStale = FOREGROUND_STALE_AFTER)
                            } else {
                                // A full stop (login, re-auth, account switch) always refreshes.
                                sync()
                            }
                        } else {
                            // Foreground starts sync immediately unless the data is already fresh.
                            syncLocked(resetRetries = false, onlyIfStale = FOREGROUND_STALE_AFTER)
                        }
                        firstIteration = false
                    } else {
                        sync()
                    }
                    val delayMillis =
                        if (consecutiveSyncFailures > 0) {
                            retryPolicy
                                .backoffDelayMillis(consecutiveSyncFailures)
                                .coerceAtMost(periodicInterval.inWholeMilliseconds)
                        } else {
                            periodicInterval.inWholeMilliseconds
                        }
                    delay(delayMillis.milliseconds)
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
        promptActionJob?.cancel()
        promptActionJob = null
        _syncPrompt.value = null
        consecutiveSyncFailures = 0
        lastSyncErrorAtMillis = null
        forceInitialSync = true
    }

    /**
     * Pauses foreground polling while preserving a pending migration or cursor prompt. The loop
     * and in-flight syncs are cancelled; a user-confirmed prompt action is allowed to finish so
     * backgrounding does not abort a migration that is already running.
     */
    fun pausePeriodicSync() {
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
    fun triggerSync(): Job = launchTriggeredSync(resetRetries = false)

    /**
     * Runs a sync only when the data is stale or local queue work is waiting. Reuses an
     * in-flight triggered sync so foreground and screen-entry triggers do not cancel each other.
     */
    fun triggerSyncIfStale(maxAge: Duration = FOREGROUND_STALE_AFTER): Job {
        triggeredSyncJob?.takeIf { it.isActive }?.let { return it }
        return launchTriggeredSync(resetRetries = false, onlyIfStale = maxAge)
    }

    /**
     * User-initiated retry from the sync error snackbar: clears persisted retry/backoff state so
     * failed queue items are attempted again, then triggers a sync.
     */
    fun retrySync(): Job = launchTriggeredSync(resetRetries = true)

    /** Confirms the one-time local migration shown by [TransactionSyncPrompt.MigrationConfirm]. */
    fun confirmMigration() {
        if (_syncPrompt.value !is TransactionSyncPrompt.MigrationConfirm) return
        launchPromptAction(TransactionSyncPrompt.MigrationInProgress) { runMigrationLocked() }
    }

    /** Retries the migration after [TransactionSyncPrompt.MigrationFailed]. */
    fun retryMigration() {
        if (_syncPrompt.value !is TransactionSyncPrompt.MigrationFailed) return
        launchPromptAction(TransactionSyncPrompt.MigrationInProgress) { runMigrationLocked() }
    }

    /** Keeps all local data and pauses sync for the current session. */
    fun cancelMigration() {
        val current = _syncPrompt.value
        if (current !is TransactionSyncPrompt.MigrationConfirm && current !is TransactionSyncPrompt.MigrationFailed) {
            return
        }
        pauseSyncForCurrentSession()
        _syncPrompt.value = null
        stopPeriodicSync()
    }

    /** Confirms resetting the invalid cursor and pulling everything again. */
    fun confirmCursorResync() {
        if (_syncPrompt.value !is TransactionSyncPrompt.InvalidCursorConfirm) return
        launchPromptAction(TransactionSyncPrompt.InvalidCursorInProgress) { runCursorResyncLocked() }
    }

    /** Retries the full resync after [TransactionSyncPrompt.InvalidCursorFailed]. */
    fun retryCursorResync() {
        if (_syncPrompt.value !is TransactionSyncPrompt.InvalidCursorFailed) return
        launchPromptAction(TransactionSyncPrompt.InvalidCursorInProgress) { runCursorResyncLocked() }
    }

    /** Keeps local data/cursor and pauses sync for the current session. */
    fun cancelCursorResync() {
        val current = _syncPrompt.value
        if (current !is TransactionSyncPrompt.InvalidCursorConfirm &&
            current !is TransactionSyncPrompt.InvalidCursorFailed
        ) {
            return
        }
        pauseSyncForCurrentSession()
        _syncPrompt.value = null
        stopPeriodicSync()
    }

    override suspend fun sync() {
        syncLocked(resetRetries = false)
    }

    override suspend fun currentCursor(): String? = syncDataSource.getTransactionCursor()?.cursor

    override fun isPausedForCurrentSession(): Boolean =
        (authRepository.authState.value as? AuthState.Authenticated)?.let { pausedSessionEpoch == it.sessionEpoch } == true

    /**
     * Flushes due local queue work without pulling remote changes. Used by the independent
     * outbox retry timer, so a healthy push connection does not need a periodic remote sync.
     */
    override suspend fun syncOutbox() {
        syncMutex.withLock {
            val authState = authRepository.authState.first()
            if (!authState.canStartSync) return
            val authenticated = authState as AuthState.Authenticated
            val ownerUserId = authenticated.profile?.id ?: return
            val sessionEpoch = authenticated.sessionEpoch
            if (pausedSessionEpoch == sessionEpoch) return
            if (_syncPrompt.value != null) return
            val due =
                syncQueueRepository.getAll().any {
                    it.failedAt == null && it.nextAttemptAt <= nowMillis()
                }
            if (!due) return
            val dataGeneration = authRepository.accountDataGeneration
            val currentJob = currentCoroutineContext()[Job]
            activeSyncJob = currentJob
            try {
                ensureSyncAccount(ownerUserId)
                if (!resolveMigration(sessionEpoch, dataGeneration, ownerUserId)) return
                processSyncQueue(sessionEpoch, dataGeneration)
            } catch (e: CancellationException) {
                throw e
            } catch (_: SyncAborted) {
                // Session or account scope changed; discard without reporting an error.
            } catch (e: Throwable) {
                handleTerminalSyncFailure(e, sessionEpoch)
            } finally {
                if (activeSyncJob === currentJob) {
                    activeSyncJob = null
                }
            }
        }
    }

    private suspend fun syncLocked(resetRetries: Boolean, onlyIfStale: Duration? = null) {
        syncMutex.withLock {
            val authState = authRepository.authState.first()
            if (!authState.canStartSync) return
            val authenticated = authState as AuthState.Authenticated
            val sessionEpoch = authenticated.sessionEpoch
            if (pausedSessionEpoch == sessionEpoch) return
            if (_syncPrompt.value != null) return
            val dataGeneration = authRepository.accountDataGeneration
            val currentJob = currentCoroutineContext()[Job]
            activeSyncJob = currentJob
            try {
                if (resetRetries) {
                    val ownerUserId = authenticated.profile?.id ?: return
                    ensureSyncAccount(ownerUserId)
                    consecutiveSyncFailures = 0
                    lastSyncErrorAtMillis = null
                    try {
                        syncQueueRepository.resetRetries()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Logger.error(TAG, "Failed to reset sync retries", e)
                    }
                }
                performSync(sessionEpoch, dataGeneration, authenticated, onlyIfStale)
                consecutiveSyncFailures = 0
                lastSyncErrorAtMillis = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: SyncAborted) {
                // The session or account-data generation changed; stop writing without an error.
            } catch (e: Throwable) {
                consecutiveSyncFailures += 1
                handleTerminalSyncFailure(e, sessionEpoch)
            } finally {
                if (activeSyncJob === currentJob) {
                    activeSyncJob = null
                }
            }
        }
    }

    private fun launchTriggeredSync(resetRetries: Boolean, onlyIfStale: Duration? = null): Job {
        triggeredSyncJob?.cancel()
        val job =
            scope.launch {
                syncLocked(resetRetries, onlyIfStale)
            }
        triggeredSyncJob = job
        job.invokeOnCompletion {
            if (triggeredSyncJob === job) {
                triggeredSyncJob = null
            }
        }
        return job
    }

    private fun launchPromptAction(
        inProgress: TransactionSyncPrompt,
        block: suspend () -> Unit,
    ) {
        _syncPrompt.value = inProgress
        val job =
            scope.launch {
                syncMutex.withLock { block() }
            }
        promptActionJob = job
        job.invokeOnCompletion {
            if (promptActionJob === job) {
                promptActionJob = null
            }
        }
    }

    private fun pauseSyncForCurrentSession() {
        pausedSessionEpoch = (authRepository.authState.value as? AuthState.Authenticated)?.sessionEpoch
    }

    private suspend fun performSync(
        sessionEpoch: Long,
        dataGeneration: Long,
        authenticated: AuthState.Authenticated,
        onlyIfStale: Duration?,
    ) {
        val ownerUserId = authenticated.profile?.id ?: return
        ensureSyncAccount(ownerUserId)

        // 1. One-time legacy local-data migration gate.
        if (!resolveMigration(sessionEpoch, dataGeneration, ownerUserId)) return

        if (onlyIfStale != null && !isStale(onlyIfStale)) return

        forceInitialSync = false
        Logger.info(TAG, "Starting sync for user=$ownerUserId")

        // 2. Incremental pull driven by the per-account server cursor (never the device clock).
        val storedCursor = syncDataSource.getTransactionCursor()
        if (storedCursor != null && (storedCursor.userId != ownerUserId || storedCursor.cursor.isBlank())) {
            _syncPrompt.value = TransactionSyncPrompt.InvalidCursorConfirm(InvalidCursorReason.ACCOUNT_MISMATCH)
            return
        }

        val pull =
            try {
                pullAllPages(
                    initialCursor = storedCursor?.cursor,
                    sessionEpoch = sessionEpoch,
                    dataGeneration = dataGeneration,
                    skipActiveWithQueuedDelete = true,
                )
            } catch (_: InvalidCursorException) {
                _syncPrompt.value =
                    TransactionSyncPrompt.InvalidCursorConfirm(InvalidCursorReason.REJECTED_BY_SERVER)
                return
            }
        ensureSessionCurrent(sessionEpoch, dataGeneration)
        pull.continuationCursor?.let { cursor ->
            syncDataSource.setTransactionCursor(ownerUserId, cursor)
        }
        syncDataSource.setLastSyncAt(nowMillis())

        // 3. Upload pending local operations.
        processSyncQueue(sessionEpoch, dataGeneration)
        Logger.info(TAG, "Sync completed")
    }

    override suspend fun isStale(maxAge: Duration): Boolean {
        val lastSyncAt = syncDataSource.getLastSyncAt()
        if (lastSyncAt <= 0L || nowMillis() - lastSyncAt >= maxAge.inWholeMilliseconds) return true
        return syncQueueRepository.getAll().any { it.failedAt == null }
    }

    /**
     * Resolves the one-time local migration before any incremental pull. Returns true when normal
     * sync may continue, false when a prompt was raised or sync must stop.
     */
    private suspend fun resolveMigration(
        sessionEpoch: Long,
        dataGeneration: Long,
        ownerUserId: String,
    ): Boolean {
        ensureSyncAccount(ownerUserId)
        val state = transactionMigrationStore.getState()
        val backupPresent = transactionMigrationStore.hasBackup()
        if (state.status == TransactionMigrationStatus.COMPLETED &&
            !backupPresent &&
            (state.ownerUserId == null || state.ownerUserId == ownerUserId)
        ) {
            return true
        }

        // An interrupted migration (or a backup left behind) is restored before prompting again.
        var currentStatus = state.status
        if (currentStatus == TransactionMigrationStatus.MIGRATING || backupPresent) {
            recoverInterruptedMigration(ownerUserId)
            currentStatus = TransactionMigrationStatus.PENDING
            ensureSessionCurrent(sessionEpoch, dataGeneration)
        }

        val localTransactions = transactionRepository.getAllTransactions()
        val pendingQueue = syncQueueRepository.getAll()
        val legacyCursorPresent = syncDataSource.getLegacyLastTransactionSyncTime() > 0L
        if (localTransactions.isEmpty() && pendingQueue.isEmpty() && !legacyCursorPresent) {
            // Nothing to migrate: also covers PENDING/MIGRATING recovered with an empty backup and
            // a stale COMPLETED state owned by a previous account.
            transactionMigrationStore.markCompleted(ownerUserId)
            return true
        }

        if (currentStatus != TransactionMigrationStatus.PENDING) {
            transactionMigrationStore.markPending(ownerUserId)
        }

        // Upload unsynced local work first so the clear step cannot lose queued operations.
        val preUpload =
            processSyncQueue(
                sessionEpoch = sessionEpoch,
                dataGeneration = dataGeneration,
                emitErrors = false,
                preserveUnmatchedDeletes = true,
            )
        ensureSessionCurrent(sessionEpoch, dataGeneration)
        if (preUpload.remainingCount > preUpload.unmatchedDeleteCount) {
            _syncPrompt.value =
                TransactionSyncPrompt.MigrationFailed(
                    failure = preUpload.lastFailure,
                    pendingQueueCount = preUpload.remainingCount - preUpload.unmatchedDeleteCount,
                )
            return false
        }

        val remainingTransactions = transactionRepository.getAllTransactions()
        val legacyCursorStillPresent = syncDataSource.getLegacyLastTransactionSyncTime() > 0L
        if (remainingTransactions.isEmpty() &&
            !legacyCursorStillPresent &&
            preUpload.unmatchedDeleteCount == 0
        ) {
            // The queue was the only legacy data and it is now fully uploaded.
            transactionMigrationStore.markCompleted(ownerUserId)
            return true
        }

        _syncPrompt.value =
            TransactionSyncPrompt.MigrationConfirm(
                transactionCount = remainingTransactions.size,
                unmatchedDeleteCount = preUpload.unmatchedDeleteCount,
            )
        return false
    }

    private suspend fun recoverInterruptedMigration(ownerUserId: String) {
        val backup = transactionMigrationStore.getBackup()
        if (backup.isNotEmpty()) {
            // Local rows from a partial pull stay; the backup rows are upserted over them.
            transactionRepository.insertTransactions(backup)
            transactionMigrationStore.deleteBackup()
        } else if (transactionMigrationStore.hasBackup()) {
            transactionMigrationStore.deleteBackup()
        }
        syncDataSource.clearTransactionCursor()
        transactionMigrationStore.markPending(ownerUserId)
        Logger.warn(TAG, "Recovered interrupted migration: restored ${backup.size} local transactions")
    }

    private suspend fun runMigrationLocked() {
        val authState = authRepository.authState.first()
        if (!authState.canStartSync) {
            _syncPrompt.value = null
            return
        }
        val authenticated = authState as AuthState.Authenticated
        val sessionEpoch = authenticated.sessionEpoch
        val ownerUserId = authenticated.profile?.id
        if (ownerUserId == null) {
            _syncPrompt.value = null
            return
        }
        val dataGeneration = authRepository.accountDataGeneration
        var migrationStarted = false
        var completed = false
        try {
            ensureSyncAccount(ownerUserId)
            // A retry must be able to upload items that were left in backoff/failed state.
            syncQueueRepository.resetRetries()
            val preUpload = processSyncQueue(sessionEpoch, dataGeneration, emitErrors = false)
            ensureSessionCurrent(sessionEpoch, dataGeneration)
            if (preUpload.remainingCount > 0) {
                _syncPrompt.value =
                    TransactionSyncPrompt.MigrationFailed(
                        failure = preUpload.lastFailure,
                        pendingQueueCount = preUpload.remainingCount,
                    )
                return
            }

            // A backup still present belongs to an interrupted/failed attempt that may not have
            // been restored yet; restore it before taking a fresh backup of current local data.
            if (transactionMigrationStore.hasBackup()) {
                recoverInterruptedMigration(ownerUserId)
                ensureSessionCurrent(sessionEpoch, dataGeneration)
            }
            transactionMigrationStore.markMigrating(ownerUserId)
            migrationStarted = true
            val backup = transactionMigrationStore.backupAndClearTransactions()
            syncDataSource.clearTransactionCursor()
            syncDataSource.clearLegacyLastTransactionSyncTime()
            ensureSessionCurrent(sessionEpoch, dataGeneration)

            val pull =
                pullAllPages(
                    initialCursor = null,
                    sessionEpoch = sessionEpoch,
                    dataGeneration = dataGeneration,
                    collectServerRows = true,
                )
            ensureSessionCurrent(sessionEpoch, dataGeneration)
            verifyMigrationPull(pull.activeIds, pull.tombstonedIds)
            restoreUnaccountedBackupTransactions(
                backup = backup,
                serverRows = pull.serverRows,
                localIds = transactionRepository.getAllTransactions().map { it.id }.toSet(),
            )
            pull.continuationCursor?.let { syncDataSource.setTransactionCursor(ownerUserId, it) }
            syncDataSource.setLastSyncAt(nowMillis())
            transactionMigrationStore.deleteBackup()
            transactionMigrationStore.markCompleted(ownerUserId)
            completed = true
            _syncPrompt.value = null
            Logger.info(TAG, "Transaction migration completed (${pull.activeIds.size} transactions)")
        } catch (e: CancellationException) {
            if (migrationStarted && !completed) {
                withContext(NonCancellable) { recoverMigrationFailure(ownerUserId) }
            }
            _syncPrompt.value = null
            throw e
        } catch (e: SyncAborted) {
            val accountCleared = authRepository.accountDataGeneration != dataGeneration
            if (migrationStarted && !completed && !accountCleared) {
                // Restore only while the account is still current; after an account-data clear
                // the cleaner owns the backup/state and old rows must not be resurrected.
                withContext(NonCancellable) { recoverMigrationFailure(ownerUserId) }
            }
            _syncPrompt.value = null
            return
        } catch (e: Throwable) {
            if (completed) {
                handleTerminalSyncFailure(e, sessionEpoch)
                return
            }
            if (e.isStaleSessionFailure()) {
                _syncPrompt.value = null
                return
            }
            if (e.isSessionExpiryFailure()) {
                withContext(NonCancellable) {
                    if (migrationStarted) recoverMigrationFailure(ownerUserId)
                    authRepository.notifySessionExpired(
                        failedRefreshToken = e.sessionExpiryRefreshToken(),
                        expectedSessionEpoch = sessionEpoch,
                    )
                }
                _syncPrompt.value = null
                return
            }
            if (migrationStarted) {
                withContext(NonCancellable) { recoverMigrationFailure(ownerUserId) }
            }
            Logger.error(TAG, "Transaction migration failed", e)
            _syncPrompt.value = TransactionSyncPrompt.MigrationFailed(e.toFailure())
            return
        }

        // Upload anything queued while the confirmation dialog was open.
        try {
            processSyncQueue(sessionEpoch, dataGeneration)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            handleTerminalSyncFailure(e, sessionEpoch)
        }
    }

    private suspend fun recoverMigrationFailure(ownerUserId: String) {
        try {
            val backup = transactionMigrationStore.getBackup()
            if (backup.isNotEmpty()) {
                transactionRepository.insertTransactions(backup)
                transactionMigrationStore.deleteBackup()
            } else if (transactionMigrationStore.hasBackup()) {
                transactionMigrationStore.deleteBackup()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Keep the backup in place so startup recovery can restore it.
            Logger.error(TAG, "Failed to restore migration backup", e)
        }
        try {
            syncDataSource.clearTransactionCursor()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Logger.error(TAG, "Failed to clear sync cursor after migration failure", e)
        }
        try {
            transactionMigrationStore.markPending(ownerUserId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Logger.error(TAG, "Failed to mark migration pending", e)
        }
    }

    private suspend fun verifyMigrationPull(
        activeIds: Set<String>,
        tombstonedIds: Set<String>,
    ) {
        if (activeIds.isEmpty() && tombstonedIds.isEmpty()) return
        val localIds = transactionRepository.getAllTransactions().map { it.id }.toSet()
        val missing = activeIds - localIds
        if (missing.isNotEmpty()) {
            throw IllegalStateException(
                "Migration verification failed: ${missing.size} fetched transactions are missing locally",
            )
        }
        val resurrected = tombstonedIds intersect localIds
        if (resurrected.isNotEmpty()) {
            throw IllegalStateException(
                "Migration verification failed: ${resurrected.size} tombstoned transactions are still local",
            )
        }
    }

    /**
     * Rows created by older app versions before the sync queue existed have no queue entry and
     * are not on the server. They are not synced and must not disappear with the backup. A backup
     * row is accounted for when its ID exists on the server, is still local, or matches a server
     * row by business fields (older clients kept a local UUID while the server generated a
     * different one). Every other row is restored and queued for upload by the post-migration
     * push.
     */
    private suspend fun restoreUnaccountedBackupTransactions(
        backup: List<Transaction>,
        serverRows: List<TransactionResponse>,
        localIds: Set<String>,
    ) {
        if (backup.isEmpty()) return
        val availableServerRows = serverRows.toMutableList()
        val toRestore = mutableListOf<Transaction>()
        for (row in backup) {
            if (row.id in localIds) continue
            val exactIndex = availableServerRows.indexOfFirst { it.id == row.id }
            if (exactIndex >= 0) {
                availableServerRows.removeAt(exactIndex)
                continue
            }
            val legacyMatchIndex = availableServerRows.indexOfFirst { matchesLegacyServerRow(row, it) }
            if (legacyMatchIndex >= 0) {
                availableServerRows.removeAt(legacyMatchIndex)
                continue
            }
            toRestore += row
        }
        if (toRestore.isEmpty()) return

        transactionRepository.insertTransactions(toRestore)
        toRestore.forEach { row ->
            syncQueueRepository.enqueue(TRANSACTION_ENTITY_TYPE, row.id, OPERATION_CREATE)
        }
        Logger.warn(TAG, "Restored ${toRestore.size} unsynced backup transactions for upload")
    }

    private fun matchesLegacyServerRow(
        local: Transaction,
        server: TransactionResponse,
    ): Boolean =
        local.assetId == server.assetCode &&
            local.type.value == server.type &&
            local.quantity == server.quantity &&
            local.price == server.price &&
            local.amount == server.amount &&
            local.tradeDate == server.tradeDate

    private suspend fun runCursorResyncLocked() {
        val authState = authRepository.authState.first()
        if (!authState.canStartSync) {
            _syncPrompt.value = null
            return
        }
        val authenticated = authState as AuthState.Authenticated
        val sessionEpoch = authenticated.sessionEpoch
        val ownerUserId = authenticated.profile?.id
        if (ownerUserId == null) {
            _syncPrompt.value = null
            return
        }
        val dataGeneration = authRepository.accountDataGeneration
        try {
            ensureSyncAccount(ownerUserId)
            // Reset only after explicit confirmation; local data is never cleared here.
            syncDataSource.clearTransactionCursor()
            val pull = pullAllPages(initialCursor = null, sessionEpoch, dataGeneration)
            ensureSessionCurrent(sessionEpoch, dataGeneration)
            pull.continuationCursor?.let { syncDataSource.setTransactionCursor(ownerUserId, it) }
            syncDataSource.setLastSyncAt(nowMillis())
            _syncPrompt.value = null
            Logger.info(TAG, "Cursor resync completed")
        } catch (e: CancellationException) {
            _syncPrompt.value = null
            throw e
        } catch (e: SyncAborted) {
            _syncPrompt.value = null
            return
        } catch (e: Throwable) {
            if (e.isStaleSessionFailure()) {
                _syncPrompt.value = null
                return
            }
            if (e.isSessionExpiryFailure()) {
                withContext(NonCancellable) {
                    authRepository.notifySessionExpired(
                        failedRefreshToken = e.sessionExpiryRefreshToken(),
                        expectedSessionEpoch = sessionEpoch,
                    )
                }
                _syncPrompt.value = null
                return
            }
            _syncPrompt.value = TransactionSyncPrompt.InvalidCursorFailed(e.toFailure())
            return
        }

        try {
            processSyncQueue(sessionEpoch, dataGeneration)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            handleTerminalSyncFailure(e, sessionEpoch)
        }
    }

    /**
     * Pulls every page starting at [initialCursor] until the server returns a null `nextCursor`.
     *
     * The server returns `nextCursor` only when another page exists; the final non-empty page
     * returns null, so the loop stops without an extra empty-page request. Older servers may
     * still return a cursor on the last non-empty page and then an empty page, which the loop
     * also accepts.
     */
    private suspend fun pullAllPages(
        initialCursor: String?,
        sessionEpoch: Long,
        dataGeneration: Long,
        collectServerRows: Boolean = false,
        skipActiveWithQueuedDelete: Boolean = false,
    ): PullResult {
        val activeIds = mutableSetOf<String>()
        val tombstonedIds = mutableSetOf<String>()
        val serverRows = mutableListOf<TransactionResponse>()
        val queuedDeleteIds =
            if (skipActiveWithQueuedDelete) {
                syncQueueRepository
                    .getAll()
                    .filter { it.operation == OPERATION_DELETE }
                    .map { it.entityId }
                    .toSet()
            } else {
                emptySet()
            }
        val seenCursors = mutableSetOf<String>().apply { initialCursor?.let { add(it) } }
        var cursor = initialCursor
        var continuationCursor = initialCursor
        while (true) {
            ensureSessionCurrent(sessionEpoch, dataGeneration)
            val requestCursor = cursor
            val page =
                try {
                    transactionApi.getTransactions(cursor = requestCursor)
                } catch (e: Throwable) {
                    if (e is CancellationException) throw e
                    if (requestCursor != null && e is Failure.Http && e.status == HttpStatusCode.BadRequest) {
                        throw InvalidCursorException(e)
                    }
                    throw e
                }
            ensureSessionCurrent(sessionEpoch, dataGeneration)
            if (collectServerRows) {
                serverRows += page.items
            }

            val nonDeleted = page.items.filter { it.deletedAt == null && it.id !in queuedDeleteIds }
            val tombstones = page.items.filter { it.deletedAt != null }.map { it.id }
            if (nonDeleted.isNotEmpty()) {
                val accepted = mutableListOf<Transaction>()
                for (item in nonDeleted) {
                    writeCoordinator.withEntityLock(item.id) {
                        val queuedDelete =
                            syncQueueRepository.getAll().any {
                                it.entityType == TRANSACTION_ENTITY_TYPE &&
                                    it.entityId == item.id &&
                                    it.operation == OPERATION_DELETE
                            }
                        if (queuedDelete) return@withEntityLock
                        val domain = item.toDomain()
                        transactionRepository.mergeServerTransactions(listOf(domain))
                        accepted += domain
                        activeIds += domain.id
                        // A later active row supersedes an earlier tombstone for the same id.
                        tombstonedIds -= domain.id
                    }
                }
                enrichAssets(accepted)
            }
            if (tombstones.isNotEmpty()) {
                tombstones.forEach { id ->
                    writeCoordinator.withEntityLock(id) {
                        tombstonedIds += id
                        // A tombstone supersedes an earlier active row for the same id.
                        activeIds -= id
                        transactionRepository.deleteByIds(listOf(id))
                        // A tombstone supersedes any queued work for the deleted entity.
                        syncQueueRepository.removeByEntityId(TRANSACTION_ENTITY_TYPE, id)
                    }
                }
            }

            val next = page.nextCursor
            if (next == null) break
            if (page.items.isEmpty()) {
                throw IllegalStateException("Server returned an empty transaction page with a continuation cursor")
            }
            if (!seenCursors.add(next)) {
                throw IllegalStateException("Server returned a repeated transaction cursor")
            }
            continuationCursor = next
            cursor = next
        }
        ensureSessionCurrent(sessionEpoch, dataGeneration)
        return PullResult(
            continuationCursor = continuationCursor,
            activeIds = activeIds,
            tombstonedIds = tombstonedIds,
            serverRows = serverRows,
        )
    }

    private suspend fun processSyncQueue(
        sessionEpoch: Long,
        dataGeneration: Long,
        emitErrors: Boolean = true,
        preserveUnmatchedDeletes: Boolean = false,
    ): QueueProcessingResult {
        val pendingItems = syncQueueRepository.getAll()
        var lastFailure: Failure? = null
        var unmatchedDeleteCount = 0
        val deletedEntityIds = mutableSetOf<String>()
        val deleteEntityIds =
            pendingItems
                .filter { it.operation == OPERATION_DELETE }
                .map { it.entityId }
                .toSet()
        val createEntityIds =
            pendingItems
                .filter { it.operation == OPERATION_CREATE }
                .map { it.entityId }
                .toSet()
        for (item in pendingItems) {
            ensureSessionCurrent(sessionEpoch, dataGeneration)
            if (item.entityId in deletedEntityIds) {
                // A DELETE already succeeded for this entity; drop any remaining queued work.
                syncQueueRepository.remove(item.id)
                continue
            }
            // Failed items wait for an explicit retry; backed-off items wait for their attempt time.
            if (item.failedAt != null) {
                val supersededByDelete = item.operation == OPERATION_CREATE && item.entityId in deleteEntityIds
                if (!supersededByDelete && emitErrors && item.id !in reportedFailedQueueItemIds) {
                    // Surface previously failed items once per service instance so the retry action
                    // remains reachable after a restart without retrying them automatically.
                    val emitted =
                        emitSyncError(
                            Failure.Transport.Unknown(
                                IllegalStateException("Queued ${item.operation} ${item.entityId} previously failed"),
                            ),
                        )
                    if (emitted) reportedFailedQueueItemIds += item.id
                }
                continue
            }
            val now = nowMillis()
            if (item.nextAttemptAt > now) continue
            try {
                when (
                    val outcome =
                        processQueueItem(
                            item = item,
                            sessionEpoch = sessionEpoch,
                            dataGeneration = dataGeneration,
                            hasQueuedDelete = item.entityId in deleteEntityIds,
                            hasQueuedCreate = item.entityId in createEntityIds,
                            preserveUnmatchedDeletes = preserveUnmatchedDeletes,
                        )
                ) {
                    is QueueItemOutcome.Deleted -> deletedEntityIds += outcome.entityId
                    QueueItemOutcome.UnmatchedDelete -> unmatchedDeleteCount++
                    QueueItemOutcome.Completed -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SyncAborted) {
                throw e
            } catch (e: Throwable) {
                if (e.isStaleSessionFailure()) throw e
                // Session expiry aborts the whole sync so it is reported once to AuthRepository.
                if (e.isSessionExpiryFailure()) throw e
                val failure = e.toFailure()
                lastFailure = failure
                val attempts = item.retryCount + 1
                val transient = failure.isTransient()
                if (transient) {
                    val nextAttemptAt = nowMillis() + retryPolicy.backoffDelayMillis(attempts)
                    syncQueueRepository.recordRetry(
                        id = item.id,
                        retryCount = attempts,
                        nextAttemptAt = nextAttemptAt,
                        failedAt = null,
                    )
                } else {
                    // Non-retryable 4xx (except DELETE 404): stop the item until the user
                    // explicitly retries. Transient failures above keep backing off instead.
                    syncQueueRepository.recordRetry(
                        id = item.id,
                        retryCount = attempts,
                        nextAttemptAt = 0L,
                        failedAt = nowMillis(),
                    )
                }
                Logger.warn(TAG, "Queue item ${item.id} (${item.operation} ${item.entityId}) failed: ${failure.message}")
                if (emitErrors) {
                    if (emitSyncError(failure)) reportedFailedQueueItemIds += item.id
                }
            }
        }
        return QueueProcessingResult(
            remainingCount = syncQueueRepository.getAll().size,
            lastFailure = lastFailure,
            unmatchedDeleteCount = unmatchedDeleteCount,
        )
    }

    private suspend fun processQueueItem(
        item: SyncQueueItem,
        sessionEpoch: Long,
        dataGeneration: Long,
        hasQueuedDelete: Boolean,
        hasQueuedCreate: Boolean,
        preserveUnmatchedDeletes: Boolean,
    ): QueueItemOutcome =
        writeCoordinator.withEntityLock(item.entityId) {
            when (item.operation) {
                OPERATION_CREATE -> {
                    val transaction = transactionRepository.getTransactionById(item.entityId)
                    if (transaction == null) {
                        ensureSessionCurrent(sessionEpoch, dataGeneration)
                        if (hasQueuedDelete) {
                            // The local row was deleted before upload; cancel the CREATE and let the
                            // queued DELETE run next and treat the server 404 as success.
                            syncQueueRepository.remove(item.id)
                            QueueItemOutcome.Completed
                        } else {
                            // Never silently drop queued work: surface the orphaned CREATE so the
                            // user sees the failure and migration pre-upload cannot clear local data.
                            throw IllegalStateException("Local transaction ${item.entityId} is missing for queued CREATE")
                        }
                    } else {
                        val response = transactionApi.createTransaction(transaction.toCreateRequest())
                        ensureSessionCurrent(sessionEpoch, dataGeneration)
                        // The server uses the client-generated id; only the server updatedAt is written back.
                        transactionRepository.updateServerUpdatedAt(transaction.id, response.updatedAt)
                        syncQueueRepository.remove(item.id)
                        QueueItemOutcome.Completed
                    }
                }

                OPERATION_DELETE -> {
                    var notFound = false
                    try {
                        transactionApi.deleteTransaction(item.entityId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        val alreadyDeleted = e is Failure.Http && e.status == HttpStatusCode.NotFound
                        if (!alreadyDeleted) throw e
                        notFound = true
                    }
                    ensureSessionCurrent(sessionEpoch, dataGeneration)
                    if (notFound && preserveUnmatchedDeletes && !hasQueuedCreate) {
                        // Older clients kept the local UUID while the server generated another ID. A
                        // later local delete therefore queued this local ID, which the server cannot
                        // match. Keep the item and surface it in the migration prompt instead of
                        // silently dropping the user's deletion and resurrecting the server row.
                        QueueItemOutcome.UnmatchedDelete
                    } else {
                        transactionRepository.deleteTransaction(item.entityId)
                        // A successful DELETE supersedes any queued CREATE/DELETE work for this entity.
                        syncQueueRepository.removeByEntityId(TRANSACTION_ENTITY_TYPE, item.entityId)
                        QueueItemOutcome.Deleted(item.entityId)
                    }
                }

                else -> {
                    throw IllegalStateException("Unsupported sync operation: ${item.operation}")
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

    private fun ensureSyncAccount(ownerUserId: String) {
        if (!syncDataSource.isAccountActive(ownerUserId)) throw SyncAborted()
    }

    private suspend fun handleTerminalSyncFailure(
        e: Throwable,
        sessionEpoch: Long,
    ) {
        if (e is CancellationException) throw e
        if (e is SyncAborted) return
        if (e.isStaleSessionFailure()) return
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
            val failure = e.toFailure()
            Logger.warn(TAG, "Sync failed: ${failure.message}")
            val now = nowMillis()
            val lastReported = lastSyncErrorAtMillis
            if (lastReported == null || now - lastReported >= ERROR_REPORT_INTERVAL_MILLIS) {
                if (emitSyncError(failure)) {
                    lastSyncErrorAtMillis = now
                }
            }
        }
    }

    private fun emitSyncError(failure: Failure?): Boolean = _syncErrors.tryEmit(failure)

    private fun Throwable.toFailure(): Failure = this as? Failure ?: Failure.Transport.Unknown(this)

    private fun Failure.isTransient(): Boolean =
        when (this) {
            is Failure.Http -> status == HttpStatusCode.TooManyRequests || status.value >= 500
            is Failure.Transport.Network -> true
            is Failure.Transport.Timeout -> true
            is Failure.Transport.Serialization -> false
            is Failure.Transport.Unknown -> false
        }

    private fun TransactionResponse.toDomain(): Transaction {
        val transactionType =
            TransactionType.fromCodeOrNull(type)
                ?: throw Failure.Transport.Serialization(
                    IllegalArgumentException("Unknown transaction type code: $type"),
                )
        if (
            !TransactionRules.isValidRecord(
                assetCode = assetCode,
                assetName = assetName,
                type = type,
                quantity = quantity,
                price = price,
                amount = amount,
            )
        ) {
            throw Failure.Transport.Serialization(
                IllegalArgumentException("Invalid transaction fields: id=$id"),
            )
        }
        return Transaction(
            id = id,
            assetId = assetCode,
            type = transactionType,
            quantity = quantity,
            price = price,
            amount = amount,
            tradeDate = tradeDate,
            timestamp = createdAt,
            updatedAt = updatedAt,
        )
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

    private data class PullResult(
        val continuationCursor: String?,
        val activeIds: Set<String>,
        val tombstonedIds: Set<String>,
        val serverRows: List<TransactionResponse> = emptyList(),
    )

    private data class QueueProcessingResult(
        val remainingCount: Int,
        val lastFailure: Failure?,
        val unmatchedDeleteCount: Int = 0,
    )

    private sealed interface QueueItemOutcome {
        data class Deleted(val entityId: String) : QueueItemOutcome

        data object UnmatchedDelete : QueueItemOutcome

        data object Completed : QueueItemOutcome
    }

    private class InvalidCursorException(cause: Throwable) : Exception(cause)

    private class SyncAborted : Exception()

    private companion object {
        private const val TAG = "TransactionSync"
        private const val TRANSACTION_ENTITY_TYPE = "transaction"
        private const val OPERATION_CREATE = "CREATE"
        private const val OPERATION_DELETE = "DELETE"
        private val FOREGROUND_STALE_AFTER = 30.seconds
        private const val ERROR_REPORT_INTERVAL_MILLIS = 5 * 60_000L
    }
}
