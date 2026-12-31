package com.yoke.gainful.data.account

import androidx.datastore.core.DataStore
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.dao.LegacyAccountMigrationDao
import com.yoke.gainful.proto.AccountDataProto
import com.yoke.gainful.proto.AccountStateProto
import com.yoke.gainful.proto.AppSettingsProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.ImportStateProto
import com.yoke.gainful.proto.MigrationStateProto
import com.yoke.gainful.proto.SyncStateProto
import com.yoke.gainful.proto.UserProfileProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LegacyAccountDataMigratorTest {
    @Test
    fun migratesKnownOwnerAndClearsLegacyFields() =
        runTest {
            val store =
                MemoryDataStore(
                    legacyRoot(
                        lastUserId = "user-a",
                        profileId = "user-a",
                    ),
                )
            val dao = FakeMigrationDao(legacyRows = true)

            val result = LegacyAccountDataMigrator(store, dao, now = { 99L }).migrate()

            assertEquals(LegacyAccountMigrationResult.Migrated("user-a"), result)
            val root = store.data.first()
            assertEquals("alice", root.local_accounts["user-a"]?.username)
            assertEquals(7, root.accounts["user-a"]?.settings?.refresh_minutes)
            assertEquals(456L, root.accounts["user-a"]?.settings?.last_quote_refresh_at)
            assertEquals(listOf("600519"), root.accounts["user-a"]?.watchlist?.quote_ids)
            assertEquals("cursor", root.accounts["user-a"]?.sync_state?.transaction_cursor)
            assertEquals(1, root.accounts["user-a"]?.import_state?.last_import_count)
            assertEquals(1, root.legacy_migration?.state)
            assertEquals(1, root.account_data_schema_version)
            assertEquals("user-a", root.account_state?.last_user_id)
            assertEquals("user-a", root.user_profile?.id)
            assertEquals(0, root.app_settings?.refresh_minutes)
            assertEquals(emptyList(), root.watchlist?.quote_ids)
            assertEquals("", root.sync_state?.transaction_cursor.orEmpty())
            assertEquals(0L, root.import_state?.last_import_at)
            assertEquals(0, root.migration_state?.status)
            assertEquals(1, dao.moveCalls)
            assertTrue(dao.targetRows)
            assertEquals(false, dao.legacyRows)
        }

    @Test
    fun missingOwnerDiscardsLegacyDataEvenWhenProfileExists() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        user_profile =
                            UserProfileProto(
                                id = "user-a",
                                username = "alice",
                            ),
                        watchlist = WatchlistProto(quote_ids = listOf("600519")),
                    ),
                )
            val dao = FakeMigrationDao(legacyRows = true)

            val result = LegacyAccountDataMigrator(store, dao, now = { 99L }).migrate()

            assertEquals(LegacyAccountMigrationResult.Discarded, result)
            val root = store.data.first()
            assertEquals(emptyList(), root.watchlist?.quote_ids)
            assertEquals(1, root.legacy_migration?.state)
            assertEquals(0, dao.moveCalls)
            assertEquals(1, dao.deleteCalls)
            assertTrue(root.accounts.isEmpty())
        }

    @Test
    fun ownerProfileConflictDiscardsLegacyData() =
        runTest {
            val store =
                MemoryDataStore(
                    legacyRoot(
                        lastUserId = "user-a",
                        profileId = "user-b",
                    ),
                )
            val dao = FakeMigrationDao(legacyRows = true)

            val result = LegacyAccountDataMigrator(store, dao, now = { 99L }).migrate()

            assertEquals(LegacyAccountMigrationResult.Discarded, result)
            val root = store.data.first()
            assertEquals(1, root.legacy_migration?.state)
            assertEquals(0, dao.moveCalls)
            assertEquals(1, dao.deleteCalls)
            assertEquals(emptyList(), root.watchlist?.quote_ids)
            assertTrue(root.accounts.isEmpty())
            assertEquals("user-a", root.account_state?.last_user_id)
        }

    @Test
    fun targetConflictDiscardsLegacyDataWithoutOverwritingExistingAccount() =
        runTest {
            val store =
                MemoryDataStore(
                    legacyRoot(
                        lastUserId = "user-a",
                        profileId = "user-a",
                    ).copy(
                        accounts =
                            mapOf(
                                "user-a" to
                                    AccountDataProto(
                                        watchlist = WatchlistProto(quote_ids = listOf("existing")),
                                    ),
                            ),
                    ),
                )
            val dao = FakeMigrationDao(legacyRows = true)

            val result = LegacyAccountDataMigrator(store, dao, now = { 99L }).migrate()

            assertEquals(LegacyAccountMigrationResult.Discarded, result)
            val root = store.data.first()
            assertEquals(1, root.legacy_migration?.state)
            assertEquals(listOf("existing"), root.accounts["user-a"]?.watchlist?.quote_ids)
            assertEquals(0, dao.moveCalls)
            assertEquals(1, dao.deleteCalls)
            assertEquals(emptyList(), root.watchlist?.quote_ids)
        }

    @Test
    fun migratesDataStoreAfterRoomRowsWereAlreadyMoved() =
        runTest {
            val store =
                MemoryDataStore(
                    legacyRoot(
                        lastUserId = "user-a",
                        profileId = "user-a",
                    ),
                )
            val dao = FakeMigrationDao(legacyRows = false, targetRows = true)

            val result = LegacyAccountDataMigrator(store, dao, now = { 99L }).migrate()

            assertEquals(LegacyAccountMigrationResult.Migrated("user-a"), result)
            assertEquals(0, dao.moveCalls)
            assertEquals(1, store.data.first().accounts["user-a"]?.import_state?.last_import_count)
            assertEquals(emptyList(), store.data.first().watchlist?.quote_ids)
        }

    @Test
    fun ownerWithoutProfileMigratesWithPlaceholder() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        account_state = AccountStateProto(last_user_id = "user-a"),
                        watchlist = WatchlistProto(quote_ids = listOf("600519")),
                    ),
                )
            val dao = FakeMigrationDao(legacyRows = true)

            val result = LegacyAccountDataMigrator(store, dao, now = { 99L }).migrate()

            assertEquals(LegacyAccountMigrationResult.Migrated("user-a"), result)
            assertEquals("Account user-a", store.data.first().local_accounts["user-a"]?.username)
        }

    @Test
    fun nothingToMigrateWhenThereIsNoLegacyData() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())

            val result = LegacyAccountDataMigrator(store, FakeMigrationDao(), now = { 99L }).migrate()

            assertEquals(LegacyAccountMigrationResult.NothingToMigrate, result)
            assertNull(store.data.first().legacy_migration)
        }

    private fun legacyRoot(
        lastUserId: String,
        profileId: String,
    ) = GainfulDataProto(
        account_state = AccountStateProto(last_user_id = lastUserId),
        user_profile =
            UserProfileProto(
                id = profileId,
                username = "alice",
                email = "alice@example.com",
                nickname = "Ali",
                avatar_url = "/avatars/alice.png",
                created_at = 10L,
            ),
        app_settings = AppSettingsProto(refresh_minutes = 7, last_export_at = 123L, last_quote_refresh_at = 456L),
        watchlist = WatchlistProto(quote_ids = listOf("600519")),
        sync_state = SyncStateProto(transaction_cursor = "cursor", transaction_cursor_user_id = lastUserId),
        import_state =
            ImportStateProto(
                last_import_at = 50L,
                last_import_file_name = "trades.csv",
                last_import_count = 1,
            ),
        migration_state = MigrationStateProto(status = 3, owner_user_id = lastUserId),
    )

    private class FakeMigrationDao(
        var legacyRows: Boolean = false,
        var targetRows: Boolean = false,
    ) : LegacyAccountMigrationDao {
        var moveCalls = 0
            private set
        var deleteCalls = 0
            private set

        override suspend fun hasAnyAccountData(accountId: String): Boolean =
            if (accountId == LEGACY_ACCOUNT_ID) legacyRows else targetRows

        override suspend fun moveTransactions(
            fromAccountId: String,
            toAccountId: String,
        ) = Unit

        override suspend fun moveSyncQueue(
            fromAccountId: String,
            toAccountId: String,
        ) = Unit

        override suspend fun movePnlCache(
            fromAccountId: String,
            toAccountId: String,
        ) = Unit

        override suspend fun moveMigrationBackup(
            fromAccountId: String,
            toAccountId: String,
        ) = Unit

        override suspend fun moveAccountData(
            fromAccountId: String,
            toAccountId: String,
        ): Boolean {
            if (targetRows) return false
            moveCalls++
            legacyRows = false
            targetRows = true
            return true
        }

        override suspend fun deleteTransactions(accountId: String) = Unit

        override suspend fun deleteSyncQueue(accountId: String) = Unit

        override suspend fun deletePnlCache(accountId: String) = Unit

        override suspend fun deleteMigrationBackup(accountId: String) = Unit

        override suspend fun deleteAccountData(accountId: String) {
            deleteCalls++
            legacyRows = false
        }
    }

    private class MemoryDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(
            transform: suspend (GainfulDataProto) -> GainfulDataProto,
        ): GainfulDataProto {
            val updated = transform(state.value)
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }
}
