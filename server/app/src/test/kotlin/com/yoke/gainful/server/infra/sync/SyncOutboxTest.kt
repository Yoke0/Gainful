package com.yoke.gainful.server.infra.sync

import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.api.rest.PutWatchlistRequest
import com.yoke.gainful.api.rest.WatchlistItemDto
import com.yoke.gainful.server.TEST_TOKEN_CONFIG
import com.yoke.gainful.server.feature.account.SessionService
import com.yoke.gainful.server.feature.transactions.TransactionService
import com.yoke.gainful.server.feature.watchlist.WatchlistService
import com.yoke.gainful.server.infra.database.SyncOutbox
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.UserWatchlists
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.sync.SessionRevokeReason
import com.yoke.gainful.server.sync.SyncEventPublisher
import com.yoke.gainful.server.sync.SyncPushConfig
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid

class SyncOutboxTest {
    @Test
    fun `recorder rolls back with the owning database transaction`() =
        runTest {
            val db = newDatabase()
            val userId = insertUser(db)

            assertFailsWith<IllegalStateException> {
                transaction(db) {
                    SyncOutboxRecorder().recordTransactionChanged(userId, "tx-1", null)
                    error("rollback")
                }
            }

            transaction(db) {
                assertEquals(0, SyncOutbox.selectAll().count())
            }
        }

    @Test
    fun `poller delivers committed transaction and watchlist hints once`() =
        runTest {
            val db = newDatabase()
            val userId = insertUser(db)
            val publisher = RecordingPublisher()
            val poller = SyncOutboxPoller(publisher = publisher, config = SyncPushConfig())

            // Initialize the poller before rows exist, matching server startup behavior.
            poller.pollOnce()

            transaction(db) {
                val recorder = SyncOutboxRecorder()
                recorder.recordTransactionChanged(userId, "tx-1", originSessionId = null)
                recorder.recordWatchlistChanged(userId, version = 3L, originSessionId = null)
            }

            poller.pollOnce()
            poller.pollOnce()

            assertEquals(1, publisher.transactions.size)
            assertEquals("tx-1", publisher.transactions.single().transactionId)
            assertEquals(1, publisher.watchlists.size)
            assertEquals(3L, publisher.watchlists.single().version)
        }

    @Test
    fun `poller delivers profile changes with the originating session`() =
        runTest {
            val db = newDatabase()
            val userId = insertUser(db)
            val originSessionId = Uuid.random()
            val publisher = RecordingPublisher()
            val poller = SyncOutboxPoller(publisher = publisher, config = SyncPushConfig())
            poller.pollOnce()

            transaction(db) {
                SyncOutboxRecorder().recordProfileChanged(userId, originSessionId)
            }

            poller.pollOnce()

            val call = publisher.profiles.single()
            assertEquals(userId, call.userId)
            assertEquals(originSessionId, call.originSessionId)
        }

    @Test
    fun `watermark service reads the latest transaction cursor and watchlist version`() =
        runTest {
            val db = newDatabase()
            val userId = insertUser(db)
            val transactionService = TransactionService(syncHints = SyncOutboxRecorder())
            val watchlistService = WatchlistService(syncHints = SyncOutboxRecorder())

            val now = Clock.System.now().toEpochMilliseconds()
            transactionService.createTransaction(
                userId,
                CreateTransactionRequest(
                    id = Uuid.random().toString(),
                    assetCode = "600519",
                    assetName = "Moutai",
                    type = 0,
                    quantity = 1.0,
                    price = 1800.0,
                    amount = 1800.0,
                    tradeDate = now,
                ),
            )
            watchlistService.putWatchlist(
                userId,
                PutWatchlistRequest(
                    baseVersion = 0L,
                    items = listOf(WatchlistItemDto(quoteId = "600519", followedAt = now)),
                ),
            )

            val watermark = SyncWatermarkService(transactionService, watchlistService).current(userId)

            assertNotNull(watermark.transactionCursor)
            assertEquals(1L, watermark.watchlistVersion)
            transaction(db) {
                assertEquals(2, SyncOutbox.selectAll().count())
            }
        }

    @Test
    fun `two pollers reading the shared outbox deliver to their local publishers`() =
        runTest {
            val db = newDatabase()
            val userId = insertUser(db)
            val firstPublisher = RecordingPublisher()
            val secondPublisher = RecordingPublisher()
            val firstPoller = SyncOutboxPoller(firstPublisher, SyncPushConfig())
            val secondPoller = SyncOutboxPoller(secondPublisher, SyncPushConfig())
            firstPoller.pollOnce()
            secondPoller.pollOnce()

            transaction(db) {
                SyncOutboxRecorder().recordTransactionChanged(userId, "tx-shared", null)
            }

            firstPoller.pollOnce()
            secondPoller.pollOnce()

            assertEquals("tx-shared", firstPublisher.transactions.single().transactionId)
            assertEquals("tx-shared", secondPublisher.transactions.single().transactionId)
        }

    @Test
    fun `session revocation is recorded with the session update and delivered by the poller`() =
        runTest {
            val db = newDatabase()
            val userId = insertUser(db)
            val sessionId = Uuid.random()
            transaction(db) {
                UserSessions.insert {
                    it[id] = sessionId
                    it[UserSessions.userId] = userId
                    it[expiresAt] = Clock.System.now().plus(1.days).toLocalDateTime(TimeZone.UTC)
                }
            }
            val publisher = RecordingPublisher()
            val poller = SyncOutboxPoller(publisher, SyncPushConfig())
            poller.pollOnce()

            val sessionService = SessionService(TEST_TOKEN_CONFIG, SyncOutboxRecorder())
            val revoked = sessionService.revokeSession(userId, sessionId, SessionRevokeReason.USER_REVOKED)

            assertNotNull(revoked)
            transaction(db) {
                val row = SyncOutbox.selectAll().single()
                assertEquals("session_revoked", row[SyncOutbox.kind])
            }

            poller.pollOnce()

            val call = publisher.revocations.single()
            assertEquals(userId, call.userId)
            assertEquals(sessionId, call.sessionId)
            assertEquals(SessionRevokeReason.USER_REVOKED, call.reason)
        }

    private fun newDatabase(): Database {
        val db =
            Database.connect(
                "jdbc:h2:mem:sync_outbox_${Uuid.random()};DB_CLOSE_DELAY=-1",
                driver = "org.h2.Driver",
            )
        transaction(db) {
            SchemaUtils.create(Users, UserSessions, Transactions, UserWatchlists, SyncOutbox)
        }
        return db
    }

    private fun insertUser(db: Database): Uuid {
        val userId = Uuid.random()
        transaction(db) {
            Users.insert {
                it[id] = userId
                it[username] = "sync-outbox-user-${userId.toString().take(8)}"
                it[usernameNormalized] = "sync-outbox-user-${userId.toString().take(8)}"
                it[email] = "${userId.toString().take(8)}@test.com"
                it[emailNormalized] = "${userId.toString().take(8)}@test.com"
                it[passwordHash] = "hash"
            }
        }
        return userId
    }

    private class RecordingPublisher : SyncEventPublisher {
        val transactions = mutableListOf<TransactionCall>()
        val watchlists = mutableListOf<WatchlistCall>()
        val profiles = mutableListOf<ProfileCall>()
        val revocations = mutableListOf<RevocationCall>()

        override fun transactionChanged(
            userId: Uuid,
            originSessionId: Uuid?,
            transactionId: String?,
        ) {
            transactions += TransactionCall(userId, originSessionId, transactionId)
        }

        override fun watchlistChanged(
            userId: Uuid,
            originSessionId: Uuid?,
            version: Long?,
        ) {
            watchlists += WatchlistCall(userId, originSessionId, version)
        }

        override fun profileChanged(
            userId: Uuid,
            originSessionId: Uuid?,
        ) {
            profiles += ProfileCall(userId, originSessionId)
        }

        override fun sessionRevoked(
            userId: Uuid,
            sessionId: Uuid,
            reason: SessionRevokeReason,
        ) {
            revocations += RevocationCall(userId, sessionId, reason)
        }

        override fun forceResync(
            userId: Uuid,
            reason: String,
            target: String?,
        ) = Unit
    }

    private data class TransactionCall(
        val userId: Uuid,
        val originSessionId: Uuid?,
        val transactionId: String?,
    )

    private data class WatchlistCall(
        val userId: Uuid,
        val originSessionId: Uuid?,
        val version: Long?,
    )

    private data class ProfileCall(
        val userId: Uuid,
        val originSessionId: Uuid?,
    )

    private data class RevocationCall(
        val userId: Uuid,
        val sessionId: Uuid,
        val reason: SessionRevokeReason,
    )
}
