package com.yoke.gainful.server.infra.sync

import com.yoke.gainful.server.infra.database.SyncOutbox
import com.yoke.gainful.server.sync.SessionRevokeReason
import com.yoke.gainful.server.sync.SyncEventPublisher
import com.yoke.gainful.server.sync.SyncPushConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * Each server instance polls the shared outbox and broadcasts only to its local connections.
 * Starting at the current maximum id is intentional: connected clients already force a REST
 * sync on connect, so historical hints do not need replay. Heartbeats remain the safety net if
 * this poller is stopped or rows are cleaned up.
 */
class SyncOutboxPoller(
    private val publisher: SyncEventPublisher,
    private val config: SyncPushConfig,
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val clock: () -> Instant = { Clock.System.now() },
) {
    private val log = LoggerFactory.getLogger(SyncOutboxPoller::class.java)

    @Volatile
    private var lastSeenId: Long? = null

    @Volatile
    private var lastCleanupAt: Instant? = null

    /**
     * Captures the current maximum id before the server starts accepting connections. Rows
     * committed after this point are delivered by [run], even if they arrive before the first
     * poll; historical rows are intentionally not replayed.
     */
    fun initialize() {
        if (lastSeenId != null) return
        lastSeenId = transaction { currentMaxId() }
    }

    suspend fun run() {
        while (currentCoroutineContext().isActive) {
            try {
                pollOnce()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("Failed to poll sync outbox", e)
            }
            delay(config.outboxPollInterval)
        }
    }

    suspend fun pollOnce() {
        ensureInitialized()
        val after = lastSeenId ?: return
        val rows =
            withContext(Dispatchers.IO) {
                transaction { fetchAfter(after, config.outboxBatchSize) }
            }
        for (row in rows) {
            val delivered =
                try {
                    deliver(row)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.warn("Failed to deliver sync outbox row id={}", row.id, e)
                    false
                }
            if (!delivered) break
            lastSeenId = row.id
        }
        withContext(Dispatchers.IO) {
            transaction { cleanupIfDue() }
        }
    }

    private suspend fun ensureInitialized() {
        if (lastSeenId != null) return
        withContext(Dispatchers.IO) {
            if (lastSeenId != null) return@withContext
            lastSeenId = transaction { currentMaxId() }
        }
    }

    private fun currentMaxId(): Long =
        SyncOutbox
            .selectAll()
            .orderBy(SyncOutbox.id to SortOrder.DESC)
            .limit(1)
            .singleOrNull()
            ?.get(SyncOutbox.id) ?: 0L

    private fun fetchAfter(
        id: Long,
        limit: Int,
    ): List<OutboxRow> =
        SyncOutbox
            .selectAll()
            .where { SyncOutbox.id greater id }
            .orderBy(SyncOutbox.id to SortOrder.ASC)
            .limit(limit)
            .map { row ->
                OutboxRow(
                    id = row[SyncOutbox.id],
                    userId = row[SyncOutbox.userId],
                    kind = row[SyncOutbox.kind],
                    payload = row[SyncOutbox.payload],
                    originSessionId = row[SyncOutbox.originSessionId],
                )
            }

    private fun deliver(row: OutboxRow) {
        val payload = json.decodeFromString<SyncOutboxPayload>(row.payload)
        when (row.kind) {
            KIND_TRANSACTION -> {
                val transactionId = payload.transactionId ?: return
                publisher.transactionChanged(
                    userId = row.userId,
                    originSessionId = row.originSessionId,
                    transactionId = transactionId,
                )
            }

            KIND_WATCHLIST -> {
                val version = payload.watchlistVersion ?: return
                publisher.watchlistChanged(
                    userId = row.userId,
                    originSessionId = row.originSessionId,
                    version = version,
                )
            }

            KIND_PROFILE_CHANGED -> {
                publisher.profileChanged(
                    userId = row.userId,
                    originSessionId = row.originSessionId,
                )
            }

            KIND_SESSION_REVOKED -> {
                val sessionId =
                    payload.sessionId
                        ?.let { runCatching { Uuid.parse(it) }.getOrNull() }
                        ?: return
                val reason =
                    payload.sessionRevokeReason
                        ?.let { runCatching { SessionRevokeReason.valueOf(it) }.getOrNull() }
                        ?: return
                publisher.sessionRevoked(
                    userId = row.userId,
                    sessionId = sessionId,
                    reason = reason,
                )
            }

            else -> {
                log.debug("Ignoring unknown sync outbox kind={}", row.kind)
            }
        }
    }

    private fun cleanupIfDue() {
        val now = clock()
        val previous = lastCleanupAt
        if (previous != null && now - previous < CLEANUP_INTERVAL) return
        lastCleanupAt = now
        val cutoff = (now - config.outboxRetention).toLocalDateTime(TimeZone.UTC)
        SyncOutbox.deleteWhere { SyncOutbox.createdAt less cutoff }
    }

    private data class OutboxRow(
        val id: Long,
        val userId: Uuid,
        val kind: String,
        val payload: String,
        val originSessionId: Uuid?,
    )

    private companion object {
        const val KIND_TRANSACTION = "transaction"
        const val KIND_WATCHLIST = "watchlist"
        const val KIND_PROFILE_CHANGED = "profile_changed"
        const val KIND_SESSION_REVOKED = "session_revoked"
        val CLEANUP_INTERVAL: Duration = 1.hours
    }
}
