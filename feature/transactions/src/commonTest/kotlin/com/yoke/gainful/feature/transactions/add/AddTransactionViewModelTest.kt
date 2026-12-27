package com.yoke.gainful.feature.transactions.add

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.SnackbarEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class AddTransactionViewModelTest {
    @Test
    fun repeatedSave_waitsForAssetInsertionAndPersistsOnlyOnce() =
        runTest {
            val insertion = CompletableDeferred<Unit>()
            val saving = CompletableDeferred<Unit>()
            val transactions = mutableListOf<Transaction>()
            var insertions = 0
            withViewModel(insert = {
                insertions++
                insertion.await()
            }, add = {
                transactions += it
                saving.await()
            }) { vm ->
                validBuy(vm)
                runCurrent()
                assertEquals(0, insertions)
                vm.onIntent(AddTransactionIntent.SaveTransaction)
                vm.onIntent(AddTransactionIntent.SaveTransaction)
                assertTrue(vm.uiState.value.isSaving)
                assertFalse(vm.uiState.value.canSave)
                runCurrent()
                assertEquals(1, insertions)
                assertTrue(transactions.isEmpty())
                insertion.complete(Unit)
                runCurrent()
                assertEquals(1, transactions.size)
                assertFalse(vm.uiState.value.saveSuccess)
                vm.onIntent(AddTransactionIntent.SaveTransaction)
                saving.complete(Unit)
                runCurrent()
                assertTrue(vm.uiState.value.saveSuccess)
                assertFalse(vm.uiState.value.isSaving)
                vm.onIntent(AddTransactionIntent.SaveTransaction)
                runCurrent()
                assertEquals(1, transactions.size)
            }
        }

    @Test
    fun holdingSelection_doesNotOverwriteStoredAssetMetadata() =
        runTest {
            val holding = holding()
            var insertions = 0
            val transactions = mutableListOf<Transaction>()
            withViewModel(holdings = { MutableStateFlow(listOf(holding)) }, insert = { insertions++ }, add = { transactions += it }) { vm ->
                runCurrent()
                vm.onIntent(AddTransactionIntent.SelectType(TransactionType.DIVIDEND))
                vm.onIntent(AddTransactionIntent.SelectAssetFromHolding(holding))
                vm.onIntent(AddTransactionIntent.AmountChanged("25"))
                vm.onIntent(AddTransactionIntent.SaveTransaction)
                runCurrent()
                assertEquals(0, insertions)
                assertEquals(1, transactions.size)
                assertEquals(holding.assetId, transactions.single().assetId)
                assertEquals(0.0, transactions.single().price)
                assertEquals(0.0, transactions.single().quantity)
                assertEquals(0L, transactions.single().updatedAt)
            }
        }

    @Test
    fun failedInsertion_reportsFailureAndAllowsRetryWithoutSaving() =
        runTest {
            val events = mutableListOf<SnackbarEvent>()
            var saves = 0
            withViewModel(insert = { error("insert failed") }, add = { saves++ }) { vm ->
                backgroundScope.launch { vm.events.collect { events += it } }
                validBuy(vm)
                vm.onIntent(AddTransactionIntent.SaveTransaction)
                runCurrent()
                assertEquals(0, saves)
                assertEquals(1, events.size)
                assertTrue(events.single() is SnackbarEvent.Error)
                assertFalse(vm.uiState.value.saveSuccess)
                assertFalse(vm.uiState.value.isSaving)
                assertTrue(vm.uiState.value.canSave)
            }
        }

    @Test
    fun cancelledSave_emitsNoFailureOrSuccessAndReleasesGuard() =
        runTest {
            val events = mutableListOf<SnackbarEvent>()
            withViewModel(add = { throw CancellationException("cancelled") }) { vm ->
                backgroundScope.launch { vm.events.collect { events += it } }
                validBuy(vm)
                vm.onIntent(AddTransactionIntent.SaveTransaction)
                runCurrent()
                assertTrue(events.isEmpty())
                assertFalse(vm.uiState.value.saveSuccess)
                assertFalse(vm.uiState.value.isSaving)
            }
        }

    @Test
    fun changedQuery_cancelsInFlightSearchBeforeNextDebounce() =
        runTest {
            val oldRequest = CompletableDeferred<Unit>()
            val queries = mutableListOf<String>()
            var oldCancelled = false
            withViewModel(search = { query ->
                queries += query
                if (query == "old") {
                    try {
                        oldRequest.await()
                    } finally {
                        oldCancelled = true
                    }
                }
                listOf(asset(query))
            }) { vm ->
                vm.onIntent(AddTransactionIntent.OpenSearch)
                vm.onIntent(AddTransactionIntent.SearchQueryChanged("old"))
                runCurrent()
                advanceTimeBy(300.milliseconds)
                runCurrent()
                assertEquals(listOf("old"), queries)
                vm.onIntent(AddTransactionIntent.SearchQueryChanged("new"))
                runCurrent()
                assertTrue(oldCancelled)
                advanceTimeBy(300.milliseconds)
                runCurrent()
                assertEquals(listOf("old", "new"), queries)
                assertEquals(listOf("new"), vm.uiState.value.suggestions.map { it.code })
            }
        }

    @Test
    fun changedQuery_clearsClickableOldSuggestionsImmediately() =
        runTest {
            withViewModel(search = { listOf(asset(it)) }) { vm ->
                vm.onIntent(AddTransactionIntent.OpenSearch)
                vm.onIntent(AddTransactionIntent.SearchQueryChanged("old"))
                runCurrent()
                advanceTimeBy(300.milliseconds)
                runCurrent()
                assertEquals(1, vm.uiState.value.suggestions.size)
                vm.onIntent(AddTransactionIntent.SearchQueryChanged("new"))
                assertTrue(vm.uiState.value.suggestions.isEmpty())
                runCurrent()
                vm.onIntent(AddTransactionIntent.CloseSearch)
                advanceTimeBy(300.milliseconds)
                runCurrent()
                assertTrue(vm.uiState.value.suggestions.isEmpty())
            }
        }

    @Test
    fun invalidNumbers_neverReachPersistence() =
        runTest {
            var saves = 0
            var insertions = 0
            withViewModel(add = { saves++ }, insert = { insertions++ }) { vm ->
                validBuy(vm)
                vm.onIntent(AddTransactionIntent.AmountChanged("NaN"))
                vm.onIntent(AddTransactionIntent.SaveTransaction)
                runCurrent()
                assertEquals(0, saves)
                assertEquals(0, insertions)
            }
        }

    @Test
    fun closingPicker_cancelsInFlightRequestWithoutError() =
        runTest {
            val request = CompletableDeferred<Unit>()
            var cancelled = false
            val events = mutableListOf<SnackbarEvent>()
            withViewModel(search = {
                try {
                    request.await()
                } finally {
                    cancelled = true
                }
                listOf(asset())
            }) { vm ->
                backgroundScope.launch { vm.events.collect { events += it } }
                vm.onIntent(AddTransactionIntent.OpenSearch)
                vm.onIntent(AddTransactionIntent.SearchQueryChanged("BYD"))
                runCurrent()
                advanceTimeBy(300.milliseconds)
                runCurrent()
                vm.onIntent(AddTransactionIntent.CloseSearch)
                runCurrent()
                assertTrue(cancelled)
                assertTrue(events.isEmpty())
                assertTrue(vm.uiState.value.suggestions.isEmpty())
            }
        }

    @Test
    fun switchingToHoldingOnlyTypes_clearsSameTickerWithDifferentCanonicalId() =
        runTest {
            var saves = 0
            withViewModel(holdings = { MutableStateFlow(listOf(holding())) }, add = { saves++ }) { vm ->
                runCurrent()
                for (type in listOf(TransactionType.SELL, TransactionType.DIVIDEND)) {
                    vm.onIntent(AddTransactionIntent.SelectType(TransactionType.BUY))
                    validBuy(vm)
                    vm.onIntent(AddTransactionIntent.SelectAsset(asset().copy(unifiedCode = "different-market-id")))
                    vm.onIntent(AddTransactionIntent.SelectType(type))
                    assertNull(vm.uiState.value.selectedAsset)
                    assertNull(vm.uiState.value.selectedHolding)
                    assertFalse(vm.uiState.value.canSave)
                    vm.onIntent(AddTransactionIntent.SaveTransaction)
                    runCurrent()
                }
                assertEquals(0, saves)
            }
        }

    @Test
    fun repeatedSearchQuery_preservesResultsWithoutAnotherRequest() =
        runTest {
            var searches = 0
            withViewModel(search = {
                searches++
                listOf(asset(it))
            }) { vm ->
                vm.onIntent(AddTransactionIntent.OpenSearch)
                vm.onIntent(AddTransactionIntent.SearchQueryChanged("BYD"))
                runCurrent()
                advanceTimeBy(300.milliseconds)
                runCurrent()
                val results = vm.uiState.value.suggestions
                assertEquals(1, results.size)
                vm.onIntent(AddTransactionIntent.SearchQueryChanged("BYD"))
                assertEquals(results, vm.uiState.value.suggestions)
                advanceTimeBy(300.milliseconds)
                runCurrent()
                assertEquals(1, searches)
                assertEquals(results, vm.uiState.value.suggestions)
            }
        }

    @Test
    fun sameCanonicalIdDifferentQuoteMarket_isFilteredAndBlockedOnTypeSwitch() =
        runTest {
            val bank = asset("000001").copy(quoteId = "0.000001")
            val index = bank.copy(name = "Index", quoteId = "1.000001")
            val fund = bank.copy(name = "Fund", quoteId = "150.000001")
            val position = holding().copy(assetId = "000001", code = "000001", quoteId = bank.quoteId)
            var saves = 0
            withViewModel(
                search = { listOf(bank, index, fund) },
                holdings = { MutableStateFlow(listOf(position)) },
                add = { saves++ },
            ) { vm ->
                runCurrent()
                vm.onIntent(AddTransactionIntent.OpenSearch)
                vm.onIntent(AddTransactionIntent.SearchQueryChanged("000001"))
                runCurrent()
                advanceTimeBy(300.milliseconds)
                runCurrent()
                assertEquals(listOf(bank), vm.uiState.value.suggestions)
                for (type in listOf(TransactionType.SELL, TransactionType.DIVIDEND)) {
                    vm.onIntent(AddTransactionIntent.SelectType(TransactionType.BUY))
                    validBuy(vm)
                    vm.onIntent(AddTransactionIntent.SelectAsset(index))
                    assertFalse(vm.uiState.value.canSave)
                    vm.onIntent(AddTransactionIntent.SelectType(type))
                    assertNull(vm.uiState.value.selectedAsset)
                    assertFalse(vm.uiState.value.canSave)
                    vm.onIntent(AddTransactionIntent.SaveTransaction)
                    runCurrent()
                }
                assertEquals(0, saves)
                vm.onIntent(AddTransactionIntent.SelectAssetFromHolding(position))
                assertEquals(bank.quoteId, vm.uiState.value.selectedAsset?.quoteId)
                assertEquals(position, vm.uiState.value.selectedHolding)
            }
        }

    private fun validBuy(vm: AddTransactionViewModel) {
        vm.onIntent(AddTransactionIntent.SelectAsset(asset()))
        vm.onIntent(AddTransactionIntent.AmountChanged("100"))
        vm.onIntent(AddTransactionIntent.PriceChanged("10"))
        vm.onIntent(AddTransactionIntent.QuantityChanged("10"))
    }

    private suspend fun TestScope.withViewModel(
        search: suspend (String) -> List<Asset> = { emptyList() },
        add: suspend (Transaction) -> Unit = {},
        holdings: () -> Flow<List<HoldingDisplay>> = { MutableStateFlow(emptyList()) },
        insert: suspend (Asset) -> Unit = {},
        block: suspend TestScope.(AddTransactionViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = AddTransactionViewModel(searchAssets = search, addTransaction = add, getHoldings = holdings, insertAsset = insert)
        try {
            block(vm)
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private fun asset(code: String = "002594") =
        Asset(
            innerCode = code,
            code = code,
            name = "BYD",
            pinYin = "BYD",
            id = code,
            jys = "",
            classify = "",
            marketType = "",
            typeName = "A股",
            securityType = "",
            market = 0,
            typeUS = "",
            quoteId = "0.$code",
            unifiedCode = code,
        )

    private fun holding() =
        HoldingDisplay(
            id = "002594",
            assetId = "002594",
            code = "002594",
            name = "BYD",
            pinYin = "BYD",
            quantity = 200.0,
            averageCost = 0.0,
            currentPrice = 0.0,
            preClose = 0.0,
            changePercent = 0.0,
            changeAmount = 0.0,
        )
}
