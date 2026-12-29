package com.yoke.gainful.server.feature.transactions

import com.yoke.gainful.server.feature.transactions.TransactionTimeValidation
import com.yoke.gainful.server.infra.http.ValidationException
import java.util.Base64
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * Opaque keyset cursor for the transaction sync endpoint.
 *
 * The cursor encodes the exact server-side `(updatedAt, id)` position of the last item in a
 * page. Timestamps are stored as epoch seconds plus nanoseconds so sub-millisecond database
 * values (for example PostgreSQL microseconds) survive the round trip without truncation.
 */
internal object TransactionCursor {
    private const val VERSION = "v1"
    private const val SEPARATOR = '|'
    private const val INVALID_CURSOR_MESSAGE = "Invalid cursor"

    data class Position(
        val updatedAt: Instant,
        val id: Uuid,
    )

    fun encode(position: Position): String {
        val payload =
            listOf(
                VERSION,
                position.updatedAt.epochSeconds.toString(),
                position.updatedAt.nanosecondsOfSecond.toString(),
                position.id.toString(),
            ).joinToString(SEPARATOR.toString())
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray(Charsets.UTF_8))
    }

    fun decode(cursor: String): Position {
        val payload =
            try {
                String(Base64.getUrlDecoder().decode(cursor), Charsets.UTF_8)
            } catch (_: Exception) {
                throw ValidationException(INVALID_CURSOR_MESSAGE)
            }
        val parts = payload.split(SEPARATOR)
        if (parts.size != 4 || parts[0] != VERSION) {
            throw ValidationException(INVALID_CURSOR_MESSAGE)
        }
        val epochSeconds =
            parts[1].toLongOrNull()
                ?: throw ValidationException(INVALID_CURSOR_MESSAGE)
        val nanoseconds =
            parts[2].toLongOrNull()
                ?: throw ValidationException(INVALID_CURSOR_MESSAGE)
        TransactionTimeValidation.validateCursorTimestamp(epochSeconds, nanoseconds)
        val id =
            try {
                Uuid.parse(parts[3])
            } catch (_: IllegalArgumentException) {
                throw ValidationException(INVALID_CURSOR_MESSAGE)
            }
        val updatedAt =
            try {
                Instant.fromEpochSeconds(epochSeconds, nanoseconds)
            } catch (_: Exception) {
                throw ValidationException(INVALID_CURSOR_MESSAGE)
            }
        return Position(updatedAt = updatedAt, id = id)
    }
}
