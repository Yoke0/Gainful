package com.yoke.gainful.file

import kotlinx.coroutines.runBlocking
import okio.FileSystem
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileAvatarStoreTest {
    private lateinit var root: File

    @BeforeTest
    fun setUp() {
        root = Files.createTempDirectory("avatar-store-test").toFile()
    }

    @AfterTest
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun `save persists avatar under the account directory and resolves the matching url`() =
        runBlocking {
            val store = FileAvatarStore(root.absolutePath, FileSystem.SYSTEM)
            val bytes = byteArrayOf(1, 2, 3)

            assertTrue(store.save("user-1", "/avatars/a.jpg", bytes))

            val avatarFile = File(root, "user-1/avatar/avatar.jpg")
            assertTrue(avatarFile.isFile)
            assertContentEquals(bytes, avatarFile.readBytes())
            assertEquals("/avatars/a.jpg", File(root, "user-1/avatar/avatar.url").readText())
            assertTrue(store.localUri("user-1", "/avatars/a.jpg").orEmpty().startsWith("file:"))
            assertNull(store.localUri("user-1", "/avatars/b.jpg"))
            assertNull(store.localUri("other", "/avatars/a.jpg"))
        }

    @Test
    fun `save replaces the avatar when the url changes`() =
        runBlocking {
            val store = FileAvatarStore(root.absolutePath, FileSystem.SYSTEM)
            assertTrue(store.save("user-1", "/avatars/a.jpg", byteArrayOf(1, 2, 3)))
            val updated = byteArrayOf(4, 5, 6)

            assertTrue(store.save("user-1", "/avatars/b.jpg", updated))

            assertContentEquals(updated, File(root, "user-1/avatar/avatar.jpg").readBytes())
            assertEquals("/avatars/b.jpg", File(root, "user-1/avatar/avatar.url").readText())
            assertNull(store.localUri("user-1", "/avatars/a.jpg"))
            assertTrue(store.localUri("user-1", "/avatars/b.jpg") != null)
        }

    @Test
    fun `save rejects invalid accounts and oversized avatars`() =
        runBlocking {
            val store = FileAvatarStore(root.absolutePath, FileSystem.SYSTEM)

            assertFalse(store.save("../escape", "/avatars/a.jpg", byteArrayOf(1)))
            assertFalse(store.save("user-1", "/avatars/a.jpg", ByteArray(MAX_AVATAR_BYTES + 1)))
            assertFalse(File(root, "user-1/avatar/avatar.jpg").exists())
        }

    @Test
    fun `clear avatar keeps camera temp files and account deletion removes the account directory`() =
        runBlocking {
            val store = FileAvatarStore(root.absolutePath, FileSystem.SYSTEM)
            assertTrue(store.save("user-1", "/avatars/a.jpg", byteArrayOf(1, 2, 3)))
            val tempFile = File(root, "user-1/avatar/avatar_camera.jpg").apply { writeBytes(byteArrayOf(9)) }

            store.clearAvatar("user-1")

            assertFalse(File(root, "user-1/avatar/avatar.jpg").exists())
            assertFalse(File(root, "user-1/avatar/avatar.url").exists())
            assertTrue(tempFile.isFile)

            store.deleteAccount("user-1")

            assertFalse(File(root, "user-1").exists())
        }
}
