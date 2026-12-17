package com.yoke.gainful.feature.transactions.overview

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.common.time.TimeMonitor
import com.yoke.gainful.common.time.TimeSnapshot
import com.yoke.gainful.domain.usecase.transaction.TransactionWithAsset
import com.yoke.gainful.feature.transactions.FixedTimeMonitor
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModelTest {
    @Test
    fun exposesMonitorTimeState() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val monitor = MutableTimeMonitor(TimeSnapshot(LocalDate(2026, 12, 10), TimeZone.UTC))
            val vm =
                TransactionsViewModel(
                    getTransactionsWithAssets = { MutableStateFlow(emptyList()) },
                    deleteTransactionAction = {},
                    timeMonitor = monitor,
                )
            try {
                runCurrent()
                assertEquals(monitor.time.value, vm.uiState.value.time)

                val next = TimeSnapshot(LocalDate(2026, 12, 11), TimeZone.of("Asia/Tokyo"))
                monitor.update(next)
                runCurrent()
                assertEquals(next, vm.uiState.value.time)
            } finally {
                vm.viewModelScope.cancel()
                Dispatchers.resetMain()
            }
        }

    @Test
    fun deletion_emitsSuccessOnlyAfterCompletion() =
        runTest {
            val deletion = CompletableDeferred<Unit>()
            val items = MutableStateFlow(listOf(item("a")))
            withViewModel(items = { items }, delete = { id ->
                assertEquals("a", id)
                deletion.await()
                items.value = emptyList()
            }) { vm ->
                val events = mutableListOf<TransactionsEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                runCurrent()
                vm.onIntent(TransactionsIntent.SelectTransaction("a"))
                vm.onIntent(TransactionsIntent.DeleteTransaction("a"))
                runCurrent()
                assertTrue(events.isEmpty())
                assertEquals(listOf("a"), vm.uiState.value.transactions.map { it.id })
                assertNull(vm.uiState.value.selectedTransaction)
                deletion.complete(Unit)
                runCurrent()
                assertEquals(listOf<TransactionsEvent>(TransactionsEvent.Deleted), events)
                assertTrue(vm.uiState.value.transactions.isEmpty())
            }
        }

    @Test
    fun failedDeletion_emitsOnlyFailureAndKeepsRecord() =
        runTest {
            withViewModel(delete = { error("delete failed") }) { vm ->
                val events = mutableListOf<TransactionsEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                runCurrent()
                vm.onIntent(TransactionsIntent.DeleteTransaction("a"))
                runCurrent()
                assertEquals(listOf<TransactionsEvent>(TransactionsEvent.DeleteFailed("delete failed")), events)
                assertEquals(listOf("a"), vm.uiState.value.transactions.map { it.id })
            }
        }

    @Test
    fun cancelledDeletion_emitsNoSuccessOrFailure() =
        runTest {
            withViewModel(delete = { throw CancellationException("cancelled") }) { vm ->
                val events = mutableListOf<TransactionsEvent>()
                backgroundScope.launch { vm.events.collect { events += it } }
                runCurrent()
                vm.onIntent(TransactionsIntent.DeleteTransaction("a"))
                runCurrent()
                assertTrue(events.isEmpty())
                assertEquals(listOf("a"), vm.uiState.value.transactions.map { it.id })
            }
        }

    @Test
    fun repeatedLoad_keepsOneActiveCollector() =
        runTest {
            val items = MutableStateFlow(listOf(item("a")))
            var subscriptions = 0
            withViewModel(items = {
                flow {
                    subscriptions++
                    items.collect { emit(it) }
                }
            }) { vm ->
                vm.onIntent(TransactionsIntent.LoadTransactions)
                vm.onIntent(TransactionsIntent.LoadTransactions)
                runCurrent()
                assertEquals(1, subscriptions)
                vm.onIntent(TransactionsIntent.LoadTransactions)
                items.value = listOf(item("b"))
                runCurrent()
                assertEquals(1, subscriptions)
                assertEquals(listOf("b"), vm.uiState.value.transactions.map { it.id })
            }
        }

    @Test
    fun setFilter_normalizesEmptyCustomDateRange() =
        runTest {
            withViewModel { vm ->
                vm.onIntent(
                    TransactionsIntent.SetFilter(
                        TransactionFilter(
                            type = TransactionType.BUY,
                            datePreset = TransactionDatePreset.CUSTOM,
                        ),
                    ),
                )
                assertEquals(TransactionDatePreset.ALL, vm.uiState.value.filter.datePreset)
                assertEquals(TransactionType.BUY, vm.uiState.value.filter.type)
            }
        }

    @Test
    fun transactionEmission_preservesFiltersAndUpdatesSelectedRecord() =
        runTest {
            val items = MutableStateFlow(listOf(item("a")))
            withViewModel(items = { items }) { vm ->
                runCurrent()
                val filter =
                    TransactionFilter(
                        type = TransactionType.BUY,
                        datePreset = TransactionDatePreset.LAST_MONTH,
                        assetId = "a",
                    )
                vm.onIntent(TransactionsIntent.SetFilter(filter))
                vm.onIntent(TransactionsIntent.SelectTransaction("a"))
                items.value = listOf(item("a", amount = 120.0))
                runCurrent()
                assertEquals(filter, vm.uiState.value.filter)
                assertEquals(120.0, vm.uiState.value.selectedTransaction?.amount)
                items.value = emptyList()
                runCurrent()
                assertNull(vm.uiState.value.selectedTransactionId)
                assertEquals(filter, vm.uiState.value.filter)
            }
        }

    private suspend fun TestScope.withViewModel(
        items: () -> Flow<List<TransactionWithAsset>> = { MutableStateFlow(listOf(item("a"))) },
        delete: suspend (String) -> Unit = {},
        block: suspend TestScope.(TransactionsViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm =
            TransactionsViewModel(
                getTransactionsWithAssets = items,
                deleteTransactionAction = delete,
                timeMonitor = FixedTimeMonitor(),
            )
        try {
            block(vm)
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private fun item(id: String, amount: Double = 105.0) =
        TransactionWithAsset(
            transaction =
                Transaction(
                    id = id,
                    assetId = id,
                    type = TransactionType.BUY,
                    quantity = 10.0,
                    price = 10.0,
                    amount = amount,
                    tradeDate = 0L,
                    timestamp = 0L,
                ),
            code = id,
            name = id,
            pinYin = id,
        )
}

private class MutableTimeMonitor(initial: TimeSnapshot) : TimeMonitor {
    private val state = MutableStateFlow(initial)
    override val time: StateFlow<TimeSnapshot> = state

    override fun now(): Instant = Instant.fromEpochMilliseconds(0)

    override fun timeZone(): TimeZone = state.value.timeZone

    fun update(snapshot: TimeSnapshot) {
        state.value = snapshot
    }
}
