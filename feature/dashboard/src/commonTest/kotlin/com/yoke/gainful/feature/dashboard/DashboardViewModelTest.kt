package com.yoke.gainful.feature.dashboard

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.data.repository.KLineCacheRepository
import com.yoke.gainful.data.repository.PnlCacheRepository
import com.yoke.gainful.domain.usecase.dashboard.GetPnlDataUseCase
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {
    @Test
    fun quoteUpdatesPreserveOpenDetailAndSelectedPeriod() =
        runTest {
            val holdings = MutableStateFlow(emptyList<HoldingDisplay>())
            withViewModel(holdings = holdings) { vm ->
                vm.onIntent(cell(2))
                runCurrent()
                assertEquals(LocalDate(2026, 11, 2), vm.uiState.value.selectedPnlDate)
                holdings.value = listOf(holding())
                runCurrent()
                assertEquals(LocalDate(2026, 11, 2), vm.uiState.value.selectedPnlDate)
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.WEEK))
                runCurrent()
                holdings.value = listOf(holding().copy(currentPrice = 12.0))
                runCurrent()
                assertEquals(PnlPeriodType.WEEK, vm.uiState.value.selectedPnlPeriod)
                assertEquals(PnlPeriodType.WEEK, vm.uiState.value.pnlData?.period?.type)
            }
        }

    @Test
    fun latestPeriodRequestWinsAndRapidNavigationUsesLatestMonth() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            var calls = 0
            withViewModel(readPnl = {
                calls++
                if (calls == 2) gate.await()
                emptyMap()
            }) { vm ->
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.WEEK))
                runCurrent()
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.MONTH))
                runCurrent()
                gate.complete(Unit)
                runCurrent()
                assertEquals(PnlPeriodType.MONTH, vm.uiState.value.selectedPnlPeriod)
                assertEquals(PnlPeriodType.MONTH, vm.uiState.value.pnlData?.period?.type)
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.DAY))
                runCurrent()
                vm.onIntent(DashboardIntent.NavigatePnlPeriod(-1))
                vm.onIntent(DashboardIntent.NavigatePnlPeriod(-1))
                runCurrent()
                assertEquals(10, vm.uiState.value.pnlMonth)
                assertEquals(10, vm.uiState.value.pnlData?.period?.month)
            }
        }

    @Test
    fun dismissCancelsPendingDetail() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            var shouldWait = false
            withViewModel(readKlines = {
                if (shouldWait) gate.await()
                emptyList()
            }) { vm ->
                shouldWait = true
                vm.onIntent(cell(2))
                runCurrent()
                vm.onIntent(DashboardIntent.DismissPnlDetail)
                gate.complete(Unit)
                runCurrent()
                assertNull(vm.uiState.value.selectedPnlDate)
            }
        }

    @Test
    fun refreshDeduplicatesAndResetsCountdownAfterCompletion() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            var refreshes = 0
            withViewModel(refresh = {
                refreshes++
                gate.await()
            }) { vm ->
                vm.onIntent(DashboardIntent.Refresh)
                vm.onIntent(DashboardIntent.Refresh)
                runCurrent()
                assertEquals(1, refreshes)
                assertTrue(vm.isRefreshing.value)
                assertEquals(0, vm.countdown.value)
                advanceTimeBy(60_000)
                runCurrent()
                assertEquals(1, refreshes)
                gate.complete(Unit)
                runCurrent()
                assertFalse(vm.isRefreshing.value)
                assertEquals(180, vm.countdown.value)
            }
        }

    @Test
    fun portfolioObserverRecoversAfterTransientFailure() =
        runTest {
            var attempts = 0
            withViewModel(getHoldings = {
                flow {
                    attempts++
                    if (attempts == 1) error("temporary repository failure")
                    emit(listOf(holding()))
                }
            }) { vm ->
                assertEquals(1, attempts)
                advanceTimeBy(1000)
                runCurrent()
                assertEquals(2, attempts)
                assertEquals(1, vm.uiState.value.holdings.size)
                assertFalse(vm.uiState.value.isLoading)
            }
        }

    @Test
    fun changingRefreshIntervalRestartsTimer() =
        runTest {
            val minutes = MutableStateFlow(3)
            withViewModel(minutes = minutes) { vm ->
                assertEquals(180, vm.countdown.value)
                advanceTimeBy(10_000)
                runCurrent()
                assertEquals(170, vm.countdown.value)
                minutes.value = 1
                runCurrent()
                assertEquals(60, vm.countdown.value)
            }
        }

    @Test
    fun failedRefreshClearsBusyStateAndRestartsTimer() =
        runTest {
            withViewModel(refresh = { error("quote failure") }) { vm ->
                vm.onIntent(DashboardIntent.Refresh)
                runCurrent()
                assertFalse(vm.isRefreshing.value)
                assertEquals(180, vm.countdown.value)
            }
        }

    @Test
    fun monthNavigationCannotMoveIntoFutureYear() =
        runTest {
            withViewModel { vm ->
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.MONTH))
                vm.onIntent(DashboardIntent.NavigatePnlPeriod(1))
                runCurrent()
                assertEquals(2026, vm.uiState.value.pnlYear)
            }
        }

    private suspend fun TestScope.withViewModel(
        holdings: MutableStateFlow<List<HoldingDisplay>> = MutableStateFlow(emptyList()),
        getHoldings: () -> Flow<List<HoldingDisplay>> = { holdings },
        readPnl: suspend () -> Map<String, Double> = { emptyMap() },
        readKlines: suspend () -> List<KLine> = { emptyList() },
        refresh: suspend () -> Unit = {},
        minutes: MutableStateFlow<Int> = MutableStateFlow(3),
        block: suspend TestScope.(DashboardViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val pnlRepository =
            object : PnlCacheRepository {
                override suspend fun getDailyPnl(startDate: String, endDate: String) = readPnl()

                override suspend fun saveDailyPnl(dailyPnl: Map<String, Double>) = Unit

                override suspend fun clear() = Unit
            }
        val klineRepository =
            object : KLineCacheRepository {
                override suspend fun getByAssetId(assetId: String) = readKlines()

                override suspend fun getByAssetIdAndDate(assetId: String, date: String): KLine? = null

                override suspend fun insertAll(assetId: String, klines: List<KLine>) = Unit

                override suspend fun deleteByAssetId(assetId: String) = Unit
            }
        val vm =
            DashboardViewModel(
                getHoldings = getHoldings,
                getTransactions = { flowOf(listOf(transaction())) },
                getPnlDataUseCase = GetPnlDataUseCase(pnlRepository, klineRepository, today = { LocalDate(2026, 12, 10) }),
                getAssets = { flowOf(emptyList()) },
                refreshQuotes = refresh,
                refreshMinutes = minutes,
                syncWidget = {},
                today = { LocalDate(2026, 12, 10) },
            )
        try {
            runCurrent()
            block(vm)
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private fun cell(day: Int) = DashboardIntent.SelectPnlCell(2026, 11, day, PnlPeriodType.DAY)

    private fun holding() =
        HoldingDisplay(
            id = "A",
            assetId = "A",
            code = "A",
            name = "Stock A",
            quantity = 10.0,
            averageCost = 10.0,
            currentPrice = 11.0,
            preClose = 10.0,
            changePercent = 10.0,
            changeAmount = 1.0,
        )

    private fun transaction(): Transaction {
        val millis = LocalDateTime(2026, 9, 1, 12, 0).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
        return Transaction(
            id = "buy",
            assetId = "A",
            type = TransactionType.BUY,
            quantity = 10.0,
            price = 10.0,
            amount = 100.0,
            tradeDate = millis,
            timestamp = millis,
        )
    }
}
