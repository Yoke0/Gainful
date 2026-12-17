package com.yoke.gainful.feature.holdings.overview

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.feature.holdings.FixedTimeMonitor
import com.yoke.gainful.model.ClosedPosition
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HoldingsViewModelTest {
    @Test
    fun computesTotalsAndSupportsSort() =
        runTest {
            val holdings =
                MutableStateFlow(
                    listOf(
                        holding(name = "A", price = 10.0, quantity = 10.0, changeAmount = 1.0, totalBuys = 50.0),
                        holding(name = "B", price = 20.0, quantity = 10.0, changeAmount = 2.0, totalBuys = 100.0),
                    ),
                )
            withViewModel(holdings = holdings) { vm ->
                assertEquals(listOf("A", "B"), vm.uiState.value.holdings.map { it.name })
                assertEquals(300.0, vm.uiState.value.totalValue, 1e-9)
                assertEquals(150.0, vm.uiState.value.totalPnl, 1e-9)
                assertEquals(100.0, vm.uiState.value.totalPnlPct, 1e-9)
                assertEquals(30.0, vm.uiState.value.totalDayPnl, 1e-9)
                assertEquals(30.0 / 270.0 * 100.0, vm.uiState.value.totalDayPnlPct, 1e-9)

                vm.onIntent(HoldingsIntent.SetSort(HoldingsSort.MarketValue))
                runCurrent()
                assertEquals(listOf("B", "A"), vm.uiState.value.holdings.map { it.name })
            }
        }

    @Test
    fun cumulativePnlIncludesRealizedGainsFromClosedPositions() =
        runTest {
            val holdings =
                MutableStateFlow(
                    listOf(holding(name = "A", price = 10.0, quantity = 10.0, totalBuys = 100.0)),
                )
            val closed = MutableStateFlow(listOf(closed(name = "B", date = 1L)))
            withViewModel(holdings = holdings, closed = closed) { vm ->
                // A: market value 100, buys 100 -> 0 open gain.
                // B: bought 100, sold 110 -> 10 realised gain.
                assertEquals(10.0, vm.uiState.value.totalPnl, 1e-9)
                assertEquals(5.0, vm.uiState.value.totalPnlPct, 1e-9)
            }
        }

    @Test
    fun fullyClosedPortfolioPreservesHistoricalPnlAndExcludesItFromDailyPnl() =
        runTest {
            val holdings = MutableStateFlow(emptyList<HoldingDisplay>())
            val closed = MutableStateFlow(listOf(closed(name = "B", date = 1L).copy(totalDividends = 5.0)))
            withViewModel(holdings = holdings, closed = closed) { vm ->
                assertEquals(0.0, vm.uiState.value.totalValue, 1e-9)
                assertEquals(15.0, vm.uiState.value.totalPnl, 1e-9)
                assertEquals(15.0, vm.uiState.value.totalPnlPct, 1e-9)
                assertEquals(0.0, vm.uiState.value.totalDayPnl, 1e-9)
                assertEquals(0.0, vm.uiState.value.totalDayPnlPct, 1e-9)
            }
        }

    @Test
    fun dividendOnlyPortfolioPreservesCashFlowGainWithoutDisplayPositions() =
        runTest {
            val portfolioTransactions = MutableStateFlow(cashFlows("dividend-only", 0.0, 0.0, 25.0))
            withViewModel(holdings = MutableStateFlow(emptyList()), portfolioTransactions = portfolioTransactions) { vm ->
                assertTrue(vm.uiState.value.holdings.isEmpty())
                assertTrue(vm.uiState.value.closedPositions.isEmpty())
                assertEquals(25.0, vm.uiState.value.totalPnl, 1e-9)
                assertEquals(0.0, vm.uiState.value.totalPnlPct, 1e-9)
                assertEquals(0.0, vm.uiState.value.totalDayPnl, 1e-9)
            }
        }

    @Test
    fun dividendOnlyCashFlowsUpdateCumulativeGainIndependentlyOfDisplayLists() =
        runTest {
            val holdings = MutableStateFlow(listOf(holding("A", 10.0, 10.0, totalBuys = 100.0)))
            val portfolioTransactions = MutableStateFlow(cashFlows("A", 100.0, 0.0, 0.0))
            withViewModel(holdings = holdings, portfolioTransactions = portfolioTransactions) { vm ->
                assertEquals(0.0, vm.uiState.value.totalPnl, 1e-9)
                portfolioTransactions.value = portfolioTransactions.value + cashFlows("dividend-only", 0.0, 0.0, 25.0)
                runCurrent()
                assertEquals(25.0, vm.uiState.value.totalPnl, 1e-9)
                assertEquals(25.0, vm.uiState.value.totalPnlPct, 1e-9)
            }
        }

    @Test
    fun staleClosedDisplayRowsDoNotDuplicateReopenedAssetCashFlows() =
        runTest {
            val holdings =
                MutableStateFlow(listOf(holding("A", 10.0, 10.0, totalBuys = 200.0).copy(totalSells = 110.0)))
            val closed = MutableStateFlow(listOf(closed("A", 1L)))
            val portfolioTransactions = MutableStateFlow(cashFlows("A", 200.0, 110.0, 0.0))
            withViewModel(holdings = holdings, closed = closed, portfolioTransactions = portfolioTransactions) { vm ->
                assertEquals(10.0, vm.uiState.value.totalPnl, 1e-9)
                assertEquals(5.0, vm.uiState.value.totalPnlPct, 1e-9)
                closed.value = emptyList()
                runCurrent()
                assertEquals(10.0, vm.uiState.value.totalPnl, 1e-9)
                assertEquals(5.0, vm.uiState.value.totalPnlPct, 1e-9)
            }
        }

    @Test
    fun openingDetailLoadsTransactionsAndDismissClearsThem() =
        runTest {
            val holdings = MutableStateFlow(listOf(holding(name = "A", price = 10.0, quantity = 10.0)))
            val transactions = MutableStateFlow(listOf(trade(id = "t1", assetId = "A")))
            withViewModel(holdings = holdings, transactions = transactions) { vm ->
                vm.onIntent(HoldingsIntent.OpenHoldingDetail("A"))
                runCurrent()

                val selection = assertIs<SelectedDetail.Holding>(vm.uiState.value.selectedDetail)
                assertEquals("A", selection.assetId)
                assertEquals(listOf("t1"), vm.uiState.value.detailTransactions.map { it.id })

                vm.onIntent(HoldingsIntent.DismissDetail)
                runCurrent()
                assertNull(vm.uiState.value.selectedDetail)
                assertTrue(vm.uiState.value.detailTransactions.isEmpty())
            }
        }

    @Test
    fun switchingDetailClearsPreviousAssetTransactionsBeforeNewDataArrives() =
        runTest {
            val holdings =
                MutableStateFlow(
                    listOf(holding(name = "A", price = 10.0, quantity = 10.0), holding(name = "B", price = 20.0, quantity = 10.0)),
                )
            val pending = MutableSharedFlow<List<Transaction>>()
            withViewModel(
                holdings = holdings,
                transactionsByAsset = { assetId ->
                    if (assetId == "A") MutableStateFlow(listOf(trade(id = "a1", assetId = "A"))) else pending
                },
            ) { vm ->
                vm.onIntent(HoldingsIntent.OpenHoldingDetail("A"))
                runCurrent()
                assertEquals(listOf("a1"), vm.uiState.value.detailTransactions.map { it.id })

                vm.onIntent(HoldingsIntent.OpenHoldingDetail("B"))
                runCurrent()
                assertEquals("B", vm.uiState.value.selectedDetail?.assetId)
                assertTrue(vm.uiState.value.detailTransactions.isEmpty())

                pending.emit(listOf(trade(id = "b1", assetId = "B")))
                runCurrent()
                assertEquals(listOf("b1"), vm.uiState.value.detailTransactions.map { it.id })
            }
        }

    @Test
    fun closedPositionsAreSortedByLastSellDateDescending() =
        runTest {
            val closed =
                MutableStateFlow(
                    listOf(
                        closed(name = "old", date = 1L),
                        closed(name = "new", date = 2L),
                    ),
                )
            withViewModel(holdings = MutableStateFlow(emptyList()), closed = closed) { vm ->
                assertEquals(listOf("new", "old"), vm.uiState.value.closedPositions.map { it.name })
            }
        }

    @Test
    fun refreshEmitsSuccessAndFailure() =
        runTest {
            val holdings = MutableStateFlow(listOf(holding(name = "A", price = 10.0, quantity = 10.0)))
            val events = mutableListOf<HoldingsEvent>()

            withViewModel(
                holdings = holdings,
                refresh = { 1 },
                events = events,
            ) { vm ->
                vm.onIntent(HoldingsIntent.Refresh)
                runCurrent()
                assertEquals(listOf<HoldingsEvent>(HoldingsEvent.Refreshed), events)
                assertEquals(false, vm.uiState.value.isRefreshing)
            }

            events.clear()
            withViewModel(
                holdings = holdings,
                refresh = { 0 },
                events = events,
            ) { vm ->
                vm.onIntent(HoldingsIntent.Refresh)
                runCurrent()
                assertEquals(listOf<HoldingsEvent>(HoldingsEvent.RefreshFailed), events)
            }
        }

    @Test
    fun refreshDeduplicatesHoldingAndClosedQuoteIdsAndIgnoresBlankIds() =
        runTest {
            val holdings = MutableStateFlow(listOf(holding(name = "A", price = 10.0, quantity = 10.0)))
            val closed =
                MutableStateFlow(
                    listOf(
                        closed(name = "shared", date = 3L).copy(quoteId = "q-A"),
                        closed(name = "unique", date = 2L).copy(quoteId = "q-B"),
                        closed(name = "missing", date = 1L),
                    ),
                )
            var requestedIds = emptyList<String>()
            withViewModel(
                holdings = holdings,
                closed = closed,
                refresh = { quoteIds ->
                    requestedIds = quoteIds
                    2
                },
            ) { vm ->
                vm.onIntent(HoldingsIntent.Refresh)
                runCurrent()
                assertEquals(listOf("q-A", "q-B"), requestedIds)
            }
        }

    @Test
    fun cancelledRefreshResetsRefreshingWithoutEmittingFailure() =
        runTest {
            val holdings = MutableStateFlow(listOf(holding(name = "A", price = 10.0, quantity = 10.0)))
            val events = mutableListOf<HoldingsEvent>()
            withViewModel(
                holdings = holdings,
                refresh = { throw CancellationException("cancelled") },
                events = events,
            ) { vm ->
                vm.onIntent(HoldingsIntent.Refresh)
                runCurrent()
                assertEquals(false, vm.uiState.value.isRefreshing)
                assertTrue(events.isEmpty())
            }
        }

    @Test
    fun refreshDoesNotRunTwiceWhileInFlight() =
        runTest {
            val holdings = MutableStateFlow(listOf(holding(name = "A", price = 10.0, quantity = 10.0)))
            val gate = CompletableDeferred<Unit>()
            var calls = 0
            val events = mutableListOf<HoldingsEvent>()

            withViewModel(
                holdings = holdings,
                refresh = {
                    calls += 1
                    gate.await()
                    1
                },
                events = events,
            ) { vm ->
                vm.onIntent(HoldingsIntent.Refresh)
                vm.onIntent(HoldingsIntent.Refresh)
                runCurrent()
                assertEquals(1, calls)
                vm.onIntent(HoldingsIntent.Refresh)
                runCurrent()
                assertEquals(1, calls)

                gate.complete(Unit)
                runCurrent()
                assertEquals(1, calls)
                assertEquals(listOf<HoldingsEvent>(HoldingsEvent.Refreshed), events)
            }
        }

    private suspend fun TestScope.withViewModel(
        holdings: MutableStateFlow<List<HoldingDisplay>>,
        closed: MutableStateFlow<List<ClosedPosition>> = MutableStateFlow(emptyList()),
        transactions: MutableStateFlow<List<Transaction>> = MutableStateFlow(emptyList()),
        transactionsByAsset: (String) -> Flow<List<Transaction>> = { transactions },
        portfolioTransactions: Flow<List<Transaction>> =
            combine(holdings, closed) { open, historical ->
                open.flatMap { cashFlows(it.assetId, it.totalBuys, it.totalSells, it.totalDividends) } +
                    historical.flatMap { cashFlows(it.assetId, it.totalBuys, it.totalSells, it.totalDividends) }
            },
        refresh: suspend (List<String>) -> Int = { 1 },
        events: MutableList<HoldingsEvent> = mutableListOf(),
        block: suspend TestScope.(HoldingsViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm =
            HoldingsViewModel(
                getHoldings = { holdings },
                getClosed = { closed },
                getTransactions = { portfolioTransactions },
                getTransactionsByAsset = transactionsByAsset,
                refreshQuotes = refresh,
                timeMonitor = FixedTimeMonitor(),
            )
        backgroundScope.launch { vm.uiState.collect() }
        backgroundScope.launch { vm.refreshEvents.collect { events += it } }
        try {
            runCurrent()
            block(vm)
        } finally {
            vm.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private fun holding(
        name: String,
        price: Double,
        quantity: Double,
        changeAmount: Double = 0.0,
        totalBuys: Double = 0.0,
    ) = HoldingDisplay(
        id = name,
        assetId = name,
        code = name,
        name = name,
        pinYin = name.lowercase(),
        quantity = quantity,
        averageCost = price,
        currentPrice = price,
        preClose = price,
        changePercent = if (price > 0) changeAmount / price * 100.0 else 0.0,
        changeAmount = changeAmount,
        totalBuys = totalBuys,
        quoteId = "q-$name",
    )

    private fun closed(
        name: String,
        date: Long,
    ) = ClosedPosition(
        assetId = name,
        code = name,
        name = name,
        lastSellPrice = 10.0,
        lastSellDate = date,
        totalBuys = 100.0,
        totalSells = 110.0,
        totalDividends = 0.0,
        quantity = 10.0,
    )

    private fun cashFlows(assetId: String, buys: Double, sells: Double, dividends: Double): List<Transaction> =
        listOf(
            TransactionType.BUY to buys,
            TransactionType.SELL to sells,
            TransactionType.DIVIDEND to dividends,
        ).filter { (_, amount) -> amount != 0.0 }
            .map { (type, amount) -> trade(id = "$assetId-$type", assetId = assetId).copy(type = type, amount = amount) }

    private fun trade(
        id: String,
        assetId: String,
    ) = Transaction(
        id = id,
        assetId = assetId,
        type = TransactionType.BUY,
        quantity = 10.0,
        price = 10.0,
        amount = 100.0,
        tradeDate = 1L,
        timestamp = 1L,
    )
}
