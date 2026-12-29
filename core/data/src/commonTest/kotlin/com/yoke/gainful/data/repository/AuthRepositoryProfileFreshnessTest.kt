package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.Failure
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryProfileFreshnessTest {
    @Test
    fun `refresh profile if stale skips recent profile and fetches after expiry`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            assertEquals(1, env.authenticatedApi.getProfileCalls)

            env.repository.refreshProfileIfStale()
            assertEquals(1, env.authenticatedApi.getProfileCalls)

            now += PROFILE_FRESHNESS_TTL_MILLIS - 1
            env.repository.refreshProfileIfStale()
            assertEquals(1, env.authenticatedApi.getProfileCalls)

            now += 2
            env.repository.refreshProfileIfStale()
            assertEquals(2, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `refresh profile always fetches within freshness window`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            assertEquals(1, env.authenticatedApi.getProfileCalls)

            env.repository.refreshProfile()

            assertEquals(2, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `concurrent stale refreshes issue one profile request`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            now += PROFILE_FRESHNESS_TTL_MILLIS

            val gate = CompletableDeferred<Unit>()
            val response = env.authenticatedApi.profileResponse
            env.authenticatedApi.profileResponder = {
                gate.await()
                response
            }
            val before = env.authenticatedApi.getProfileCalls

            val first = launch { env.repository.refreshProfileIfStale() }
            val second = launch { env.repository.refreshProfileIfStale() }
            runCurrent()
            assertEquals(before + 1, env.authenticatedApi.getProfileCalls)

            gate.complete(Unit)
            runCurrent()
            first.join()
            second.join()

            assertEquals(before + 1, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `session switch invalidates profile freshness`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            assertEquals(1, env.authenticatedApi.getProfileCalls)

            env.repository.logout(clearLocalData = false)
            assertEquals(
                AuthActionResult.Success,
                env.repository.login("alice", "password1"),
            )

            assertEquals(2, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `failed forced refresh remains retryable within freshness window`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            env.authenticatedApi.profileFailure = Failure.Transport.Network()

            env.repository.refreshProfile()

            assertEquals(2, env.authenticatedApi.getProfileCalls)
            val offline = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertIs<ProfileSyncState.Offline>(offline.profileSync)

            env.authenticatedApi.profileFailure = null
            env.repository.refreshProfileIfStale()

            assertEquals(3, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `uncertain nickname update failure invalidates freshness`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            env.authenticatedApi.updateProfileFailure =
                Failure.Http(HttpStatusCode.InternalServerError, "Internal server error")

            assertTrue(env.repository.updateProfile("Alice 2").isFailure)
            env.repository.refreshProfileIfStale()

            assertEquals(2, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `nickname validation failure keeps freshness`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            env.authenticatedApi.updateProfileFailure =
                Failure.Http(HttpStatusCode.BadRequest, "Invalid nickname")

            assertTrue(env.repository.updateProfile("Alice 2").isFailure)
            env.repository.refreshProfileIfStale()

            assertEquals(1, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `uncertain password change failure invalidates freshness`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            env.authenticatedApi.changePasswordFailure =
                Failure.Http(HttpStatusCode.InternalServerError, "Internal server error")

            assertTrue(env.repository.changePassword("OldPass@123", "NewPass@123").isFailure)
            env.repository.refreshProfileIfStale()

            assertEquals(2, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `successful password change invalidates freshness`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }

            assertTrue(env.repository.changePassword("OldPass@123", "NewPass@123").isSuccess)
            env.repository.refreshProfileIfStale()

            assertEquals(2, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `uncertain email verification failure invalidates freshness`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            env.authenticatedApi.verifyCurrentEmailFailure =
                Failure.Http(HttpStatusCode.InternalServerError, "Internal server error")

            assertTrue(env.repository.verifyCurrentEmail("challenge-1", "123456").isFailure)
            env.repository.refreshProfileIfStale()

            assertEquals(2, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `nickname update resets profile freshness`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            now += PROFILE_FRESHNESS_TTL_MILLIS
            env.authenticatedApi.updateProfileResponse =
                env.authenticatedApi.profileResponse.copy(nickname = "Alice 2")

            assertTrue(env.repository.updateProfile("Alice 2").isSuccess)
            env.repository.refreshProfileIfStale()

            assertEquals(1, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `email verification resets profile freshness`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            now += PROFILE_FRESHNESS_TTL_MILLIS
            env.authenticatedApi.verifyCurrentEmailResponse =
                env.authenticatedApi.profileResponse.copy(emailVerifiedAt = 123L)

            assertTrue(env.repository.verifyCurrentEmail("challenge-1", "123456").isSuccess)
            env.repository.refreshProfileIfStale()

            assertEquals(1, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `avatar update does not extend full profile freshness`() =
        runTest {
            var now = 0L
            val env = loggedInEnv(backgroundScope) { now }
            now += PROFILE_FRESHNESS_TTL_MILLIS

            assertTrue(env.repository.uploadAvatar(byteArrayOf(1), "avatar.png").isSuccess)
            env.repository.refreshProfileIfStale()

            assertEquals(2, env.authenticatedApi.getProfileCalls)
        }

    @Test
    fun `cold start refresh coalesces with early page refresh`() =
        runTest {
            var now = 0L
            val env = createTestEnv(backgroundScope, nowMillis = { now })
            env.seedTokens()
            env.seedProfileProto("user-1", "alice")
            val gate = CompletableDeferred<Unit>()
            val response = env.authenticatedApi.profileResponse
            env.authenticatedApi.profileResponder = {
                gate.await()
                response
            }

            env.repository.restoreSession()
            runCurrent()
            assertEquals(1, env.authenticatedApi.getProfileCalls)

            val pageRefresh = launch { env.repository.refreshProfileIfStale() }
            runCurrent()
            gate.complete(Unit)
            runCurrent()
            pageRefresh.join()

            assertEquals(1, env.authenticatedApi.getProfileCalls)
        }

    private suspend fun loggedInEnv(
        backgroundScope: CoroutineScope,
        nowMillis: () -> Long,
    ): TestEnv {
        val env = createTestEnv(backgroundScope, nowMillis = nowMillis)
        assertEquals(AuthActionResult.Success, env.repository.login("alice", "password1"))
        return env
    }
}
