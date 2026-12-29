package com.yoke.gainful.file

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

const val MAX_AVATAR_BYTES = 2 * 1024 * 1024

private const val AVATAR_FILE_NAME = "avatar.jpg"
private const val METADATA_FILE_NAME = "avatar.url"

interface AvatarStore {
    fun localUri(accountId: String?, avatarUrl: String?): String?

    suspend fun save(accountId: String, avatarUrl: String, bytes: ByteArray): Boolean

    suspend fun clearAvatar(accountId: String)

    suspend fun deleteAccount(accountId: String)
}

internal fun String?.safeAccountId(): String? =
    this?.takeIf { id ->
        id.isNotEmpty() && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }

class FileAvatarStore(
    rootDirectory: String,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : AvatarStore {
    private val root = rootDirectory.toPath()
    private val writeMutex = Mutex()

    override fun localUri(accountId: String?, avatarUrl: String?): String? {
        val url = avatarUrl?.takeIf { it.isNotBlank() } ?: return null
        val directory = avatarDirectory(accountId) ?: return null
        val file = directory / AVATAR_FILE_NAME
        val metadata = directory / METADATA_FILE_NAME
        return try {
            if (!fileSystem.exists(file) || !fileSystem.exists(metadata)) return null
            val storedUrl = fileSystem.read(metadata) { readUtf8() }
            if (storedUrl != url) return null
            fileUri(file.toString())
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun save(
        accountId: String,
        avatarUrl: String,
        bytes: ByteArray,
    ): Boolean {
        val url = avatarUrl.takeIf { it.isNotBlank() } ?: return false
        if (bytes.isEmpty() || bytes.size > MAX_AVATAR_BYTES) return false
        val directory = avatarDirectory(accountId) ?: return false
        val file = directory / AVATAR_FILE_NAME
        val metadata = directory / METADATA_FILE_NAME
        val tempFile = directory / "$AVATAR_FILE_NAME.tmp"
        val tempMetadata = directory / "$METADATA_FILE_NAME.tmp"
        return withContext(ioDispatcher) {
            writeMutex.withLock {
                try {
                    fileSystem.createDirectories(directory)
                    fileSystem.write(tempFile) { write(bytes) }
                    fileSystem.write(tempMetadata) { writeUtf8(url) }
                    fileSystem.delete(file, mustExist = false)
                    fileSystem.atomicMove(tempFile, file)
                    fileSystem.delete(metadata, mustExist = false)
                    fileSystem.atomicMove(tempMetadata, metadata)
                    true
                } catch (e: CancellationException) {
                    deleteQuietly(tempFile)
                    deleteQuietly(tempMetadata)
                    throw e
                } catch (_: Exception) {
                    deleteQuietly(tempFile)
                    deleteQuietly(tempMetadata)
                    false
                }
            }
        }
    }

    override suspend fun clearAvatar(accountId: String) {
        val directory = avatarDirectory(accountId) ?: return
        withContext(ioDispatcher) {
            writeMutex.withLock {
                deleteQuietly(directory / AVATAR_FILE_NAME)
                deleteQuietly(directory / METADATA_FILE_NAME)
                deleteQuietly(directory / "$AVATAR_FILE_NAME.tmp")
                deleteQuietly(directory / "$METADATA_FILE_NAME.tmp")
            }
        }
    }

    override suspend fun deleteAccount(accountId: String) {
        val directory = accountDirectory(accountId) ?: return
        withContext(ioDispatcher) {
            writeMutex.withLock {
                try {
                    fileSystem.deleteRecursively(directory, mustExist = false)
                } catch (_: Exception) {
                    // Cache cleanup must not block account removal.
                }
            }
        }
    }

    private fun accountDirectory(accountId: String?): Path? =
        accountId.safeAccountId()?.let { root / it }

    private fun avatarDirectory(accountId: String?): Path? =
        accountDirectory(accountId)?.let { it / "avatar" }

    private fun deleteQuietly(path: Path) {
        try {
            fileSystem.delete(path, mustExist = false)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort cleanup.
        }
    }
}
