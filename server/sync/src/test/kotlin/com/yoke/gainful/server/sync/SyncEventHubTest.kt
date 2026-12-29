package com.yoke.gainful.server.sync

import com.yoke.gainful.api.push.v1.PushCloseCodes
import com.yoke.gainful.api.push.v1.PushEventTypes
import com.yoke.gainful.api.push.v1.RevokeReason
import com.yoke.gainful.api.push.v1.ServerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class SyncEventHubTest {
    private val mapper = ProtocolMapper(now = { 123L }, idGenerator = { "event-1" })

    @Test
    fun `data event broadcasts to the user except the origin session`() {
        val hub = SyncEventHub(SyncPushConfig(), mapper)
        val userId = Uuid.random()
        val originSession = Uuid.random()
        val origin = FakeConnection(userId, originSession)
        val other = FakeConnection(userId, Uuid.random())
        val otherUser = FakeConnection(Uuid.random(), Uuid.random())
        assertTrue(hub.register(origin))
        assertTrue(hub.register(other))
        assertTrue(hub.register(otherUser))

        hub.transactionChanged(userId, originSession, "tx-1")

        assertTrue(origin.sent.isEmpty())
        assertEquals(1, other.sent.size)
        val message = other.sent.single()
        assertEquals(PushEventTypes.TRANSACTION_CHANGED, message.type)
        assertEquals(originSession.toString(), message.origin_session_id)
        assertEquals("transactions/tx-1", message.subject)
        assertTrue(otherUser.sent.isEmpty())
    }

    @Test
    fun `data event without an origin broadcasts to every connection`() {
        val hub = SyncEventHub(SyncPushConfig(), mapper)
        val userId = Uuid.random()
        val first = FakeConnection(userId, Uuid.random())
        val second = FakeConnection(userId, Uuid.random())
        hub.register(first)
        hub.register(second)

        hub.watchlistChanged(userId, originSessionId = null, version = 7L)

        assertEquals(1, first.sent.size)
        assertEquals(1, second.sent.size)
        assertEquals(7L, first.sent.single().watchlist_changed?.version)
        assertEquals(PushEventTypes.WATCHLIST_CHANGED, first.sent.single().type)
    }

    @Test
    fun `profile change broadcasts to other sessions only`() {
        val hub = SyncEventHub(SyncPushConfig(), mapper)
        val userId = Uuid.random()
        val originSession = Uuid.random()
        val origin = FakeConnection(userId, originSession)
        val other = FakeConnection(userId, Uuid.random())
        hub.register(origin)
        hub.register(other)

        hub.profileChanged(userId, originSession)

        assertTrue(origin.sent.isEmpty())
        val message = other.sent.single()
        assertEquals(PushEventTypes.PROFILE_CHANGED, message.type)
        assertEquals("profile", message.subject)
        assertEquals(originSession.toString(), message.origin_session_id)
    }

    @Test
    fun `session revoked closes every connection for the target session`() {
        val hub = SyncEventHub(SyncPushConfig(), mapper)
        val userId = Uuid.random()
        val targetSession = Uuid.random()
        val target = FakeConnection(userId, targetSession)
        val other = FakeConnection(userId, Uuid.random())
        hub.register(target)
        hub.register(other)

        hub.sessionRevoked(userId, targetSession, SessionRevokeReason.USER_REVOKED)

        assertEquals(listOf(PushCloseCodes.SESSION_INVALID to "Session invalid"), target.closeCalls)
        assertEquals(1, target.sent.size)
        assertEquals(PushEventTypes.SESSION_REVOKED, target.sent.single().type)
        assertTrue(other.closeCalls.isEmpty())
        assertTrue(other.sent.isEmpty())
    }

    @Test
    fun `expired session closes the target session`() {
        val hub = SyncEventHub(SyncPushConfig(), mapper)
        val userId = Uuid.random()
        val sessionId = Uuid.random()
        val connection = FakeConnection(userId, sessionId)
        hub.register(connection)

        hub.expireSession(userId, sessionId)

        assertEquals(PushCloseCodes.SESSION_INVALID to "Session invalid", connection.closeCalls.single())
        assertEquals(RevokeReason.REVOKE_REASON_SESSION_EXPIRED, connection.sent.single().session_revoked?.reason)
    }

    @Test
    fun `connection limits reject extra connections`() {
        val hub =
            SyncEventHub(
                SyncPushConfig(maxConnectionsPerSession = 1, maxConnectionsPerUser = 2),
                mapper,
            )
        val userId = Uuid.random()
        val sessionId = Uuid.random()
        assertTrue(hub.register(FakeConnection(userId, sessionId)))
        assertFalse(hub.register(FakeConnection(userId, sessionId)))
        assertTrue(hub.register(FakeConnection(userId, Uuid.random())))
        assertFalse(hub.register(FakeConnection(userId, Uuid.random())))
        assertTrue(hub.register(FakeConnection(Uuid.random(), Uuid.random())))
    }

    @Test
    fun `slow consumer is closed and other consumers still receive the event`() {
        val hub = SyncEventHub(SyncPushConfig(), mapper)
        val userId = Uuid.random()
        val slow = FakeConnection(userId, Uuid.random(), accept = false)
        val healthy = FakeConnection(userId, Uuid.random())
        hub.register(slow)
        hub.register(healthy)

        hub.transactionChanged(userId, originSessionId = null, transactionId = "tx-2")

        assertEquals(PushCloseCodes.OVERLOADED to "Client too slow", slow.closeCalls.single())
        assertEquals(1, healthy.sent.size)
    }

    @Test
    fun `closeAll closes every registered connection`() {
        val hub = SyncEventHub(SyncPushConfig(), mapper)
        val first = FakeConnection(Uuid.random(), Uuid.random())
        val second = FakeConnection(Uuid.random(), Uuid.random())
        hub.register(first)
        hub.register(second)

        hub.closeAll()

        assertEquals(PushCloseCodes.SERVER_SHUTDOWN to "Server shutting down", first.closeCalls.single())
        assertEquals(PushCloseCodes.SERVER_SHUTDOWN to "Server shutting down", second.closeCalls.single())
        assertEquals(0, hub.connectionCount())
    }

    @Test
    fun `force resync event has no origin and reserved type`() {
        val hub = SyncEventHub(SyncPushConfig(), mapper)
        val userId = Uuid.random()
        val connection = FakeConnection(userId, Uuid.random())
        hub.register(connection)

        hub.forceResync(userId, "migration", target = "transactions")

        val message = connection.sent.single()
        assertEquals(PushEventTypes.FORCE_RESYNC, message.type)
        assertNull(message.origin_session_id)
        assertEquals("migration", message.force_resync?.reason)
        assertEquals("transactions", message.force_resync?.target)
    }

    private class FakeConnection(
        override val userId: Uuid,
        override val sessionId: Uuid,
        private val accept: Boolean = true,
    ) : SyncConnection {
        val sent = mutableListOf<ServerMessage>()
        val closeCalls = mutableListOf<Pair<Int, String>>()

        override fun send(message: ServerMessage): Boolean {
            if (accept) sent += message
            return accept
        }

        override fun close(
            code: Int,
            reason: String,
        ) {
            closeCalls += code to reason
        }

        override fun closeAfter(
            message: ServerMessage,
            code: Int,
            reason: String,
        ) {
            sent += message
            closeCalls += code to reason
        }
    }
}
