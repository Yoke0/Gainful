package com.yoke.gainful.feature.dashboard

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.KLineCacheRepository
import com.yoke.gainful.data.repository.PnlCacheRepository
import com.yoke.gainful.domain.usecase.dashboard.GetPnlDataUseCase
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.CancellationException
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
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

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
            var gateLoads = false
            withViewModel(readPnl = {
                if (gateLoads) gate.await()
                emptyMap()
            }) { vm ->
                gateLoads = true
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
    fun pnlDataStaysVisibleWhileNextPeriodLoads() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            var gateLoads = false
            withViewModel(readPnl = {
                if (gateLoads) gate.await()
                emptyMap()
            }) { vm ->
                val initial = assertNotNull(vm.uiState.value.pnlData)
                gateLoads = true
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.WEEK))
                runCurrent()

                assertTrue(vm.uiState.value.isPnlLoading)
                assertEquals(initial, vm.uiState.value.pnlData)

                gate.complete(Unit)
                runCurrent()

                assertFalse(vm.uiState.value.isPnlLoading)
                assertEquals(PnlPeriodType.WEEK, vm.uiState.value.pnlData?.period?.type)
            }
        }

    @Test
    fun navigationUsesPreloadedNeighbourWithoutLoadingFlash() =
        runTest {
            withViewModel { vm ->
                val initial = assertNotNull(vm.uiState.value.pnlData)
                val previous = assertNotNull(vm.uiState.value.previousPnlData)
                assertEquals(11, previous.period.month)

                vm.onIntent(DashboardIntent.NavigatePnlPeriod(-1))
                runCurrent()

                assertEquals(11, vm.uiState.value.pnlData?.period?.month)
                assertFalse(vm.uiState.value.isPnlLoading)
                assertEquals(initial, vm.uiState.value.nextPnlData)
            }
        }

    @Test
    fun failedPeriodLoadRestoresDisplayedPeriod() =
        runTest {
            var failLoads = false
            withViewModel(readPnl = {
                if (failLoads) error("pnl failure")
                emptyMap()
            }) { vm ->
                failLoads = true
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.WEEK))
                runCurrent()

                assertFalse(vm.uiState.value.isPnlLoading)
                assertEquals(PnlPeriodType.DAY, vm.uiState.value.selectedPnlPeriod)
                assertEquals(PnlPeriodType.DAY, vm.uiState.value.pnlData?.period?.type)
            }
        }

    @Test
    fun rapidNavigationDoesNotReuseCacheForWrongTarget() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            var gateLoads = false
            withViewModel(readPnl = {
                if (gateLoads) gate.await()
                emptyMap()
            }) { vm ->
                gateLoads = true
                vm.onIntent(DashboardIntent.NavigatePnlPeriod(-1))
                runCurrent()
                vm.onIntent(DashboardIntent.NavigatePnlPeriod(-1))
                runCurrent()
                assertEquals(10, vm.uiState.value.pnlMonth)
                assertEquals(11, vm.uiState.value.nextPnlData?.period?.month)

                vm.onIntent(DashboardIntent.NavigatePnlPeriod(1))
                assertEquals(11, vm.uiState.value.pnlMonth)
                assertEquals(11, vm.uiState.value.pnlData?.period?.month)
                assertNull(vm.uiState.value.previousPnlData)
                gate.complete(Unit)
                runCurrent()
                assertEquals(11, vm.uiState.value.pnlData?.period?.month)
            }
        }

    @Test
    fun currentPagePublishesWithoutWaitingForOptionalNeighbour() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            var reads = 0
            var gateNeighbours = false
            withViewModel(readPnl = {
                reads++
                if (gateNeighbours && reads > 1) gate.await()
                emptyMap()
            }) { vm ->
                reads = 0
                gateNeighbours = true
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.WEEK))
                runCurrent()
                assertEquals(PnlPeriodType.WEEK, vm.uiState.value.pnlData?.period?.type)
                assertFalse(vm.uiState.value.isPnlLoading)
                assertNull(vm.uiState.value.previousPnlData)
                gate.complete(Unit)
                runCurrent()
                assertEquals(PnlPeriodType.WEEK, vm.uiState.value.previousPnlData?.period?.type)
            }
        }

    @Test
    fun optionalNeighbourFailureDoesNotDiscardCurrentPage() =
        runTest {
            var reads = 0
            var failNeighbours = false
            withViewModel(readPnl = {
                reads++
                if (failNeighbours && reads > 1) error("optional prefetch failure")
                emptyMap()
            }) { vm ->
                reads = 0
                failNeighbours = true
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.WEEK))
                runCurrent()
                assertEquals(PnlPeriodType.WEEK, vm.uiState.value.selectedPnlPeriod)
                assertEquals(PnlPeriodType.WEEK, vm.uiState.value.pnlData?.period?.type)
                assertFalse(vm.uiState.value.isPnlLoading)
                assertNull(vm.uiState.value.previousPnlData)
            }
        }

    @Test
    fun neighboursPublishIndependentlyAndCancelWithSupersededRequest() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            var reads = 0
            var gatePrevious = false
            withViewModel(readPnl = {
                reads++
                if (gatePrevious && reads == 2) gate.await()
                emptyMap()
            }) { vm ->
                reads = 0
                gatePrevious = true
                vm.onIntent(DashboardIntent.NavigatePnlPeriod(-1))
                runCurrent()
                assertEquals(11, vm.uiState.value.pnlData?.period?.month)
                assertNull(vm.uiState.value.previousPnlData)
                assertEquals(12, vm.uiState.value.nextPnlData?.period?.month)
                assertFalse(vm.uiState.value.isPnlLoading)

                gatePrevious = false
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.MONTH))
                runCurrent()
                gate.complete(Unit)
                runCurrent()
                assertEquals(PnlPeriodType.MONTH, vm.uiState.value.pnlData?.period?.type)
                assertNull(vm.uiState.value.previousPnlData)
                assertNull(vm.uiState.value.nextPnlData)
            }
        }

    @Test
    fun switchingToDayOrWeekClampsRetainedMonthToTransactionAndTodayBounds() =
        runTest {
            withViewModel(today = LocalDate(2026, 2, 10), firstTradeDate = LocalDate(2025, 9, 1)) { vm ->
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.MONTH))
                runCurrent()
                vm.onIntent(DashboardIntent.NavigatePnlPeriod(-1))
                runCurrent()
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.DAY))
                runCurrent()
                assertEquals(2025, vm.uiState.value.pnlYear)
                assertEquals(9, vm.uiState.value.pnlMonth)
                assertEquals(9, vm.uiState.value.pnlData?.period?.month)

                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.MONTH))
                runCurrent()
                vm.onIntent(DashboardIntent.NavigatePnlPeriod(1))
                runCurrent()
                vm.onIntent(DashboardIntent.SelectPnlPeriod(PnlPeriodType.WEEK))
                runCurrent()
                assertEquals(2026, vm.uiState.value.pnlYear)
                assertEquals(2, vm.uiState.value.pnlMonth)
                assertEquals(2, vm.uiState.value.pnlData?.period?.month)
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
            withViewModel(refresh = { _ ->
                refreshes++
                if (refreshes == 2) gate.await()
            }) { vm ->
                assertEquals(1, refreshes)
                vm.onIntent(DashboardIntent.Refresh)
                vm.onIntent(DashboardIntent.Refresh)
                runCurrent()
                assertEquals(2, refreshes)
                assertTrue(vm.isRefreshing.value)
                assertEquals(0, vm.countdown.value)
                advanceTimeBy(60_000.milliseconds)
                runCurrent()
                assertEquals(2, refreshes)
                gate.complete(Unit)
                runCurrent()
                assertFalse(vm.isRefreshing.value)
                assertEquals(180, vm.countdown.value)
            }
        }

    @Test
    fun initialRefreshRunsImmediatelyAndCountdownStartsAfterIt() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            var refreshes = 0
            withViewModel(refresh = { _ ->
                refreshes++
                gate.await()
            }) { vm ->
                assertEquals(1, refreshes)
                assertTrue(vm.isRefreshing.value)
                assertEquals(0, vm.countdown.value)

                gate.complete(Unit)
                runCurrent()

                assertFalse(vm.isRefreshing.value)
                assertEquals(180, vm.countdown.value)
            }
        }

    @Test
    fun persistedRefreshTimeResumesCountdownWithoutImmediateRefresh() =
        runTest {
            var refreshes = 0
            val now = 1_000_000L
            withViewModel(
                refresh = { _ -> refreshes++ },
                lastQuoteRefreshAt = { now - 50_000L },
                nowMillis = { now },
            ) { vm ->
                assertEquals(0, refreshes)
                assertEquals(130, vm.countdown.value)

                advanceTimeBy(10_000.milliseconds)
                runCurrent()

                assertEquals(0, refreshes)
                assertEquals(120, vm.countdown.value)

                advanceTimeBy(120_000.milliseconds)
                runCurrent()

                assertEquals(1, refreshes)
                assertEquals(180, vm.countdown.value)
            }
        }

    @Test
    fun expiredPersistedRefreshTimeRefreshesImmediately() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            var refreshes = 0
            val now = 1_000_000L
            withViewModel(
                refresh = { _ ->
                    refreshes++
                    gate.await()
                },
                lastQuoteRefreshAt = { now - 200_000L },
                nowMillis = { now },
            ) { vm ->
                assertEquals(1, refreshes)
                assertTrue(vm.isRefreshing.value)
                assertEquals(0, vm.countdown.value)

                gate.complete(Unit)
                runCurrent()

                assertEquals(180, vm.countdown.value)
            }
        }

    @Test
    fun persistedRefreshTimeReadFailureFallsBackToImmediateRefresh() =
        runTest {
            var refreshes = 0
            withViewModel(
                refresh = { _ -> refreshes++ },
                lastQuoteRefreshAt = { error("storage unavailable") },
            ) { vm ->
                assertEquals(1, refreshes)
                assertEquals(180, vm.countdown.value)
            }
        }

    @Test
    fun changingRefreshIntervalDuringInitialRefreshDoesNotCancelIt() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val minutes = MutableStateFlow(3)
            var refreshes = 0
            var cancelled = false
            withViewModel(
                refresh = { _ ->
                    refreshes++
                    try {
                        gate.await()
                    } catch (error: CancellationException) {
                        cancelled = true
                        throw error
                    }
                },
                minutes = minutes,
            ) { vm ->
                assertEquals(1, refreshes)

                minutes.value = 1
                runCurrent()

                assertEquals(1, refreshes)
                assertFalse(cancelled)

                gate.complete(Unit)
                runCurrent()

                assertEquals(1, refreshes)
                assertFalse(cancelled)
                assertEquals(60, vm.countdown.value)
            }
        }

    @Test
    fun kLineWarmupRunsOnceAndReloadsPnlAfterSuccess() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val holdings = MutableStateFlow(listOf(holding()))
            var warmupCalls = 0
            var computeCalls = 0
            var pnlReads = 0
            withViewModel(
                holdings = holdings,
                readPnl = {
                    pnlReads++
                    emptyMap()
                },
                computePnl = { computeCalls++ },
                warmupKLines = {
                    warmupCalls++
                    gate.await()
                    true
                },
            ) { vm ->
                assertEquals(1, warmupCalls)
                val computeBefore = computeCalls
                val readsBefore = pnlReads

                gate.complete(Unit)
                runCurrent()

                assertEquals(1, warmupCalls)
                assertEquals(computeBefore + 1, computeCalls)
                assertTrue(pnlReads > readsBefore)

                holdings.value = listOf(holding().copy(currentPrice = 12.0))
                runCurrent()
                assertEquals(1, warmupCalls)
            }
        }

    @Test
    fun failedKLineWarmupDoesNotRecomputePnl() =
        runTest {
            var computeCalls = 0
            var pnlReads = 0
            withViewModel(
                readPnl = {
                    pnlReads++
                    emptyMap()
                },
                computePnl = { computeCalls++ },
                warmupKLines = { false },
            ) { vm ->
                val computeBefore = computeCalls
                val readsBefore = pnlReads
                runCurrent()

                assertEquals(computeBefore, computeCalls)
                assertEquals(readsBefore, pnlReads)
            }
        }

    @Test
    fun kLineWarmupStartsWhenTransactionsFirstAppear() =
        runTest {
            val transactions = MutableStateFlow(emptyList<Transaction>())
            var warmupCalls = 0
            withViewModel(
                getTransactions = { transactions },
                warmupKLines = {
                    warmupCalls++
                    true
                },
            ) { vm ->
                assertEquals(0, warmupCalls)

                transactions.value = listOf(transaction(LocalDate(2026, 9, 1)))
                runCurrent()

                assertEquals(1, warmupCalls)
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
                assertTrue(vm.uiState.value.loadError is Failure.Transport.Unknown)
                advanceTimeBy(1000.milliseconds)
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
                advanceTimeBy(10_000.milliseconds)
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
            withViewModel(refresh = { _ -> error("quote failure") }) { vm ->
                vm.onIntent(DashboardIntent.Refresh)
                runCurrent()
                assertFalse(vm.isRefreshing.value)
                assertEquals(180, vm.countdown.value)
            }
        }

    @Test
    fun manualRefreshForcesQuotesWhileInitialAndPollingRefreshesReuseCache() =
        runTest {
            val forces = mutableListOf<Boolean>()
            withViewModel(refresh = { force -> forces += force }) { vm ->
                assertEquals(listOf(false), forces)

                vm.onIntent(DashboardIntent.Refresh)
                runCurrent()
                assertEquals(listOf(false, true), forces)

                advanceTimeBy(180_000.milliseconds)
                runCurrent()
                assertEquals(listOf(false, true, false), forces)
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

    @Test
    fun transactionChangesRecomputePnl() =
        runTest {
            val transactions = MutableStateFlow(listOf(transaction(LocalDate(2026, 9, 1))))
            var computeCalls = 0
            withViewModel(
                getTransactions = { transactions },
                computePnl = { computeCalls++ },
            ) { vm ->
                runCurrent()
                assertEquals(1, computeCalls)

                transactions.value = transactions.value + transaction(LocalDate(2026, 12, 3)).copy(id = "second")
                runCurrent()

                assertEquals(2, computeCalls)
            }
        }

    private suspend fun TestScope.withViewModel(
        holdings: MutableStateFlow<List<HoldingDisplay>> = MutableStateFlow(emptyList()),
        getHoldings: () -> Flow<List<HoldingDisplay>> = { holdings },
        readPnl: suspend () -> Map<String, Double> = { emptyMap() },
        readKlines: suspend () -> List<KLine> = { emptyList() },
        refresh: suspend (Boolean) -> Unit = {},
        minutes: MutableStateFlow<Int> = MutableStateFlow(3),
        lastQuoteRefreshAt: suspend () -> Long = { 0L },
        nowMillis: () -> Long = { 0L },
        getTransactions: (() -> Flow<List<Transaction>>)? = null,
        computePnl: suspend () -> Unit = {},
        warmupKLines: suspend () -> Boolean = { false },
        today: LocalDate = LocalDate(2026, 12, 10),
        firstTradeDate: LocalDate = LocalDate(2026, 9, 1),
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
                override suspend fun getByAssetId(
                    assetId: String,
                    period: KLinePeriod,
                    fqType: FqType,
                ) = readKlines()

                override suspend fun getByAssetIdAndDate(
                    assetId: String,
                    date: String,
                    period: KLinePeriod,
                    fqType: FqType,
                ): KLine? = null

                override suspend fun insertAll(
                    assetId: String,
                    klines: List<KLine>,
                    period: KLinePeriod,
                    fqType: FqType,
                ) = Unit

                override suspend fun deleteByAssetId(assetId: String) = Unit
            }
        val vm =
            DashboardViewModel(
                getHoldings = getHoldings,
                getTransactions = getTransactions ?: { flowOf(listOf(transaction(firstTradeDate))) },
                getPnlDataUseCase = GetPnlDataUseCase(pnlRepository, klineRepository, today = { today }),
                getAssets = { flowOf(emptyList()) },
                refreshQuotes = refresh,
                refreshMinutes = minutes,
                lastQuoteRefreshAt = lastQuoteRefreshAt,
                nowMillis = nowMillis,
                syncWidget = {},
                computePnl = computePnl,
                warmupKLines = warmupKLines,
                today = { today },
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

    private fun transaction(date: LocalDate): Transaction {
        val millis =
            LocalDateTime(
                date.year,
                date.month,
                date.day,
                12,
                0,
            ).toInstant(TimeZoneContext.System.currentTimeZone(), TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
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
