package com.yoke.gainful.server.infra.storage

import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalFileStorageTest {
    private fun newStorage(): Pair<LocalFileStorage, File> {
        val root = File("test-storage-${UUID.randomUUID()}").apply { mkdirs() }
        return LocalFileStorage(root.absolutePath) to root
    }

    @Test
    fun `put read list and delete a file`() =
        runTest {
            val (storage, root) = newStorage()
            try {
                val bytes = byteArrayOf(1, 2, 3, 4)
                val info = storage.put("avatar.jpg", bytes)

                assertEquals("avatar.jpg", info.key)
                assertEquals(4, info.sizeBytes)
                assertContentEquals(bytes, storage.read("avatar.jpg"))
                assertEquals(listOf("avatar.jpg"), storage.list().map { it.key })
                assertTrue(storage.delete("avatar.jpg"))
                assertFalse(storage.delete("avatar.jpg"))
                assertNull(storage.read("avatar.jpg"))
                assertTrue(storage.list().isEmpty())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun `rejects unsafe keys`() =
        runTest {
            val (storage, root) = newStorage()
            try {
                for (key in listOf("../escape.jpg", "nested/avatar.jpg", "nested\\avatar.jpg", "", ".", "..")) {
                    assertFailsWith<IllegalArgumentException> { storage.put(key, byteArrayOf(1)) }
                    assertNull(storage.read(key))
                    assertFalse(storage.delete(key))
                }
                assertTrue(storage.list().isEmpty())
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun `does not overwrite an existing key`() =
        runTest {
            val (storage, root) = newStorage()
            try {
                storage.put("avatar.jpg", byteArrayOf(1))
                assertFailsWith<FileAlreadyExistsException> {
                    storage.put("avatar.jpg", byteArrayOf(2))
                }
                assertContentEquals(byteArrayOf(1), storage.read("avatar.jpg"))
                assertEquals(1, root.listFiles()?.count { it.isFile })
            } finally {
                root.deleteRecursively()
            }
        }

    @Test
    fun `list ignores directories and keeps regular files`() =
        runTest {
            val (storage, root) = newStorage()
            try {
                File(root, "nested").mkdirs()
                storage.put("avatar.jpg", byteArrayOf(1))
                assertEquals(listOf("avatar.jpg"), storage.list().map { it.key })
            } finally {
                root.deleteRecursively()
            }
        }
}
