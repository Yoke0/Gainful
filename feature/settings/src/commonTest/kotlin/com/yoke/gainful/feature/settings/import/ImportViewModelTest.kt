@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.datastore.core.DataStore
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.CreateTransactionRequest
import com.yoke.gainful.api.Failure
import com.yoke.gainful.api.TransactionResponse
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.ImportRepository
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.OfflineImportRepository
import com.yoke.gainful.data.repository.SyncQueueItem
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionSyncRepository
import com.yoke.gainful.datastore.ImportDataSource
import com.yoke.gainful.domain.usecase.asset.SearchAssetsUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsWithAssetsOnceUseCase
import com.yoke.gainful.feature.settings.model.CsvConfig
import com.yoke.gainful.feature.settings.model.ImportParseError
import com.yoke.gainful.feature.settings.model.ImportPresentation
import com.yoke.gainful.feature.settings.model.ImportStep
import com.yoke.gainful.feature.settings.testing.FakeAuthRepository
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import com.yoke.gainful.proto.GainfulDataProto
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ImportViewModelTest {
    private val config =
        CsvConfig(
            headers = listOf("Date", "Code", "Name", "Type", "Quantity", "Price", "Amount"),
            typeValues = listOf("Buy", "Sell", "Dividend"),
        )
    private val buy = "2024-01-15 09:30,SH600000,Test,Buy,100,10.5,1060"
    private val sell = "2024-01-16 10:00,SH600519,Other,Sell,10,1800,17950"

    @Test
    fun successfulImport_insertsOnceShowsResultAndPersistsSummary() =
        runTest {
            val transactions = FakeTransactions()
            val store = MemoryDataStore()
            withViewModel(transactions = transactions, store = store) { vm ->
                vm.onIntent(ImportIntent.OpenEntry)
                assertEquals(1, vm.uiState.value.progressStep)
                select(vm, csv(buy, buy, sell, "bad,SH600000,Test,Buy,100,10,1000"))
                assertEquals(2, vm.uiState.value.progressStep)
                assertEquals(2, vm.uiState.value.counts.importable)
                assertEquals(1, vm.uiState.value.counts.duplicates)
                assertEquals(1, vm.uiState.value.counts.invalid)
                vm.onIntent(ImportIntent.ConfirmImport)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertEquals(1, transactions.writeCalls)
                assertEquals(2, transactions.state.value.size)
                assertEquals(setOf(TransactionType.BUY, TransactionType.SELL), transactions.state.value.map { it.type }.toSet())
                val result = assertNotNull(vm.uiState.value.result)
                assertEquals(2, result.imported)
                assertEquals(1, result.buy)
                assertEquals(1, result.sell)
                assertEquals(1, result.skippedDuplicates)
                assertEquals(1, result.invalid)
                assertEquals("trades.csv", result.fileName)
                assertEquals(ImportStep.RESULT, vm.uiState.value.step)
                assertEquals(3, vm.uiState.value.progressStep)
                val saved = ImportDataSource(store).lastImport.first()
                assertTrue(saved.at > 0L)
                assertEquals("trades.csv", saved.fileName)
                assertEquals(2, saved.imported)
                assertEquals(1, saved.skipped)
                assertEquals(saved, vm.uiState.value.lastImport)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertEquals(1, transactions.writeCalls)
                vm.onIntent(ImportIntent.Close)
                assertEquals(ImportPresentation.CLOSED, vm.uiState.value.presentation)
                assertEquals(saved, vm.uiState.value.lastImport)
            }
        }

    @Test
    fun writeFailure_preservesPreviewAndAllowsSingleRetry() =
        runTest {
            val transactions = FakeTransactions(write = { if (writeCalls == 1) error("storage unavailable") })
            withViewModel(transactions = transactions) { vm ->
                select(vm)
                val preview = vm.uiState.value.preview
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertTrue(vm.uiState.value.writeError)
                assertFalse(vm.uiState.value.isImporting)
                assertSame(preview, vm.uiState.value.preview)
                assertNull(vm.uiState.value.result)
                assertTrue(transactions.state.value.isEmpty())
                vm.onIntent(ImportIntent.ConfirmImport)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertEquals(2, transactions.writeCalls)
                assertEquals(1, transactions.state.value.size)
                assertFalse(vm.uiState.value.writeError)
                assertNotNull(vm.uiState.value.result)
            }
        }

    @Test
    fun writeCancellation_isNotReportedAsFailure() =
        runTest {
            val transactions = FakeTransactions(write = { throw CancellationException("cancelled") })
            withViewModel(transactions = transactions) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertFalse(vm.uiState.value.isImporting)
                assertFalse(vm.uiState.value.writeError)
                assertNull(vm.uiState.value.result)
            }
        }

    @Test
    fun reimportCancel_restoresCompletedResultAndCompletedPreview() =
        runTest {
            withViewModel { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                val result = assertNotNull(vm.uiState.value.result)
                val preview = assertNotNull(vm.uiState.value.preview)
                val items = vm.uiState.value.displayItems
                vm.onIntent(ImportIntent.Reimport)
                assertEquals(ImportPresentation.HALF, vm.uiState.value.presentation)
                assertEquals(ImportStep.RESULT, vm.uiState.value.returnTo)
                vm.onIntent(ImportIntent.OpenEntry)
                vm.onIntent(ImportIntent.RequestClose)
                assertEquals(ImportPresentation.FULL, vm.uiState.value.presentation)
                assertEquals(ImportStep.RESULT, vm.uiState.value.step)
                assertSame(result, vm.uiState.value.result)
                assertSame(preview, vm.uiState.value.preview)
                assertEquals(items, vm.uiState.value.displayItems)
                assertFalse(vm.uiState.value.dismissRequested)
            }
        }

    @Test
    fun collapseCancel_restoresPreviewThenRequiresDiscardConfirmation() =
        runTest {
            withViewModel { vm ->
                select(vm)
                vm.onIntent(ImportIntent.RemoveRow(0))
                val preview = vm.uiState.value.preview
                vm.onIntent(ImportIntent.Collapse)
                assertEquals(ImportStep.PREVIEW, vm.uiState.value.returnTo)
                vm.onIntent(ImportIntent.RequestClose)
                assertSame(preview, vm.uiState.value.preview)
                assertEquals(ImportPresentation.FULL, vm.uiState.value.presentation)
                assertFalse(vm.uiState.value.dismissRequested)
                vm.onIntent(ImportIntent.RequestClose)
                assertTrue(vm.uiState.value.leaveDialogOpen)
                vm.onIntent(ImportIntent.RequestClose)
                assertFalse(vm.uiState.value.leaveDialogOpen)
                assertFalse(vm.uiState.value.dismissRequested)
                vm.onIntent(ImportIntent.RequestClose)
                assertTrue(vm.uiState.value.leaveDialogOpen)
                vm.onIntent(ImportIntent.DiscardAndClose)
                assertTrue(vm.uiState.value.dismissRequested)
            }
        }

    @Test
    fun busyParsing_ignoresCollapseReimportAndImport() =
        runTest {
            val read = CompletableDeferred<Unit>()
            val transactions = FakeTransactions(read = { read.await() })
            withViewModel(transactions = transactions) { vm ->
                vm.onIntent(ImportIntent.SelectFile(csv(buy), "trades.csv", config))
                runCurrent()
                vm.onIntent(ImportIntent.Collapse)
                vm.onIntent(ImportIntent.Reimport)
                vm.onIntent(ImportIntent.OpenEntry)
                vm.onIntent(ImportIntent.RequestClose)
                vm.onIntent(ImportIntent.ConfirmImport)
                vm.onIntent(ImportIntent.ToggleGuide)
                vm.onIntent(ImportIntent.SetProblemsExpanded(true))
                assertEquals(ImportPresentation.FULL, vm.uiState.value.presentation)
                assertTrue(vm.uiState.value.isParsing)
                assertFalse(vm.uiState.value.dismissRequested)
                assertFalse(vm.uiState.value.guideExpanded)
                assertFalse(vm.uiState.value.problemsExpanded)
                assertEquals(0, transactions.writeCalls)
                read.complete(Unit)
                vm.uiState.first { !it.isParsing }
                assertNotNull(vm.uiState.value.preview)
            }
        }

    @Test
    fun busyWriting_ignoresDuplicateConfirmAndNavigation() =
        runTest {
            val written = CompletableDeferred<Unit>()
            val transactions = FakeTransactions(write = { written.await() })
            withViewModel(transactions = transactions) { vm ->
                select(vm, csv(buy, buy, sell))
                vm.onIntent(ImportIntent.RemoveRow(2))
                val preview = vm.uiState.value.preview
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                vm.onIntent(ImportIntent.RemoveRow(0))
                vm.onIntent(ImportIntent.UndoRemove)
                vm.onIntent(ImportIntent.ConfirmImport)
                vm.onIntent(ImportIntent.Collapse)
                vm.onIntent(ImportIntent.Reimport)
                vm.onIntent(ImportIntent.OpenEntry)
                vm.onIntent(ImportIntent.RequestClose)
                vm.onIntent(ImportIntent.SelectFile(csv(sell), "other.csv", config))
                vm.onIntent(ImportIntent.SetProblemsExpanded(true))
                vm.onIntent(ImportIntent.ToggleGuide)
                assertTrue(vm.uiState.value.isImporting)
                assertEquals(ImportPresentation.FULL, vm.uiState.value.presentation)
                assertSame(preview, vm.uiState.value.preview)
                assertFalse(vm.uiState.value.problemsExpanded)
                assertFalse(vm.uiState.value.guideExpanded)
                assertEquals(1, transactions.writeCalls)
                written.complete(Unit)
                runCurrent()
                assertNotNull(vm.uiState.value.result)
            }
        }

    @Test
    fun staleConfirm_cannotImportFromHalfDiscardOrClosedSheet() =
        runTest {
            val transactions = FakeTransactions()
            withViewModel(transactions = transactions) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.Collapse)
                vm.onIntent(ImportIntent.ConfirmImport)
                vm.onIntent(ImportIntent.RequestClose)
                vm.onIntent(ImportIntent.RequestClose)
                vm.onIntent(ImportIntent.ConfirmImport)
                vm.onIntent(ImportIntent.DiscardAndClose)
                vm.onIntent(ImportIntent.ConfirmImport)
                vm.onIntent(ImportIntent.Close)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertEquals(0, transactions.writeCalls)
            }
        }

    @Test
    fun existingReadFailure_showsErrorAndNeverEnablesImport() =
        runTest {
            val transactions = FakeTransactions(read = { error("read unavailable") })
            withViewModel(transactions = transactions) { vm ->
                vm.onIntent(ImportIntent.SelectFile(csv(buy), "trades.csv", config))
                runCurrent()
                assertEquals(ImportParseError.ReadExisting, vm.uiState.value.parseError)
                assertEquals("trades.csv", vm.uiState.value.parseErrorFileName)
                assertEquals(ImportPresentation.HALF, vm.uiState.value.presentation)
                assertFalse(vm.uiState.value.isParsing)
                assertNull(vm.uiState.value.preview)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertEquals(0, transactions.writeCalls)
            }
        }

    @Test
    fun existingReadCancellation_isNotAParseError() =
        runTest {
            withViewModel(transactions = FakeTransactions(read = { throw CancellationException("cancelled") })) { vm ->
                vm.onIntent(ImportIntent.SelectFile(csv(buy), "trades.csv", config))
                runCurrent()
                assertNull(vm.uiState.value.parseError)
                assertFalse(vm.uiState.value.isParsing)
                assertNull(vm.uiState.value.preview)
            }
        }

    @Test
    fun existingDuplicate_isSkippedAfterReimport() =
        runTest {
            val transactions = FakeTransactions()
            withViewModel(transactions = transactions) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                vm.onIntent(ImportIntent.Reimport)
                select(vm)
                assertEquals(1, vm.uiState.value.counts.duplicates)
                assertEquals(0, vm.uiState.value.counts.importable)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertEquals(1, transactions.writeCalls)
                assertEquals(1, transactions.state.value.size)
            }
        }

    @Test
    fun enrichmentStorageFailures_keepUsablePreviewAndRemoteNames() =
        runTest {
            val assets = FakeAssets(search = { error("lookup unavailable") }, insertAction = { error("cache unavailable") })
            val market = FakeMarket { listOf(asset(it, "Enriched")) }
            withViewModel(assets = assets, market = market) { vm ->
                select(vm)
                vm.uiState.first { it.displayItems.firstOrNull()?.name == "Enriched" }
                assertNull(vm.uiState.value.parseError)
                assertNotNull(vm.uiState.value.preview)
                assertEquals(1, vm.uiState.value.counts.importable)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertEquals(1, vm.uiState.value.result?.imported)
            }
        }

    @Test
    fun enrichmentSearchFailure_keepsOriginalDisplayItems() =
        runTest {
            withViewModel(market = FakeMarket { error("network unavailable") }) { vm ->
                select(vm)
                runCurrent()
                assertEquals("Test", vm.uiState.value.displayItems.single().name)
                assertEquals(1, vm.uiState.value.counts.importable)
                assertNull(vm.uiState.value.parseError)
            }
        }

    @Test
    fun replacingFile_cancelsStructuredEnrichmentWork() =
        runTest {
            val started = CompletableDeferred<Unit>()
            val cancelled = CompletableDeferred<Unit>()
            val market =
                FakeMarket {
                    if (it == "SH600000") {
                        started.complete(Unit)
                        try {
                            awaitCancellation()
                        } finally {
                            cancelled.complete(Unit)
                        }
                    } else {
                        emptyList()
                    }
                }
            withViewModel(market = market) { vm ->
                select(vm)
                started.await()
                select(vm, csv(sell))
                cancelled.await()
                assertEquals("SH600519", vm.uiState.value.displayItems.single().code)
            }
        }

    @Test
    fun sameFilename_lateEnrichmentCannotReplaceNewPreview() =
        runTest {
            val oldSearch = CompletableDeferred<List<Asset>>()
            val started = CompletableDeferred<Unit>()
            val market =
                FakeMarket { code ->
                    if (code == "SH600000") {
                        started.complete(Unit)
                        withContext(NonCancellable) { oldSearch.await() }
                    } else {
                        listOf(asset(code, "New name"))
                    }
                }
            withViewModel(market = market) { vm ->
                select(vm)
                started.await()
                select(vm, csv(sell))
                vm.uiState.first { it.displayItems.singleOrNull()?.name == "New name" }
                val preview = vm.uiState.value.preview
                oldSearch.complete(listOf(asset("SH600000", "Old name")))
                runCurrent()
                assertSame(preview, vm.uiState.value.preview)
                assertEquals("New name", vm.uiState.value.displayItems.single().name)
            }
        }

    @Test
    fun removeAndUndo_ignoreProblemRowsAndResetAcrossSelection() =
        runTest {
            withViewModel { vm ->
                select(vm, csv(buy, buy, sell))
                vm.onIntent(ImportIntent.RemoveRow(1))
                assertEquals(1, vm.uiState.value.counts.duplicates)
                assertEquals(2, vm.uiState.value.counts.importable)
                assertFalse(vm.uiState.value.undoVisible)
                vm.onIntent(ImportIntent.RemoveRow(0))
                assertEquals(1, vm.uiState.value.counts.importable)
                assertTrue(vm.uiState.value.undoVisible)
                vm.onIntent(ImportIntent.UndoRemove)
                assertEquals(2, vm.uiState.value.counts.importable)
                assertFalse(vm.uiState.value.undoVisible)
                advanceTimeBy(2_000L)
                select(vm, csv(buy, sell))
                assertFalse(vm.uiState.value.undoVisible)
                assertNull(vm.uiState.value.lastRemoved)
                vm.onIntent(ImportIntent.RemoveRow(1))
                advanceTimeBy(2_001L)
                runCurrent()
                assertTrue(vm.uiState.value.undoVisible)
                advanceTimeBy(2_000L)
                runCurrent()
                assertFalse(vm.uiState.value.undoVisible)
            }
        }

    @Test
    fun removeRow_ignoresInvalidRows() =
        runTest {
            withViewModel { vm ->
                select(vm, csv(buy, "bad,SH600000,Test,Buy,100,10,1000"))
                assertEquals(1, vm.uiState.value.counts.invalid)
                vm.onIntent(ImportIntent.RemoveRow(1))
                assertEquals(1, vm.uiState.value.counts.invalid)
                assertFalse(vm.uiState.value.undoVisible)
            }
        }

    @Test
    fun problemsExpanded_togglesAndResetsOnNewSelection() =
        runTest {
            withViewModel { vm ->
                select(vm, csv(buy, buy, sell))
                assertFalse(vm.uiState.value.problemsExpanded)
                vm.onIntent(ImportIntent.SetProblemsExpanded(true))
                assertTrue(vm.uiState.value.problemsExpanded)
                vm.onIntent(ImportIntent.OpenEntry)
                assertFalse(vm.uiState.value.problemsExpanded)
                select(vm, csv(buy, sell))
                assertFalse(vm.uiState.value.problemsExpanded)
            }
        }

    @Test
    fun guideOverlay_closesBeforeSheetAndResetsOnFileSelection() =
        runTest {
            withViewModel { vm ->
                vm.onIntent(ImportIntent.OpenEntry)
                vm.onIntent(ImportIntent.ToggleGuide)
                assertTrue(vm.uiState.value.guideExpanded)
                vm.onIntent(ImportIntent.RequestClose)
                assertFalse(vm.uiState.value.guideExpanded)
                assertEquals(ImportPresentation.HALF, vm.uiState.value.presentation)
                assertFalse(vm.uiState.value.dismissRequested)
                vm.onIntent(ImportIntent.ToggleGuide)
                assertTrue(vm.uiState.value.guideExpanded)
                select(vm)
                assertFalse(vm.uiState.value.guideExpanded)
                assertNull(vm.uiState.value.parseErrorFileName)
                vm.onIntent(ImportIntent.RequestClose)
                assertTrue(vm.uiState.value.leaveDialogOpen)
            }
        }

    @Test
    fun missingColumns_storeFileNameAndColumns() =
        runTest {
            withViewModel { vm ->
                val missingAmount =
                    "Date,Code,Name,Type,Quantity,Price\n2024-01-15 09:30,SH600000,Test,Buy,100,10.5"
                vm.onIntent(ImportIntent.SelectFile(missingAmount, "missing.csv", config))
                vm.uiState.first { !it.isParsing }
                val error = assertIs<ImportParseError.MissingColumns>(vm.uiState.value.parseError)
                assertEquals(listOf("Amount"), error.columns)
                assertEquals("missing.csv", vm.uiState.value.parseErrorFileName)
                assertNull(vm.uiState.value.preview)
                assertEquals(ImportPresentation.HALF, vm.uiState.value.presentation)
            }
        }

    @Test
    fun formatError_storesFileNameAndClearsOnNewSelection() =
        runTest {
            withViewModel { vm ->
                vm.onIntent(ImportIntent.SelectFile("not a csv", "broken.txt", config))
                vm.uiState.first { !it.isParsing }
                assertEquals(ImportParseError.Format, vm.uiState.value.parseError)
                assertEquals("broken.txt", vm.uiState.value.parseErrorFileName)
                assertNull(vm.uiState.value.preview)
                select(vm)
                assertNull(vm.uiState.value.parseError)
                assertNull(vm.uiState.value.parseErrorFileName)
            }
        }

    @Test
    fun historyReadAndWriteFailures_doNotLoseSuccessfulResult() =
        runTest {
            val history =
                object : ImportRepository {
                    override val lastImport: Flow<LastImportSummary> = flow { error("history unavailable") }

                    override suspend fun setLastImport(summary: LastImportSummary) = error("history write unavailable")
                }
            withViewModel(history = history) { vm ->
                runCurrent()
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertNotNull(vm.uiState.value.result)
                assertFalse(vm.uiState.value.writeError)
                assertEquals(LastImportSummary(), vm.uiState.value.lastImport)
            }
        }

    @Test
    fun directUpload_sessionExpiry_notifiesAuthRepository() =
        runTest {
            val notified = CompletableDeferred<Unit>()
            val auth =
                FakeAuthRepository(
                    initialAuthState = AuthState.Authenticated(profile = null),
                    notifySessionExpiredAction = { notified.complete(Unit) },
                )
            val transactions = FakeTransactions()
            val queue = RecordingSyncQueue()
            val sync =
                FakeTransactionSyncRepository(
                    create = { throw Failure.Http(HttpStatusCode.Unauthorized, "Session expired") },
                )
            withViewModel(auth = auth, transactions = transactions, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertNotNull(vm.uiState.value.result)
                runCurrent()
                val imported = transactions.state.value.single()
                assertTrue(notified.isCompleted)
                assertEquals(1, auth.notifySessionExpiredCalls)
                assertEquals(imported.id, sync.created.single().id)
                assertEquals(listOf(imported.id to "CREATE"), queue.enqueued.value)
            }
        }

    @Test
    fun directUpload_networkFailure_enqueuesWithoutNotifyingSessionExpiry() =
        runTest {
            val auth = FakeAuthRepository(initialAuthState = AuthState.Authenticated(profile = null))
            val transactions = FakeTransactions()
            val queue = RecordingSyncQueue()
            val sync = FakeTransactionSyncRepository(create = { throw Failure.Transport.Network() })
            withViewModel(auth = auth, transactions = transactions, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertNotNull(vm.uiState.value.result)
                runCurrent()
                val imported = transactions.state.value.single()
                assertEquals(imported.id, sync.created.single().id)
                assertEquals(listOf(imported.id to "CREATE"), queue.enqueued.value)
                assertEquals(0, auth.notifySessionExpiredCalls)
            }
        }

    @Test
    fun directUpload_success_usesLocalIdWritesBackServerUpdatedAtAndDoesNotEnqueueOrNotify() =
        runTest {
            val auth = FakeAuthRepository(initialAuthState = AuthState.Authenticated(profile = null))
            val transactions = FakeTransactions()
            val queue = RecordingSyncQueue()
            val sync =
                FakeTransactionSyncRepository(
                    create = { request ->
                        TransactionResponse(
                            id = request.id,
                            assetCode = request.assetCode,
                            type = request.type,
                            quantity = request.quantity,
                            price = request.price,
                            amount = request.amount,
                            tradeDate = request.tradeDate,
                            createdAt = 1L,
                            updatedAt = 2L,
                        )
                    },
                )
            withViewModel(auth = auth, transactions = transactions, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertNotNull(vm.uiState.value.result)
                runCurrent()
                val imported = transactions.state.value.single()
                assertEquals(imported.id, sync.created.single().id)
                assertEquals(2L, imported.updatedAt)
                assertEquals(listOf(imported.id to 2L), transactions.updatedAtWrites)
                assertTrue(queue.enqueued.value.isEmpty())
                assertEquals(0, auth.notifySessionExpiredCalls)
            }
        }

    @Test
    fun directUpload_success_clearsExistingQueuedUploadForTheSameId() =
        runTest {
            val auth = FakeAuthRepository(initialAuthState = AuthState.Authenticated(profile = null))
            val queue = RecordingSyncQueue()
            val transactions =
                FakeTransactions(onInserted = { rows -> rows.forEach { queue.seed(it.id, "CREATE") } })
            val sync = FakeTransactionSyncRepository()
            withViewModel(auth = auth, transactions = transactions, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                runCurrent()

                val imported = transactions.state.value.single()
                assertTrue(queue.enqueued.value.isEmpty())
                assertTrue(imported.id in queue.removed.value)
                assertEquals(listOf(imported.id to 2L), transactions.updatedAtWrites)
            }
        }

    @Test
    fun directUpload_success_afterLocalRowRemoved_doesNotWriteBackOrClearQueue() =
        runTest {
            val auth = FakeAuthRepository(initialAuthState = AuthState.Authenticated(profile = null))
            val transactions = FakeTransactions()
            val queue = RecordingSyncQueue()
            val sync =
                FakeTransactionSyncRepository(
                    create = { request ->
                        transactions.state.value = emptyList()
                        queue.seed(request.id, "DELETE")
                        TransactionResponse(
                            id = request.id,
                            assetCode = request.assetCode,
                            type = request.type,
                            quantity = request.quantity,
                            price = request.price,
                            amount = request.amount,
                            tradeDate = request.tradeDate,
                            createdAt = 1L,
                            updatedAt = 2L,
                        )
                    },
                )
            withViewModel(auth = auth, transactions = transactions, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                runCurrent()

                assertTrue(transactions.updatedAtWrites.isEmpty())
                assertTrue(queue.removed.value.isEmpty())
                // The pre-upload CREATE stays alongside the DELETE queued while the row vanished.
                assertEquals(2, queue.enqueued.value.size)
            }
        }

    @Test
    fun directUpload_success_afterAccountClear_removesRemainingRowsWithoutWriteBack() =
        runTest {
            val auth = FakeAuthRepository(initialAuthState = AuthState.Authenticated(profile = null))
            val transactions = FakeTransactions()
            val queue = RecordingSyncQueue()
            val sync =
                FakeTransactionSyncRepository(
                    create = { request ->
                        auth.accountDataGeneration = 1L
                        TransactionResponse(
                            id = request.id,
                            assetCode = request.assetCode,
                            type = request.type,
                            quantity = request.quantity,
                            price = request.price,
                            amount = request.amount,
                            tradeDate = request.tradeDate,
                            createdAt = 1L,
                            updatedAt = 2L,
                        )
                    },
                )
            withViewModel(auth = auth, transactions = transactions, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                runCurrent()

                assertTrue(transactions.state.value.isEmpty())
                assertTrue(transactions.updatedAtWrites.isEmpty())
                assertTrue(queue.enqueued.value.isEmpty())
                assertEquals(1, queue.removed.value.size)
            }
        }

    @Test
    fun directUpload_staleRefresh_doesNotNotifyOrLoseQueuedRow() =
        runTest {
            val auth = FakeAuthRepository(initialAuthState = AuthState.Authenticated(profile = null))
            val queue = RecordingSyncQueue()
            val sync = FakeTransactionSyncRepository(create = { throw StaleSessionRefreshException("old-refresh") })
            withViewModel(auth = auth, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                runCurrent()
                assertEquals(0, auth.notifySessionExpiredCalls)
                assertEquals(1, queue.enqueued.value.size)
            }
        }

    @Test
    fun directUpload_afterAccountDataClear_doesNotRequeue() =
        runTest {
            val auth = FakeAuthRepository(initialAuthState = AuthState.Authenticated(profile = null))
            val transactions = FakeTransactions()
            val queue = RecordingSyncQueue()
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val sync =
                FakeTransactionSyncRepository(
                    create = {
                        started.complete(Unit)
                        release.await()
                        throw Failure.Transport.Network()
                    },
                )
            withViewModel(auth = auth, transactions = transactions, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertTrue(started.isCompleted)

                transactions.state.value = emptyList()
                auth.accountDataGeneration = 1L
                release.complete(Unit)
                runCurrent()

                assertTrue(queue.enqueued.value.isEmpty())
                assertEquals(0, auth.notifySessionExpiredCalls)
            }
        }

    @Test
    fun directUpload_loggedOut_enqueuesWithoutCallingRepository() =
        runTest {
            val auth = FakeAuthRepository(initialAuthState = AuthState.LoggedOut)
            val transactions = FakeTransactions()
            val queue = RecordingSyncQueue()
            val sync = FakeTransactionSyncRepository(create = { error("Logged-out imports must not upload") })
            withViewModel(auth = auth, transactions = transactions, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                runCurrent()

                assertNotNull(vm.uiState.value.result)
                val imported = transactions.state.value.single()
                assertEquals(listOf(imported.id to "CREATE"), queue.enqueued.value)
                assertTrue(sync.created.isEmpty())
                assertEquals(0, auth.notifySessionExpiredCalls)
            }
        }

    @Test
    fun import_landingDuringAccountClear_isRolledBackAndNotUploaded() =
        runTest {
            val auth = FakeAuthRepository(initialAuthState = AuthState.Authenticated(profile = null))
            val transactions = FakeTransactions(write = { auth.accountDataGeneration = 1L })
            val queue = RecordingSyncQueue()
            val sync = FakeTransactionSyncRepository(create = { error("Rolled-back imports must not be uploaded") })
            withViewModel(auth = auth, transactions = transactions, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()

                assertTrue(transactions.state.value.isEmpty())
                assertTrue(queue.enqueued.value.isEmpty())
                assertTrue(sync.created.isEmpty())
                assertTrue(vm.uiState.value.writeError)
            }
        }

    @Test
    fun import_remainingDuringAccountClear_isRemovedInsteadOfUploaded() =
        runTest {
            val auth = FakeAuthRepository(initialAuthState = AuthState.Authenticated(profile = null))
            val transactions = FakeTransactions()
            val queue = RecordingSyncQueue()
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val sync =
                FakeTransactionSyncRepository(
                    create = {
                        started.complete(Unit)
                        release.await()
                        throw Failure.Transport.Network()
                    },
                )
            withViewModel(auth = auth, transactions = transactions, queue = queue, syncRepository = sync) { vm ->
                select(vm)
                vm.onIntent(ImportIntent.ConfirmImport)
                runCurrent()
                assertTrue(started.isCompleted)

                auth.accountDataGeneration = 1L
                release.complete(Unit)
                runCurrent()

                assertTrue(transactions.state.value.isEmpty())
                assertTrue(queue.enqueued.value.isEmpty())
            }
        }

    private suspend fun select(vm: ImportViewModel, content: String = csv(buy)) {
        vm.onIntent(ImportIntent.SelectFile(content, "trades.csv", config))
        vm.uiState.first { !it.isParsing }
        assertNotNull(vm.uiState.value.preview)
    }

    private fun csv(vararg rows: String): String =
        (listOf("Date,Code,Name,Type,Quantity,Price,Amount") + rows).joinToString("\n")

    private suspend fun TestScope.withViewModel(
        transactions: FakeTransactions = FakeTransactions(),
        assets: FakeAssets = FakeAssets(),
        market: FakeMarket = FakeMarket(),
        store: MemoryDataStore = MemoryDataStore(),
        history: ImportRepository = OfflineImportRepository(ImportDataSource(store)),
        auth: FakeAuthRepository = FakeAuthRepository(),
        queue: SyncQueueRepository = NoOpSyncQueue,
        syncRepository: TransactionSyncRepository = FakeTransactionSyncRepository(),
        block: suspend TestScope.(ImportViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm =
            ImportViewModel(
                transactionRepository = transactions,
                syncQueueRepository = queue,
                transactionSyncRepository = syncRepository,
                authRepository = auth,
                getTransactionsWithAssetsOnceUseCase = GetTransactionsWithAssetsOnceUseCase(transactions, assets),
                assetRepository = assets,
                searchAssetsUseCase = SearchAssetsUseCase(market),
                importRepository = history,
                uploadScope = backgroundScope,
            )
        try {
            block(vm)
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private fun asset(code: String, name: String) =
        Asset(
            innerCode = code,
            code = code,
            name = name,
            pinYin = "TEST",
            id = code,
            jys = "SH",
            classify = "",
            marketType = "",
            typeName = "Stock",
            securityType = "",
            market = 1,
            typeUS = "",
            quoteId = code,
            unifiedCode = code,
        )

    private class FakeTransactions(
        private val read: suspend () -> Unit = {},
        private val write: suspend FakeTransactions.() -> Unit = {},
        private val onInserted: suspend (List<Transaction>) -> Unit = {},
    ) : TransactionRepository {
        val state = MutableStateFlow<List<Transaction>>(emptyList())
        val updatedAtWrites = mutableListOf<Pair<String, Long>>()
        var writeCalls = 0

        override fun getTransactions(): Flow<List<Transaction>> = state

        override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> = state

        override suspend fun getAllTransactions(): List<Transaction> {
            read()
            return state.value
        }

        override suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long) = state.value

        override suspend fun getTransactionById(id: String) = state.value.find { it.id == id }

        override suspend fun insertTransaction(transaction: Transaction) = insertTransactions(listOf(transaction))

        override suspend fun insertTransactions(transactions: List<Transaction>) {
            writeCalls++
            write()
            state.value += transactions
            onInserted(transactions)
        }

        override suspend fun deleteTransaction(id: String) = deleteByIds(listOf(id))

        override suspend fun deleteByIds(ids: List<String>) {
            state.value = state.value.filterNot { it.id in ids }
        }

        override suspend fun mergeServerTransactions(transactions: List<Transaction>) = Unit

        override suspend fun updateServerUpdatedAt(id: String, updatedAt: Long) {
            updatedAtWrites += id to updatedAt
            state.value = state.value.map { if (it.id == id) it.copy(updatedAt = updatedAt) else it }
        }
    }

    private class FakeAssets(
        private val search: suspend (String) -> List<Asset> = { emptyList() },
        private val insertAction: suspend (Asset) -> Unit = {},
    ) : AssetRepository {
        override fun getAssets(): Flow<List<Asset>> = MutableStateFlow(emptyList())

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? = null

        override suspend fun searchAssets(keyword: String): List<Asset> = search(keyword)

        override suspend fun insertAssets(assets: List<Asset>) = Unit

        override suspend fun insertAsset(asset: Asset): Unit = insertAction(asset)
    }

    private class FakeMarket(private val searchAction: suspend (String) -> List<Asset> = { emptyList() }) : MarketRepository {
        override suspend fun search(query: String, count: Int) = searchAction(query)

        override suspend fun getQuote(secId: String): StockQuote? = null

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> = emptyList()

        override suspend fun getTrends(secId: String): List<StockTrend> = emptyList()

        override suspend fun getKLines(
            secId: String,
            period: KLinePeriod,
            fqType: FqType,
            startDate: String,
            endDate: String,
        ): List<KLine> = emptyList()
    }

    private class MemoryDataStore : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(GainfulDataProto())
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto {
            val updated = transform(state.value)
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }

    private object NoOpSyncQueue : SyncQueueRepository {
        override suspend fun getAll(): List<SyncQueueItem> = emptyList()

        override suspend fun enqueue(entityType: String, entityId: String, operation: String) = Unit

        override suspend fun remove(id: Int) = Unit

        override suspend fun removeByEntityId(entityType: String, entityId: String) = Unit

        override suspend fun deleteAll() = Unit

        override suspend fun recordRetry(id: Int, retryCount: Int, nextAttemptAt: Long, failedAt: Long?) = Unit

        override suspend fun resetRetries() = Unit
    }

    private class RecordingSyncQueue : SyncQueueRepository {
        private val _enqueued = MutableStateFlow<List<Pair<String, String>>>(emptyList())
        val enqueued: StateFlow<List<Pair<String, String>>> = _enqueued
        private val _removed = MutableStateFlow<List<String>>(emptyList())
        val removed: StateFlow<List<String>> = _removed

        suspend fun seed(entityId: String, operation: String) {
            _enqueued.update { it + (entityId to operation) }
        }

        override suspend fun getAll(): List<SyncQueueItem> = emptyList()

        override suspend fun enqueue(entityType: String, entityId: String, operation: String) {
            _enqueued.update { it + (entityId to operation) }
        }

        override suspend fun remove(id: Int) = Unit

        override suspend fun removeByEntityId(entityType: String, entityId: String) {
            _removed.update { it + entityId }
            _enqueued.update { rows -> rows.filterNot { it.first == entityId } }
        }

        override suspend fun deleteAll() = Unit

        override suspend fun recordRetry(id: Int, retryCount: Int, nextAttemptAt: Long, failedAt: Long?) = Unit

        override suspend fun resetRetries() = Unit
    }

    private class FakeTransactionSyncRepository(
        private val create: suspend (CreateTransactionRequest) -> TransactionResponse = { request ->
            TransactionResponse(
                id = request.id,
                assetCode = request.assetCode,
                assetName = request.assetName,
                type = request.type,
                quantity = request.quantity,
                price = request.price,
                amount = request.amount,
                tradeDate = request.tradeDate,
                createdAt = 1L,
                updatedAt = 2L,
            )
        },
    ) : TransactionSyncRepository {
        val created = mutableListOf<CreateTransactionRequest>()
        val deleted = mutableListOf<String>()

        override suspend fun createTransaction(request: CreateTransactionRequest): TransactionResponse {
            created += request
            return create(request)
        }

        override suspend fun deleteTransaction(id: String) {
            deleted += id
        }
    }
}
