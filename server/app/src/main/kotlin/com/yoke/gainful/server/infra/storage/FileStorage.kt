package com.yoke.gainful.server.infra.storage

import kotlin.time.Instant

data class StoredFileInfo(
    val key: String,
    val sizeBytes: Long,
    val lastModified: Instant,
)

interface FileStorage {
    suspend fun put(key: String, bytes: ByteArray): StoredFileInfo

    suspend fun read(key: String): ByteArray?

    suspend fun delete(key: String): Boolean

    suspend fun list(): List<StoredFileInfo>
}
