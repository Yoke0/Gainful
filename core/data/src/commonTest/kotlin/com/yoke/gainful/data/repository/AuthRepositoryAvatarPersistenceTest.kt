package com.yoke.gainful.data.repository

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryAvatarPersistenceTest {
    @Test
    fun `avatar upload persists cropped bytes for the active account`() =
        runTest {
            val store = FakeAvatarStore()
            val env = createTestEnv(backgroundScope, avatarStore = store)
            env.publicApi.downloadAvatarFailure = IllegalStateException("skip refresh download")
            env.signIn()
            runCurrent()
            env.authenticatedApi.avatarUrl = "/avatars/new.png"
            val bytes = byteArrayOf(7, 8, 9)

            val result = env.repository.uploadAvatar(bytes, "avatar.jpg")

            assertTrue(result.isSuccess)
            assertEquals("user-1", store.savedAccountId)
            assertEquals("/avatars/new.png", store.savedUrl)
            assertContentEquals(bytes, store.savedBytes)
            assertEquals(1, store.saveCalls)
        }

    @Test
    fun `profile refresh downloads and persists the current avatar`() =
        runTest {
            val store = FakeAvatarStore()
            val env = createTestEnv(backgroundScope, avatarStore = store)
            env.publicApi.downloadedAvatarBytes = byteArrayOf(1, 2, 3)
            env.signIn()
            runCurrent()
            assertEquals("/avatars/alice.png", store.savedUrl)

            env.publicApi.downloadedAvatarBytes = byteArrayOf(7, 8, 9)
            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(avatarUrl = "/avatars/updated.png")
            env.repository.refreshProfile()
            runCurrent()

            assertEquals("user-1", store.savedAccountId)
            assertEquals("/avatars/updated.png", store.savedUrl)
            assertContentEquals(byteArrayOf(7, 8, 9), store.savedBytes)
            assertTrue(env.publicApi.downloadAvatarCalls >= 2)
        }

    @Test
    fun `profile refresh clears the local avatar when the url is removed`() =
        runTest {
            val store = FakeAvatarStore()
            val env = createTestEnv(backgroundScope, avatarStore = store)
            env.publicApi.downloadAvatarFailure = IllegalStateException("skip refresh download")
            env.signIn()
            runCurrent()
            assertTrue(store.save("user-1", "/avatars/alice.png", byteArrayOf(1)))

            env.authenticatedApi.profileResponse =
                env.authenticatedApi.profileResponse.copy(avatarUrl = null)
            env.repository.refreshProfile()
            runCurrent()

            assertEquals(1, store.clearCalls)
            assertNull(store.savedUrl)
        }
}
