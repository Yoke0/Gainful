package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.model.RecentAccount
import com.yoke.gainful.proto.AccountStateProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.RecentAccountsProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecentAccountsDataSourceTest {
    @Test
    fun missingHistory_readsAsEmpty() =
        runTest {
            val source = RecentAccountsDataSource(MemoryDataStore(GainfulDataProto()))

            assertEquals(emptyList(), source.accounts.first())
        }

    @Test
    fun record_putsNewestFirstAndReturnsUpdatedHistory() =
        runTest {
            val source = RecentAccountsDataSource(MemoryDataStore(GainfulDataProto()))

            source.record("alice")
            val updated = source.record("bob")

            assertEquals(listOf("bob", "alice"), updated.map(RecentAccount::username))
            assertEquals(listOf("bob", "alice"), source.accounts.first().map(RecentAccount::username))
        }

    @Test
    fun record_deduplicatesCaseInsensitivelyAndReplacesCasing() =
        runTest {
            val source = RecentAccountsDataSource(MemoryDataStore(GainfulDataProto()))
            source.record("Alice")
            source.record("bob")

            val updated = source.record("ALICE")

            assertEquals(listOf("ALICE", "bob"), updated.map(RecentAccount::username))
        }

    @Test
    fun record_capsHistoryAtMaximum() =
        runTest {
            val source = RecentAccountsDataSource(MemoryDataStore(GainfulDataProto()))
            (1..MAX_RECENT_ACCOUNTS + 2).forEach { source.record("user$it") }

            val usernames = source.accounts.first().map(RecentAccount::username)

            assertEquals(MAX_RECENT_ACCOUNTS, usernames.size)
            assertEquals("user${MAX_RECENT_ACCOUNTS + 2}", usernames.first())
            assertEquals("user3", usernames.last())
        }

    @Test
    fun record_ignoresBlankValues() =
        runTest {
            val source = RecentAccountsDataSource(MemoryDataStore(GainfulDataProto()))

            val updated = source.record("   ")

            assertEquals(emptyList(), updated)
            assertEquals(emptyList(), source.accounts.first())
        }

    @Test
    fun record_storesAvatarUrlAndPreservesItWhenOnlyUsernameIsRecorded() =
        runTest {
            val source = RecentAccountsDataSource(MemoryDataStore(GainfulDataProto()))

            source.record("alice", "/avatars/alice.png")
            val updated = source.record("alice")

            assertEquals(listOf(RecentAccount("alice", "/avatars/alice.png")), updated)
        }

    @Test
    fun record_replacesAvatarUrlAndCarriesItAcrossCasingChanges() =
        runTest {
            val source = RecentAccountsDataSource(MemoryDataStore(GainfulDataProto()))
            source.record("Alice", "/avatars/old.png")

            val updated = source.record("alice", "/avatars/new.png")

            assertEquals(listOf(RecentAccount("alice", "/avatars/new.png")), updated)
        }

    @Test
    fun cap_dropsAvatarUrlsForDroppedAccounts() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val source = RecentAccountsDataSource(store)
            (1..MAX_RECENT_ACCOUNTS).forEach { source.record("user$it", "/avatars/user$it.png") }

            source.record("newest", "/avatars/newest.png")

            val accounts = source.accounts.first()
            assertEquals(MAX_RECENT_ACCOUNTS, accounts.size)
            assertEquals("/avatars/newest.png", accounts.first().avatarUrl)
            val proto = store.data.first().recent_accounts
            assertEquals(MAX_RECENT_ACCOUNTS, proto?.avatar_urls?.size)
            assertTrue(proto?.avatar_urls?.keys?.none { it == "user1" } == true)
        }

    @Test
    fun history_survivesAccountStateClear() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        account_state = AccountStateProto(last_user_id = "user-1"),
                        recent_accounts = RecentAccountsProto(usernames = listOf("alice", "bob")),
                    ),
                )
            val accounts = AccountStateDataSource(store)
            val source = RecentAccountsDataSource(store)

            accounts.clearLastUserId()

            assertEquals(listOf("alice", "bob"), source.accounts.first().map(RecentAccount::username))
        }

    @Test
    fun record_storesUserIdAndPreservesItWhenOnlyUsernameIsRecorded() =
        runTest {
            val source = RecentAccountsDataSource(MemoryDataStore(GainfulDataProto()))

            source.record("alice", "/avatars/alice.png", userId = "user-a")
            val updated = source.record("alice")

            assertEquals(
                listOf(RecentAccount("alice", "/avatars/alice.png", "user-a")),
                updated,
            )
        }

    @Test
    fun removeByUserId_removesMatchingEntriesButKeepsLegacyEntries() =
        runTest {
            val source = RecentAccountsDataSource(MemoryDataStore(GainfulDataProto()))
            source.record("alice", "/avatars/alice.png", userId = "user-a")
            source.record("bob", "/avatars/bob.png", userId = "user-b")
            source.record("legacy")

            source.removeByUserId("user-a")

            assertEquals(
                listOf("legacy", "bob"),
                source.accounts.first().map(RecentAccount::username),
            )
            assertEquals(
                listOf(RecentAccount("legacy"), RecentAccount("bob", "/avatars/bob.png", "user-b")),
                source.accounts.first(),
            )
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
}
