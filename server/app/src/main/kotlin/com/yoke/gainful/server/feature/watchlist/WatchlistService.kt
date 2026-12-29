package com.yoke.gainful.server.feature.watchlist

import com.yoke.gainful.api.rest.PutWatchlistRequest
import com.yoke.gainful.api.rest.WatchlistItemDto
import com.yoke.gainful.api.rest.WatchlistResponse
import com.yoke.gainful.server.feature.watchlist.WatchlistValidation
import com.yoke.gainful.server.infra.database.UserWatchlists
import com.yoke.gainful.server.infra.http.ConflictException
import com.yoke.gainful.server.sync.NoOpSyncHintRecorder
import com.yoke.gainful.server.sync.SyncHintRecorder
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

class WatchlistService(
    private val syncHints: SyncHintRecorder = NoOpSyncHintRecorder,
) {
    private val json = Json { ignoreUnknownKeys = true }

    data class WatchlistPutResult(
        val response: WatchlistResponse,
        val changed: Boolean,
    )

    fun getWatchlist(userId: Uuid): WatchlistResponse =
        transaction {
            UserWatchlists
                .selectAll()
                .where { UserWatchlists.userId eq userId }
                .singleOrNull()
                ?.toResponse()
                ?: WatchlistResponse(version = 0L, items = emptyList(), updatedAt = 0L)
        }

    fun currentVersion(userId: Uuid): Long =
        transaction {
            UserWatchlists
                .selectAll()
                .where { UserWatchlists.userId eq userId }
                .singleOrNull()
                ?.get(UserWatchlists.version) ?: 0L
        }

    fun putWatchlist(
        userId: Uuid,
        request: PutWatchlistRequest,
        originSessionId: Uuid? = null,
    ): WatchlistPutResult {
        val now = Clock.System.now()
        val normalized = WatchlistValidation.validateAndNormalize(request, now.toEpochMilliseconds())
        return try {
            putWatchlistOnce(userId, request.baseVersion, normalized, now.toEpochMilliseconds(), originSessionId)
        } catch (cause: ExposedSQLException) {
            if (cause.sqlState != UNIQUE_VIOLATION_SQL_STATE) throw cause
            // A concurrent first PUT created the row. Retry once against the committed row so
            // the second writer resolves idempotency/conflict instead of returning 500.
            putWatchlistOnce(userId, request.baseVersion, normalized, now.toEpochMilliseconds(), originSessionId)
        }
    }

    private fun putWatchlistOnce(
        userId: Uuid,
        baseVersion: Long,
        incoming: List<WatchlistItemDto>,
        nowMillis: Long,
        originSessionId: Uuid?,
    ): WatchlistPutResult {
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
                    return@transaction WatchlistPutResult(
                        response = WatchlistResponse(version = 0L, items = emptyList(), updatedAt = 0L),
                        changed = false,
                    )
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
                syncHints.recordWatchlistChanged(userId, 1L, originSessionId)
                return@transaction WatchlistPutResult(
                    response =
                        WatchlistResponse(
                            version = 1L,
                            items = finalItems,
                            updatedAt = nowMillis,
                        ),
                    changed = true,
                )
            }

            val currentItems = decodeItems(existing[UserWatchlists.items])
            val finalItems = mergeFollowTimes(currentItems, incoming)
            if (finalItems == currentItems) {
                return@transaction WatchlistPutResult(existing.toResponse(), changed = false)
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
            syncHints.recordWatchlistChanged(userId, nextVersion, originSessionId)
            WatchlistPutResult(
                response =
                    WatchlistResponse(
                        version = nextVersion,
                        items = finalItems,
                        updatedAt = nowMillis,
                    ),
                changed = true,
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
