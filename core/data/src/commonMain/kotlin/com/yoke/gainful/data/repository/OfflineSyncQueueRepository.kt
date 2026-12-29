package com.yoke.gainful.data.repository

import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.dao.SyncQueueDao
import com.yoke.gainful.database.model.SyncQueueEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

class OfflineSyncQueueRepository(
    private val dao: SyncQueueDao,
    private val accountId: String = LEGACY_ACCOUNT_ID,
) : SyncQueueRepository {
    private val enqueueMutex = Mutex()

    override suspend fun getAll(): List<SyncQueueItem> {
        return dao.getAll(accountId).map { it.toDomain() }
    }

    override suspend fun enqueue(entityType: String, entityId: String, operation: String) {
        // Re-enqueueing the same operation is idempotent: keep a single row and clear any prior
        // failure/backoff state so the fresh attempt is eligible for processing again. The mutex
        // serializes the check+insert pair so concurrent callers cannot create duplicates.
        enqueueMutex.withLock {
            if (dao.countByEntity(entityType, entityId, operation, accountId) > 0) {
                dao.resetRetryForEntity(entityType, entityId, operation, accountId)
                return
            }
            dao.insert(
                SyncQueueEntity(
                    accountId = accountId,
                    entityType = entityType,
                    entityId = entityId,
                    operation = operation,
                    createdAt = Clock.System.now().toEpochMilliseconds(),
                ),
            )
        }
    }

    override suspend fun remove(id: Int) {
        dao.deleteById(id, accountId)
    }

    override suspend fun removeByEntityId(entityType: String, entityId: String) {
        dao.deleteByEntityId(entityType, entityId, accountId)
    }

    override suspend fun deleteAll() {
        dao.deleteAll(accountId)
    }

    override suspend fun recordRetry(id: Int, retryCount: Int, nextAttemptAt: Long, failedAt: Long?) {
        dao.updateRetry(
            id = id,
            retryCount = retryCount,
            nextAttemptAt = nextAttemptAt,
            failedAt = failedAt,
            accountId = accountId,
        )
    }

    override suspend fun resetRetries() {
        dao.resetAllRetries(accountId)
    }

    override suspend fun resetTransientRetries() {
        dao.resetTransientRetries(accountId)
    }

    private fun SyncQueueEntity.toDomain() =
        SyncQueueItem(
            id = id,
            entityType = entityType,
            entityId = entityId,
            operation = operation,
            createdAt = createdAt,
            retryCount = retryCount,
            nextAttemptAt = nextAttemptAt,
            failedAt = failedAt,
        )
}
