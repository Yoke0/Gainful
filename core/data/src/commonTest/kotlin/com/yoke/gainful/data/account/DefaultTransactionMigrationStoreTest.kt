package com.yoke.gainful.data.account

import androidx.datastore.core.DataStore
import com.yoke.gainful.database.dao.TransactionMigrationDao
import com.yoke.gainful.database.model.TransactionEntity
import com.yoke.gainful.database.model.TransactionMigrationBackupEntity
import com.yoke.gainful.datastore.MigrationDataSource
import com.yoke.gainful.datastore.SettingsDataSource
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.proto.AppSettingsProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.MigrationStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DefaultTransactionMigrationStoreTest {
    @Test
    fun stateTransitions_persistOwnerAndStatus() =
        runTest {
            val fixture = Fixture()

            assertEquals(TransactionMigrationState(), fixture.store.getState())
            assertFalse(fixture.store.hasMigrationData())

            fixture.store.markPending("user-1")
            assertEquals(TransactionMigrationState(TransactionMigrationStatus.PENDING, "user-1"), fixture.store.getState())
            assertTrue(fixture.store.hasMigrationData())

            fixture.store.markMigrating("user-1")
            assertEquals(TransactionMigrationState(TransactionMigrationStatus.MIGRATING, "user-1"), fixture.store.getState())

            fixture.store.markCompleted("user-1")
            assertEquals(TransactionMigrationState(TransactionMigrationStatus.COMPLETED, "user-1"), fixture.store.getState())
            // Completed metadata is account-owned (cleared by clearMigrationData) but is not data
            // that should keep AccountDataChecker.hasAccountData true.
            assertFalse(fixture.store.hasMigrationData())
        }

    @Test
    fun completedStateWithBackup_stillCountsAsMigrationData() =
        runTest {
            val fixture = Fixture()
            fixture.dao.local += transaction("tx-1", updatedAt = 0L)
            fixture.store.markCompleted("user-1")
            fixture.store.backupAndClearTransactions()

            assertTrue(fixture.store.hasBackup())
            assertTrue(fixture.store.hasMigrationData())

            fixture.store.deleteBackup()
            assertFalse(fixture.store.hasMigrationData())
        }

    @Test
    fun backupAndClearTransactions_movesLocalRowsIntoBackup() =
        runTest {
            val fixture = Fixture()
            val first = transaction("tx-1", updatedAt = 0L)
            val second = transaction("tx-2", updatedAt = 500L)
            fixture.dao.local += listOf(first, second)

            val backedUp = fixture.store.backupAndClearTransactions()

            assertEquals(setOf("tx-1", "tx-2"), backedUp.map { it.id }.toSet())
            assertEquals(TransactionType.BUY, backedUp.first { it.id == "tx-2" }.type)
            assertEquals(500L, backedUp.first { it.id == "tx-2" }.updatedAt)
            assertTrue(fixture.dao.local.isEmpty())
            assertTrue(fixture.store.hasBackup())
            assertTrue(fixture.store.hasMigrationData())
            assertEquals(setOf("tx-1", "tx-2"), fixture.store.getBackup().map { it.id }.toSet())
        }

    @Test
    fun backup_replacesPreviousBackupAndKeepsNewLocalWrites() =
        runTest {
            val fixture = Fixture()
            fixture.dao.local += transaction("old", updatedAt = 0L)
            fixture.store.backupAndClearTransactions()

            fixture.dao.local += transaction("new", updatedAt = 0L)
            fixture.store.backupAndClearTransactions()

            assertEquals(listOf("new"), fixture.store.getBackup().map { it.id })
            assertTrue(fixture.dao.local.isEmpty())

            fixture.dao.local += transaction("after", updatedAt = 0L)
            assertEquals(listOf("after"), fixture.dao.local.map { it.id })
            assertEquals(listOf("new"), fixture.store.getBackup().map { it.id })
        }

    @Test
    fun deleteBackup_keepsMigrationStateUntilCompleted() =
        runTest {
            val fixture = Fixture()
            fixture.dao.local += transaction("tx-1", updatedAt = 0L)
            fixture.store.markMigrating("user-1")
            fixture.store.backupAndClearTransactions()

            fixture.store.deleteBackup()

            assertFalse(fixture.store.hasBackup())
            assertEquals(TransactionMigrationStatus.MIGRATING, fixture.store.getState().status)
            assertTrue(fixture.store.hasMigrationData())
        }

    @Test
    fun clearMigrationData_clearsBackupAndStateButKeepsDeviceSettings() =
        runTest {
            val fixture = Fixture(initial = GainfulDataProto(app_settings = AppSettingsProto(refresh_minutes = 10)))
            fixture.dao.local += transaction("tx-1", updatedAt = 0L)
            fixture.store.markMigrating("user-1")
            fixture.store.backupAndClearTransactions()

            fixture.store.clearMigrationData()

            assertEquals(TransactionMigrationState(), fixture.store.getState())
            assertFalse(fixture.store.hasBackup())
            assertFalse(fixture.store.hasMigrationData())
            assertEquals(10, fixture.settingsDataSource.appSettings.first().refreshMinutes)
        }

    @Test
    fun migrationState_readsUnknownPersistedStatusSafely() =
        runTest {
            val fixture =
                Fixture(
                    initial =
                        GainfulDataProto(
                            migration_state = MigrationStateProto(status = 99, owner_user_id = "user-1"),
                        ),
                )

            assertEquals(
                TransactionMigrationState(TransactionMigrationStatus.UNINITIALIZED, "user-1"),
                fixture.store.getState(),
            )
            assertFalse(fixture.store.hasMigrationData())
        }

    private class Fixture(
        initial: GainfulDataProto = GainfulDataProto(),
    ) {
        private val dataStore = MemoryDataStore(initial)
        val dao = FakeMigrationDao()
        val settingsDataSource = SettingsDataSource(dataStore)
        val store: TransactionMigrationStore =
            DefaultTransactionMigrationStore(dao, MigrationDataSource(dataStore))
    }

    private class FakeMigrationDao : TransactionMigrationDao() {
        val local = mutableListOf<TransactionEntity>()
        private val backupRows = mutableListOf<TransactionMigrationBackupEntity>()

        override suspend fun getAllTransactions(accountId: String): List<TransactionEntity> = local.toList()

        override suspend fun getBackup(accountId: String): List<TransactionMigrationBackupEntity> = backupRows.toList()

        override suspend fun hasBackup(accountId: String): Boolean = backupRows.isNotEmpty()

        override suspend fun deleteBackup(accountId: String) {
            backupRows.clear()
        }

        override suspend fun clearSyncedTransactions(accountId: String) {
            local.clear()
        }

        override suspend fun insertBackup(transactions: List<TransactionMigrationBackupEntity>) {
            backupRows += transactions
        }
    }

    private class MemoryDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto {
            val updated = transform(state.value)
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }

    private fun transaction(
        id: String,
        updatedAt: Long,
    ) = TransactionEntity(
        id = id,
        assetId = "600519",
        type = TransactionType.BUY.value,
        quantity = 10.0,
        price = 100.0,
        amount = 1000.0,
        tradeDate = 111L,
        timestamp = 222L,
        updatedAt = updatedAt,
    )
}
