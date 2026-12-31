package com.yoke.gainful.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.model.SyncQueueEntity

@Dao
interface SyncQueueDao {
    /** Insertion order so a CREATE is processed before a later DELETE for the same entity. */
    @Query("SELECT * FROM sync_queue WHERE account_id = :accountId ORDER BY id ASC")
    suspend fun getAll(accountId: String = LEGACY_ACCOUNT_ID): List<SyncQueueEntity>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE account_id = :accountId")
    suspend fun count(accountId: String = LEGACY_ACCOUNT_ID): Int

    @Query(
        "SELECT COUNT(*) FROM sync_queue WHERE account_id = :accountId " +
            "AND entity_type = :entityType AND entity_id = :entityId AND operation = :operation",
    )
    suspend fun countByEntity(
        entityType: String,
        entityId: String,
        operation: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    ): Int

    @Insert
    suspend fun insert(item: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE account_id = :accountId AND id = :id")
    suspend fun deleteById(
        id: Int,
        accountId: String = LEGACY_ACCOUNT_ID,
    )

    @Query(
        "DELETE FROM sync_queue WHERE account_id = :accountId " +
            "AND entity_type = :entityType AND entity_id = :entityId AND operation = :operation",
    )
    suspend fun deleteByEntity(
        entityType: String,
        entityId: String,
        operation: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    )

    @Query(
        "DELETE FROM sync_queue WHERE account_id = :accountId " +
            "AND entity_type = :entityType AND entity_id = :entityId",
    )
    suspend fun deleteByEntityId(
        entityType: String,
        entityId: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    )

    @Query("DELETE FROM sync_queue WHERE account_id = :accountId")
    suspend fun deleteAll(accountId: String = LEGACY_ACCOUNT_ID)

    @Query(
        "UPDATE sync_queue SET retry_count = :retryCount, next_attempt_at = :nextAttemptAt, " +
            "failed_at = :failedAt WHERE account_id = :accountId AND id = :id",
    )
    suspend fun updateRetry(
        id: Int,
        retryCount: Int,
        nextAttemptAt: Long,
        failedAt: Long?,
        accountId: String = LEGACY_ACCOUNT_ID,
    )

    @Query(
        "UPDATE sync_queue SET retry_count = 0, next_attempt_at = 0, failed_at = NULL " +
            "WHERE account_id = :accountId AND entity_type = :entityType " +
            "AND entity_id = :entityId AND operation = :operation",
    )
    suspend fun resetRetryForEntity(
        entityType: String,
        entityId: String,
        operation: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    )

    @Query(
        "UPDATE sync_queue SET retry_count = 0, next_attempt_at = 0, failed_at = NULL " +
            "WHERE account_id = :accountId",
    )
    suspend fun resetAllRetries(accountId: String = LEGACY_ACCOUNT_ID)

    @Query(
        "UPDATE sync_queue SET retry_count = 0, next_attempt_at = 0 " +
            "WHERE account_id = :accountId AND failed_at IS NULL",
    )
    suspend fun resetTransientRetries(accountId: String = LEGACY_ACCOUNT_ID)
}
