package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.RegistrationConflictDetails
import com.yoke.gainful.data.account.AccountDataSnapshot
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryRegistrationTest {
    @Test
    fun `verification stages tokens and commit activates the account`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(
                    id = "user-2",
                    username = "bob",
                    email = "bob@example.com",
                    emailVerifiedAt = 1_700_000_000_000L,
                )

            val started = env.repository.startRegistration("bob", "bob@example.com", "password1")
            assertTrue(started.isSuccess)
            assertEquals("challenge-1", started.getOrNull()?.challengeId)
            assertFalse(env.sessionTokens.hasPendingTokens)
            assertIs<AuthState.LoggedOut>(env.repository.authState.value)

            val verified = env.repository.verifyRegistration("challenge-1", "123456")
            assertTrue(verified.isSuccess)
            assertTrue(env.sessionTokens.hasPendingTokens)
            assertNull(env.sessionTokens.access)
            assertIs<AuthState.LoggedOut>(env.repository.authState.value)
            assertEquals(1, env.publicApi.verifyRegistrationCalls)

            val committed = env.repository.commitRegistration()
            assertEquals(AuthActionResult.Success, committed)
            var state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-2", state.profile?.id)
            env.repository.refreshProfile()
            state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("bob@example.com", state.profile?.email)
            assertEquals(1_700_000_000_000L, state.profile?.emailVerifiedAt)
            assertEquals("reg-access", env.sessionTokens.access)
            assertEquals("reg-refresh", env.sessionTokens.refresh)
            assertFalse(env.sessionTokens.hasPendingTokens)
            assertTrue(env.repository.recentAccounts.value.any { it.username == "bob" })
        }

    @Test
    fun `start failure keeps the client signed out`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.publicApi.startRegistrationFailure =
                Failure.Http(HttpStatusCode.TooManyRequests, "Too many requests", retryAfter = 30)

            val result = env.repository.startRegistration("bob", "bob@example.com", "password1")

            assertTrue(result.isFailure)
            assertFalse(env.sessionTokens.hasPendingTokens)
            assertIs<AuthState.LoggedOut>(env.repository.authState.value)
        }

    @Test
    fun `start conflict preserves the structured conflict details`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            val conflict =
                RegistrationConflictDetails(
                    emailRegistered = true,
                    usernameRegistered = false,
                )
            env.publicApi.startRegistrationFailure =
                Failure.Http(
                    HttpStatusCode.Conflict,
                    "Username or email already exists",
                    code = "REGISTRATION_CONFLICT",
                    conflict = conflict,
                )

            val result = env.repository.startRegistration("bob", "bob@example.com", "password1")

            val failure = assertIs<Failure.Http>(result.exceptionOrNull())
            assertEquals(conflict, failure.conflict)
            assertFalse(env.sessionTokens.hasPendingTokens)
            assertIs<AuthState.LoggedOut>(env.repository.authState.value)
        }

    @Test
    fun `verify race conflict preserves the structured conflict details`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.repository.startRegistration("bob", "bob@example.com", "password1")
            val conflict =
                RegistrationConflictDetails(
                    emailRegistered = false,
                    usernameRegistered = true,
                )
            env.publicApi.verifyRegistrationFailure =
                Failure.Http(
                    HttpStatusCode.Conflict,
                    "Username or email already exists",
                    code = "REGISTRATION_CONFLICT",
                    conflict = conflict,
                )

            val result = env.repository.verifyRegistration("challenge-1", "123456")

            val failure = assertIs<Failure.Http>(result.exceptionOrNull())
            assertEquals(conflict, failure.conflict)
            assertFalse(env.sessionTokens.hasPendingTokens)
            assertIs<AuthState.LoggedOut>(env.repository.authState.value)
        }

    @Test
    fun `verify failure discards the pending session`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.repository.startRegistration("bob", "bob@example.com", "password1")
            env.publicApi.verifyRegistrationFailure =
                Failure.Http(
                    HttpStatusCode.BadRequest,
                    "Invalid code",
                    code = "VERIFICATION_INVALID",
                    attemptsRemaining = 4,
                )

            val result = env.repository.verifyRegistration("challenge-1", "000000")

            assertTrue(result.isFailure)
            assertFalse(env.sessionTokens.hasPendingTokens)
            assertIs<AuthState.LoggedOut>(env.repository.authState.value)
        }

    @Test
    fun `cancelling a pending registration revokes the staged session`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.repository.startRegistration("bob", "bob@example.com", "password1")
            env.repository.verifyRegistration("challenge-1", "123456")
            assertTrue(env.sessionTokens.hasPendingTokens)

            assertTrue(env.repository.cancelPendingRegistration())

            assertFalse(env.sessionTokens.hasPendingTokens)
            assertTrue("reg-access" in env.authenticatedApi.revokedAccessTokens)
            assertIs<AuthState.LoggedOut>(env.repository.authState.value)
        }

    @Test
    fun `commit without a pending registration fails`() =
        runTest {
            val env = createTestEnv(backgroundScope)

            val result = env.repository.commitRegistration()

            assertIs<AuthActionResult.Failed>(result)
            assertIs<AuthState.LoggedOut>(env.repository.authState.value)
        }

    @Test
    fun `commit activates the new account without clearing account-scoped local data`() =
        runTest {
            val env = createTestEnv(backgroundScope)
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(
                    id = "user-2",
                    username = "bob",
                    email = "bob@example.com",
                )
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.accountStateDataSource.setLastUserId("user-1")
            env.repository.startRegistration("bob", "bob@example.com", "password1")
            env.repository.verifyRegistration("challenge-1", "123456")

            val committed = env.repository.commitRegistration()
            assertEquals(AuthActionResult.Success, committed)
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("user-2", env.repository.currentAccountId)
            assertEquals(0, env.cleaner.clearCalls)
            assertEquals("reg-access", env.sessionTokens.access)
        }
}
