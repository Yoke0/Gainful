package com.yoke.gainful.data.repository

import com.yoke.gainful.database.dao.SyncQueueDao
import com.yoke.gainful.database.model.SyncQueueEntity
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OfflineSyncQueueRepositoryTest {
    @Test
    fun enqueue_deduplicatesSameOperationAndResetsRetryState() =
        runTest {
            val dao = FakeSyncQueueDao()
            val repository = OfflineSyncQueueRepository(dao)

            repository.enqueue("transaction", "tx-1", "CREATE")
            val first = dao.rows.single()
            dao.updateRetry(first.id, retryCount = 3, nextAttemptAt = 500L, failedAt = 400L)

            repository.enqueue("transaction", "tx-1", "CREATE")

            val row = dao.rows.single()
            assertEquals(first.id, row.id)
            assertEquals(0, row.retryCount)
            assertEquals(0L, row.nextAttemptAt)
            assertNull(row.failedAt)
        }

    @Test
    fun enqueue_keepsCreateAndDeleteSeparateInInsertionOrder() =
        runTest {
            val dao = FakeSyncQueueDao()
            val repository = OfflineSyncQueueRepository(dao)

            repository.enqueue("transaction", "tx-1", "CREATE")
            repository.enqueue("transaction", "tx-1", "DELETE")
            repository.enqueue("transaction", "tx-2", "CREATE")

            val items = repository.getAll()
            assertEquals(listOf("tx-1", "tx-1", "tx-2"), items.map { it.entityId })
            assertEquals(listOf("CREATE", "DELETE", "CREATE"), items.map { it.operation })
        }

    @Test
    fun recordRetryAndResetRetries_updatePersistedMetadata() =
        runTest {
            val dao = FakeSyncQueueDao()
            val repository = OfflineSyncQueueRepository(dao)
            repository.enqueue("transaction", "tx-1", "CREATE")
            repository.enqueue("transaction", "tx-2", "DELETE")
            val firstId = repository.getAll().first().id

            repository.recordRetry(firstId, retryCount = 2, nextAttemptAt = 1_000L, failedAt = 900L)

            val retried = repository.getAll().first { it.id == firstId }
            assertEquals(2, retried.retryCount)
            assertEquals(1_000L, retried.nextAttemptAt)
            assertEquals(900L, retried.failedAt)

            repository.resetRetries()

            assertTrue(repository.getAll().all { it.retryCount == 0 && it.nextAttemptAt == 0L && it.failedAt == null })
        }

    @Test
    fun resetTransientRetries_keepsPermanentlyFailedItems() =
        runTest {
            val dao = FakeSyncQueueDao()
            val repository = OfflineSyncQueueRepository(dao)
            repository.enqueue("transaction", "tx-transient", "CREATE")
            repository.enqueue("transaction", "tx-permanent", "CREATE")
            val transientId = repository.getAll().first { it.entityId == "tx-transient" }.id
            val permanentId = repository.getAll().first { it.entityId == "tx-permanent" }.id
            repository.recordRetry(transientId, retryCount = 2, nextAttemptAt = 1_000L, failedAt = null)
            repository.recordRetry(permanentId, retryCount = 5, nextAttemptAt = 0L, failedAt = 900L)

            repository.resetTransientRetries()

            val transient = repository.getAll().first { it.id == transientId }
            val permanent = repository.getAll().first { it.id == permanentId }
            assertEquals(0, transient.retryCount)
            assertEquals(0L, transient.nextAttemptAt)
            assertNull(transient.failedAt)
            assertEquals(5, permanent.retryCount)
            assertEquals(900L, permanent.failedAt)
        }

    @Test
    fun removeByEntityId_removesAllOperationsForEntity() =
        runTest {
            val dao = FakeSyncQueueDao()
            val repository = OfflineSyncQueueRepository(dao)
            repository.enqueue("transaction", "tx-1", "CREATE")
            repository.enqueue("transaction", "tx-1", "DELETE")
            repository.enqueue("transaction", "tx-2", "CREATE")

            repository.removeByEntityId("transaction", "tx-1")

            assertEquals(listOf("tx-2"), repository.getAll().map { it.entityId })
        }

    private class FakeSyncQueueDao : SyncQueueDao {
        val rows = mutableListOf<SyncQueueEntity>()
        private var nextId = 1

        override suspend fun getAll(accountId: String): List<SyncQueueEntity> = rows.sortedBy { it.id }

        override suspend fun count(accountId: String): Int = rows.size

        override suspend fun countByEntity(
            entityType: String,
            entityId: String,
            operation: String,
            accountId: String,
        ): Int =
            rows.count { it.entityType == entityType && it.entityId == entityId && it.operation == operation }

        override suspend fun insert(item: SyncQueueEntity) {
            rows += item.copy(id = nextId++)
        }

        override suspend fun deleteById(id: Int, accountId: String) {
            rows.removeAll { it.id == id }
        }

        override suspend fun deleteByEntity(
            entityType: String,
            entityId: String,
            operation: String,
            accountId: String,
        ) {
            rows.removeAll { it.entityType == entityType && it.entityId == entityId && it.operation == operation }
        }

        override suspend fun deleteByEntityId(entityType: String, entityId: String, accountId: String) {
            rows.removeAll { it.entityType == entityType && it.entityId == entityId }
        }

        override suspend fun deleteAll(accountId: String) {
            rows.clear()
        }

        override suspend fun updateRetry(
            id: Int,
            retryCount: Int,
            nextAttemptAt: Long,
            failedAt: Long?,
            accountId: String,
        ) {
            val index = rows.indexOfFirst { it.id == id }
            if (index >= 0) {
                rows[index] =
                    rows[index].copy(
                        retryCount = retryCount,
                        nextAttemptAt = nextAttemptAt,
                        failedAt = failedAt,
                    )
            }
        }

        override suspend fun resetRetryForEntity(
            entityType: String,
            entityId: String,
            operation: String,
            accountId: String,
        ) {
            for (index in rows.indices) {
                val row = rows[index]
                if (row.entityType == entityType && row.entityId == entityId && row.operation == operation) {
                    rows[index] = row.copy(retryCount = 0, nextAttemptAt = 0L, failedAt = null)
                }
            }
        }

        override suspend fun resetAllRetries(accountId: String) {
            for (index in rows.indices) {
                rows[index] = rows[index].copy(retryCount = 0, nextAttemptAt = 0L, failedAt = null)
            }
        }

        override suspend fun resetTransientRetries(accountId: String) {
            for (index in rows.indices) {
                val row = rows[index]
                if (row.failedAt == null) {
                    rows[index] = row.copy(retryCount = 0, nextAttemptAt = 0L)
                }
            }
        }
    }
}
