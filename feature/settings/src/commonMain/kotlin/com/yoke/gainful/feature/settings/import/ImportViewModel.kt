@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.CreateTransactionRequest
import com.yoke.gainful.common.time.TimeMonitor
import com.yoke.gainful.common.time.TimeSnapshot
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.ImportRepository
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.datastore.UserDataSource
import com.yoke.gainful.domain.usecase.asset.SearchAssetsUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsWithAssetsOnceUseCase
import com.yoke.gainful.feature.settings.model.CsvPreviewData
import com.yoke.gainful.feature.settings.model.ImportCounts
import com.yoke.gainful.feature.settings.model.ImportFilter
import com.yoke.gainful.feature.settings.model.ImportParseError
import com.yoke.gainful.feature.settings.model.ImportPresentation
import com.yoke.gainful.feature.settings.model.ImportResult
import com.yoke.gainful.feature.settings.model.ImportStep
import com.yoke.gainful.feature.settings.model.toDisplayItems
import com.yoke.gainful.feature.settings.util.CsvUtil
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.network.server.TransactionApi
import com.yoke.gainful.ui.TransactionDisplayItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

class ImportViewModel(
    private val transactionRepository: TransactionRepository,
    private val syncQueueRepository: SyncQueueRepository,
    private val transactionApi: TransactionApi,
    private val userDataSource: UserDataSource,
    private val getTransactionsWithAssetsOnceUseCase: GetTransactionsWithAssetsOnceUseCase,
    private val assetRepository: AssetRepository,
    private val searchAssetsUseCase: SearchAssetsUseCase,
    private val importRepository: ImportRepository,
    private val timeMonitor: TimeMonitor,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ImportUiState(time = timeMonitor.time.value))
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    private var parseJob: Job? = null
    private var undoJob: Job? = null

    init {
        viewModelScope.launch {
            timeMonitor.time.collect { snapshot ->
                _uiState.update { it.copy(time = snapshot) }
            }
        }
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
        private val uploadScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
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

            ImportIntent.Collapse -> {
                collapse()
            }

            ImportIntent.ToggleGuide -> {
                _uiState.update { it.copy(guideExpanded = !it.guideExpanded) }
            }

            is ImportIntent.SelectFile -> {
                selectFile(intent)
            }

            is ImportIntent.ChangeFilter -> {
                _uiState.update { it.copy(filter = intent.filter) }
            }

            is ImportIntent.RemoveRow -> {
                removeRow(intent.index)
            }

            is ImportIntent.RemoveAll -> {
                removeAll(intent.filter)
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
                presentation = ImportPresentation.HALF,
                returnTo = if (it.presentation == ImportPresentation.FULL) it.step else it.returnTo,
                guideExpanded = false,
                parseError = null,
                leaveDialogOpen = false,
                dismissRequested = false,
            )
        }
    }

    private fun requestClose() {
        val state = _uiState.value
        if (state.isImporting || state.isParsing) return
        when {
            state.leaveDialogOpen -> {
                _uiState.update { it.copy(leaveDialogOpen = false) }
            }

            state.presentation == ImportPresentation.HALF && state.returnTo != null -> {
                _uiState.update {
                    it.copy(
                        presentation = ImportPresentation.FULL,
                        step = it.returnTo ?: ImportStep.PREVIEW,
                        returnTo = null,
                    )
                }
            }

            state.presentation == ImportPresentation.HALF -> {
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
        _uiState.value = ImportUiState(lastImport = lastImport, time = _uiState.value.time)
    }

    private fun collapse() {
        if (_uiState.value.isImporting || _uiState.value.isParsing) return
        _uiState.update {
            it.copy(
                presentation = ImportPresentation.HALF,
                returnTo = if (it.presentation == ImportPresentation.FULL) it.step else it.returnTo,
                guideExpanded = false,
            )
        }
    }

    private fun selectFile(intent: ImportIntent.SelectFile) {
        if (_uiState.value.isImporting) return
        parseJob?.cancel()
        undoJob?.cancel()
        val fileSizeBytes = intent.content.encodeToByteArray().size.toLong()
        _uiState.update {
            it.copy(
                presentation = ImportPresentation.FULL,
                step = ImportStep.PREVIEW,
                returnTo = null,
                isParsing = true,
                parseError = null,
                writeError = false,
                preview = null,
                displayItems = emptyList(),
                filter = ImportFilter.ALL,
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
                                presentation = ImportPresentation.HALF,
                            )
                        }
                        return@launch
                    }
                coroutineContext.ensureActive()
                val result =
                    try {
                        withContext(Dispatchers.Default) {
                            CsvUtil.parseCsv(
                                intent.content,
                                intent.csvConfig,
                                existing,
                                timeZone = timeMonitor.timeZone(),
                            )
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
                            presentation = ImportPresentation.HALF,
                        )
                    }
                    return@launch
                }
                if (result.missingColumns.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            parseError = ImportParseError.MissingColumns(result.missingColumns),
                            presentation = ImportPresentation.HALF,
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
                        preview = preview,
                        displayItems = preview.toDisplayItems(),
                        presentation = ImportPresentation.FULL,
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
            if (index !in preview.rows.indices || index in preview.removedIndices) return@update it
            it.copy(
                preview = preview.copy(removedIndices = preview.removedIndices + index),
                lastRemoved = RemovedRows(setOf(index)),
                undoVisible = true,
            )
        }
        scheduleUndoDismiss()
    }

    private fun removeAll(filter: ImportFilter) {
        if (_uiState.value.isImporting || _uiState.value.isParsing) return
        if (filter != ImportFilter.DUPLICATE && filter != ImportFilter.INVALID) return
        _uiState.update {
            val preview = it.preview ?: return@update it
            val targets = preview.visibleRows(filter).map { indexed -> indexed.index }.toSet()
            if (targets.isEmpty()) return@update it
            it.copy(
                preview = preview.copy(removedIndices = preview.removedIndices + targets),
                lastRemoved = RemovedRows(targets),
                undoVisible = true,
            )
        }
        scheduleUndoDismiss()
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
                delay(4_000L)
                _uiState.update { it.copy(lastRemoved = null, undoVisible = false) }
            }
    }

    private fun confirmImport() {
        val state = _uiState.value
        if (state.isImporting || state.isParsing ||
            state.presentation != ImportPresentation.FULL || state.step != ImportStep.PREVIEW ||
            state.result != null || state.dismissRequested || state.leaveDialogOpen
        ) {
            return
        }
        val preview = state.preview ?: return
        val transactions =
            CsvUtil.toTransactions(
                preview.parseResult,
                preview.removedIndices,
                nowMillis = timeMonitor.nowMillis(),
            )
        if (transactions.isEmpty()) return

        _uiState.update { it.copy(isImporting = true, writeError = false) }
        viewModelScope.launch {
            try {
                transactionRepository.insertTransactions(transactions)
            } catch (cancelled: CancellationException) {
                _uiState.update { it.copy(isImporting = false) }
                throw cancelled
            } catch (_: Exception) {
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
                )
            _uiState.update {
                it.copy(
                    isImporting = false,
                    result = result,
                    step = ImportStep.RESULT,
                    filter = ImportFilter.ALL,
                )
            }
            bestEffort {
                importRepository.setLastImport(
                    LastImportSummary(
                        at = timeMonitor.nowMillis(),
                        fileName = preview.fileName,
                        imported = transactions.size,
                        skipped = counts.duplicates,
                    ),
                )
            }
            uploadToServer(transactions)
        }
    }

    private fun reimport() {
        if (_uiState.value.isImporting || _uiState.value.isParsing) return
        undoJob?.cancel()
        _uiState.update {
            it.copy(
                presentation = ImportPresentation.HALF,
                returnTo = it.step,
                guideExpanded = false,
                parseError = null,
                filter = ImportFilter.ALL,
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

    private fun uploadToServer(transactions: List<Transaction>) {
        uploadScope.launch {
            val state = userDataSource.userState.first()
            transactions.map { tx ->
                async {
                    if (state.isLoggedIn) {
                        val result =
                            runCatching {
                                transactionApi.createTransaction(tx.toCreateRequest())
                            }
                        if (result.isSuccess) return@async
                    }
                    syncQueueRepository.enqueue("transaction", tx.id, "CREATE")
                }
            }.awaitAll()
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

data class RemovedRows(
    val indices: Set<Int>,
)

data class ImportUiState(
    val presentation: ImportPresentation = ImportPresentation.CLOSED,
    val step: ImportStep = ImportStep.PREVIEW,
    val returnTo: ImportStep? = null,
    val filter: ImportFilter = ImportFilter.ALL,
    val preview: CsvPreviewData? = null,
    val displayItems: List<TransactionDisplayItem> = emptyList(),
    val isParsing: Boolean = false,
    val parseError: ImportParseError? = null,
    val guideExpanded: Boolean = false,
    val isImporting: Boolean = false,
    val writeError: Boolean = false,
    val result: ImportResult? = null,
    val leaveDialogOpen: Boolean = false,
    val dismissRequested: Boolean = false,
    val lastRemoved: RemovedRows? = null,
    val undoVisible: Boolean = false,
    val lastImport: LastImportSummary = LastImportSummary(),
    val time: TimeSnapshot,
) {
    val progressStep: Int
        get() =
            when {
                presentation == ImportPresentation.HALF -> 1
                step == ImportStep.RESULT || result != null -> 3
                else -> 2
            }

    val counts: ImportCounts
        get() = preview?.counts() ?: ImportCounts()
}
