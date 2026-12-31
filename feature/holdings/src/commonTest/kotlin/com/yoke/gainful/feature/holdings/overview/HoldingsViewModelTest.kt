package com.yoke.gainful.feature.holdings.overview

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.model.ClosedPosition
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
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
                assertEquals(150.0, vm.uiState.value.holdingPnl, 1e-9)
                assertEquals(100.0, vm.uiState.value.holdingPnlPct, 1e-9)
                assertEquals(30.0, vm.uiState.value.totalDayPnl, 1e-9)
                assertEquals(30.0 / 270.0 * 100.0, vm.uiState.value.totalDayPnlPct, 1e-9)

                vm.onIntent(HoldingsIntent.SetSort(HoldingsSort.MarketValue))
                runCurrent()
                assertEquals(listOf("B", "A"), vm.uiState.value.holdings.map { it.name })
            }
        }

    @Test
    fun holdingPnlExcludesRealizedGainsFromClosedPositions() =
        runTest {
            val holdings =
                MutableStateFlow(
                    listOf(holding(name = "A", price = 10.0, quantity = 10.0, totalBuys = 50.0)),
                )
            val closed = MutableStateFlow(listOf(closed(name = "B", date = 1L)))
            withViewModel(holdings = holdings, closed = closed) { vm ->
                // A: market value 100, buys 50 -> 50 open gain.
                // B: bought 100, sold 110 -> 10 realised gain.
                assertEquals(50.0, vm.uiState.value.holdingPnl, 1e-9)
                assertEquals(100.0, vm.uiState.value.holdingPnlPct, 1e-9)
            }
        }

    @Test
    fun fullyClosedPortfolioHasNoHoldingPnlAndExcludesItFromDailyPnl() =
        runTest {
            val holdings = MutableStateFlow(emptyList<HoldingDisplay>())
            val closed = MutableStateFlow(listOf(closed(name = "B", date = 1L).copy(totalDividends = 5.0)))
            withViewModel(holdings = holdings, closed = closed) { vm ->
                assertEquals(0.0, vm.uiState.value.totalValue, 1e-9)
                assertEquals(0.0, vm.uiState.value.holdingPnl, 1e-9)
                assertEquals(0.0, vm.uiState.value.holdingPnlPct, 1e-9)
                assertEquals(0.0, vm.uiState.value.totalDayPnl, 1e-9)
                assertEquals(0.0, vm.uiState.value.totalDayPnlPct, 1e-9)
            }
        }

    @Test
    fun dividendOnlyPortfolioHasNoHoldingPnlWithoutDisplayPositions() =
        runTest {
            withViewModel(holdings = MutableStateFlow(emptyList())) { vm ->
                assertTrue(vm.uiState.value.holdings.isEmpty())
                assertTrue(vm.uiState.value.closedPositions.isEmpty())
                assertEquals(0.0, vm.uiState.value.holdingPnl, 1e-9)
                assertEquals(0.0, vm.uiState.value.holdingPnlPct, 1e-9)
                assertEquals(0.0, vm.uiState.value.totalDayPnl, 1e-9)
            }
        }

    @Test
    fun holdingPnlIncludesDividendsFromOpenHoldings() =
        runTest {
            val holdings =
                MutableStateFlow(
                    listOf(holding("A", 10.0, 10.0, totalBuys = 100.0).copy(totalDividends = 25.0)),
                )
            withViewModel(holdings = holdings) { vm ->
                assertEquals(25.0, vm.uiState.value.holdingPnl, 1e-9)
                assertEquals(25.0, vm.uiState.value.holdingPnlPct, 1e-9)
            }
        }

    @Test
    fun staleClosedDisplayRowsDoNotChangeHoldingPnl() =
        runTest {
            val holdings =
                MutableStateFlow(listOf(holding("A", 10.0, 10.0, totalBuys = 200.0).copy(totalSells = 110.0)))
            val closed = MutableStateFlow(listOf(closed("A", 1L)))
            withViewModel(holdings = holdings, closed = closed) { vm ->
                assertEquals(10.0, vm.uiState.value.holdingPnl, 1e-9)
                assertEquals(5.0, vm.uiState.value.holdingPnlPct, 1e-9)
                closed.value = emptyList()
                runCurrent()
                assertEquals(10.0, vm.uiState.value.holdingPnl, 1e-9)
                assertEquals(5.0, vm.uiState.value.holdingPnlPct, 1e-9)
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

    private suspend fun TestScope.withViewModel(
        holdings: MutableStateFlow<List<HoldingDisplay>>,
        closed: MutableStateFlow<List<ClosedPosition>> = MutableStateFlow(emptyList()),
        transactions: MutableStateFlow<List<Transaction>> = MutableStateFlow(emptyList()),
        transactionsByAsset: (String) -> Flow<List<Transaction>> = { transactions },
        block: suspend TestScope.(HoldingsViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm =
            HoldingsViewModel(
                getHoldings = { holdings },
                getClosed = { closed },
                getTransactionsByAsset = transactionsByAsset,
            )
        backgroundScope.launch { vm.uiState.collect() }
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
