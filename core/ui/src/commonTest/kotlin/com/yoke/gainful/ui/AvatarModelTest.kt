package com.yoke.gainful.ui

import com.yoke.gainful.file.AvatarStore
import kotlin.test.Test
import kotlin.test.assertEquals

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

        assertEquals(localFileUri, avatarModel("/avatars/a.jpg", "user-1", store))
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
}
