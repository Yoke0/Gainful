package com.yoke.gainful.datastore

import com.yoke.gainful.model.LocalAccountState
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LocalAccountsDataSourceTest {
    @Test
    fun upsertCreatesDisplaySnapshotAndSortsByLastUsed() =
        runTest {
            val source = LocalAccountsDataSource(TestDataStore(GainfulDataProto()))

            source.upsertFromProfile(profile("a", "alice"), now = 10L)
            source.upsertFromProfile(profile("b", "bob"), now = 20L)

            assertEquals(listOf("b", "a"), source.activeAccounts.first().map { it.id })
            assertEquals("alice", source.get("a")?.username)
            assertEquals(10L, source.get("a")?.createdAt)
            assertEquals(10L, source.get("a")?.lastUsedAt)
        }

    @Test
    fun profileRefreshUpdatesDisplayWithoutChangingCreatedAt() =
        runTest {
            val source = LocalAccountsDataSource(TestDataStore(GainfulDataProto()))
            source.upsertFromProfile(profile("a", "alice"), now = 10L)

            source.upsertFromProfile(profile("a", "alice-new", nickname = "Ali"), now = 50L, touchLastUsed = false)

            val account = source.get("a")
            assertEquals("alice-new", account?.username)
            assertEquals("Ali", account?.nickname)
            assertEquals(10L, account?.createdAt)
            assertEquals(10L, account?.lastUsedAt)
        }

    @Test
    fun removingAccountIsHiddenButRecoverable() =
        runTest {
            val source = LocalAccountsDataSource(TestDataStore(GainfulDataProto()))
            source.upsertFromProfile(profile("a", "alice"), now = 10L)
            source.upsertFromProfile(profile("b", "bob"), now = 20L)

            source.markRemoving("a", now = 30L)

            assertEquals(listOf("b"), source.activeAccounts.first().map { it.id })
            assertEquals(LocalAccountState.REMOVING, source.get("a")?.state)
            assertEquals(30L, source.get("a")?.removalStartedAt)

            source.remove("a")
            assertNull(source.get("a"))
            assertEquals(listOf("b"), source.activeAccounts.first().map { it.id })
        }

    @Test
    fun lateProfileRefreshDoesNotResurrectRemovingAccount() =
        runTest {
            val source = LocalAccountsDataSource(TestDataStore(GainfulDataProto()))
            source.upsertFromProfile(profile("a", "alice"), now = 10L)
            source.markRemoving("a", now = 20L)

            source.upsertFromProfile(profile("a", "alice"), now = 30L)

            assertEquals(LocalAccountState.REMOVING, source.get("a")?.state)
            assertEquals(emptyList(), source.activeAccounts.first())
        }

    @Test
    fun touchLastUsedReordersActiveAccounts() =
        runTest {
            val source = LocalAccountsDataSource(TestDataStore(GainfulDataProto()))
            source.upsertFromProfile(profile("a", "alice"), now = 10L)
            source.upsertFromProfile(profile("b", "bob"), now = 20L)

            source.touchLastUsed("a", now = 30L)

            assertEquals(listOf("a", "b"), source.activeAccounts.first().map { it.id })
            assertEquals(30L, source.get("a")?.lastUsedAt)
        }

    private fun profile(
        id: String,
        username: String,
        nickname: String? = null,
    ): UserProfile =
        UserProfile(
            id = id,
            username = username,
            email = "$username@example.com",
            nickname = nickname,
            avatarUrl = "/avatars/$id.png",
            createdAt = 1L,
        )
}
