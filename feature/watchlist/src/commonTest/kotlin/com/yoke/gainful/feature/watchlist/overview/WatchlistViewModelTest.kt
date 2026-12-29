package com.yoke.gainful.feature.watchlist.overview

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.WatchlistAddResult
import com.yoke.gainful.model.WatchlistItem
import com.yoke.gainful.ui.SnackbarEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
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
class WatchlistViewModelTest {
    @Test
    fun quoteEmission_keepsPendingOrderAndFreshPrices() =
        runTest {
            val items = MutableStateFlow(listOf(item("a"), item("b")))
            val save = CompletableDeferred<Unit>()
            withViewModel(items = { items }, reorder = { save.await() }) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.CommitOrder(listOf("b", "a")))
                runCurrent()
                items.value = listOf(item("a", 12.0), item("b", 24.0))
                runCurrent()
                assertEquals(listOf("b", "a"), vm.uiState.value.items.map { it.quoteId })
                assertEquals(listOf(24.0, 12.0), vm.uiState.value.items.map { it.price })
                save.complete(Unit)
                runCurrent()
                items.value = listOf(item("b", 25.0), item("a", 13.0))
                runCurrent()
                assertEquals(listOf("b", "a"), vm.uiState.value.items.map { it.quoteId })
            }
        }

    @Test
    fun failedOrder_restoresObservedOrderAndLatestPrices() =
        runTest {
            val items = MutableStateFlow(listOf(item("a"), item("b")))
            val save = CompletableDeferred<Unit>()
            withViewModel(items = { items }, reorder = { save.await() }) { vm ->
                val events = mutableListOf<WatchlistEvent>()
                val snackbarEvents = mutableListOf<SnackbarEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                backgroundScope.launch { vm.snackbarEvents.collect { snackbarEvents += it } }
                runCurrent()
                vm.onIntent(WatchlistIntent.ToggleEdit)
                vm.onIntent(WatchlistIntent.CommitOrder(listOf("b", "a")))
                vm.onIntent(WatchlistIntent.ToggleEdit)
                runCurrent()
                items.value = listOf(item("a", 12.0), item("b", 24.0))
                runCurrent()
                save.completeExceptionally(IllegalStateException("save failed"))
                runCurrent()
                assertEquals(listOf("a", "b"), vm.uiState.value.items.map { it.quoteId })
                assertEquals(12.0, vm.uiState.value.items.first().price)
                assertTrue(events.isEmpty())
                assertEquals(1, snackbarEvents.size)
                assertTrue((snackbarEvents.single() as SnackbarEvent.Error).failure is Failure.Transport.Unknown)
            }
        }

    @Test
    fun rapidOrders_serializeWritesAndKeepNewestOptimisticOrder() =
        runTest {
            val items = MutableStateFlow(listOf(item("a"), item("b"), item("c")))
            val firstSave = CompletableDeferred<Unit>()
            val writes = mutableListOf<List<String>>()
            withViewModel(items = { items }, reorder = {
                writes += it
                if (writes.size == 1) firstSave.await()
                items.value = it.map(::item)
            }) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.CommitOrder(listOf("b", "a", "c")))
                runCurrent()
                vm.onIntent(WatchlistIntent.CommitOrder(listOf("c", "b", "a")))
                runCurrent()
                assertEquals(1, writes.size)
                firstSave.complete(Unit)
                runCurrent()
                assertEquals(listOf(listOf("b", "a", "c"), listOf("c", "b", "a")), writes)
                assertEquals(listOf("c", "b", "a"), vm.uiState.value.items.map { it.quoteId })
            }
        }

    @Test
    fun pendingOrder_mergesExternalAddsAndRemoves() =
        runTest {
            val items = MutableStateFlow(listOf(item("a"), item("b"), item("c")))
            val save = CompletableDeferred<Unit>()
            withViewModel(items = { items }, reorder = { save.await() }) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.CommitOrder(listOf("c", "b", "a")))
                runCurrent()
                items.value = listOf(item("a"), item("c"), item("d"))
                runCurrent()
                assertEquals(listOf("c", "a", "d"), vm.uiState.value.items.map { it.quoteId })
                save.complete(Unit)
                runCurrent()
            }
        }

    @Test
    fun unacknowledgedOrder_eventuallyRestoresAuthoritativeOrder() =
        runTest {
            withViewModel { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.CommitOrder(listOf("b", "a")))
                runCurrent()
                assertEquals(listOf("b", "a"), vm.uiState.value.items.map { it.quoteId })
                advanceTimeBy(1_000.milliseconds)
                runCurrent()
                assertEquals(listOf("a", "b"), vm.uiState.value.items.map { it.quoteId })
            }
        }

    @Test
    fun repeatedObservationFailure_reportsOnlyOnceUntilRecovery() =
        runTest {
            withViewModel(items = { flow { error("offline") } }) { vm ->
                val events = mutableListOf<WatchlistEvent>()
                val snackbarEvents = mutableListOf<SnackbarEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                backgroundScope.launch { vm.snackbarEvents.collect { snackbarEvents += it } }
                runCurrent()
                advanceTimeBy(3_000.milliseconds)
                runCurrent()
                assertTrue(events.isEmpty())
                assertTrue(snackbarEvents.isEmpty())
                assertTrue(vm.uiState.value.loadError is Failure.Transport.Unknown)
                assertFalse(vm.uiState.value.isLoading)
            }
        }

    @Test
    fun observationFailure_exitsLoadingAndResubscribes() =
        runTest {
            var attempts = 0
            withViewModel(items = {
                flow {
                    attempts++
                    if (attempts == 1) error("temporary failure")
                    emit(listOf(item("a")))
                    awaitCancellation()
                }
            }) { vm ->
                runCurrent()
                assertFalse(vm.uiState.value.isLoading)
                advanceTimeBy(1_000.milliseconds)
                runCurrent()
                assertEquals(2, attempts)
                assertEquals(listOf("a"), vm.uiState.value.items.map { it.quoteId })
            }
        }

    @Test
    fun successfulRemoval_updatesMembershipWithoutSuccessEvent() =
        runTest {
            val items = MutableStateFlow(listOf(item("a"), item("b")))
            val removals = mutableListOf<String>()
            withViewModel(items = { items }, remove = { id ->
                removals += id
                items.value = items.value.filterNot { it.quoteId == id }
            }) { vm ->
                val events = mutableListOf<WatchlistEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                runCurrent()
                vm.onIntent(WatchlistIntent.RemoveItem("a"))
                runCurrent()
                assertEquals(listOf("a"), removals)
                assertEquals(listOf("b"), vm.uiState.value.items.map { it.quoteId })
                assertTrue(events.isEmpty())
            }
        }

    @Test
    fun removalSuccess_isNotOverwrittenByStaleQuoteEmission() =
        runTest {
            val items = MutableStateFlow(listOf(item("a"), item("b")))
            withViewModel(items = { items }) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.RemoveItem("a"))
                runCurrent()
                items.value = listOf(item("a", 12.0), item("b", 24.0))
                runCurrent()
                assertEquals(listOf("b"), vm.uiState.value.items.map { it.quoteId })
                assertEquals(24.0, vm.uiState.value.items.single().price)
                items.value = listOf(item("b", 25.0))
                runCurrent()
                // Once the removal is acknowledged, a later external add is legitimate.
                items.value = listOf(item("b", 25.0), item("a", 13.0))
                runCurrent()
                assertEquals(listOf("b", "a"), vm.uiState.value.items.map { it.quoteId })
            }
        }

    @Test
    fun removalAcknowledgedBeforeCompletion_allowsLaterExternalReadd() =
        runTest {
            val items = MutableStateFlow(listOf(item("a"), item("b")))
            val completeRemoval = CompletableDeferred<Unit>()
            withViewModel(
                items = { items },
                remove = { id ->
                    items.value = items.value.filterNot { it.quoteId == id }
                    completeRemoval.await()
                },
            ) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.RemoveItem("a"))
                runCurrent()
                assertEquals(listOf("b"), vm.uiState.value.items.map { it.quoteId })
                completeRemoval.complete(Unit)
                runCurrent()
                items.value = listOf(item("b", 25.0), item("a", 13.0))
                runCurrent()
                assertEquals(listOf("b", "a"), vm.uiState.value.items.map { it.quoteId })
            }
        }

    @Test
    fun failedRemoval_keepsMembershipAndReportsError() =
        runTest {
            withViewModel(remove = { error("remove failed") }) { vm ->
                val events = mutableListOf<WatchlistEvent>()
                val snackbarEvents = mutableListOf<SnackbarEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                backgroundScope.launch { vm.snackbarEvents.collect { snackbarEvents += it } }
                runCurrent()
                vm.onIntent(WatchlistIntent.RemoveItem("a"))
                runCurrent()
                assertTrue(events.isEmpty())
                assertEquals(1, snackbarEvents.size)
                assertTrue(snackbarEvents.single() is SnackbarEvent.Error)
                assertEquals(listOf("a", "b"), vm.uiState.value.items.map { it.quoteId })
            }
        }

    @Test
    fun finishingEditAfterOrderSave_emitsNoSuccessEvent() =
        runTest {
            val items = MutableStateFlow(listOf(item("a"), item("b")))
            withViewModel(items = { items }, reorder = { order -> items.value = order.map(::item) }) { vm ->
                val events = mutableListOf<WatchlistEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                runCurrent()
                vm.onIntent(WatchlistIntent.ToggleEdit)
                vm.onIntent(WatchlistIntent.CommitOrder(listOf("b", "a")))
                vm.onIntent(WatchlistIntent.ToggleEdit)
                runCurrent()
                assertEquals(listOf("b", "a"), vm.uiState.value.items.map { it.quoteId })
                assertFalse(vm.uiState.value.editMode)
                assertTrue(events.isEmpty())
            }
        }

    @Test
    fun editMode_staysAvailableForHoldingsOnlyUpdates() =
        runTest {
            val items = MutableStateFlow(listOf(item("a", holding = true)))
            withViewModel(items = { items }) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.ToggleEdit)
                assertTrue(vm.uiState.value.editMode)
                items.value = listOf(item("a", price = 12.0, holding = true))
                runCurrent()
                assertTrue(vm.uiState.value.editMode)
                assertEquals(12.0, vm.uiState.value.items.single().price)
                assertTrue(vm.uiState.value.items.single().isHolding)
            }
        }

    @Test
    fun emptyList_cannotEnterEditAndClearingListExitsEdit() =
        runTest {
            val items = MutableStateFlow(emptyList<WatchlistItem>())
            withViewModel(items = { items }) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.ToggleEdit)
                assertFalse(vm.uiState.value.editMode)

                items.value = listOf(item("a", holding = true))
                runCurrent()
                vm.onIntent(WatchlistIntent.ToggleEdit)
                assertTrue(vm.uiState.value.editMode)

                items.value = emptyList()
                runCurrent()
                assertTrue(vm.uiState.value.items.isEmpty())
                assertFalse(vm.uiState.value.editMode)
            }
        }

    @Test
    fun removingLastHolding_exitsEditWithoutObserverAcknowledgement() =
        runTest {
            withViewModel(items = { MutableStateFlow(listOf(item("a", holding = true))) }) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.ToggleEdit)
                assertTrue(vm.uiState.value.editMode)
                vm.onIntent(WatchlistIntent.RemoveItem("a"))
                runCurrent()
                assertTrue(vm.uiState.value.items.isEmpty())
                assertFalse(vm.uiState.value.editMode)
            }
        }

    @Test
    fun mixedHoldings_canReorderCompleteListAndKeepBadges() =
        runTest {
            val items = MutableStateFlow(listOf(item("a", holding = true), item("b"), item("c", holding = true)))
            val writes = mutableListOf<List<String>>()
            withViewModel(items = { items }, reorder = { order ->
                writes += order
                val byId = items.value.associateBy { it.quoteId }
                items.value = order.map { byId.getValue(it) }
            }) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.ToggleEdit)
                vm.onIntent(WatchlistIntent.CommitOrder(listOf("c", "b", "a")))
                runCurrent()
                assertEquals(listOf(listOf("c", "b", "a")), writes)
                assertEquals(listOf("c", "b", "a"), vm.uiState.value.items.map { it.quoteId })
                assertEquals(listOf(true, false, true), vm.uiState.value.items.map { it.isHolding })
                assertTrue(vm.uiState.value.editMode)
            }
        }

    @Test
    fun addingResult_clearsSearchAndEmitsOnlyFocusEvent() =
        runTest {
            val additions = mutableListOf<String>()
            withViewModel(add = {
                additions += it.quoteId
                WatchlistAddResult.Added
            }) { vm ->
                val events = mutableListOf<WatchlistEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                runCurrent()
                vm.onIntent(WatchlistIntent.QueryChanged("new"))
                vm.onIntent(WatchlistIntent.AddResult(asset("c")))
                runCurrent()
                assertEquals(listOf("c"), additions)
                assertEquals(listOf<WatchlistEvent>(WatchlistEvent.Added("c")), events)
                assertEquals("", vm.uiState.value.query)
                assertFalse(vm.uiState.value.isSearching)
            }
        }

    @Test
    fun addingFollowedResult_doesNotWriteOrEmitEvent() =
        runTest {
            val additions = mutableListOf<String>()
            withViewModel(add = {
                additions += it.quoteId
                WatchlistAddResult.Added
            }) { vm ->
                val events = mutableListOf<WatchlistEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                runCurrent()
                vm.onIntent(WatchlistIntent.AddResult(asset("a")))
                runCurrent()
                assertTrue(additions.isEmpty())
                assertTrue(events.isEmpty())
            }
        }

    @Test
    fun addingAtLimit_emitsLimitReachedWithoutWriting() =
        runTest {
            val additions = mutableListOf<String>()
            val items = MutableStateFlow((1..100).map { item("q$it") })
            withViewModel(
                items = { items },
                add = {
                    additions += it.quoteId
                    WatchlistAddResult.Added
                },
            ) { vm ->
                val events = mutableListOf<WatchlistEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                runCurrent()

                vm.onIntent(WatchlistIntent.AddResult(asset("new")))
                runCurrent()

                assertTrue(additions.isEmpty())
                assertEquals(listOf<WatchlistEvent>(WatchlistEvent.LimitReached(100)), events)
            }
        }

    @Test
    fun hiddenLocalEntriesStillCountTowardTheLimit() =
        runTest {
            val items = MutableStateFlow(listOf(item("a")))
            val localCount = MutableStateFlow(101)
            withViewModel(
                items = { items },
                localEntryCount = { localCount },
            ) { vm ->
                runCurrent()

                assertTrue(vm.uiState.value.isAtLimit)
                assertEquals(1, vm.uiState.value.overLimitCount)
            }
        }

    @Test
    fun failedAdd_keepsSearchAndReportsErrorInsteadOfFocusEvent() =
        runTest {
            withViewModel(add = { error("add failed") }) { vm ->
                val events = mutableListOf<WatchlistEvent>()
                val snackbarEvents = mutableListOf<SnackbarEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                backgroundScope.launch { vm.snackbarEvents.collect { snackbarEvents += it } }
                runCurrent()
                vm.onIntent(WatchlistIntent.QueryChanged("new"))
                vm.onIntent(WatchlistIntent.AddResult(asset("c")))
                runCurrent()
                assertTrue(events.isEmpty())
                assertEquals(1, snackbarEvents.size)
                assertTrue(snackbarEvents.single() is SnackbarEvent.Error)
                assertEquals("new", vm.uiState.value.query)
                assertEquals(listOf("a", "b"), vm.uiState.value.items.map { it.quoteId })
            }
        }

    @Test
    fun failedSearch_exposesErrorAndRetryReissuesSearch() =
        runTest {
            var attempts = 0
            withViewModel(search = {
                attempts += 1
                if (attempts == 1) error("search failed") else listOf(asset("c"))
            }) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.QueryChanged("new"))
                advanceTimeBy(300.milliseconds)
                runCurrent()
                assertTrue(vm.uiState.value.searchError is Failure.Transport.Unknown)
                assertFalse(vm.uiState.value.isSearching)

                vm.onIntent(WatchlistIntent.RetrySearch)
                advanceTimeBy(300.milliseconds)
                runCurrent()
                assertNull(vm.uiState.value.searchError)
                assertEquals(listOf("c"), vm.uiState.value.searchResults.map { it.quoteId })
            }
        }

    @Test
    fun queryChange_cancelsSearchImmediatelyRatherThanAfterDebounce() =
        runTest {
            var cancelled = false
            withViewModel(search = {
                try {
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }) { vm ->
                runCurrent()
                vm.onIntent(WatchlistIntent.QueryChanged("old"))
                advanceTimeBy(300.milliseconds)
                runCurrent()
                vm.onIntent(WatchlistIntent.QueryChanged("new"))
                runCurrent()
                assertTrue(cancelled)
                assertTrue(vm.uiState.value.isSearching)
                assertTrue(vm.uiState.value.searchResults.isEmpty())
                vm.onIntent(WatchlistIntent.QueryChanged(""))
                runCurrent()
                assertFalse(vm.uiState.value.isSearching)
            }
        }

    @Test
    fun cancelledMutation_doesNotEmitBusinessError() =
        runTest {
            withViewModel(remove = { throw CancellationException("cancelled") }) { vm ->
                val events = mutableListOf<WatchlistEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                runCurrent()
                vm.onIntent(WatchlistIntent.RemoveItem("a"))
                runCurrent()
                assertTrue(events.isEmpty())
                assertEquals(listOf("a", "b"), vm.uiState.value.items.map { it.quoteId })
            }
        }

    @Test
    fun recoverableAttempt_doesNotSwallowCancellation() =
        runTest {
            var cancelled = false
            try {
                watchlistAttempt<Unit> { throw CancellationException("cancelled") }
            } catch (_: CancellationException) {
                cancelled = true
            }
            assertTrue(cancelled)
            assertTrue(watchlistAttempt<Unit> { error("network failure") }.isFailure)
        }

    private suspend fun TestScope.withViewModel(
        items: () -> Flow<List<WatchlistItem>> = { MutableStateFlow(listOf(item("a"), item("b"))) },
        reorder: suspend (List<String>) -> Unit = {},
        remove: suspend (String) -> Unit = {},
        add: suspend (Asset) -> WatchlistAddResult = { WatchlistAddResult.Added },
        search: suspend (String) -> List<Asset> = { emptyList() },
        localEntryCount: () -> Flow<Int> = { flowOf(0) },
        block: suspend TestScope.(WatchlistViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm =
            WatchlistViewModel(
                getWatchlist = items,
                searchAssets = search,
                addToWatchlist = add,
                removeFromWatchlist = remove,
                reorderWatchlist = reorder,
                getBatchQuotes = { emptyList() },
                fetchQuotes = {},
                getRefreshMinutes = { 3 },
                getLocalEntryCount = localEntryCount,
            )
        try {
            block(vm)
        } finally {
            vm.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private fun asset(quoteId: String) =
        Asset(
            innerCode = quoteId,
            code = quoteId,
            name = quoteId,
            pinYin = "",
            id = quoteId,
            jys = "",
            classify = "",
            marketType = "",
            typeName = "",
            securityType = "",
            market = 1,
            typeUS = "",
            quoteId = quoteId,
            unifiedCode = quoteId,
        )

    private fun item(
        quoteId: String,
        price: Double = 0.0,
        holding: Boolean = false,
    ) = WatchlistItem(
        quoteId = quoteId,
        code = quoteId,
        name = quoteId,
        price = price,
        isHolding = holding,
    )
}
