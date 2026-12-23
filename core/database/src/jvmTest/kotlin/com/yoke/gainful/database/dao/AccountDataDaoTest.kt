package com.yoke.gainful.database.dao

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.yoke.gainful.database.GainfulDatabase
import com.yoke.gainful.database.model.PnlCacheEntity
import com.yoke.gainful.database.model.SyncQueueEntity
import com.yoke.gainful.database.model.TransactionEntity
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

    private fun database(): GainfulDatabase =
        Room.inMemoryDatabaseBuilder<GainfulDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()

    private fun transaction(id: String) =
        TransactionEntity(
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
    ) = SyncQueueEntity(
        entityType = "transaction",
        entityId = entityId,
        operation = operation,
        createdAt = 100L,
    )
}
