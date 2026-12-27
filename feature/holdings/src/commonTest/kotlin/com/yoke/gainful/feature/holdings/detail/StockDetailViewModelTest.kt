package com.yoke.gainful.feature.holdings.detail

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.domain.usecase.holding.StockDetailResult
import com.yoke.gainful.model.ChartPeriod
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.StockPositionSummary
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class StockDetailViewModelTest {
    @Test
    fun initialLoadPreservesIdentityAndPublishesDetail() =
        runTest {
            val detail = detail(quote = quote().copy(name = "Quote name"))
            var requestedCode: String? = null
            withViewModel(getStockDetail = {
                requestedCode = it
                detail
            }) { vm ->
                val loading = assertIs<StockDetailUiState.Loading>(vm.uiState.value)
                assertEquals("stock", loading.code)
                assertEquals("Stock name", loading.name)
                assertEquals("stockpinyin", loading.pinYin)
                finishLoad()
                val state = success(vm)
                assertEquals("stock", requestedCode)
                assertEquals("Quote name", state.name)
                assertEquals(detail.position, state.position)
                assertEquals(detail.transactions, state.transactions)
                assertEquals(detail.kLines, state.kLines)
                assertEquals(ChartPeriod.DAILY, state.selectedPeriod)
                assertFalse(state.isChartLoading)
            }
        }

    @Test
    fun failedLoadCanBeRetried() =
        runTest {
            var calls = 0
            withViewModel(getStockDetail = {
                calls += 1
                if (calls == 1) error("Load failed") else detail(name = "Recovered")
            }) { vm ->
                val error = assertIs<StockDetailUiState.Error>(vm.uiState.value)
                assertEquals("Load failed", error.errorMessage)
                assertEquals("Stock name", error.name)
                vm.onIntent(StockDetailIntent.Retry)
                assertIs<StockDetailUiState.Loading>(vm.uiState.value)
                finishLoad()
                assertEquals("Recovered", success(vm).name)
                assertEquals(2, calls)
            }
        }

    @Test
    fun retryRejectsEarlierLoadEvenWhenItCompletesNonCancellably() =
        runTest {
            val earlier = CompletableDeferred<StockDetailResult>()
            var earlierCompleted = false
            var calls = 0
            withViewModel(getStockDetail = {
                calls += 1
                if (calls == 1) {
                    withContext(NonCancellable) {
                        earlier.await().also { earlierCompleted = true }
                    }
                } else {
                    detail(name = "Latest", kLines = listOf(line("latest")))
                }
            }) { vm ->
                try {
                    assertIs<StockDetailUiState.Loading>(vm.uiState.value)
                    vm.onIntent(StockDetailIntent.Retry)
                    finishLoad()
                    assertEquals("Latest", success(vm).name)
                    earlier.complete(detail(name = "Stale", kLines = listOf(line("stale"))))
                    finishLoad()
                    assertTrue(earlierCompleted)
                    assertEquals("Latest", success(vm).name)
                    assertEquals(listOf(line("latest")), success(vm).kLines)
                    assertEquals(2, calls)
                } finally {
                    earlier.complete(detail())
                }
            }
        }

    @Test
    fun rapidWeeklyMonthlyWeeklySelectionRejectsOldSamePeriodAndOtherPeriodResults() =
        runTest {
            val firstWeekly = CompletableDeferred<List<KLine>>()
            val monthly = CompletableDeferred<List<KLine>>()
            val latestWeekly = CompletableDeferred<List<KLine>>()
            val requests = mutableListOf<ChartPeriod>()
            var completed = 0
            withViewModel(fetchKLines = { _, period ->
                requests += period
                val gate =
                    when (requests.size) {
                        1 -> firstWeekly
                        2 -> monthly
                        else -> latestWeekly
                    }
                withContext(NonCancellable) {
                    gate.await().also { completed += 1 }
                }
            }) { vm ->
                try {
                    finishLoad()
                    select(vm, ChartPeriod.WEEKLY)
                    select(vm, ChartPeriod.MONTHLY)
                    select(vm, ChartPeriod.WEEKLY)
                    assertEquals(listOf(ChartPeriod.WEEKLY, ChartPeriod.MONTHLY, ChartPeriod.WEEKLY), requests)
                    firstWeekly.complete(listOf(line("old-week")))
                    monthly.complete(listOf(line("old-month")))
                    runCurrent()
                    assertEquals(2, completed)
                    assertEquals(ChartPeriod.WEEKLY, success(vm).selectedPeriod)
                    assertTrue(success(vm).isChartLoading)
                    assertTrue(success(vm).kLines.isEmpty())
                    latestWeekly.complete(listOf(line("new-week")))
                    runCurrent()
                    assertEquals(listOf(line("new-week")), success(vm).kLines)
                    assertFalse(success(vm).isChartLoading)
                    select(vm, ChartPeriod.DAILY)
                    select(vm, ChartPeriod.WEEKLY)
                    assertEquals(5, requests.size)
                    assertEquals(listOf(line("new-week")), success(vm).kLines)
                } finally {
                    firstWeekly.complete(emptyList())
                    monthly.complete(emptyList())
                    latestWeekly.complete(emptyList())
                }
            }
        }

    @Test
    fun refreshWhileChartIsPendingDoesNotPopulateStaleCache() =
        runTest {
            val staleChart = CompletableDeferred<List<KLine>>()
            var staleCompleted = false
            var loads = 0
            val requestedQuoteIds = mutableListOf<String>()
            withViewModel(
                getStockDetail = {
                    loads += 1
                    detail(quoteId = "quote-$loads", kLines = listOf(line("daily-$loads")))
                },
                fetchKLines = { quoteId, _ ->
                    requestedQuoteIds += quoteId
                    if (requestedQuoteIds.size == 1) {
                        withContext(NonCancellable) {
                            staleChart.await().also { staleCompleted = true }
                        }
                    } else {
                        listOf(line("fresh-week"))
                    }
                },
            ) { vm ->
                try {
                    finishLoad()
                    select(vm, ChartPeriod.WEEKLY)
                    vm.onIntent(StockDetailIntent.LoadData)
                    assertIs<StockDetailUiState.Loading>(vm.uiState.value)
                    finishLoad()
                    assertEquals(listOf(line("daily-2")), success(vm).kLines)
                    staleChart.complete(listOf(line("stale-week")))
                    runCurrent()
                    assertTrue(staleCompleted)
                    assertEquals(ChartPeriod.DAILY, success(vm).selectedPeriod)
                    assertEquals(listOf(line("daily-2")), success(vm).kLines)
                    select(vm, ChartPeriod.WEEKLY)
                    assertEquals(listOf("quote-1", "quote-2"), requestedQuoteIds)
                    assertEquals(listOf(line("fresh-week")), success(vm).kLines)
                } finally {
                    staleChart.complete(emptyList())
                }
            }
        }

    @Test
    fun emptyPeriodCanBeRetriedAndPeriodSwitchRefreshesCachedBars() =
        runTest {
            val requests = mutableListOf<ChartPeriod>()
            withViewModel(fetchKLines = { _, period ->
                requests += period
                when {
                    requests.size == 1 -> emptyList()
                    period == ChartPeriod.DAILY -> listOf(line("daily"))
                    else -> listOf(line("week"))
                }
            }) { vm ->
                finishLoad()
                select(vm, ChartPeriod.WEEKLY)
                assertTrue(success(vm).kLines.isEmpty())
                assertFalse(success(vm).isChartLoading)
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(listOf(line("week")), success(vm).kLines)
                select(vm, ChartPeriod.DAILY)
                assertEquals(listOf(line("daily")), success(vm).kLines)
                select(vm, ChartPeriod.WEEKLY)
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(
                    listOf(ChartPeriod.WEEKLY, ChartPeriod.WEEKLY, ChartPeriod.DAILY, ChartPeriod.WEEKLY),
                    requests,
                )
                assertEquals(listOf(line("week")), success(vm).kLines)
            }
        }

    @Test
    fun emptyInitialDailyPeriodCanBeFetchedAgain() =
        runTest {
            var calls = 0
            withViewModel(
                getStockDetail = { detail(kLines = emptyList()) },
                fetchKLines = { _, period ->
                    assertEquals(ChartPeriod.DAILY, period)
                    calls += 1
                    listOf(line("retried-daily"))
                },
            ) { vm ->
                finishLoad()
                select(vm, ChartPeriod.DAILY)
                assertEquals(1, calls)
                assertEquals(listOf(line("retried-daily")), success(vm).kLines)
            }
        }

    @Test
    fun dailyChartViewSwitchesWithoutRefetchingAndSurvivesRefresh() =
        runTest {
            val refresh = CompletableDeferred<StockDetailResult>()
            var requests = 0
            withViewModel(
                getCachedDetail = { detail(kLines = listOf(line("cached-daily"))) },
                getStockDetail = { refresh.await() },
                fetchKLines = { _, _ ->
                    requests += 1
                    listOf(line("fetched"))
                },
            ) { vm ->
                assertEquals(DailyChartView.LINE, success(vm).dailyChartView)
                assertTrue(success(vm).isChartLoading)
                vm.onIntent(StockDetailIntent.SelectDailyChart(DailyChartView.CANDLE))
                runCurrent()
                assertEquals(DailyChartView.CANDLE, success(vm).dailyChartView)
                assertEquals(listOf(line("cached-daily")), success(vm).kLines)
                assertTrue(success(vm).isChartLoading)

                refresh.complete(detail(kLines = listOf(line("fresh-daily"))))
                runCurrent()
                assertEquals(DailyChartView.CANDLE, success(vm).dailyChartView)
                assertEquals(listOf(line("fresh-daily")), success(vm).kLines)

                vm.onIntent(StockDetailIntent.SelectDailyChart(DailyChartView.LINE))
                runCurrent()
                assertEquals(DailyChartView.LINE, success(vm).dailyChartView)
                assertEquals(0, requests)
            }
        }

    @Test
    fun selectingDailyKFromAnotherPeriodReturnsToDailyAndFetchesIt() =
        runTest {
            val requests = mutableListOf<ChartPeriod>()
            withViewModel(
                fetchKLines = { _, period ->
                    requests += period
                    if (period == ChartPeriod.DAILY) listOf(line("daily-fetch")) else listOf(line("week"))
                },
            ) { vm ->
                finishLoad()
                select(vm, ChartPeriod.WEEKLY)
                vm.onIntent(StockDetailIntent.SelectDailyChart(DailyChartView.CANDLE))
                runCurrent()

                val state = success(vm)
                assertEquals(ChartPeriod.DAILY, state.selectedPeriod)
                assertEquals(DailyChartView.CANDLE, state.dailyChartView)
                assertEquals(listOf(line("daily-fetch")), state.kLines)
                assertEquals(listOf(ChartPeriod.WEEKLY, ChartPeriod.DAILY), requests)
            }
        }

    @Test
    fun refreshPreservesDailyChartView() =
        runTest {
            val refresh = CompletableDeferred<StockDetailResult>()
            withViewModel(
                getCachedDetail = { detail(kLines = listOf(line("cached-daily"))) },
                getStockDetail = { refresh.await() },
            ) { vm ->
                vm.onIntent(StockDetailIntent.SelectDailyChart(DailyChartView.CANDLE))
                runCurrent()
                refresh.complete(detail(kLines = listOf(line("fresh-daily"))))
                runCurrent()

                assertEquals(ChartPeriod.DAILY, success(vm).selectedPeriod)
                assertEquals(DailyChartView.CANDLE, success(vm).dailyChartView)
            }
        }

    @Test
    fun dailyChartViewSwitchesWhileWaitingForDailyDataWithoutRefetching() =
        runTest {
            val refresh = CompletableDeferred<StockDetailResult>()
            var requests = 0
            withViewModel(
                getCachedDetail = { detail(quote = quote(), kLines = emptyList()) },
                getStockDetail = { refresh.await() },
                fetchKLines = { _, _ ->
                    requests += 1
                    listOf(line("fetched"))
                },
            ) { vm ->
                assertTrue(success(vm).isChartLoading)
                assertTrue(success(vm).kLines.isEmpty())

                vm.onIntent(StockDetailIntent.SelectDailyChart(DailyChartView.CANDLE))
                runCurrent()

                assertEquals(DailyChartView.CANDLE, success(vm).dailyChartView)
                assertTrue(success(vm).isChartLoading)
                assertTrue(success(vm).kLines.isEmpty())
                assertEquals(0, requests)

                refresh.complete(detail(kLines = listOf(line("fresh-daily"))))
                runCurrent()
                assertEquals(DailyChartView.CANDLE, success(vm).dailyChartView)
            }
        }

    @Test
    fun pendingPeriodIsNotRequestedTwiceAndMissingQuoteIdDoesNotFetch() =
        runTest {
            val gate = CompletableDeferred<List<KLine>>()
            var calls = 0
            withViewModel(fetchKLines = { _, _ ->
                calls += 1
                gate.await()
            }) { vm ->
                finishLoad()
                select(vm, ChartPeriod.WEEKLY)
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(1, calls)
                assertTrue(success(vm).isChartLoading)
                gate.complete(listOf(line("week")))
                runCurrent()
            }
            withViewModel(
                getStockDetail = { detail(quoteId = null) },
                fetchKLines = { _, _ -> error("Must not fetch without quote ID") },
            ) { vm ->
                finishLoad()
                select(vm, ChartPeriod.MONTHLY)
                assertEquals(ChartPeriod.MONTHLY, success(vm).selectedPeriod)
                assertTrue(success(vm).kLines.isEmpty())
                assertFalse(success(vm).isChartLoading)
            }
        }

    @Test
    fun cancellationDuringLoadOrChartDoesNotBecomeError() =
        runTest {
            withViewModel(getStockDetail = { throw CancellationException("Load cancelled") }) { vm ->
                finishLoad()
                assertIs<StockDetailUiState.Loading>(vm.uiState.value)
            }
            withViewModel(fetchKLines = { _, _ -> throw CancellationException("Chart cancelled") }) { vm ->
                finishLoad()
                select(vm, ChartPeriod.WEEKLY)
                assertIs<StockDetailUiState.Success>(vm.uiState.value)
                assertTrue(success(vm).kLines.isEmpty())
                vm.onIntent(StockDetailIntent.Retry)
                finishLoad()
                assertEquals(listOf(line("daily")), success(vm).kLines)
            }
        }

    @Test
    fun chartFailureLeavesSuccessAndCanBeRetried() =
        runTest {
            var calls = 0
            withViewModel(fetchKLines = { _, _ ->
                calls += 1
                if (calls == 1) error("Chart failed") else listOf(line("recovered"))
            }) { vm ->
                finishLoad()
                select(vm, ChartPeriod.WEEKLY)
                assertTrue(success(vm).kLines.isEmpty())
                assertFalse(success(vm).isChartLoading)
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(listOf(line("recovered")), success(vm).kLines)
                assertEquals(2, calls)
            }
        }

    @Test
    fun cachedDetailIsPublishedBeforeRefreshCompletes() =
        runTest {
            val refresh = CompletableDeferred<StockDetailResult>()
            withViewModel(
                getCachedDetail = { detail(kLines = listOf(line("cached-daily")), quote = quote()) },
                getStockDetail = { refresh.await() },
            ) { vm ->
                val cached = success(vm)
                assertEquals(listOf(line("cached-daily")), cached.kLines)
                assertEquals(quote(), cached.quote)
                assertTrue(cached.isChartLoading)

                refresh.complete(detail(kLines = listOf(line("fresh-daily")), quote = quote(price = 13.0)))
                runCurrent()

                assertEquals(listOf(line("fresh-daily")), success(vm).kLines)
                assertEquals(13.0, success(vm).price)
            }
        }

    @Test
    fun refreshFailureKeepsCachedDetail() =
        runTest {
            withViewModel(
                getCachedDetail = { detail(kLines = listOf(line("cached-daily")), quote = quote()) },
                getStockDetail = { error("offline") },
            ) { vm ->
                val state = success(vm)
                assertEquals(listOf(line("cached-daily")), state.kLines)
                assertEquals(quote(), state.quote)
            }
        }

    @Test
    fun periodSwitchShowsCachedKLinesBeforeIncrementalRefresh() =
        runTest {
            val refresh = CompletableDeferred<List<KLine>>()
            withViewModel(
                getCachedKLines = { _, period ->
                    if (period == ChartPeriod.WEEKLY) listOf(line("cached-week")) else emptyList()
                },
                fetchKLines = { _, _ -> refresh.await() },
            ) { vm ->
                finishLoad()
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(listOf(line("cached-week")), success(vm).kLines)
                assertTrue(success(vm).isChartLoading)

                refresh.complete(listOf(line("fresh-week")))
                runCurrent()
                assertEquals(listOf(line("fresh-week")), success(vm).kLines)
                assertFalse(success(vm).isChartLoading)
            }
        }

    @Test
    fun returningToLocallyCachedPeriodRestartsCancelledRefresh() =
        runTest {
            val firstWeekly = CompletableDeferred<List<KLine>>()
            var weeklyRequests = 0
            withViewModel(
                getCachedKLines = { _, period ->
                    if (period == ChartPeriod.WEEKLY) listOf(line("cached-week")) else emptyList()
                },
                fetchKLines = { _, period ->
                    if (period == ChartPeriod.WEEKLY) {
                        weeklyRequests += 1
                        if (weeklyRequests == 1) firstWeekly.await() else listOf(line("fresh-week"))
                    } else {
                        listOf(line("month"))
                    }
                },
            ) { vm ->
                finishLoad()
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(listOf(line("cached-week")), success(vm).kLines)
                assertTrue(success(vm).isChartLoading)
                select(vm, ChartPeriod.MONTHLY)
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(2, weeklyRequests)
                assertEquals(listOf(line("fresh-week")), success(vm).kLines)
                assertFalse(success(vm).isChartLoading)
                select(vm, ChartPeriod.MONTHLY)
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(3, weeklyRequests)
            }
        }

    @Test
    fun returningToRefreshedPeriodKeepsMemoryBarsOverStaleDatabaseWhenRefreshFails() =
        runTest {
            val refresh = CompletableDeferred<List<KLine>>()
            var weeklyRequests = 0
            withViewModel(
                getCachedKLines = { _, period ->
                    if (period == ChartPeriod.WEEKLY) listOf(line("stale-db-week")) else emptyList()
                },
                fetchKLines = { _, period ->
                    if (period == ChartPeriod.WEEKLY) {
                        weeklyRequests += 1
                        if (weeklyRequests == 1) listOf(line("first-week")) else refresh.await()
                    } else {
                        listOf(line("month"))
                    }
                },
            ) { vm ->
                finishLoad()
                select(vm, ChartPeriod.WEEKLY)
                select(vm, ChartPeriod.MONTHLY)
                vm.onIntent(StockDetailIntent.SelectPeriod(ChartPeriod.WEEKLY))
                assertEquals(listOf(line("first-week")), success(vm).kLines)
                assertTrue(success(vm).isChartLoading)
                runCurrent()
                assertEquals(2, weeklyRequests)
                assertEquals(listOf(line("first-week")), success(vm).kLines)
                refresh.completeExceptionally(IllegalStateException("offline"))
                runCurrent()
                assertEquals(listOf(line("first-week")), success(vm).kLines)
                assertFalse(success(vm).isChartLoading)
            }
        }

    @Test
    fun failedRefreshOfLocallyCachedPeriodCanBeRetriedBySwitchingBack() =
        runTest {
            var requests = 0
            withViewModel(
                getCachedKLines = { _, period ->
                    if (period == ChartPeriod.WEEKLY) listOf(line("cached-week")) else emptyList()
                },
                fetchKLines = { _, period ->
                    if (period == ChartPeriod.WEEKLY) {
                        requests += 1
                        if (requests == 1) error("offline") else listOf(line("fresh-week"))
                    } else {
                        listOf(line("month"))
                    }
                },
            ) { vm ->
                finishLoad()
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(listOf(line("cached-week")), success(vm).kLines)
                assertFalse(success(vm).isChartLoading)
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(1, requests)
                select(vm, ChartPeriod.MONTHLY)
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(2, requests)
                assertEquals(listOf(line("fresh-week")), success(vm).kLines)
            }
        }

    @Test
    fun pendingMainDailyRefreshSuppressesDuplicateDailyFetchAcrossPeriodSwitches() =
        runTest {
            val refresh = CompletableDeferred<StockDetailResult>()
            val chartRequests = mutableListOf<ChartPeriod>()
            withViewModel(
                getCachedDetail = { detail(quote = quote(), kLines = emptyList()) },
                getStockDetail = { refresh.await() },
                fetchKLines = { _, period ->
                    chartRequests += period
                    listOf(line("fresh-week"))
                },
            ) { vm ->
                assertTrue(success(vm).isChartLoading)
                select(vm, ChartPeriod.DAILY)
                assertTrue(chartRequests.isEmpty())
                select(vm, ChartPeriod.WEEKLY)
                assertEquals(listOf(line("fresh-week")), success(vm).kLines)
                select(vm, ChartPeriod.DAILY)
                assertEquals(listOf(ChartPeriod.WEEKLY), chartRequests)
                assertTrue(success(vm).isChartLoading)
                assertTrue(success(vm).kLines.isEmpty())
                refresh.complete(detail(kLines = listOf(line("main-daily"))))
                runCurrent()
                assertEquals(listOf(line("main-daily")), success(vm).kLines)
                assertFalse(success(vm).isChartLoading)
                select(vm, ChartPeriod.DAILY)
                assertEquals(listOf(ChartPeriod.WEEKLY), chartRequests)
            }
        }

    @Test
    fun emptyMainDailyRefreshPermitsDailyRetryAfterCompletion() =
        runTest {
            val refresh = CompletableDeferred<StockDetailResult>()
            var requests = 0
            withViewModel(
                getCachedDetail = { detail(quote = quote(), kLines = emptyList()) },
                getStockDetail = { refresh.await() },
                fetchKLines = { _, period ->
                    assertEquals(ChartPeriod.DAILY, period)
                    requests += 1
                    listOf(line("retried-daily"))
                },
            ) { vm ->
                select(vm, ChartPeriod.DAILY)
                assertEquals(0, requests)
                refresh.complete(detail(kLines = emptyList()))
                runCurrent()
                assertFalse(success(vm).isChartLoading)
                select(vm, ChartPeriod.DAILY)
                assertEquals(1, requests)
                assertEquals(listOf(line("retried-daily")), success(vm).kLines)
            }
        }

    @Test
    fun failedMainRefreshClearsDailyLoadingAndPermitsRetryBySwitchingBack() =
        runTest {
            var requests = 0
            withViewModel(
                getCachedDetail = { detail(kLines = listOf(line("cached-daily"))) },
                getStockDetail = { error("offline") },
                fetchKLines = { _, _ ->
                    requests += 1
                    listOf(line("retried-daily"))
                },
            ) { vm ->
                assertFalse(success(vm).isChartLoading)
                select(vm, ChartPeriod.WEEKLY)
                select(vm, ChartPeriod.DAILY)
                assertEquals(2, requests)
                assertEquals(listOf(line("retried-daily")), success(vm).kLines)
            }
        }

    @Test
    fun refreshPreservesSelectedPeriodAndTradeFilter() =
        runTest {
            val refresh = CompletableDeferred<StockDetailResult>()
            withViewModel(
                getCachedDetail = { detail(kLines = listOf(line("cached-daily"))) },
                getStockDetail = { refresh.await() },
            ) { vm ->
                select(vm, ChartPeriod.WEEKLY)
                vm.onIntent(StockDetailIntent.SelectTradeFilter(TradeFilter.BUY))
                refresh.complete(detail(kLines = listOf(line("fresh-daily"))))
                runCurrent()

                val state = success(vm)
                assertEquals(ChartPeriod.WEEKLY, state.selectedPeriod)
                assertEquals(TradeFilter.BUY, state.tradeFilter)
            }
        }

    @Test
    fun tradeFiltersClearSelectionAndHighlightForcesAllAndCanBeConsumed() =
        runTest {
            val trades =
                listOf(trade("buy", TransactionType.BUY), trade("sell", TransactionType.SELL), trade("dividend", TransactionType.DIVIDEND))
            withViewModel(getStockDetail = { detail(transactions = trades) }) { vm ->
                finishLoad()
                vm.onIntent(StockDetailIntent.ToggleTradeExpanded("buy"))
                assertEquals("buy", success(vm).expandedTradeId)
                vm.onIntent(StockDetailIntent.ToggleTradeExpanded("buy"))
                assertNull(success(vm).expandedTradeId)
                vm.onIntent(StockDetailIntent.HighlightTrade("sell"))
                assertEquals("sell", success(vm).highlightedTradeId)
                assertEquals(1, success(vm).highlightNonce)

                TradeFilter.entries.forEach { filter ->
                    vm.onIntent(StockDetailIntent.SelectTradeFilter(filter))
                    val state = success(vm)
                    val expectedIds =
                        when (filter) {
                            TradeFilter.ALL -> listOf("buy", "sell", "dividend")
                            TradeFilter.BUY -> listOf("buy")
                            TradeFilter.SELL -> listOf("sell")
                            TradeFilter.DIVIDEND -> listOf("dividend")
                        }
                    assertEquals(expectedIds, state.filteredTransactions.map { it.id })
                    assertNull(state.expandedTradeId)
                    assertNull(state.highlightedTradeId)
                }
                vm.onIntent(StockDetailIntent.HighlightTrade("buy"))
                assertEquals(TradeFilter.ALL, success(vm).tradeFilter)
                assertEquals("buy", success(vm).expandedTradeId)
                assertEquals("buy", success(vm).highlightedTradeId)
                assertEquals(2, success(vm).highlightNonce)
                vm.onIntent(StockDetailIntent.HighlightTrade("buy"))
                assertEquals(3, success(vm).highlightNonce)
                vm.onIntent(StockDetailIntent.ConsumeTradeHighlight)
                assertNull(success(vm).highlightedTradeId)
                assertEquals("buy", success(vm).expandedTradeId)
                assertEquals(3, success(vm).highlightNonce)
                val consumed = success(vm)
                vm.onIntent(StockDetailIntent.ConsumeTradeHighlight)
                assertEquals(consumed, success(vm))
                listOf("missing", "dividend").forEach { id ->
                    vm.onIntent(StockDetailIntent.ToggleTradeExpanded(id))
                    vm.onIntent(StockDetailIntent.HighlightTrade(id))
                    assertEquals(consumed, success(vm))
                }
            }
        }

    @Test
    fun tradeAndPeriodIntentsAreIgnoredWhileLoadingOrInError() =
        runTest {
            withViewModel(getStockDetail = { throw CancellationException("Pending load") }) { vm ->
                val loading = vm.uiState.value
                sendSelectionIntents(vm)
                assertEquals(loading, vm.uiState.value)
            }
            withViewModel(getStockDetail = { error("Failed") }) { vm ->
                val error = assertIs<StockDetailUiState.Error>(vm.uiState.value)
                sendSelectionIntents(vm)
                assertEquals(error, vm.uiState.value)
            }
        }

    @Test
    fun quoteUsabilityRequiresFinitePositivePriceAndControlsTodayPnl() {
        val position = StockPositionSummary(quantity = 10.0)
        val missing = state(position = position)
        assertFalse(missing.hasQuote)
        assertNull(missing.todayPnl)
        assertEquals(0.0, missing.marketValue)
        assertEquals(0.0, missing.price)
        assertEquals(0.0, missing.preClose)
        listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).forEach { price ->
            val unusable = state(quote = quote(price = price), position = position)
            assertFalse(unusable.hasQuote, "Price $price must be unusable")
            assertNull(unusable.todayPnl)
            assertEquals(0.0, unusable.marketValue)
        }
        val usable = state(quote = quote(price = 12.0), position = position)
        assertTrue(usable.hasQuote)
        assertEquals(120.0, usable.marketValue, 1e-9)
        assertEquals(20.0, requireNotNull(usable.todayPnl), 1e-9)
    }

    @Test
    fun todayPnlUsesMarketMovementAndTodayTradeCashFlowsButExcludesDividends() {
        val position =
            StockPositionSummary(
                quantity = 15.0,
                todayBuyQuantity = 10.0,
                todaySellQuantity = 5.0,
                todayBuyAmount = 111.0,
                todaySellAmount = 64.0,
                totalDividends = 500.0,
            )
        val state = state(quote = quote(price = 12.0), position = position)
        // Today P&L = change * remaining quantity + pre-close * (today buys - today sells)
        //             + net today sell proceeds - net today buy cost. Dividends are excluded.
        assertEquals(2.0 * 15.0 + 10.0 * (10.0 - 5.0) + 64.0 - 111.0, requireNotNull(state.todayPnl), 1e-9)
        assertEquals(state.todayPnl, state.copy(position = position.copy(totalDividends = 0.0)).todayPnl)
        val closedToday = position.copy(quantity = 0.0, todayBuyQuantity = 0.0, todaySellQuantity = 5.0, todayBuyAmount = 0.0)
        assertEquals(14.0, requireNotNull(state.copy(position = closedToday).todayPnl), 1e-9)
        assertEquals(0.0, requireNotNull(state.copy(position = StockPositionSummary()).todayPnl), 1e-9)
    }

    @Test
    fun breakEvenPercentUsesDilutedCostAndSwitchesToSafetyCushion() {
        val position = StockPositionSummary(quantity = 600.0, averageCost = 214.48)
        val belowCost = state(quote = quote(price = 206.16), position = position)
        assertEquals((214.48 / 206.16 - 1.0) * 100.0, requireNotNull(belowCost.breakEvenPercent), 1e-9)
        assertFalse(belowCost.isAboveBreakEven)

        val aboveCost = state(quote = quote(price = 220.0), position = position)
        assertEquals((214.48 / 220.0 - 1.0) * 100.0, requireNotNull(aboveCost.breakEvenPercent), 1e-9)
        assertTrue(aboveCost.isAboveBreakEven)

        assertNull(state(quote = quote(price = 220.0), position = StockPositionSummary()).breakEvenPercent)
        assertNull(state(position = position).breakEvenPercent)
    }

    @Test
    fun holdingDaysSurvivePeriodAndFilterChanges() =
        runTest {
            withViewModel(
                getStockDetail = { detail(holdingDays = 183) },
                fetchKLines = { _, _ -> listOf(line("weekly")) },
            ) { vm ->
                finishLoad()
                assertEquals(183, success(vm).holdingDays)

                select(vm, ChartPeriod.WEEKLY)
                vm.onIntent(StockDetailIntent.SelectTradeFilter(TradeFilter.BUY))
                vm.onIntent(StockDetailIntent.ToggleTradeExpanded("buy"))
                assertEquals(183, success(vm).holdingDays)
            }
        }

    private suspend fun TestScope.withViewModel(
        getStockDetail: suspend (String) -> StockDetailResult = { detail() },
        fetchKLines: suspend (String, ChartPeriod) -> List<KLine> = { _, _ -> emptyList() },
        getCachedDetail: suspend (String) -> StockDetailResult? = { null },
        getCachedKLines: suspend (String, ChartPeriod) -> List<KLine> = { _, _ -> emptyList() },
        block: suspend TestScope.(StockDetailViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm =
            StockDetailViewModel(
                getStockDetail = getStockDetail,
                fetchKLines = fetchKLines,
                getCachedDetail = getCachedDetail,
                getCachedKLines = getCachedKLines,
                stockCode = "stock",
                stockName = "Stock name",
                stockPinYin = "stockpinyin",
            )
        try {
            runCurrent()
            block(vm)
        } finally {
            vm.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.finishLoad() {
        advanceTimeBy(801.milliseconds)
        runCurrent()
    }

    private fun TestScope.select(vm: StockDetailViewModel, period: ChartPeriod) {
        vm.onIntent(StockDetailIntent.SelectPeriod(period))
        runCurrent()
    }

    private fun success(vm: StockDetailViewModel): StockDetailUiState.Success = assertIs(vm.uiState.value)

    private fun sendSelectionIntents(vm: StockDetailViewModel) {
        vm.onIntent(StockDetailIntent.SelectPeriod(ChartPeriod.WEEKLY))
        vm.onIntent(StockDetailIntent.SelectDailyChart(DailyChartView.CANDLE))
        vm.onIntent(StockDetailIntent.SelectTradeFilter(TradeFilter.BUY))
        vm.onIntent(StockDetailIntent.ToggleTradeExpanded("buy"))
        vm.onIntent(StockDetailIntent.HighlightTrade("buy"))
        vm.onIntent(StockDetailIntent.ConsumeTradeHighlight)
    }

    private fun detail(
        name: String = "Loaded name",
        quoteId: String? = "quote-stock",
        quote: StockQuote? = null,
        kLines: List<KLine> = listOf(line("daily")),
        transactions: List<Transaction> = emptyList(),
        holdingDays: Int? = null,
    ) = StockDetailResult(
        code = "stock",
        name = name,
        pinYin = "loadedpinyin",
        quoteId = quoteId,
        quote = quote,
        position = StockPositionSummary(quantity = 10.0),
        transactions = transactions,
        kLines = kLines,
        holdingDays = holdingDays,
    )

    private fun state(
        quote: StockQuote? = null,
        position: StockPositionSummary = StockPositionSummary(),
    ) = StockDetailUiState.Success(
        code = "stock",
        name = "Stock name",
        pinYin = "stockpinyin",
        quote = quote,
        position = position,
    )

    private fun trade(id: String, type: TransactionType) =
        Transaction(id = id, assetId = "stock", type = type, tradeDate = 1L, timestamp = 1L)

    private fun line(date: String) =
        KLine(
            date = date,
            open = 10.0,
            close = 12.0,
            high = 13.0,
            low = 9.0,
            volume = 100L,
            turnover = 1000.0,
            amplitude = 40.0,
            changePercent = 20.0,
            changeAmount = 2.0,
            turnoverRate = 1.0,
        )

    private fun quote(price: Double = 12.0) =
        StockQuote(
            code = "stock",
            market = 1,
            name = "Stock name",
            latestPrice = price,
            changePercent = 20.0,
            changeAmount = 2.0,
            volume = 100L,
            turnover = 1000.0,
            amplitude = 40.0,
            turnoverRate = 1.0,
            peDynamic = 10.0,
            pb = 1.0,
            high = 13.0,
            low = 9.0,
            open = 11.0,
            preClose = 10.0,
            totalMarketCap = 100000.0,
            circulatingMarketCap = 80000.0,
            industry = "Industry",
        )
}
