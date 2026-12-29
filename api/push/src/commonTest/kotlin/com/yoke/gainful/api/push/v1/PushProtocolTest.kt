package com.yoke.gainful.api.push.v1

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PushProtocolTest {
    @Test
    fun `transaction event round trips through the protobuf wire format`() {
        val message =
            ServerMessage(
                protocol_version = PushProtocol.VERSION,
                id = "event-1",
                source = PushProtocol.SOURCE,
                type = PushEventTypes.TRANSACTION_CHANGED,
                subject = "transactions/tx-1",
                occurred_at_ms = 1_700_000_000_000L,
                attributes = mapOf("trace_id" to "trace-1"),
                origin_session_id = "session-origin",
                transaction_changed =
                    TransactionChanged(
                        cursor = "cursor-1",
                        transaction_id = "tx-1",
                        kind = ChangeKind.CHANGE_KIND_CREATED,
                    ),
            )

        val decoded = ServerMessage.ADAPTER.decode(ServerMessage.ADAPTER.encode(message))

        assertEquals(PushProtocol.VERSION, decoded.protocol_version)
        assertEquals("event-1", decoded.id)
        assertEquals(PushProtocol.SOURCE, decoded.source)
        assertEquals(PushEventTypes.TRANSACTION_CHANGED, decoded.type)
        assertEquals("transactions/tx-1", decoded.subject)
        assertEquals(1_700_000_000_000L, decoded.occurred_at_ms)
        assertEquals(mapOf("trace_id" to "trace-1"), decoded.attributes)
        assertEquals("session-origin", decoded.origin_session_id)
        assertNotNull(decoded.transaction_changed)
        assertEquals("cursor-1", decoded.transaction_changed?.cursor)
        assertEquals("tx-1", decoded.transaction_changed?.transaction_id)
        assertEquals(ChangeKind.CHANGE_KIND_CREATED, decoded.transaction_changed?.kind)
        assertNull(decoded.session_revoked)
    }

    @Test
    fun `session revoke event carries target session and reason`() {
        val message =
            ServerMessage(
                protocol_version = PushProtocol.VERSION,
                id = "event-2",
                source = PushProtocol.SOURCE,
                type = PushEventTypes.SESSION_REVOKED,
                occurred_at_ms = 42L,
                session_revoked =
                    SessionRevoked(
                        session_id = "session-target",
                        reason = RevokeReason.REVOKE_REASON_USER_REVOKED,
                    ),
            )

        val decoded = ServerMessage.ADAPTER.decode(ServerMessage.ADAPTER.encode(message))

        assertNotNull(decoded.session_revoked)
        assertEquals("session-target", decoded.session_revoked?.session_id)
        assertEquals(RevokeReason.REVOKE_REASON_USER_REVOKED, decoded.session_revoked?.reason)
        assertNull(decoded.transaction_changed)
    }

    @Test
    fun `heartbeat carries transaction cursor and watchlist watermark`() {
        val message =
            ServerMessage(
                protocol_version = PushProtocol.VERSION,
                id = "event-3",
                source = PushProtocol.SOURCE,
                type = PushEventTypes.HEARTBEAT,
                occurred_at_ms = 43L,
                heartbeat =
                    SyncHeartbeat(
                        transaction_cursor = "cursor-2",
                        watchlist_version = 7L,
                        heartbeat_interval_ms = PushProtocol.HEARTBEAT_INTERVAL_MS,
                    ),
            )

        val decoded = ServerMessage.ADAPTER.decode(ServerMessage.ADAPTER.encode(message))

        assertNotNull(decoded.heartbeat)
        assertEquals("cursor-2", decoded.heartbeat?.transaction_cursor)
        assertEquals(7L, decoded.heartbeat?.watchlist_version)
        assertEquals(PushProtocol.HEARTBEAT_INTERVAL_MS, decoded.heartbeat?.heartbeat_interval_ms)
        assertNull(decoded.transaction_changed)
        assertNull(decoded.session_revoked)
    }

    @Test
    fun `profile change event round trips without payload`() {
        val message =
            ServerMessage(
                protocol_version = PushProtocol.VERSION,
                id = "event-4",
                source = PushProtocol.SOURCE,
                type = PushEventTypes.PROFILE_CHANGED,
                subject = "profile",
                occurred_at_ms = 44L,
                origin_session_id = "session-origin",
                profile_changed = ProfileChanged(),
            )

        val decoded = ServerMessage.ADAPTER.decode(ServerMessage.ADAPTER.encode(message))

        assertEquals(PushEventTypes.PROFILE_CHANGED, decoded.type)
        assertEquals("profile", decoded.subject)
        assertEquals("session-origin", decoded.origin_session_id)
        assertNotNull(decoded.profile_changed)
        assertNull(decoded.transaction_changed)
    }
}
