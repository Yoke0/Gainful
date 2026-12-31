package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.AuthResponse
import com.yoke.gainful.api.rest.UserResponse
import com.yoke.gainful.data.account.AccountDataSnapshot
import com.yoke.gainful.model.UserProfile
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthRepositoryAccountSessionTest {
    @Test
    fun verifyAccount_stagesTokensWithoutChangingTheCurrentSession() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens("a-access", "a-refresh")
            env.seedProfile("user-a", "alice")
            env.authenticatedApi.profileResponse = userResponse("user-a", "alice")
            env.repository.restoreLegacySession()
            assertEquals("user-a", env.repository.currentAccountId)

            env.publicApi.loginResponse = AuthResponse("b-access", "b-refresh", "user-b", "bob")
            val result = env.repository.verifyAccount("bob", "password")

            assertIs<AccountVerificationResult.Success>(result)
            assertEquals("user-b", result.accountId)
            assertEquals("a-access", env.sessionTokens.access)
            assertEquals("b-access", env.sessionTokens.pendingAccess)
            assertEquals("user-a", env.repository.currentAccountId)
        }

    @Test
    fun commitVerifiedAccount_switchesWithoutClearingLocalData() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.publicApi.loginResponse = AuthResponse("b-access", "b-refresh", "user-b", "bob")
            env.authenticatedApi.profileResponse = userResponse("user-b", "bob")

            env.repository.verifyAccount("bob", "password")
            val result = env.repository.commitVerifiedAccount()

            assertIs<AccountSessionResult.Success>(result)
            assertEquals("user-b", result.accountId)
            assertEquals("user-b", env.repository.currentAccountId)
            assertEquals("b-access", env.sessionTokens.access)
            assertEquals("b-refresh", env.sessionTokens.refresh)
        }

    @Test
    fun cancelVerifiedAccount_keepsTheCurrentSession() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens("a-access", "a-refresh")
            env.seedProfile("user-a", "alice")
            env.authenticatedApi.profileResponse = userResponse("user-a", "alice")
            env.repository.restoreLegacySession()

            env.publicApi.loginResponse = AuthResponse("b-access", "b-refresh", "user-b", "bob")
            env.repository.verifyAccount("bob", "password")
            val serverRevoked = env.repository.cancelVerifiedAccount()

            assertTrue(serverRevoked)
            assertEquals("user-a", env.repository.currentAccountId)
            assertEquals("a-access", env.sessionTokens.access)
            assertEquals(null, env.sessionTokens.pendingAccess)
            assertTrue("b-access" in env.authenticatedApi.revokedAccessTokens)
        }

    @Test
    fun commitVerifiedAccount_commitsTheStagedWebSession() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.publicApi.loginResponse = AuthResponse("b-access", "b-refresh", "user-b", "bob")
            env.authenticatedApi.profileResponse = userResponse("user-b", "bob")

            env.repository.verifyAccount("bob", "password")
            val result = env.repository.commitVerifiedAccount()

            assertIs<AccountSessionResult.Success>(result)
            assertEquals(listOf("b-access"), env.authenticatedApi.committedAccessTokens)
        }

    @Test
    fun commitVerifiedAccount_revokesTheStagedSessionWhenWebCommitFails() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.publicApi.loginResponse = AuthResponse("b-access", "b-refresh", "user-b", "bob")
            env.authenticatedApi.commitWebSessionFailure = IllegalStateException("commit failed")

            env.repository.verifyAccount("bob", "password")
            val result = env.repository.commitVerifiedAccount()

            assertIs<AccountSessionResult.Failed>(result)
            assertEquals(listOf("b-access"), env.authenticatedApi.committedAccessTokens)
            assertTrue("b-access" in env.authenticatedApi.revokedAccessTokens)
            assertNull(env.sessionTokens.pendingAccess)
        }

    @Test
    fun logoutSession_keepsLocalData() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens("a-access", "a-refresh")
            env.seedProfile("user-a", "alice")
            env.authenticatedApi.profileResponse = userResponse("user-a", "alice")
            env.repository.restoreLegacySession()

            val result = env.repository.logoutSession()

            assertIs<LogoutResult>(result)
            assertIs<AuthState.LoggedOut>(env.repository.authState.value)
            assertEquals(null, env.sessionTokens.access)
        }

    @Test
    fun restoreAccountSession_usesTheProvidedDisplaySnapshot() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.seedTokens("a-access", "a-refresh")
            env.authenticatedApi.profileResponse = userResponse("user-a", "alice")

            val restored =
                env.repository.restoreAccountSession(
                    accountId = "user-a",
                    profileSnapshot = UserProfile(id = "user-a", username = "alice", email = ""),
                )

            assertTrue(restored)
            assertEquals("user-a", env.repository.currentAccountId)
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
        }

    private fun userResponse(
        id: String,
        username: String,
    ) = UserResponse(
        id = id,
        username = username,
        email = "$username@example.com",
        nickname = username,
        avatarUrl = null,
        createdAt = 0L,
    )
}
