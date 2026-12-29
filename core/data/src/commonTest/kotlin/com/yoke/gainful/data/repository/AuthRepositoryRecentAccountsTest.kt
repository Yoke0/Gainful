package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.account.AccountDataSnapshot
import com.yoke.gainful.model.RecentAccount
import com.yoke.gainful.proto.RecentAccountsProto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryRecentAccountsTest {
    @Test
    fun `successful login records the canonical username and avatar`() =
        runTest {
            val env = createTestEnv(backgroundScope)

            env.repository.login("alice", "password1")

            assertEquals(
                listOf(RecentAccount("alice", "/avatars/alice.png")),
                env.repository.recentAccounts.value,
            )
            assertEquals(
                listOf(RecentAccount("alice", "/avatars/alice.png")),
                env.recentAccountsDataSource.accounts.first(),
            )
        }

    @Test
    fun `failed login does not record a username`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.publicApi.loginFailure = Failure.Transport.Network()

            val result = env.repository.login("alice", "password1")

            assertIs<AuthActionResult.Failed>(result)
            assertTrue(env.repository.recentAccounts.value.isEmpty())
            assertTrue(env.recentAccountsDataSource.accounts.first().isEmpty())
        }

    @Test
    fun `successful registration records the username and avatar`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(
                    id = "user-2",
                    username = "bob",
                    email = "bob@example.com",
                    avatarUrl = "/avatars/bob.png",
                )

            val result = env.repository.register("bob", "bob@example.com", "password1")

            assertEquals(AuthActionResult.Success, result)
            assertEquals(
                listOf(RecentAccount("bob", "/avatars/bob.png")),
                env.repository.recentAccounts.value,
            )
        }

    @Test
    fun `confirmed account switch records the new username and avatar`() =
        runTest {
            val env = accountSwitchEnv(backgroundScope)
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))
            assertTrue(env.repository.recentAccounts.value.isEmpty())

            val result = env.repository.confirmAccountSwitch(clearLocalData = true)

            assertEquals(AccountSwitchResult.Confirmed, result)
            assertEquals(
                listOf(RecentAccount("bob", "/avatars/bob.png")),
                env.repository.recentAccounts.value,
            )
        }

    @Test
    fun `cancelled account switch does not record the pending username`() =
        runTest {
            val env = accountSwitchEnv(backgroundScope)
            assertIs<AuthActionResult.AccountSwitchRequired>(env.repository.login("bob", "password1"))

            env.repository.cancelAccountSwitch()

            assertTrue(env.repository.recentAccounts.value.isEmpty())
        }

    @Test
    fun `restored authenticated profile records the username and avatar`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens()
            env.seedProfile(id = "user-1", username = "alice", avatarUrl = "/avatars/alice.png")

            env.repository.restoreSession()

            assertEquals(
                listOf(RecentAccount("alice", "/avatars/alice.png")),
                env.repository.recentAccounts.value,
            )
        }

    @Test
    fun `session expiry records the last username and avatar when history was empty`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.repository.login("alice", "password1")
            env.dataStore.setInitial(
                env.dataStore.current.copy(recent_accounts = RecentAccountsProto()),
            )

            env.repository.notifySessionExpired()

            assertIs<AuthState.Expired>(env.repository.authState.value)
            assertEquals(
                listOf(RecentAccount("alice", "/avatars/alice.png")),
                env.recentAccountsDataSource.accounts.first(),
            )
        }

    @Test
    fun `logout records the departing username and avatar and clear data keeps history`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.repository.login("alice", "password1")
            env.dataStore.setInitial(
                env.dataStore.current.copy(recent_accounts = RecentAccountsProto()),
            )

            env.repository.logout(clearLocalData = true)

            assertEquals(AuthState.LoggedOut, env.repository.authState.value)
            assertEquals(
                listOf(RecentAccount("alice", "/avatars/alice.png")),
                env.recentAccountsDataSource.accounts.first(),
            )
        }

    @Test
    fun `avatar upload updates the recent account avatar`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.repository.login("alice", "password1")
            env.authenticatedApi.avatarUrl = "/avatars/new.png"

            val result = env.repository.uploadAvatar(byteArrayOf(1, 2, 3), "avatar.png")

            assertTrue(result.isSuccess)
            assertEquals(
                listOf(RecentAccount("alice", "/avatars/new.png")),
                env.repository.recentAccounts.value,
            )
        }

    @Test
    fun `profile refresh updates the recent account avatar`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.repository.login("alice", "password1")
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(avatarUrl = "/avatars/updated.png")

            env.repository.refreshProfile()

            assertEquals(
                listOf(RecentAccount("alice", "/avatars/updated.png")),
                env.repository.recentAccounts.value,
            )
        }

    @Test
    fun `history write failure does not fail login`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.dataStore.failUpdateWhen = { updated ->
                updated.recent_accounts?.usernames?.isNotEmpty() == true
            }

            val result = env.repository.login("alice", "password1")

            assertEquals(AuthActionResult.Success, result)
            assertTrue(env.repository.recentAccounts.value.isEmpty())
        }

    private suspend fun accountSwitchEnv(
        backgroundScope: CoroutineScope,
    ): TestEnv {
        val env = createTestEnv(backgroundScope)
        env.accountStateDataSource.setLastUserId("user-1")
        env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
        env.publicApi.loginResponse =
            env.publicApi.loginResponse!!.copy(userId = "user-2", username = "bob")
        env.authenticatedApi.profileResponse =
            env.authenticatedApi.profileResponse.copy(
                id = "user-2",
                username = "bob",
                email = "bob@example.com",
                avatarUrl = "/avatars/bob.png",
            )
        return env
    }
}
