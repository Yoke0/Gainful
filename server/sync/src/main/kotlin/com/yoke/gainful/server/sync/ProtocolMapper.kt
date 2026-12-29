package com.yoke.gainful.server.sync

import com.yoke.gainful.api.push.v1.ChangeKind
import com.yoke.gainful.api.push.v1.ForceResync
import com.yoke.gainful.api.push.v1.ProfileChanged
import com.yoke.gainful.api.push.v1.PushEventTypes
import com.yoke.gainful.api.push.v1.PushProtocol
import com.yoke.gainful.api.push.v1.RevokeReason
import com.yoke.gainful.api.push.v1.ServerMessage
import com.yoke.gainful.api.push.v1.SessionRevoked
import com.yoke.gainful.api.push.v1.SyncHeartbeat
import com.yoke.gainful.api.push.v1.TransactionChanged
import com.yoke.gainful.api.push.v1.WatchlistChanged
import kotlin.time.Clock
import kotlin.uuid.Uuid

class ProtocolMapper(
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val idGenerator: () -> String = { Uuid.random().toString() },
) {
    fun toMessage(
        event: SyncEvent,
        originSessionId: Uuid?,
    ): ServerMessage {
        val base =
            ServerMessage(
                protocol_version = PushProtocol.VERSION,
                id = idGenerator(),
                source = PushProtocol.SOURCE,
                type = event.type(),
                occurred_at_ms = now(),
                origin_session_id = originSessionId?.toString(),
            )
        return when (event) {
            is SyncEvent.TransactionChanged -> {
                base.copy(
                    subject = event.transactionId?.let { "transactions/$it" },
                    transaction_changed =
                        TransactionChanged(
                            transaction_id = event.transactionId,
                            kind = ChangeKind.CHANGE_KIND_UNSPECIFIED,
                        ),
                )
            }

            is SyncEvent.WatchlistChanged -> {
                base.copy(
                    subject = "watchlist",
                    watchlist_changed = WatchlistChanged(version = event.version),
                )
            }

            is SyncEvent.ProfileChanged -> {
                base.copy(
                    subject = "profile",
                    profile_changed = ProfileChanged(),
                )
            }

            is SyncEvent.SessionRevoked -> {
                base.copy(
                    subject = "sessions/${event.sessionId}",
                    session_revoked =
                        SessionRevoked(
                            session_id = event.sessionId.toString(),
                            reason = event.reason.toProto(),
                        ),
                )
            }

            is SyncEvent.ForceResync -> {
                base.copy(
                    force_resync =
                        ForceResync(
                            reason = event.reason,
                            target = event.target,
                        ),
                )
            }

            is SyncEvent.Heartbeat -> {
                base.copy(
                    subject = "sync/heartbeat",
                    heartbeat =
                        SyncHeartbeat(
                            transaction_cursor = event.transactionCursor,
                            watchlist_version = event.watchlistVersion,
                            heartbeat_interval_ms = event.heartbeatIntervalMs,
                        ),
                )
            }
        }
    }

    private fun SyncEvent.type(): String =
        when (this) {
            is SyncEvent.TransactionChanged -> PushEventTypes.TRANSACTION_CHANGED
            is SyncEvent.WatchlistChanged -> PushEventTypes.WATCHLIST_CHANGED
            is SyncEvent.ProfileChanged -> PushEventTypes.PROFILE_CHANGED
            is SyncEvent.SessionRevoked -> PushEventTypes.SESSION_REVOKED
            is SyncEvent.ForceResync -> PushEventTypes.FORCE_RESYNC
            is SyncEvent.Heartbeat -> PushEventTypes.HEARTBEAT
        }

    private fun SessionRevokeReason.toProto(): RevokeReason =
        when (this) {
            SessionRevokeReason.USER_REVOKED -> RevokeReason.REVOKE_REASON_USER_REVOKED
            SessionRevokeReason.PASSWORD_CHANGED -> RevokeReason.REVOKE_REASON_PASSWORD_CHANGED
            SessionRevokeReason.EMAIL_CHANGED -> RevokeReason.REVOKE_REASON_EMAIL_CHANGED
            SessionRevokeReason.PASSWORD_RESET -> RevokeReason.REVOKE_REASON_PASSWORD_RESET
            SessionRevokeReason.TOKEN_REUSE -> RevokeReason.REVOKE_REASON_TOKEN_REUSE
            SessionRevokeReason.SESSION_EXPIRED -> RevokeReason.REVOKE_REASON_SESSION_EXPIRED
        }
}
