package com.yoke.gainful.server.infra.sync

import com.yoke.gainful.server.infra.database.SyncOutbox
import com.yoke.gainful.server.sync.SessionRevokeReason
import com.yoke.gainful.server.sync.SyncHintRecorder
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.jdbc.insert
import kotlin.uuid.Uuid

@Serializable
internal data class SyncOutboxPayload(
    val transactionId: String? = null,
    val watchlistVersion: Long? = null,
    val sessionId: String? = null,
    val sessionRevokeReason: String? = null,
)

/**
 * Writes hints inside the caller's database transaction. The transaction owns atomicity with the
 * business mutation; this class must not start its own transaction or publish directly.
 */
class SyncOutboxRecorder(
    private val json: Json = Json { ignoreUnknownKeys = true },
) : SyncHintRecorder {
    override fun recordTransactionChanged(
        userId: Uuid,
        transactionId: String,
        originSessionId: Uuid?,
    ) {
        insert(
            userId = userId,
            kind = KIND_TRANSACTION,
            payload = SyncOutboxPayload(transactionId = transactionId),
            originSessionId = originSessionId,
        )
    }

    override fun recordWatchlistChanged(
        userId: Uuid,
        version: Long,
        originSessionId: Uuid?,
    ) {
        insert(
            userId = userId,
            kind = KIND_WATCHLIST,
            payload = SyncOutboxPayload(watchlistVersion = version),
            originSessionId = originSessionId,
        )
    }

    override fun recordProfileChanged(
        userId: Uuid,
        originSessionId: Uuid?,
    ) {
        insert(
            userId = userId,
            kind = KIND_PROFILE_CHANGED,
            payload = SyncOutboxPayload(),
            originSessionId = originSessionId,
        )
    }

    override fun recordSessionRevoked(
        userId: Uuid,
        sessionId: Uuid,
        reason: SessionRevokeReason,
    ) {
        insert(
            userId = userId,
            kind = KIND_SESSION_REVOKED,
            payload =
                SyncOutboxPayload(
                    sessionId = sessionId.toString(),
                    sessionRevokeReason = reason.name,
                ),
            originSessionId = null,
        )
    }

    private fun insert(
        userId: Uuid,
        kind: String,
        payload: SyncOutboxPayload,
        originSessionId: Uuid?,
    ) {
        SyncOutbox.insert {
            it[SyncOutbox.userId] = userId
            it[SyncOutbox.kind] = kind
            it[SyncOutbox.payload] = json.encodeToString(payload)
            it[SyncOutbox.originSessionId] = originSessionId
        }
    }

    private companion object {
        const val KIND_TRANSACTION = "transaction"
        const val KIND_WATCHLIST = "watchlist"
        const val KIND_PROFILE_CHANGED = "profile_changed"
        const val KIND_SESSION_REVOKED = "session_revoked"
    }
}
