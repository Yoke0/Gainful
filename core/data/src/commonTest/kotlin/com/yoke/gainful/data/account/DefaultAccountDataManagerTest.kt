package com.yoke.gainful.data.account

import androidx.datastore.core.DataStore
import com.yoke.gainful.database.dao.PnlCacheDao
import com.yoke.gainful.database.dao.SyncQueueDao
import com.yoke.gainful.database.dao.TransactionDao
import com.yoke.gainful.database.model.PnlCacheEntity
import com.yoke.gainful.database.model.SyncQueueEntity
import com.yoke.gainful.database.model.TransactionEntity
import com.yoke.gainful.datastore.AccountStateDataSource
import com.yoke.gainful.datastore.DeviceDataSource
import com.yoke.gainful.datastore.ImportDataSource
import com.yoke.gainful.datastore.SettingsDataSource
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.datastore.UserDataSource
import com.yoke.gainful.datastore.WatchlistDataSource
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.proto.AccountStateProto
import com.yoke.gainful.proto.AppSettingsProto
import com.yoke.gainful.proto.DeviceStateProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.ImportStateProto
import com.yoke.gainful.proto.SyncStateProto
import com.yoke.gainful.proto.UserProfileProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DefaultAccountDataManagerTest {
    @Test
    fun snapshot_emptyStore_reportsNoAccountData() =
        runTest {
            val fixture = Fixture()

            val snapshot = fixture.manager.snapshot()

            assertEquals(AccountDataSnapshot(), snapshot)
            assertFalse(snapshot.hasPendingSyncQueue)
            assertFalse(snapshot.hasAccountData)
        }

    @Test
    fun snapshot_detectsEveryAccountDataSource() =
        runTest {
            val fixture =
                Fixture(
                    initial =
                        GainfulDataProto(
                            watchlist = WatchlistProto(quote_ids = listOf("600000")),
                            import_state =
                                ImportStateProto(
                                    last_import_at = 123L,
                                    last_import_file_name = "trades.csv",
                                    last_import_count = 1,
                                ),
                            sync_state = SyncStateProto(last_transaction_sync_time = 42L),
                        ),
                    transactionDao = FakeTransactionDao(hasTransactions = true),
                    syncQueueDao = FakeSyncQueueDao(pendingCount = 3),
                    pnlCacheDao = FakePnlCacheDao(hasCache = true),
                    migrationDataHandler = FakeMigrationDataHandler(hasData = true),
                )

            val snapshot = fixture.manager.snapshot()

            assertTrue(snapshot.hasTransactions)
            assertEquals(3, snapshot.pendingSyncCount)
            assertTrue(snapshot.hasPendingSyncQueue)
            assertTrue(snapshot.hasWatchlist)
            assertTrue(snapshot.hasPnlCache)
            assertTrue(snapshot.hasImportSummary)
            assertTrue(snapshot.hasSyncCursor)
            assertTrue(snapshot.hasMigrationData)
            assertTrue(snapshot.hasAccountData)
        }

    @Test
    fun snapshot_zeroImportTimestampAndSyncCursor_areNotDetected() =
        runTest {
            val fixture =
                Fixture(
                    initial =
                        GainfulDataProto(
                            import_state = ImportStateProto(last_import_file_name = "trades.csv"),
                            sync_state = SyncStateProto(last_transaction_sync_time = 0L),
                        ),
                )

            val snapshot = fixture.manager.snapshot()

            assertFalse(snapshot.hasImportSummary)
            assertFalse(snapshot.hasSyncCursor)
            assertFalse(snapshot.hasAccountData)
        }

    @Test
    fun snapshot_transactionCursorAlone_countsAsSyncCursor() =
        runTest {
            val fixture =
                Fixture(
                    initial =
                        GainfulDataProto(
                            sync_state =
                                SyncStateProto(
                                    transaction_cursor = "cursor-1",
                                    transaction_cursor_user_id = "user-1",
                                ),
                        ),
                )

            val snapshot = fixture.manager.snapshot()

            assertTrue(snapshot.hasSyncCursor)
            assertTrue(snapshot.hasAccountData)
        }

    @Test
    fun snapshot_lastSyncAtAlone_isNotAccountData() =
        runTest {
            val fixture =
                Fixture(
                    initial = GainfulDataProto(sync_state = SyncStateProto(last_sync_at = 42L)),
                )

            val snapshot = fixture.manager.snapshot()

            assertFalse(snapshot.hasSyncCursor)
            assertFalse(snapshot.hasAccountData)
        }

    @Test
    fun snapshot_migrationDataAlone_countsAsAccountData() =
        runTest {
            val fixture = Fixture(migrationDataHandler = FakeMigrationDataHandler(hasData = true))

            val snapshot = fixture.manager.snapshot()

            assertTrue(snapshot.hasMigrationData)
            assertTrue(snapshot.hasAccountData)
        }

    @Test
    fun clearAccountData_clearsAccountOwnedDataAndPreservesDeviceData() =
        runTest {
            val fixture =
                Fixture(
                    initial =
                        GainfulDataProto(
                            user_profile =
                                UserProfileProto(
                                    id = "user-1",
                                    username = "alice",
                                    email = "alice@example.com",
                                    nickname = "Alice",
                                    avatar_url = "/avatars/alice.png",
                                    created_at = 1_700_000_000_000L,
                                ),
                            app_settings =
                                AppSettingsProto(
                                    refresh_minutes = 10,
                                    open_hour = 9,
                                    open_minute = 30,
                                    close_hour = 15,
                                    close_minute = 0,
                                    gain_loss_color_scheme = GainLossColorScheme.GREEN_UP.ordinal,
                                    last_export_at = 999L,
                                ),
                            sync_state =
                                SyncStateProto(
                                    last_transaction_sync_time = 42L,
                                    last_sync_at = 43L,
                                ),
                            watchlist = WatchlistProto(quote_ids = listOf("600000", "000001")),
                            import_state =
                                ImportStateProto(
                                    last_import_at = 123L,
                                    last_import_file_name = "trades.csv",
                                    last_import_count = 5,
                                    last_import_skipped = 1,
                                ),
                            account_state = AccountStateProto(last_user_id = "user-1"),
                            device_state =
                                DeviceStateProto(
                                    installation_id = "3f2a1c9e-7b4d-4a6e-9c2f-1d8e5b7a6c40",
                                ),
                        ),
                    transactionDao = FakeTransactionDao(hasTransactions = true),
                    syncQueueDao = FakeSyncQueueDao(pendingCount = 2),
                    pnlCacheDao = FakePnlCacheDao(hasCache = true),
                    migrationDataHandler = FakeMigrationDataHandler(hasData = true),
                )

            fixture.manager.clearAccountData()

            // Account-owned data is cleared, including migration data through the injected handler.
            assertEquals(1, fixture.transactionDao.deleteAllCalls)
            assertEquals(1, fixture.syncQueueDao.deleteAllCalls)
            assertEquals(1, fixture.pnlCacheDao.deleteAllCalls)
            assertEquals(1, fixture.migrationDataHandler.clearCalls)
            assertEquals(emptyList(), fixture.watchlistDataSource.quoteIds.first())
            assertEquals(LastImportSummary(), fixture.importDataSource.lastImport.first())
            assertEquals(0L, fixture.syncDataSource.getLastSyncAt())
            assertNull(fixture.syncDataSource.getTransactionCursor())
            assertEquals(0L, fixture.syncDataSource.getLegacyLastTransactionSyncTime())
            assertNull(fixture.accountStateDataSource.getLastUserId())
            assertFalse(fixture.manager.snapshot().hasAccountData)
            assertEquals("3f2a1c9e-7b4d-4a6e-9c2f-1d8e5b7a6c40", fixture.deviceDataSource.getOrCreateInstallationId())

            // Device-level app settings and the auth profile are not touched by the cleaner.
            assertEquals(
                AppSettings(
                    refreshMinutes = 10,
                    openHour = 9,
                    openMinute = 30,
                    closeHour = 15,
                    closeMinute = 0,
                    gainLossColorScheme = GainLossColorScheme.GREEN_UP,
                    lastExportAt = 999L,
                ),
                fixture.settingsDataSource.appSettings.first(),
            )
            assertEquals(
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "alice@example.com",
                    nickname = "Alice",
                    avatarUrl = "/avatars/alice.png",
                    createdAt = 1_700_000_000_000L,
                ),
                fixture.userDataSource.getProfile(),
            )
        }

    @Test
    fun clearAccountData_propagatesCleanupFailure() =
        runTest {
            val fixture =
                Fixture(
                    migrationDataHandler =
                        FakeMigrationDataHandler(
                            hasData = true,
                            clearFailure = IllegalStateException("migration clear failed"),
                        ),
                )

            assertFailsWith<IllegalStateException> { fixture.manager.clearAccountData() }
            assertEquals(1, fixture.migrationDataHandler.clearCalls)
        }

    private class Fixture(
        initial: GainfulDataProto = GainfulDataProto(),
        val transactionDao: FakeTransactionDao = FakeTransactionDao(),
        val syncQueueDao: FakeSyncQueueDao = FakeSyncQueueDao(),
        val pnlCacheDao: FakePnlCacheDao = FakePnlCacheDao(),
        val migrationDataHandler: FakeMigrationDataHandler = FakeMigrationDataHandler(),
    ) {
        private val store = MemoryDataStore(initial)
        val watchlistDataSource = WatchlistDataSource(store)
        val importDataSource = ImportDataSource(store)
        val syncDataSource = SyncDataSource(store)
        val accountStateDataSource = AccountStateDataSource(store)
        val settingsDataSource = SettingsDataSource(store)
        val userDataSource = UserDataSource(store)
        val deviceDataSource = DeviceDataSource(store)

        val manager =
            DefaultAccountDataManager(
                transactionDao = transactionDao,
                syncQueueDao = syncQueueDao,
                pnlCacheDao = pnlCacheDao,
                watchlistDataSource = watchlistDataSource,
                importDataSource = importDataSource,
                syncDataSource = syncDataSource,
                accountStateDataSource = accountStateDataSource,
                migrationDataHandler = migrationDataHandler,
            )
    }

    private class MemoryDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto {
            val updated = transform(state.value)
            // Exercise on-disk protobuf encoding rather than only copying in-memory values.
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }

    private class FakeTransactionDao(
        var hasTransactions: Boolean = false,
    ) : TransactionDao {
        var deleteAllCalls = 0
            private set

        override fun getAll(accountId: String): Flow<List<TransactionEntity>> = MutableStateFlow(emptyList())

        override fun getByAssetId(assetId: String, accountId: String): Flow<List<TransactionEntity>> =
            MutableStateFlow(emptyList())

        override suspend fun getAllList(accountId: String): List<TransactionEntity> = emptyList()

        override suspend fun getAllByDateRange(
            startDate: Long,
            endDate: Long,
            accountId: String,
        ): List<TransactionEntity> = emptyList()

        override suspend fun getById(id: String, accountId: String): TransactionEntity? = null

        override suspend fun insert(transaction: TransactionEntity) = Unit

        override suspend fun insertAll(transactions: List<TransactionEntity>) = Unit

        override suspend fun deleteById(id: String, accountId: String) = Unit

        override suspend fun deleteByIds(ids: List<String>, accountId: String) = Unit

        override suspend fun deleteAll(accountId: String) {
            deleteAllCalls++
            hasTransactions = false
        }

        override suspend fun updateServerUpdatedAt(
            id: String,
            updatedAt: Long,
            accountId: String,
        ) = Unit

        override suspend fun enqueueCreate(id: String, createdAt: Long, accountId: String) = Unit

        override suspend fun hasAny(accountId: String): Boolean = hasTransactions
    }

    private class FakeSyncQueueDao(
        var pendingCount: Int = 0,
    ) : SyncQueueDao {
        var deleteAllCalls = 0
            private set

        override suspend fun getAll(accountId: String): List<SyncQueueEntity> = emptyList()

        override suspend fun count(accountId: String): Int = pendingCount

        override suspend fun countByEntity(
            entityType: String,
            entityId: String,
            operation: String,
            accountId: String,
        ): Int = 0

        override suspend fun insert(item: SyncQueueEntity) = Unit

        override suspend fun deleteById(id: Int, accountId: String) = Unit

        override suspend fun deleteByEntity(
            entityType: String,
            entityId: String,
            operation: String,
            accountId: String,
        ) = Unit

        override suspend fun deleteByEntityId(
            entityType: String,
            entityId: String,
            accountId: String,
        ) = Unit

        override suspend fun deleteAll(accountId: String) {
            deleteAllCalls++
            pendingCount = 0
        }

        override suspend fun updateRetry(
            id: Int,
            retryCount: Int,
            nextAttemptAt: Long,
            failedAt: Long?,
            accountId: String,
        ) = Unit

        override suspend fun resetRetryForEntity(
            entityType: String,
            entityId: String,
            operation: String,
            accountId: String,
        ) = Unit

        override suspend fun resetAllRetries(accountId: String) = Unit

        override suspend fun resetTransientRetries(accountId: String) = Unit
    }

    private class FakePnlCacheDao(
        var hasCache: Boolean = false,
    ) : PnlCacheDao {
        var deleteAllCalls = 0
            private set

        override suspend fun getByDateRange(
            startDate: String,
            endDate: String,
            accountId: String,
        ): List<PnlCacheEntity> = emptyList()

        override suspend fun insertAll(entities: List<PnlCacheEntity>) = Unit

        override suspend fun deleteAll(accountId: String) {
            deleteAllCalls++
            hasCache = false
        }

        override suspend fun hasAny(accountId: String): Boolean = hasCache
    }

    private class FakeMigrationDataHandler(
        var hasData: Boolean = false,
        private val clearFailure: Throwable? = null,
    ) : MigrationDataHandler {
        var clearCalls = 0
            private set

        override suspend fun hasMigrationData(): Boolean = hasData

        override suspend fun clearMigrationData() {
            clearCalls++
            clearFailure?.let { throw it }
            hasData = false
        }
    }
}
