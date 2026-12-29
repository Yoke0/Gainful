@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.ImportRepository
import com.yoke.gainful.data.repository.NoOpSyncRequestSink
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.SyncRequestSink
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionSyncRepository
import com.yoke.gainful.data.repository.TransactionWriteCoordinator
import com.yoke.gainful.data.repository.isSessionExpiryFailure
import com.yoke.gainful.data.repository.isStaleSessionFailure
import com.yoke.gainful.data.repository.sessionExpiryRefreshToken
import com.yoke.gainful.domain.usecase.asset.SearchAssetsUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsWithAssetsOnceUseCase
import com.yoke.gainful.feature.settings.model.CsvPreviewData
import com.yoke.gainful.feature.settings.model.ImportCounts
import com.yoke.gainful.feature.settings.model.ImportParseError
import com.yoke.gainful.feature.settings.model.ImportPresentation
import com.yoke.gainful.feature.settings.model.ImportResult
import com.yoke.gainful.feature.settings.model.ImportStep
import com.yoke.gainful.feature.settings.model.toDisplayItems
import com.yoke.gainful.feature.settings.util.CsvUtil
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.TransactionDisplayItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

class ImportViewModel(
    private val transactionRepository: TransactionRepository,
    private val syncQueueRepository: SyncQueueRepository,
    private val transactionSyncRepository: TransactionSyncRepository,
    private val authRepository: AuthRepository,
    private val getTransactionsWithAssetsOnceUseCase: GetTransactionsWithAssetsOnceUseCase,
    private val assetRepository: AssetRepository,
    private val searchAssetsUseCase: SearchAssetsUseCase,
    private val importRepository: ImportRepository,
    private val uploadScope: CoroutineScope = applicationUploadScope,
    private val writeCoordinator: TransactionWriteCoordinator = TransactionWriteCoordinator(),
    private val syncRequests: SyncRequestSink = NoOpSyncRequestSink,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ImportUiState())
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    private var parseJob: Job? = null
    private var undoJob: Job? = null

    init {
        viewModelScope.launch {
            importRepository.lastImport
                .catch { /* Import history is optional; keep the last known summary on storage failure. */ }
                .collect { summary ->
                    _uiState.update { it.copy(lastImport = summary) }
                }
        }
    }

    companion object {
        // Application-level scope for uploads — not tied to any ViewModel
        private val applicationUploadScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private const val IMPORT_UPLOAD_CONCURRENCY = 4
    }

    fun onIntent(intent: ImportIntent) {
        when (intent) {
            ImportIntent.OpenEntry -> {
                openEntry()
            }

            ImportIntent.RequestClose -> {
                requestClose()
            }

            ImportIntent.Close -> {
                close()
            }

            ImportIntent.ToggleGuide -> {
                val state = _uiState.value
                if (state.presentation == ImportPresentation.ENTRY && !state.isImporting && !state.isParsing) {
                    _uiState.update { it.copy(guideExpanded = !it.guideExpanded) }
                }
            }

            is ImportIntent.SelectFile -> {
                selectFile(intent)
            }

            is ImportIntent.RemoveRow -> {
                removeRow(intent.index)
            }

            is ImportIntent.SetProblemsExpanded -> {
                setProblemsExpanded(intent.expanded)
            }

            ImportIntent.UndoRemove -> {
                undoRemove()
            }

            ImportIntent.DismissUndo -> {
                dismissUndo()
            }

            ImportIntent.ConfirmImport -> {
                confirmImport()
            }

            ImportIntent.Reimport -> {
                reimport()
            }

            ImportIntent.DismissLeave -> {
                _uiState.update { it.copy(leaveDialogOpen = false) }
            }

            ImportIntent.DiscardAndClose -> {
                _uiState.update {
                    it.copy(leaveDialogOpen = false, dismissRequested = true)
                }
            }
        }
    }

    private fun openEntry() {
        if (_uiState.value.isImporting || _uiState.value.isParsing) return
        _uiState.update {
            it.copy(
                presentation = ImportPresentation.ENTRY,
                returnTo = if (it.presentation == ImportPresentation.WORKSPACE) it.step else it.returnTo,
                guideExpanded = false,
                parseError = null,
                parseErrorFileName = null,
                problemsExpanded = false,
                leaveDialogOpen = false,
                dismissRequested = false,
            )
        }
    }

    private fun requestClose() {
        val state = _uiState.value
        if (state.isImporting || state.isParsing) return
        when {
            state.guideExpanded -> {
                _uiState.update { it.copy(guideExpanded = false) }
            }

            state.leaveDialogOpen -> {
                _uiState.update { it.copy(leaveDialogOpen = false) }
            }

            state.presentation == ImportPresentation.ENTRY && state.returnTo != null -> {
                _uiState.update {
                    it.copy(
                        presentation = ImportPresentation.WORKSPACE,
                        step = it.returnTo ?: ImportStep.PREVIEW,
                        returnTo = null,
                    )
                }
            }

            state.presentation == ImportPresentation.ENTRY -> {
                _uiState.update { it.copy(dismissRequested = true) }
            }

            state.step == ImportStep.PREVIEW -> {
                _uiState.update { it.copy(leaveDialogOpen = true) }
            }

            else -> {
                _uiState.update { it.copy(dismissRequested = true) }
            }
        }
    }

    private fun close() {
        parseJob?.cancel()
        parseJob = null
        undoJob?.cancel()
        val lastImport = _uiState.value.lastImport
        _uiState.value = ImportUiState(lastImport = lastImport)
    }

    private fun selectFile(intent: ImportIntent.SelectFile) {
        if (_uiState.value.isImporting) return
        parseJob?.cancel()
        undoJob?.cancel()
        val fileSizeBytes = intent.content.encodeToByteArray().size.toLong()
        _uiState.update {
            it.copy(
                presentation = ImportPresentation.WORKSPACE,
                step = ImportStep.PREVIEW,
                returnTo = null,
                isParsing = true,
                parseError = null,
                parseErrorFileName = null,
                guideExpanded = false,
                problemsExpanded = false,
                writeError = false,
                preview = null,
                displayItems = emptyList(),
                result = null,
                leaveDialogOpen = false,
                dismissRequested = false,
                lastRemoved = null,
                undoVisible = false,
            )
        }

        parseJob =
            viewModelScope.launch {
                val existing =
                    try {
                        getTransactionsWithAssetsOnceUseCase()
                    } catch (cancelled: CancellationException) {
                        coroutineContext.ensureActive()
                        _uiState.update { it.copy(isParsing = false) }
                        throw cancelled
                    } catch (_: Exception) {
                        coroutineContext.ensureActive()
                        _uiState.update {
                            it.copy(
                                isParsing = false,
                                parseError = ImportParseError.ReadExisting,
                                parseErrorFileName = intent.fileName,
                                presentation = ImportPresentation.ENTRY,
                            )
                        }
                        return@launch
                    }
                coroutineContext.ensureActive()
                val result =
                    try {
                        withContext(Dispatchers.Default) {
                            CsvUtil.parseCsv(intent.content, intent.csvConfig, existing)
                        }
                    } catch (cancelled: CancellationException) {
                        coroutineContext.ensureActive()
                        _uiState.update { it.copy(isParsing = false) }
                        throw cancelled
                    } catch (_: Exception) {
                        coroutineContext.ensureActive()
                        null
                    }

                if (result == null) {
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            parseError = ImportParseError.Format,
                            parseErrorFileName = intent.fileName,
                            presentation = ImportPresentation.ENTRY,
                        )
                    }
                    return@launch
                }
                if (result.missingColumns.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            parseError = ImportParseError.MissingColumns(result.missingColumns),
                            parseErrorFileName = intent.fileName,
                            presentation = ImportPresentation.ENTRY,
                        )
                    }
                    return@launch
                }

                val preview =
                    CsvPreviewData(
                        fileName = intent.fileName,
                        parseResult = result,
                        fileSizeBytes = fileSizeBytes,
                    )
                _uiState.update {
                    it.copy(
                        isParsing = false,
                        parseErrorFileName = null,
                        preview = preview,
                        displayItems = preview.toDisplayItems(),
                        presentation = ImportPresentation.WORKSPACE,
                        step = ImportStep.PREVIEW,
                    )
                }
                enrichAssets(preview)
            }
    }

    private suspend fun enrichAssets(preview: CsvPreviewData) {
        val displayItems = preview.toDisplayItems().toMutableList()

        val codesToEnrich =
            displayItems
                .filter { it.name.isBlank() || it.pinYin.isBlank() }
                .map { it.code }
                .filter { it.isNotBlank() }
                .distinct()

        val dbAssets =
            codesToEnrich.mapNotNull { code ->
                val assets = bestEffort { assetRepository.searchAssets(code) }.orEmpty()
                assets.find { it.innerCode == code || it.code == code }?.let { code to it }
            }.toMap()

        val codesToSearch = codesToEnrich.filter { it !in dbAssets }

        val searchResults =
            coroutineScope {
                codesToSearch.map { code ->
                    async {
                        val results = bestEffort { searchAssetsUseCase(code) }.orEmpty()
                        code to results.find { it.innerCode == code || it.code == code }
                    }
                }.awaitAll().toMap()
            }

        searchResults.forEach { (_, asset) ->
            if (asset != null) {
                bestEffort { assetRepository.insertAsset(asset) }
            }
        }

        val assetMap = dbAssets + searchResults.mapNotNull { (code, asset) -> asset?.let { code to it } }.toMap()

        for ((index, item) in displayItems.withIndex()) {
            if (item.name.isNotBlank() && item.pinYin.isNotBlank()) continue
            val asset = assetMap[item.code] ?: continue
            displayItems[index] = item.copy(name = asset.name, pinYin = asset.pinYin)
        }

        coroutineContext.ensureActive()
        _uiState.update { state ->
            if (state.preview?.parseResult !== preview.parseResult || state.presentation == ImportPresentation.CLOSED) {
                state
            } else {
                state.copy(displayItems = displayItems)
            }
        }
    }

    private fun removeRow(index: Int) {
        if (_uiState.value.isImporting || _uiState.value.isParsing) return
        _uiState.update {
            val preview = it.preview ?: return@update it
            if (!preview.isImportable(index)) return@update it
            it.copy(
                preview = preview.copy(removedIndices = preview.removedIndices + index),
                lastRemoved = RemovedRows(setOf(index)),
                undoVisible = true,
            )
        }
        scheduleUndoDismiss()
    }

    private fun setProblemsExpanded(expanded: Boolean) {
        val state = _uiState.value
        if (state.isImporting || state.isParsing || state.step != ImportStep.PREVIEW || state.preview == null) return
        _uiState.update { it.copy(problemsExpanded = expanded) }
    }

    private fun undoRemove() {
        if (_uiState.value.isImporting || _uiState.value.isParsing) return
        undoJob?.cancel()
        _uiState.update {
            val preview = it.preview ?: return@update it
            val lastRemoved = it.lastRemoved ?: return@update it
            it.copy(
                preview = preview.copy(removedIndices = preview.removedIndices - lastRemoved.indices),
                lastRemoved = null,
                undoVisible = false,
            )
        }
    }

    private fun dismissUndo() {
        undoJob?.cancel()
        _uiState.update { it.copy(lastRemoved = null, undoVisible = false) }
    }

    private fun scheduleUndoDismiss() {
        undoJob?.cancel()
        undoJob =
            viewModelScope.launch {
                delay(4_000L.milliseconds)
                _uiState.update { it.copy(lastRemoved = null, undoVisible = false) }
            }
    }

    private fun confirmImport() {
        val state = _uiState.value
        if (state.isImporting || state.isParsing ||
            state.presentation != ImportPresentation.WORKSPACE || state.step != ImportStep.PREVIEW ||
            state.result != null || state.dismissRequested || state.leaveDialogOpen || state.guideExpanded
        ) {
            return
        }
        val preview = state.preview ?: return
        val transactions = CsvUtil.toTransactions(preview.parseResult, preview.removedIndices)
        if (transactions.isEmpty()) return

        _uiState.update { it.copy(isImporting = true, writeError = false) }
        viewModelScope.launch {
            val dataGeneration = authRepository.accountDataGeneration
            try {
                transactionRepository.insertTransactionsWithCreateQueue(transactions)
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) {
                    if (transactions.any { transactionRepository.getTransactionById(it.id) != null }) {
                        uploadToServer(transactions, dataGeneration)
                    }
                }
                _uiState.update { it.copy(isImporting = false) }
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(isImporting = false, writeError = true) }
                return@launch
            }

            val aborted =
                withContext(NonCancellable) {
                    if (authRepository.accountDataGeneration != dataGeneration) {
                        deleteImportedRows(transactions)
                        true
                    } else {
                        uploadToServer(transactions, dataGeneration)
                        false
                    }
                }
            if (aborted) {
                _uiState.update { it.copy(isImporting = false, writeError = true) }
                return@launch
            }

            val counts = preview.counts()
            val result =
                ImportResult(
                    imported = transactions.size,
                    buy = transactions.count { it.type == TransactionType.BUY },
                    sell = transactions.count { it.type == TransactionType.SELL },
                    dividend = transactions.count { it.type == TransactionType.DIVIDEND },
                    skippedDuplicates = counts.duplicates,
                    invalid = counts.invalid,
                    fileName = preview.fileName,
                )
            _uiState.update {
                it.copy(
                    isImporting = false,
                    result = result,
                    step = ImportStep.RESULT,
                    problemsExpanded = false,
                )
            }
            bestEffort {
                importRepository.setLastImport(
                    LastImportSummary(
                        at = Clock.System.now().toEpochMilliseconds(),
                        fileName = preview.fileName,
                        imported = transactions.size,
                        skipped = counts.duplicates,
                    ),
                )
            }
        }
    }

    private fun reimport() {
        if (_uiState.value.isImporting || _uiState.value.isParsing) return
        undoJob?.cancel()
        _uiState.update {
            it.copy(
                presentation = ImportPresentation.ENTRY,
                returnTo = it.step,
                guideExpanded = false,
                parseError = null,
                parseErrorFileName = null,
                problemsExpanded = false,
                lastRemoved = null,
                undoVisible = false,
                dismissRequested = false,
            )
        }
    }

    private suspend fun <T> bestEffort(block: suspend () -> T): T? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    private suspend fun uploadToServer(
        transactions: List<Transaction>,
        dataGeneration: Long,
    ) {
        val authState = authRepository.authState.first()
        val sessionEpoch = (authState as? AuthState.Authenticated)?.sessionEpoch
        uploadScope.launch {
            if (authRepository.accountDataGeneration != dataGeneration) {
                deleteImportedRows(transactions)
                return@launch
            }
            val permits = Semaphore(IMPORT_UPLOAD_CONCURRENCY)
            coroutineScope {
                transactions.map { tx ->
                    launch {
                        permits.withPermit {
                            writeCoordinator.withEntityLock(tx.id) {
                                uploadImportedTransaction(
                                    tx = tx,
                                    authState = authState,
                                    sessionEpoch = sessionEpoch,
                                    dataGeneration = dataGeneration,
                                )
                            }
                        }
                    }
                }
            }
            syncRequests.requestOutbox()
        }
    }

    private suspend fun uploadImportedTransaction(
        tx: Transaction,
        authState: AuthState,
        sessionEpoch: Long?,
        dataGeneration: Long,
    ) {
        if (!isUploadStillCurrent(tx.id, dataGeneration)) {
            if (authRepository.accountDataGeneration != dataGeneration) {
                syncQueueRepository.removeByEntityId("transaction", tx.id)
                deleteImportedRows(listOf(tx))
            }
            return
        }
        // Enqueue before the online upload so a crash during the request cannot leave an
        // unqueued local-only row. The queue item is removed once the server owns the record.
        var queued = false
        try {
            syncQueueRepository.enqueue("transaction", tx.id, "CREATE")
            queued = true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fall back to enqueueing after the upload attempt below.
        }
        if (authState is AuthState.Authenticated) {
            try {
                val response = transactionSyncRepository.createTransaction(tx.toCreateRequest())
                if (isUploadStillCurrent(tx.id, dataGeneration)) {
                    // Persist the server-authoritative updatedAt and drop any queued
                    // upload for the id the server now owns.
                    transactionRepository.updateServerUpdatedAt(tx.id, response.updatedAt)
                    syncQueueRepository.removeByEntityId("transaction", tx.id)
                } else if (authRepository.accountDataGeneration != dataGeneration) {
                    syncQueueRepository.removeByEntityId("transaction", tx.id)
                    deleteImportedRows(listOf(tx))
                }
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!e.isStaleSessionFailure() && e.isSessionExpiryFailure()) {
                    try {
                        authRepository.notifySessionExpired(
                            failedRefreshToken = e.sessionExpiryRefreshToken(),
                            expectedSessionEpoch = sessionEpoch,
                        )
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        // Keep the record queued for retry below.
                    }
                }
            }
        }
        // Keep the record queued for retry, including after session expiry,
        // so a failed direct upload never drops imported transactions.
        if (authRepository.accountDataGeneration != dataGeneration) {
            syncQueueRepository.removeByEntityId("transaction", tx.id)
            deleteImportedRows(listOf(tx))
        } else if (!queued && isUploadStillCurrent(tx.id, dataGeneration)) {
            syncQueueRepository.enqueue("transaction", tx.id, "CREATE")
            // Close the check-then-enqueue race with a concurrent account-data clear.
            if (authRepository.accountDataGeneration != dataGeneration) {
                syncQueueRepository.removeByEntityId("transaction", tx.id)
                deleteImportedRows(listOf(tx))
            }
        }
    }

    private suspend fun deleteImportedRows(transactions: List<Transaction>) {
        for (tx in transactions) {
            try {
                transactionRepository.deleteTransaction(tx.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Best-effort cleanup of rows that landed after account data was cleared.
            }
        }
    }

    private suspend fun isUploadStillCurrent(
        transactionId: String,
        dataGeneration: Long,
    ): Boolean =
        authRepository.accountDataGeneration == dataGeneration &&
            transactionRepository.getTransactionById(transactionId) != null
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

data class RemovedRows(
    val indices: Set<Int>,
)

data class ImportUiState(
    val presentation: ImportPresentation = ImportPresentation.CLOSED,
    val step: ImportStep = ImportStep.PREVIEW,
    val returnTo: ImportStep? = null,
    val preview: CsvPreviewData? = null,
    val displayItems: List<TransactionDisplayItem> = emptyList(),
    val isParsing: Boolean = false,
    val parseError: ImportParseError? = null,
    val parseErrorFileName: String? = null,
    val guideExpanded: Boolean = false,
    val problemsExpanded: Boolean = false,
    val isImporting: Boolean = false,
    val writeError: Boolean = false,
    val result: ImportResult? = null,
    val leaveDialogOpen: Boolean = false,
    val dismissRequested: Boolean = false,
    val lastRemoved: RemovedRows? = null,
    val undoVisible: Boolean = false,
    val lastImport: LastImportSummary = LastImportSummary(),
) {
    val progressStep: Int
        get() =
            when {
                presentation == ImportPresentation.ENTRY -> 1
                step == ImportStep.RESULT || result != null -> 3
                else -> 2
            }

    val counts: ImportCounts
        get() = preview?.counts() ?: ImportCounts()
}
