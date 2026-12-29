package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.Failure
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryProfileUpdateTest {
    @Test
    fun `updateProfile persists nickname and publishes refreshed profile`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.updateProfileResponse =
                env.authenticatedApi.profileResponse.copy(nickname = "Alice Updated")

            val result = env.repository.updateProfile("Alice Updated")

            assertTrue(result.isSuccess)
            assertEquals(1, env.authenticatedApi.updateProfileCalls)
            assertEquals("Alice Updated", env.authenticatedApi.lastUpdateProfileRequest?.nickname)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("Alice Updated", state.profile?.nickname)
            assertEquals(ProfileSyncState.Synced, state.profileSync)
            assertEquals("Alice Updated", env.userDataSource.getProfile()?.nickname)
            assertEquals("Alice Updated", env.repository.userProfile.value?.nickname)
        }

    @Test
    fun `updateProfile failure keeps the session and cached profile`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.updateProfileFailure = Failure.Transport.Network()

            val result = env.repository.updateProfile("Alice Updated")

            assertTrue(result.isFailure)
            assertIs<Failure.Transport.Network>(result.exceptionOrNull())
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("Alice", state.profile?.nickname)
            assertEquals("access", env.sessionTokens.access)
            assertEquals("Alice", env.userDataSource.getProfile()?.nickname)
        }

    @Test
    fun `updateProfile unauthorized expires the session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.updateProfileFailure =
                Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized")

            val result = env.repository.updateProfile("Alice Updated")

            assertTrue(result.isFailure)
            assertIs<AuthState.Expired>(env.repository.authState.value)
            assertNull(env.sessionTokens.access)
            assertNull(env.userDataSource.getProfile())
        }

    @Test
    fun `updateProfile waits for an in-flight refresh and is not overwritten`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            val refreshStarted = CompletableDeferred<Unit>()
            val releaseRefresh = CompletableDeferred<Unit>()
            env.authenticatedApi.profileResponder = {
                refreshStarted.complete(Unit)
                releaseRefresh.await()
                env.authenticatedApi.profileResponse.copy(nickname = "Stale Alice")
            }
            val refreshJob = launch { env.repository.refreshProfile() }
            runCurrent()
            assertTrue(refreshStarted.isCompleted)
            env.authenticatedApi.updateProfileResponse =
                env.authenticatedApi.profileResponse.copy(nickname = "New Alice")

            val updateJob = launch { env.repository.updateProfile("New Alice") }
            runCurrent()
            assertEquals(0, env.authenticatedApi.updateProfileCalls)

            releaseRefresh.complete(Unit)
            runCurrent()
            refreshJob.join()
            updateJob.join()

            assertEquals(1, env.authenticatedApi.updateProfileCalls)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("New Alice", state.profile?.nickname)
            assertEquals("New Alice", env.userDataSource.getProfile()?.nickname)
        }

    @Test
    fun `updateProfile waits for an in-flight avatar upload`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            val avatarStarted = CompletableDeferred<Unit>()
            val releaseAvatar = CompletableDeferred<Unit>()
            env.authenticatedApi.avatarResponder = {
                avatarStarted.complete(Unit)
                releaseAvatar.await()
                "/avatars/new.png"
            }
            env.authenticatedApi.updateProfileResponse =
                env.authenticatedApi.profileResponse.copy(
                    nickname = "New Alice",
                    avatarUrl = "/avatars/new.png",
                )

            val avatarJob = launch { env.repository.uploadAvatar(byteArrayOf(1), "avatar.png") }
            runCurrent()
            assertTrue(avatarStarted.isCompleted)

            val updateJob = launch { env.repository.updateProfile("New Alice") }
            runCurrent()
            assertEquals(0, env.authenticatedApi.updateProfileCalls)

            releaseAvatar.complete(Unit)
            runCurrent()
            avatarJob.join()
            updateJob.join()

            assertEquals(1, env.authenticatedApi.updateProfileCalls)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("New Alice", state.profile?.nickname)
            assertEquals("/avatars/new.png", state.profile?.avatarUrl)
        }

    @Test
    fun `updateProfile waits for an in-flight avatar restore`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            val restoreStarted = CompletableDeferred<Unit>()
            val releaseRestore = CompletableDeferred<Unit>()
            env.authenticatedApi.restoreAvatarResponder = {
                restoreStarted.complete(Unit)
                releaseRestore.await()
                "/avatars/restored.png"
            }
            env.authenticatedApi.updateProfileResponse =
                env.authenticatedApi.profileResponse.copy(
                    nickname = "New Alice",
                    avatarUrl = "/avatars/restored.png",
                )

            val restoreJob = launch { env.repository.restoreAvatar("file-2") }
            runCurrent()
            assertTrue(restoreStarted.isCompleted)

            val updateJob = launch { env.repository.updateProfile("New Alice") }
            runCurrent()
            assertEquals(0, env.authenticatedApi.updateProfileCalls)

            releaseRestore.complete(Unit)
            runCurrent()
            restoreJob.join()
            updateJob.join()

            assertEquals(1, env.authenticatedApi.updateProfileCalls)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("New Alice", state.profile?.nickname)
            assertEquals("/avatars/restored.png", state.profile?.avatarUrl)
        }

    @Test
    fun `updateProfile cancellation is rethrown without changing the profile`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.updateProfileFailure = CancellationException("cancelled")

            assertFailsWith<CancellationException> {
                env.repository.updateProfile("Alice Updated")
            }

            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("Alice", state.profile?.nickname)
            assertEquals("access", env.sessionTokens.access)
        }

    private suspend fun loggedInEnv(backgroundScope: CoroutineScope): TestEnv {
        val env = createTestEnv(backgroundScope)
        val result = env.signIn()
        assertEquals(AccountSessionResult.Success("user-1"), result)
        assertIs<AuthState.Authenticated>(env.repository.authState.value)
        return env
    }
}
