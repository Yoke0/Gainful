package com.yoke.gainful.data.repository

import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Serializes transaction mutations per transaction id across add, import, delete, and queue sync.
 *
 * Without this, a DELETE could reach the server before an in-flight CREATE for the same id (404
 * treated as success, then the CREATE commits and the next pull resurrects the row), and queue
 * cleanup for a completed upload could drop a concurrently enqueued DELETE.
 */
class TransactionWriteCoordinator {
    private val stripes = Array(STRIPE_COUNT) { Mutex() }

    suspend fun <T> withEntityLock(
        entityId: String,
        accountId: String = LEGACY_ACCOUNT_ID,
        block: suspend () -> T,
    ): T {
        val key = "$accountId:$entityId"
        val stripe = stripes[(key.hashCode() and Int.MAX_VALUE) % stripes.size]
        return stripe.withLock { block() }
    }

    private companion object {
        const val STRIPE_COUNT = 64
    }
}
