package com.yoke.gainful.server.sync

import kotlin.uuid.Uuid

sealed interface SyncEvent {
    data class TransactionChanged(
        val transactionId: String?,
    ) : SyncEvent

    data class WatchlistChanged(
        val version: Long?,
    ) : SyncEvent

    data object ProfileChanged : SyncEvent

    data class SessionRevoked(
        val sessionId: Uuid,
        val reason: SessionRevokeReason,
    ) : SyncEvent

    data class ForceResync(
        val reason: String,
        val target: String?,
    ) : SyncEvent

    data class Heartbeat(
        val transactionCursor: String?,
        val watchlistVersion: Long,
        val heartbeatIntervalMs: Long,
    ) : SyncEvent
}

enum class SessionRevokeReason {
    USER_REVOKED,
    PASSWORD_CHANGED,
    EMAIL_CHANGED,
    PASSWORD_RESET,
    TOKEN_REUSE,
    SESSION_EXPIRED,
}
