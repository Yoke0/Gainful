package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.SessionResponse
import com.yoke.gainful.data.account.AccountDataSnapshot
import com.yoke.gainful.model.UserDevice
import com.yoke.gainful.model.UserSession
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthRepositorySessionsTest {
    @Test
    fun `getSessions maps server sessions including current device`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.sessionsResponse =
                listOf(
                    SessionResponse(
                        id = "session-1",
                        deviceInfo = "Desktop",
                        device =
                            DeviceInfo(
                                platform = "macos",
                                model = "MacBook Pro",
                                osVersion = "15",
                                appVersion = "1.3.5",
                            ),
                        ipAddress = "203.0.113.10",
                        createdAt = 1_700_000_000_000L,
                        lastActiveAt = 1_700_000_050_000L,
                        isCurrent = true,
                    ),
                    SessionResponse(
                        id = "session-2",
                        deviceInfo = "Android",
                        ipAddress = null,
                        createdAt = 1_700_000_100_000L,
                        isCurrent = false,
                    ),
                )

            val result = env.repository.getSessions()

            assertTrue(result.isSuccess)
            assertEquals(
                listOf(
                    UserSession(
                        id = "session-1",
                        deviceInfo = "Desktop",
                        device =
                            UserDevice(
                                platform = "macos",
                                model = "MacBook Pro",
                                osVersion = "15",
                                appVersion = "1.3.5",
                            ),
                        ipAddress = "203.0.113.10",
                        createdAt = 1_700_000_000_000L,
                        lastActiveAt = 1_700_000_050_000L,
                        isCurrent = true,
                    ),
                    UserSession(
                        id = "session-2",
                        deviceInfo = "Android",
                        ipAddress = null,
                        createdAt = 1_700_000_100_000L,
                        isCurrent = false,
                    ),
                ),
                result.getOrNull(),
            )
            assertEquals(1, env.authenticatedApi.getSessionsCalls)
        }

    @Test
    fun `getSessions unauthorized and forbidden enter expired and keep account data`() =
        runTest {
            for (status in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden)) {
                val env = loggedInEnv(backgroundScope)
                env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
                env.authenticatedApi.getSessionsFailure = Failure.Http(status, "denied")

                val result = env.repository.getSessions()

                assertTrue(result.isFailure)
                assertEquals(status, assertIs<Failure.Http>(result.exceptionOrNull()).status)
                val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
                assertEquals("alice", expired.lastUsername)
                assertEquals(1L, expired.sessionExpiredEventId)
                assertNull(env.sessionTokens.access)
                assertNull(env.userDataSource.getProfile())
                assertEquals("user-1", env.accountStateDataSource.getLastUserId())
                assertTrue(env.checker.snapshot.hasAccountData)
                assertEquals(0, env.cleaner.clearCalls)
            }
        }

    @Test
    fun `getSessions marks current from access token when server omits it`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.sessionTokens.access = "header.eyJzaWQiOiJzZXNzaW9uLTEifQ.signature"
            env.authenticatedApi.sessionsResponse =
                listOf(
                    SessionResponse(
                        id = "session-1",
                        deviceInfo = "Android",
                        createdAt = 1_700_000_000_000L,
                        isCurrent = false,
                    ),
                    SessionResponse(
                        id = "session-2",
                        deviceInfo = "Desktop",
                        createdAt = 1_700_000_100_000L,
                        isCurrent = false,
                    ),
                )

            val result = env.repository.getSessions()

            assertTrue(result.isSuccess)
            val sessions = result.getOrThrow()
            assertTrue(sessions.single { it.id == "session-1" }.isCurrent)
            assertTrue(!sessions.single { it.id == "session-2" }.isCurrent)
        }

    @Test
    fun `revokeSession rejects current session from access token`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.sessionTokens.access = "header.eyJzaWQiOiJzZXNzaW9uLWN1cnJlbnQifQ.signature"

            val result = env.repository.revokeSession("session-current")

            assertTrue(result.isFailure)
            assertEquals(
                HttpStatusCode.BadRequest,
                assertIs<Failure.Http>(result.exceptionOrNull()).status,
            )
            assertEquals(0, env.authenticatedApi.revokeSessionCalls)
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
        }

    @Test
    fun `getSessions expired refresh token enters expired`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.getSessionsFailure = RefreshTokenExpiredException()

            val result = env.repository.getSessions()

            assertTrue(result.isFailure)
            assertEquals(HttpStatusCode.Unauthorized, assertIs<Failure.Http>(result.exceptionOrNull()).status)
            assertIs<AuthState.Expired>(env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
        }

    @Test
    fun `getSessions transient failure keeps the session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.getSessionsFailure = Failure.Transport.Network()

            val result = env.repository.getSessions()

            assertTrue(result.isFailure)
            assertIs<Failure.Transport.Network>(result.exceptionOrNull())
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("access", env.sessionTokens.access)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `revokeSession revokes the requested session and keeps the current session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)

            val result = env.repository.revokeSession("session-other")

            assertTrue(result.isSuccess)
            assertEquals(listOf("session-other"), env.authenticatedApi.revokedSessionIds)
            assertEquals(1, env.authenticatedApi.revokeSessionCalls)
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("access", env.sessionTokens.access)
        }

    @Test
    fun `revokeSession treats not found as already revoked`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.revokeSessionFailure = Failure.Http(HttpStatusCode.NotFound, "Not found")

            val result = env.repository.revokeSession("session-gone")

            assertTrue(result.isSuccess)
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("access", env.sessionTokens.access)
            assertEquals("user-1", env.userDataSource.getProfile()?.id)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `revokeSession unauthorized enters expired and keeps account data`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.checker.snapshot = AccountDataSnapshot(hasTransactions = true)
            env.authenticatedApi.revokeSessionFailure =
                Failure.Http(HttpStatusCode.Unauthorized, "denied")

            val result = env.repository.revokeSession("session-other")

            assertTrue(result.isFailure)
            assertEquals(
                HttpStatusCode.Unauthorized,
                assertIs<Failure.Http>(result.exceptionOrNull()).status,
            )
            val expired = assertIs<AuthState.Expired>(env.repository.authState.value)
            assertEquals("alice", expired.lastUsername)
            assertEquals(1L, expired.sessionExpiredEventId)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
            assertEquals("user-1", env.accountStateDataSource.getLastUserId())
            assertTrue(env.checker.snapshot.hasAccountData)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `revokeSession forbidden keeps the current session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.revokeSessionFailure =
                Failure.Http(HttpStatusCode.Forbidden, "Cannot revoke another user's session")

            val result = env.repository.revokeSession("session-other")

            assertTrue(result.isFailure)
            assertEquals(
                HttpStatusCode.Forbidden,
                assertIs<Failure.Http>(result.exceptionOrNull()).status,
            )
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("access", env.sessionTokens.access)
            assertEquals("user-1", env.userDataSource.getProfile()?.id)
            assertEquals(0, env.cleaner.clearCalls)
        }

    @Test
    fun `revokeSession expired refresh token enters expired`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.revokeSessionFailure = RefreshTokenExpiredException()

            val result = env.repository.revokeSession("session-other")

            assertTrue(result.isFailure)
            assertEquals(HttpStatusCode.Unauthorized, assertIs<Failure.Http>(result.exceptionOrNull()).status)
            assertIs<AuthState.Expired>(env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
        }

    @Test
    fun `revokeSession server error keeps the session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.revokeSessionFailure =
                Failure.Http(HttpStatusCode.InternalServerError, "Internal server error")

            val result = env.repository.revokeSession("session-other")

            assertTrue(result.isFailure)
            assertEquals(
                HttpStatusCode.InternalServerError,
                assertIs<Failure.Http>(result.exceptionOrNull()).status,
            )
            assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("access", env.sessionTokens.access)
            assertEquals(0, env.cleaner.clearCalls)
        }

    private suspend fun loggedInEnv(
        backgroundScope: CoroutineScope,
    ): TestEnv {
        val env = createTestEnv(backgroundScope)
        val result = env.repository.login("alice", "password1")
        assertEquals(AuthActionResult.Success, result)
        assertIs<AuthState.Authenticated>(env.repository.authState.value)
        return env
    }
}
