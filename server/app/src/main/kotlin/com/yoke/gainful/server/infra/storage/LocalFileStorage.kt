package com.yoke.gainful.server.infra.storage

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import kotlin.time.Instant
import kotlin.uuid.Uuid

class LocalFileStorage(
    rootDirectory: String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : FileStorage {
    private val root = Path.of(rootDirectory).toAbsolutePath().normalize()

    override suspend fun put(key: String, bytes: ByteArray): StoredFileInfo =
        withContext(ioDispatcher) {
            val target = resolveKey(key) ?: throw IllegalArgumentException("Invalid storage key")
            Files.createDirectories(root)
            val temp = root.resolve(".tmp-${Uuid.random()}")
            try {
                Files.write(temp, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
                if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                    throw FileAlreadyExistsException(target.toString())
                }
                try {
                    Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temp, target)
                }
                val attributes = Files.readAttributes(target, BasicFileAttributes::class.java)
                StoredFileInfo(
                    key = key,
                    sizeBytes = attributes.size(),
                    lastModified = Instant.fromEpochMilliseconds(attributes.lastModifiedTime().toMillis()),
                )
            } catch (cause: CancellationException) {
                Files.deleteIfExists(temp)
                throw cause
            } catch (cause: Exception) {
                Files.deleteIfExists(temp)
                throw cause
            }
        }

    override suspend fun read(key: String): ByteArray? =
        withContext(ioDispatcher) {
            val target = resolveKey(key) ?: return@withContext null
            if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) return@withContext null
            Files.readAllBytes(target)
        }

    override suspend fun delete(key: String): Boolean =
        withContext(ioDispatcher) {
            val target = resolveKey(key) ?: return@withContext false
            if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) return@withContext false
            Files.deleteIfExists(target)
        }

    override suspend fun list(): List<StoredFileInfo> =
        withContext(ioDispatcher) {
            if (!Files.isDirectory(root)) return@withContext emptyList()
            val stream = Files.walk(root)
            try {
                stream
                    .filter { Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS) }
                    .map { path ->
                        val attributes = Files.readAttributes(path, BasicFileAttributes::class.java)
                        StoredFileInfo(
                            key = root.relativize(path).toString(),
                            sizeBytes = attributes.size(),
                            lastModified = Instant.fromEpochMilliseconds(attributes.lastModifiedTime().toMillis()),
                        )
                    }
                    .toList()
            } finally {
                stream.close()
            }
        }

    private fun resolveKey(key: String): Path? {
        if (
            key.isBlank() ||
            key == "." ||
            key == ".." ||
            key.contains('/') ||
            key.contains('\\')
        ) {
            return null
        }
        val candidate = root.resolve(key).normalize()
        return candidate.takeIf { it.parent == root }
    }
}
