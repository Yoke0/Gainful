package com.yoke.gainful.server.service

import com.yoke.gainful.api.PutWatchlistRequest
import com.yoke.gainful.api.WatchlistItemDto
import com.yoke.gainful.api.WatchlistResponse
import com.yoke.gainful.server.db.UserWatchlists
import com.yoke.gainful.server.plugins.ConflictException
import com.yoke.gainful.server.util.WatchlistValidation
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.vendors.ForUpdateOption
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

class WatchlistService {
    private val json = Json { ignoreUnknownKeys = true }

    fun getWatchlist(userId: Uuid): WatchlistResponse =
        transaction {
            UserWatchlists
                .selectAll()
                .where { UserWatchlists.userId eq userId }
                .singleOrNull()
                ?.toResponse()
                ?: WatchlistResponse(version = 0L, items = emptyList(), updatedAt = 0L)
        }

    fun putWatchlist(
        userId: Uuid,
        request: PutWatchlistRequest,
    ): WatchlistResponse {
        val now = Clock.System.now()
        val normalized = WatchlistValidation.validateAndNormalize(request, now.toEpochMilliseconds())
        return try {
            putWatchlistOnce(userId, request.baseVersion, normalized, now.toEpochMilliseconds())
        } catch (cause: ExposedSQLException) {
            if (cause.sqlState != UNIQUE_VIOLATION_SQL_STATE) throw cause
            // A concurrent first PUT created the row. Retry once against the committed row so
            // the second writer resolves idempotency/conflict instead of returning 500.
            putWatchlistOnce(userId, request.baseVersion, normalized, now.toEpochMilliseconds())
        }
    }

    private fun putWatchlistOnce(
        userId: Uuid,
        baseVersion: Long,
        incoming: List<WatchlistItemDto>,
        nowMillis: Long,
    ): WatchlistResponse {
        val tz = TimeZoneContext.System.currentTimeZone()
        return transaction {
            val existing =
                UserWatchlists
                    .selectAll()
                    .where { UserWatchlists.userId eq userId }
                    .forUpdate(ForUpdateOption.ForUpdate)
                    .singleOrNull()

            if (existing == null) {
                val currentItems = emptyList<WatchlistItemDto>()
                val finalItems = mergeFollowTimes(currentItems, incoming)
                if (finalItems == currentItems) {
                    return@transaction WatchlistResponse(version = 0L, items = emptyList(), updatedAt = 0L)
                }
                if (baseVersion != 0L) {
                    throw ConflictException(VERSION_CONFLICT_MESSAGE)
                }
                UserWatchlists.insert {
                    it[UserWatchlists.userId] = userId
                    it[UserWatchlists.version] = 1L
                    it[UserWatchlists.items] = json.encodeToString(finalItems)
                    it[UserWatchlists.updatedAt] =
                        Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(tz)
                }
                return@transaction WatchlistResponse(
                    version = 1L,
                    items = finalItems,
                    updatedAt = nowMillis,
                )
            }

            val currentItems = decodeItems(existing[UserWatchlists.items])
            val finalItems = mergeFollowTimes(currentItems, incoming)
            if (finalItems == currentItems) {
                return@transaction existing.toResponse()
            }
            val currentVersion = existing[UserWatchlists.version]
            if (baseVersion != currentVersion) {
                throw ConflictException(VERSION_CONFLICT_MESSAGE)
            }

            val nextVersion = currentVersion + 1
            UserWatchlists.update({ UserWatchlists.userId eq userId }) {
                it[UserWatchlists.items] = json.encodeToString(finalItems)
                it[UserWatchlists.version] = nextVersion
                it[UserWatchlists.updatedAt] =
                    Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(tz)
            }
            WatchlistResponse(
                version = nextVersion,
                items = finalItems,
                updatedAt = nowMillis,
            )
        }
    }

    private fun mergeFollowTimes(
        existing: List<WatchlistItemDto>,
        incoming: List<WatchlistItemDto>,
    ): List<WatchlistItemDto> {
        val existingTimes = existing.associate { it.quoteId to it.followedAt }
        return incoming.map { item ->
            item.copy(followedAt = maxOf(existingTimes[item.quoteId] ?: 0L, item.followedAt))
        }
    }

    private fun decodeItems(raw: String): List<WatchlistItemDto> =
        if (raw.isBlank()) {
            emptyList()
        } else {
            json.decodeFromString(raw)
        }

    private fun ResultRow.toResponse(): WatchlistResponse {
        val tz = TimeZoneContext.System.currentTimeZone()
        return WatchlistResponse(
            version = this[UserWatchlists.version],
            items = decodeItems(this[UserWatchlists.items]),
            updatedAt = this[UserWatchlists.updatedAt].toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds(),
        )
    }

    private companion object {
        const val VERSION_CONFLICT_MESSAGE = "Watchlist version conflict"
        const val UNIQUE_VIOLATION_SQL_STATE = "23505"
    }
}
