package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.AvatarHistoryItem
import com.yoke.gainful.api.rest.AvatarHistoryResponse
import com.yoke.gainful.api.rest.Failure
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryAvatarHistoryTest {
    @Test
    fun `getAvatarHistory maps lastUsedAt and falls back to createdAt`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.avatarHistoryResponse =
                AvatarHistoryResponse(
                    currentAvatarUrl = "/avatars/current.jpg",
                    items =
                        listOf(
                            AvatarHistoryItem(
                                fileId = "current",
                                avatarUrl = "/avatars/current.jpg",
                                createdAt = 1_000L,
                                lastUsedAt = 2_000L,
                                isCurrent = true,
                            ),
                            AvatarHistoryItem(
                                fileId = "older",
                                avatarUrl = "/avatars/older.jpg",
                                createdAt = 500L,
                                lastUsedAt = 0L,
                                isCurrent = false,
                            ),
                        ),
                )

            val result = env.repository.getAvatarHistory()

            val history = assertNotNull(result.getOrNull())
            assertEquals("/avatars/current.jpg", history.currentAvatarUrl)
            assertEquals(listOf(2_000L, 500L), history.items.map { it.lastUsedAt })
            assertTrue(history.items.first().isCurrent)
            assertTrue(!history.items.last().isCurrent)
        }

    @Test
    fun `restoreAvatar updates and persists the restored profile avatar`() =
        runTest {
            val store = FakeAvatarStore()
            val env = createTestEnv(backgroundScope, avatarStore = store)
            env.publicApi.downloadedAvatarBytes = byteArrayOf(7, 8, 9)
            env.signIn()
            runCurrent()
            env.authenticatedApi.restoredAvatarUrl = "/avatars/restored.png"

            val result = env.repository.restoreAvatar("file-2")

            assertTrue(result.isSuccess)
            val state = assertIs<AuthState.Authenticated>(env.repository.authState.value)
            assertEquals("/avatars/restored.png", state.profile?.avatarUrl)
            assertEquals("/avatars/restored.png", env.repository.userProfile.value?.avatarUrl)
            assertEquals("/avatars/restored.png", env.userDataSource.getProfile()?.avatarUrl)
            assertEquals("file-2", env.authenticatedApi.lastRestoredFileId)
            runCurrent()
            assertEquals("user-1", store.savedAccountId)
            assertEquals("/avatars/restored.png", store.savedUrl)
        }

    @Test
    fun `restoreAvatar unauthorized expires the session`() =
        runTest {
            val env = loggedInEnv(backgroundScope)
            env.authenticatedApi.restoreAvatarFailure =
                Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized")

            val result = env.repository.restoreAvatar("file-2")

            assertTrue(result.isFailure)
            assertIs<AuthState.Expired>(env.repository.authState.value)
            assertNull(env.userDataSource.getProfile())
        }

    private suspend fun loggedInEnv(backgroundScope: CoroutineScope): TestEnv {
        val env = createTestEnv(backgroundScope)
        val result = env.signIn()
        assertEquals(AccountSessionResult.Success("user-1"), result)
        assertIs<AuthState.Authenticated>(env.repository.authState.value)
        return env
    }
}
