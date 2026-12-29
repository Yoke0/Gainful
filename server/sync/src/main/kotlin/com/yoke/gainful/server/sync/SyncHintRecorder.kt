package com.yoke.gainful.server.sync

import kotlin.uuid.Uuid

/**
 * Records durable change hints inside the owning database transaction. Implementations must not
 * open their own transaction or publish directly.
 */
interface SyncHintRecorder {
    fun recordTransactionChanged(
        userId: Uuid,
        transactionId: String,
        originSessionId: Uuid?,
    )

    fun recordWatchlistChanged(
        userId: Uuid,
        version: Long,
        originSessionId: Uuid?,
    )

    fun recordProfileChanged(
        userId: Uuid,
        originSessionId: Uuid?,
    ) = Unit

    fun recordSessionRevoked(
        userId: Uuid,
        sessionId: Uuid,
        reason: SessionRevokeReason,
    ) = Unit
}

object NoOpSyncHintRecorder : SyncHintRecorder {
    override fun recordTransactionChanged(
        userId: Uuid,
        transactionId: String,
        originSessionId: Uuid?,
    ) = Unit

    override fun recordWatchlistChanged(
        userId: Uuid,
        version: Long,
        originSessionId: Uuid?,
    ) = Unit

    override fun recordProfileChanged(
        userId: Uuid,
        originSessionId: Uuid?,
    ) = Unit

    override fun recordSessionRevoked(
        userId: Uuid,
        sessionId: Uuid,
        reason: SessionRevokeReason,
    ) = Unit
}
