package com.yoke.gainful.ui

import com.yoke.gainful.file.AvatarStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class AvatarModelTest {
    @Test
    fun `avatar model prefers a matching local avatar file`() {
        val localFileUri = "file:///cache/accounts/user-1/avatar/avatar.jpg"
        val store =
            object : AvatarStore {
                override fun localUri(accountId: String?, avatarUrl: String?): String? =
                    localFileUri.takeIf { accountId == "user-1" && avatarUrl == "/avatars/a.jpg" }

                override suspend fun save(accountId: String, avatarUrl: String, bytes: ByteArray): Boolean =
                    error("Not used")

                override suspend fun clearAvatar(accountId: String) = error("Not used")

                override suspend fun deleteAccount(accountId: String) = error("Not used")
            }

        val version = "/avatars/a.jpg".hashCode().toUInt().toString(16)
        assertEquals("$localFileUri?avatar=$version", avatarModel("/avatars/a.jpg", "user-1", store))
        assertEquals(
            "https://example.com/a.jpg",
            avatarModel("https://example.com/a.jpg", "other", store),
        )
    }

    @Test
    fun `avatar model falls back to the server url when no local file matches`() {
        val store =
            object : AvatarStore {
                override fun localUri(accountId: String?, avatarUrl: String?): String? = null

                override suspend fun save(accountId: String, avatarUrl: String, bytes: ByteArray): Boolean =
                    error("Not used")

                override suspend fun clearAvatar(accountId: String) = error("Not used")

                override suspend fun deleteAccount(accountId: String) = error("Not used")
            }

        assertEquals("https://example.com/a.jpg", avatarModel("https://example.com/a.jpg", "user-1", store))
    }

    @Test
    fun `local avatar model changes when the avatar url changes`() {
        val localFileUri = "file:///cache/accounts/user-1/avatar/avatar.jpg"
        val store =
            object : AvatarStore {
                override fun localUri(accountId: String?, avatarUrl: String?): String? = localFileUri

                override suspend fun save(accountId: String, avatarUrl: String, bytes: ByteArray): Boolean =
                    error("Not used")

                override suspend fun clearAvatar(accountId: String) = error("Not used")

                override suspend fun deleteAccount(accountId: String) = error("Not used")
            }

        assertNotEquals(
            avatarModel("/avatars/a.jpg", "user-1", store),
            avatarModel("/avatars/b.jpg", "user-1", store),
        )
    }
}
