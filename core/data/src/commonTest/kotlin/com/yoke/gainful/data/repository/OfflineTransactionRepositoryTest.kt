package com.yoke.gainful.data.repository

import com.yoke.gainful.database.dao.TransactionDao
import com.yoke.gainful.database.model.TransactionEntity
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OfflineTransactionRepositoryTest {
    @Test
    fun mergeServerTransactions_isServerAuthoritativeAndReplacesOlderLocalRows() =
        runTest {
            val dao = FakeTransactionDao()
            val repository = OfflineTransactionRepository(dao)
            dao.rows["tx-1"] =
                entity(
                    id = "tx-1",
                    amount = 10.0,
                    updatedAt = 999L,
                )

            repository.mergeServerTransactions(
                listOf(transaction(id = "tx-1", amount = 20.0, updatedAt = 100L)),
            )

            val merged = dao.rows.getValue("tx-1")
            assertEquals(20.0, merged.amount)
            assertEquals(100L, merged.updatedAt)
        }

    @Test
    fun mergeServerTransactions_insertsNewRowsAndIgnoresEmptyPages() =
        runTest {
            val dao = FakeTransactionDao()
            val repository = OfflineTransactionRepository(dao)

            repository.mergeServerTransactions(emptyList())
            assertTrue(dao.rows.isEmpty())

            repository.mergeServerTransactions(
                listOf(
                    transaction(id = "tx-1", updatedAt = 100L),
                    transaction(id = "tx-2", updatedAt = 200L),
                ),
            )

            assertEquals(setOf("tx-1", "tx-2"), dao.rows.keys)
            assertEquals(setOf("tx-1", "tx-2"), repository.getAllTransactions().map { it.id }.toSet())
        }

    @Test
    fun updateServerUpdatedAt_updatesOnlyServerTimestamp() =
        runTest {
            val dao = FakeTransactionDao()
            val repository = OfflineTransactionRepository(dao)
            dao.rows["tx-1"] = entity(id = "tx-1", amount = 10.0, updatedAt = 0L)

            repository.updateServerUpdatedAt("tx-1", 555L)

            val updated = dao.rows.getValue("tx-1")
            assertEquals(555L, updated.updatedAt)
            assertEquals(10.0, updated.amount)
            assertEquals(222L, updated.timestamp)
            assertEquals(111L, updated.tradeDate)

            // Missing rows are a no-op (the account data may have been cleared mid-flight).
            repository.updateServerUpdatedAt("missing", 777L)
            assertNull(dao.rows["missing"])
        }

    @Test
    fun insertAndDelete_reflectInObservedFlow() =
        runTest {
            val dao = FakeTransactionDao()
            val repository = OfflineTransactionRepository(dao)

            repository.insertTransactions(
                listOf(
                    transaction(id = "tx-1", updatedAt = 0L),
                    transaction(id = "tx-2", updatedAt = 0L),
                ),
            )
            assertEquals(setOf("tx-1", "tx-2"), repository.getTransactions().first().map { it.id }.toSet())

            repository.deleteByIds(listOf("tx-1"))
            assertEquals(listOf("tx-2"), repository.getTransactions().first().map { it.id })

            repository.deleteTransaction("tx-2")
            assertTrue(repository.getTransactions().first().isEmpty())
        }

    @Test
    fun insertWithCreateQueue_insertsLocalRowAndQueuesCreate() =
        runTest {
            val dao = FakeTransactionDao()
            val repository = OfflineTransactionRepository(dao)

            repository.insertTransactionWithCreateQueue(transaction(id = "tx-1", updatedAt = 0L))

            assertEquals(setOf("tx-1"), dao.rows.keys)
            assertEquals(listOf("tx-1"), dao.queuedCreates.map { it.first })
        }

    private class FakeTransactionDao : TransactionDao {
        val rows = linkedMapOf<String, TransactionEntity>()
        val queuedCreates = mutableListOf<Pair<String, Long>>()
        private val state = MutableStateFlow<List<TransactionEntity>>(emptyList())

        override fun getAll(accountId: String): Flow<List<TransactionEntity>> = state

        override fun getByAssetId(assetId: String, accountId: String): Flow<List<TransactionEntity>> =
            MutableStateFlow(rows.values.filter { it.assetId == assetId })

        override suspend fun getAllList(accountId: String): List<TransactionEntity> = rows.values.toList()

        override suspend fun getAllByDateRange(
            startDate: Long,
            endDate: Long,
            accountId: String,
        ): List<TransactionEntity> =
            rows.values.filter { it.tradeDate in startDate..endDate }

        override suspend fun getById(id: String, accountId: String): TransactionEntity? = rows[id]

        override suspend fun insert(transaction: TransactionEntity) {
            rows[transaction.id] = transaction
            publish()
        }

        override suspend fun insertAll(transactions: List<TransactionEntity>) {
            transactions.forEach { rows[it.id] = it }
            publish()
        }

        override suspend fun deleteById(id: String, accountId: String) {
            rows.remove(id)
            publish()
        }

        override suspend fun deleteByIds(ids: List<String>, accountId: String) {
            ids.forEach { rows.remove(it) }
            publish()
        }

        override suspend fun deleteAll(accountId: String) {
            rows.clear()
            publish()
        }

        override suspend fun hasAny(accountId: String): Boolean = rows.isNotEmpty()

        override suspend fun updateServerUpdatedAt(id: String, updatedAt: Long, accountId: String) {
            val existing = rows[id] ?: return
            rows[id] = existing.copy(updatedAt = updatedAt)
            publish()
        }

        override suspend fun enqueueCreate(id: String, createdAt: Long, accountId: String) {
            queuedCreates += id to createdAt
        }

        private fun publish() {
            state.value = rows.values.toList()
        }
    }

    private fun transaction(
        id: String,
        amount: Double = 10.0,
        updatedAt: Long,
    ) = Transaction(
        id = id,
        assetId = "600519",
        type = TransactionType.BUY,
        quantity = 1.0,
        price = 10.0,
        amount = amount,
        tradeDate = 111L,
        timestamp = 222L,
        updatedAt = updatedAt,
    )

    private fun entity(
        id: String,
        amount: Double,
        updatedAt: Long,
    ) = TransactionEntity(
        id = id,
        assetId = "600519",
        type = TransactionType.BUY.value,
        quantity = 1.0,
        price = 10.0,
        amount = amount,
        tradeDate = 111L,
        timestamp = 222L,
        updatedAt = updatedAt,
    )
}
