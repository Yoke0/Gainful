package com.yoke.gainful.database.model

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID

@Entity(
    tableName = "sync_queue",
    indices = [Index(value = ["account_id", "id"])],
)
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "account_id") val accountId: String = LEGACY_ACCOUNT_ID,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val operation: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "retry_count", defaultValue = "0") val retryCount: Int = 0,
    @ColumnInfo(name = "next_attempt_at", defaultValue = "0") val nextAttemptAt: Long = 0L,
    @ColumnInfo(name = "failed_at") val failedAt: Long? = null,
)
