package com.yoke.gainful.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.yoke.gainful.database.model.SyncQueueEntity

@Dao
interface SyncQueueDao {
    /** Insertion order so a CREATE is processed before a later DELETE for the same entity. */
    @Query("SELECT * FROM sync_queue ORDER BY id ASC")
    suspend fun getAll(): List<SyncQueueEntity>

    @Query("SELECT COUNT(*) FROM sync_queue")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM sync_queue WHERE entity_type = :entityType AND entity_id = :entityId AND operation = :operation")
    suspend fun countByEntity(entityType: String, entityId: String, operation: String): Int

    @Insert
    suspend fun insert(item: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM sync_queue WHERE entity_type = :entityType AND entity_id = :entityId AND operation = :operation")
    suspend fun deleteByEntity(entityType: String, entityId: String, operation: String)

    @Query("DELETE FROM sync_queue WHERE entity_type = :entityType AND entity_id = :entityId")
    suspend fun deleteByEntityId(entityType: String, entityId: String)

    @Query("DELETE FROM sync_queue")
    suspend fun deleteAll()

    @Query(
        "UPDATE sync_queue SET retry_count = :retryCount, next_attempt_at = :nextAttemptAt, failed_at = :failedAt WHERE id = :id",
    )
    suspend fun updateRetry(id: Int, retryCount: Int, nextAttemptAt: Long, failedAt: Long?)

    @Query(
        "UPDATE sync_queue SET retry_count = 0, next_attempt_at = 0, failed_at = NULL " +
            "WHERE entity_type = :entityType AND entity_id = :entityId AND operation = :operation",
    )
    suspend fun resetRetryForEntity(entityType: String, entityId: String, operation: String)

    @Query("UPDATE sync_queue SET retry_count = 0, next_attempt_at = 0, failed_at = NULL")
    suspend fun resetAllRetries()
}
