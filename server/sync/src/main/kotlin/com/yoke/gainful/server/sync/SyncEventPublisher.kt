package com.yoke.gainful.server.sync

import kotlin.uuid.Uuid

/**
 * Best-effort push event port used by server features. Implementations must not throw.
 */
interface SyncEventPublisher {
    fun transactionChanged(
        userId: Uuid,
        originSessionId: Uuid?,
        transactionId: String? = null,
    )

    fun watchlistChanged(
        userId: Uuid,
        originSessionId: Uuid?,
        version: Long? = null,
    )

    fun profileChanged(
        userId: Uuid,
        originSessionId: Uuid?,
    )

    fun sessionRevoked(
        userId: Uuid,
        sessionId: Uuid,
        reason: SessionRevokeReason,
    )

    fun forceResync(
        userId: Uuid,
        reason: String,
        target: String? = null,
    )
}

object NoOpSyncEventPublisher : SyncEventPublisher {
    override fun transactionChanged(
        userId: Uuid,
        originSessionId: Uuid?,
        transactionId: String?,
    ) = Unit

    override fun watchlistChanged(
        userId: Uuid,
        originSessionId: Uuid?,
        version: Long?,
    ) = Unit

    override fun profileChanged(
        userId: Uuid,
        originSessionId: Uuid?,
    ) = Unit

    override fun sessionRevoked(
        userId: Uuid,
        sessionId: Uuid,
        reason: SessionRevokeReason,
    ) = Unit

    override fun forceResync(
        userId: Uuid,
        reason: String,
        target: String?,
    ) = Unit
}
