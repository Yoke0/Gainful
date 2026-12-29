package com.yoke.gainful.data.repository

data class SyncQueueItem(
    val id: Int,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val createdAt: Long,
    val retryCount: Int = 0,
    val nextAttemptAt: Long = 0L,
    val failedAt: Long? = null,
)

interface SyncQueueRepository {
    suspend fun getAll(): List<SyncQueueItem>

    suspend fun enqueue(entityType: String, entityId: String, operation: String)

    suspend fun remove(id: Int)

    suspend fun removeByEntityId(entityType: String, entityId: String)

    suspend fun deleteAll()

    /** Persists retry/backoff metadata for an item after a failed upload attempt. */
    suspend fun recordRetry(id: Int, retryCount: Int, nextAttemptAt: Long, failedAt: Long?)

    /** Clears retry/backoff/failed state so the user can manually retry all queued work. */
    suspend fun resetRetries()

    /** Clears backoff for transient failures without retrying permanently failed items. */
    suspend fun resetTransientRetries()
}
