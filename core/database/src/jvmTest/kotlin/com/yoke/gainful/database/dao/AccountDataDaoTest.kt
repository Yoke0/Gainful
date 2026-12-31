package com.yoke.gainful.database.dao

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.yoke.gainful.database.GainfulDatabase
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.model.PnlCacheEntity
import com.yoke.gainful.database.model.SyncQueueEntity
import com.yoke.gainful.database.model.TransactionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountDataDaoTest {
    @Test
    fun emptyTables_reportNoAccountData() =
        runTest {
            val database = database()
            try {
                assertFalse(database.transactionDao().hasAny())
                assertEquals(0, database.syncQueueDao().count())
                assertFalse(database.pnlCacheDao().hasAny())
            } finally {
                database.close()
            }
        }

    @Test
    fun insertedRows_areDetectedAndDeleteAllResetsDetection() =
        runTest {
            val database = database()
            try {
                val transactionDao = database.transactionDao()
                transactionDao.insert(transaction("transaction-1"))
                assertTrue(transactionDao.hasAny())
                transactionDao.deleteAll()
                assertFalse(transactionDao.hasAny())

                val syncQueueDao = database.syncQueueDao()
                syncQueueDao.insert(syncItem(entityId = "transaction-1", operation = "create"))
                syncQueueDao.insert(syncItem(entityId = "transaction-2", operation = "delete"))
                assertEquals(2, syncQueueDao.count())
                syncQueueDao.deleteAll()
                assertEquals(0, syncQueueDao.count())

                val pnlCacheDao = database.pnlCacheDao()
                pnlCacheDao.insertAll(listOf(PnlCacheEntity(date = "2026-11-03", pnl = 10.0, lastUpdated = 1L)))
                assertTrue(pnlCacheDao.hasAny())
                pnlCacheDao.deleteAll()
                assertFalse(pnlCacheDao.hasAny())
            } finally {
                database.close()
            }
        }

    @Test
    fun insertWithCreateQueue_writesTransactionAndOutboxRowAtomically() =
        runTest {
            val database = database()
            try {
                val transactionDao = database.transactionDao()
                val syncQueueDao = database.syncQueueDao()

                transactionDao.insertWithCreateQueue(transaction("tx-1"), createdAt = 123L)
                transactionDao.insertAllWithCreateQueue(
                    listOf(transaction("tx-2"), transaction("tx-3")),
                    createdAt = 456L,
                )

                assertEquals(setOf("tx-1", "tx-2", "tx-3"), transactionDao.getAllList().map { it.id }.toSet())
                assertEquals(3, syncQueueDao.count())
                val queued = syncQueueDao.getAll()
                assertEquals(setOf("tx-1", "tx-2", "tx-3"), queued.map { it.entityId }.toSet())
                assertTrue(queued.all { it.operation == "CREATE" })
            } finally {
                database.close()
            }
        }

    @Test
    fun backupAndClearTransactions_copiesRowsReplacesOldBackupAndClearsLocalAtomically() =
        runTest {
            val database = database()
            try {
                val transactionDao = database.transactionDao()
                val migrationDao = database.transactionMigrationDao()
                transactionDao.insert(transaction("tx-1"))
                transactionDao.insert(transaction("tx-2"))

                val firstBackup = migrationDao.backupAndClearTransactions()
                assertEquals(setOf("tx-1", "tx-2"), firstBackup.map { it.id }.toSet())
                assertFalse(transactionDao.hasAny())
                assertTrue(migrationDao.hasBackup())
                assertEquals(setOf("tx-1", "tx-2"), migrationDao.getBackup().map { it.id }.toSet())

                // A newer backup replaces the previous one; later local writes remain untouched.
                transactionDao.insert(transaction("tx-3"))
                val secondBackup = migrationDao.backupAndClearTransactions()
                assertEquals(listOf("tx-3"), secondBackup.map { it.id })
                assertEquals(listOf("tx-3"), migrationDao.getBackup().map { it.id })
                assertFalse(transactionDao.hasAny())

                // A row written after the backup/clear transaction stays local and is not in backup.
                transactionDao.insert(transaction("tx-4"))
                assertEquals(listOf("tx-4"), transactionDao.getAllList().map { it.id })
                assertEquals(listOf("tx-3"), migrationDao.getBackup().map { it.id })

                migrationDao.deleteBackup()
                assertFalse(migrationDao.hasBackup())
                assertEquals(listOf("tx-4"), transactionDao.getAllList().map { it.id })
            } finally {
                database.close()
            }
        }

    @Test
    fun backupAndClearTransactions_neverLosesConcurrentWrites() =
        runTest {
            val database = database()
            try {
                val transactionDao = database.transactionDao()
                val migrationDao = database.transactionMigrationDao()
                val initialIds = (0 until 10).map { "initial-$it" }
                val concurrentIds = (0 until 10).map { "concurrent-$it" }
                transactionDao.insertAll(initialIds.map { transaction(it) })

                val writers =
                    concurrentIds.map { id ->
                        launch(Dispatchers.Default) {
                            transactionDao.insert(transaction(id))
                        }
                    }
                val backedUp = migrationDao.backupAndClearTransactions()
                writers.joinAll()

                val backupIds = migrationDao.getBackup().map { it.id }
                val localIds = transactionDao.getAllList().map { it.id }
                // Every row is either backed up or still local: the atomic transaction never
                // drops a write that raced with it.
                assertEquals((initialIds + concurrentIds).toSet(), (backupIds + localIds).toSet())
                assertEquals(backedUp.map { it.id }.toSet(), backupIds.toSet())
                assertTrue(backupIds.isNotEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun backupAndClearTransactions_keepsRowsWithPendingQueueWorkLocal() =
        runTest {
            val database = database()
            try {
                val transactionDao = database.transactionDao()
                val syncQueueDao = database.syncQueueDao()
                val migrationDao = database.transactionMigrationDao()
                transactionDao.insert(transaction("synced"))
                transactionDao.insert(transaction("queued"))
                syncQueueDao.insert(syncItem(entityId = "queued", operation = "CREATE"))

                val backedUp = migrationDao.backupAndClearTransactions()

                assertEquals(setOf("synced", "queued"), backedUp.map { it.id }.toSet())
                assertEquals(setOf("synced", "queued"), migrationDao.getBackup().map { it.id }.toSet())
                // The unsynced row stays local so the post-migration queue push can upload it.
                assertEquals(listOf("queued"), transactionDao.getAllList().map { it.id })
            } finally {
                database.close()
            }
        }

    @Test
    fun backupAndClearTransactions_preservesAllTransactionFields() =
        runTest {
            val database = database()
            try {
                val transactionDao = database.transactionDao()
                val migrationDao = database.transactionMigrationDao()
                val original = transaction("tx-1").copy(updatedAt = 987L)
                transactionDao.insert(original)

                migrationDao.backupAndClearTransactions()

                val backup = migrationDao.getBackup().single()
                assertEquals(original.id, backup.id)
                assertEquals(original.assetId, backup.assetId)
                assertEquals(original.type, backup.type)
                assertEquals(original.quantity, backup.quantity)
                assertEquals(original.price, backup.price)
                assertEquals(original.amount, backup.amount)
                assertEquals(original.tradeDate, backup.tradeDate)
                assertEquals(original.timestamp, backup.timestamp)
                assertEquals(original.updatedAt, backup.updatedAt)
            } finally {
                database.close()
            }
        }

    @Test
    fun syncQueue_ordersByInsertionAndPersistsRetryMetadata() =
        runTest {
            val database = database()
            try {
                val syncQueueDao = database.syncQueueDao()
                syncQueueDao.insert(syncItem(entityId = "tx-1", operation = "CREATE"))
                syncQueueDao.insert(syncItem(entityId = "tx-1", operation = "DELETE"))
                syncQueueDao.insert(syncItem(entityId = "tx-2", operation = "CREATE"))

                val items = syncQueueDao.getAll()
                assertEquals(listOf("CREATE", "DELETE", "CREATE"), items.map { it.operation })
                assertEquals(listOf("tx-1", "tx-1", "tx-2"), items.map { it.entityId })

                val first = items.first()
                syncQueueDao.updateRetry(
                    id = first.id,
                    retryCount = 2,
                    nextAttemptAt = 1_000L,
                    failedAt = 900L,
                )
                val updated = syncQueueDao.getAll().first()
                assertEquals(2, updated.retryCount)
                assertEquals(1_000L, updated.nextAttemptAt)
                assertEquals(900L, updated.failedAt)

                syncQueueDao.resetRetryForEntity("transaction", "tx-1", "CREATE")
                val reset = syncQueueDao.getAll().first()
                assertEquals(0, reset.retryCount)
                assertEquals(0L, reset.nextAttemptAt)
                assertEquals(null, reset.failedAt)

                syncQueueDao.updateRetry(first.id, retryCount = 5, nextAttemptAt = 2_000L, failedAt = 1_500L)
                syncQueueDao.resetAllRetries()
                val allReset = syncQueueDao.getAll().first()
                assertEquals(0, allReset.retryCount)
                assertEquals(0L, allReset.nextAttemptAt)
                assertEquals(null, allReset.failedAt)

                assertEquals(1, syncQueueDao.countByEntity("transaction", "tx-1", "CREATE"))
                assertEquals(0, syncQueueDao.countByEntity("transaction", "tx-1", "UPDATE"))
            } finally {
                database.close()
            }
        }

    @Test
    fun accountScopedQueries_isolateTransactionsQueuesAndPnl() =
        runTest {
            val database = database()
            try {
                val transactionDao = database.transactionDao()
                transactionDao.insert(transaction("shared-id", accountId = "a"))
                transactionDao.insert(transaction("shared-id", accountId = "b"))
                transactionDao.insert(transaction("only-a", accountId = "a"))

                assertEquals(
                    setOf("shared-id", "only-a"),
                    transactionDao.getAllList("a").map { it.id }.toSet(),
                )
                assertEquals(listOf("shared-id"), transactionDao.getAllList("b").map { it.id })
                assertFalse(transactionDao.hasAny("c"))

                transactionDao.deleteAll("a")
                assertFalse(transactionDao.hasAny("a"))
                assertTrue(transactionDao.hasAny("b"))
                assertEquals(listOf("shared-id"), transactionDao.getAllList("b").map { it.id })

                val syncQueueDao = database.syncQueueDao()
                syncQueueDao.insert(syncItem(entityId = "shared-id", operation = "CREATE", accountId = "a"))
                syncQueueDao.insert(syncItem(entityId = "shared-id", operation = "CREATE", accountId = "b"))
                assertEquals(1, syncQueueDao.countByEntity("transaction", "shared-id", "CREATE", "a"))
                assertEquals(1, syncQueueDao.countByEntity("transaction", "shared-id", "CREATE", "b"))
                syncQueueDao.deleteAll("a")
                assertEquals(0, syncQueueDao.count("a"))
                assertEquals(1, syncQueueDao.count("b"))

                val pnlCacheDao = database.pnlCacheDao()
                pnlCacheDao.insertAll(
                    listOf(
                        PnlCacheEntity(accountId = "a", date = "2026-11-03", pnl = 10.0, lastUpdated = 1L),
                        PnlCacheEntity(accountId = "b", date = "2026-11-03", pnl = 20.0, lastUpdated = 1L),
                    ),
                )
                assertEquals(10.0, pnlCacheDao.getByDateRange("2026-11-01", "2026-11-30", "a").single().pnl)
                assertEquals(20.0, pnlCacheDao.getByDateRange("2026-11-01", "2026-11-30", "b").single().pnl)
                pnlCacheDao.deleteAll("a")
                assertFalse(pnlCacheDao.hasAny("a"))
                assertTrue(pnlCacheDao.hasAny("b"))
            } finally {
                database.close()
            }
        }

    @Test
    fun backupAndClearTransactions_isAccountScoped() =
        runTest {
            val database = database()
            try {
                val transactionDao = database.transactionDao()
                val migrationDao = database.transactionMigrationDao()
                transactionDao.insert(transaction("shared-id", accountId = "a"))
                transactionDao.insert(transaction("shared-id", accountId = "b"))

                val backedUp = migrationDao.backupAndClearTransactions("a")

                assertEquals(listOf("shared-id"), backedUp.map { it.id })
                assertEquals("a", backedUp.single().accountId)
                assertFalse(transactionDao.hasAny("a"))
                assertTrue(transactionDao.hasAny("b"))
                assertEquals(listOf("shared-id"), migrationDao.getBackup("a").map { it.id })
                assertFalse(migrationDao.hasBackup("b"))
            } finally {
                database.close()
            }
        }

    private fun database(): GainfulDatabase =
        Room.inMemoryDatabaseBuilder<GainfulDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()

    private fun transaction(
        id: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) =
        TransactionEntity(
            accountId = accountId,
            id = id,
            assetId = "asset-1",
            type = 0,
            quantity = 10.0,
            price = 1.0,
            amount = 10.0,
            tradeDate = 100L,
            timestamp = 100L,
            updatedAt = 100L,
        )

    private fun syncItem(
        entityId: String,
        operation: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) = SyncQueueEntity(
        accountId = accountId,
        entityType = "transaction",
        entityId = entityId,
        operation = operation,
        createdAt = 100L,
    )
}
