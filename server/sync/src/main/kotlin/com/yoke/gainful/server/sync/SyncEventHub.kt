package com.yoke.gainful.server.sync

import com.yoke.gainful.api.push.v1.PushCloseCodes
import org.slf4j.LoggerFactory
import kotlin.uuid.Uuid

class SyncEventHub(
    private val config: SyncPushConfig,
    private val mapper: ProtocolMapper = ProtocolMapper(),
) : SyncEventPublisher {
    private val log = LoggerFactory.getLogger(SyncEventHub::class.java)
    private val lock = Any()
    private val connections = mutableMapOf<Uuid, MutableSet<SyncConnection>>()

    internal fun register(connection: SyncConnection): Boolean =
        synchronized(lock) {
            val userConnections = connections.getOrPut(connection.userId) { mutableSetOf() }
            if (userConnections.size >= config.maxConnectionsPerUser) return false
            if (userConnections.count { it.sessionId == connection.sessionId } >= config.maxConnectionsPerSession) {
                return false
            }
            userConnections.add(connection)
            true
        }

    internal fun unregister(connection: SyncConnection) {
        synchronized(lock) {
            val userConnections = connections[connection.userId] ?: return
            userConnections.remove(connection)
            if (userConnections.isEmpty()) connections.remove(connection.userId)
        }
    }

    internal fun expireSession(
        userId: Uuid,
        sessionId: Uuid,
    ) {
        closeSession(userId, sessionId, SessionRevokeReason.SESSION_EXPIRED)
    }

    override fun transactionChanged(
        userId: Uuid,
        originSessionId: Uuid?,
        transactionId: String?,
    ) {
        broadcast(userId, SyncEvent.TransactionChanged(transactionId), originSessionId)
    }

    override fun watchlistChanged(
        userId: Uuid,
        originSessionId: Uuid?,
        version: Long?,
    ) {
        broadcast(userId, SyncEvent.WatchlistChanged(version), originSessionId)
    }

    override fun profileChanged(
        userId: Uuid,
        originSessionId: Uuid?,
    ) {
        broadcast(userId, SyncEvent.ProfileChanged, originSessionId)
    }

    override fun sessionRevoked(
        userId: Uuid,
        sessionId: Uuid,
        reason: SessionRevokeReason,
    ) {
        closeSession(userId, sessionId, reason)
    }

    override fun forceResync(
        userId: Uuid,
        reason: String,
        target: String?,
    ) {
        broadcast(userId, SyncEvent.ForceResync(reason, target), originSessionId = null)
    }

    fun closeAll(
        code: Int = PushCloseCodes.SERVER_SHUTDOWN,
        reason: String = "Server shutting down",
    ) {
        val targets =
            synchronized(lock) {
                connections.values.flatten().also { connections.clear() }
            }
        targets.forEach { connection ->
            runCatching { connection.close(code, reason) }
                .onFailure { log.warn("Failed to close sync connection", it) }
        }
    }

    internal fun connectionCount(): Int = synchronized(lock) { connections.values.sumOf { it.size } }

    private fun broadcast(
        userId: Uuid,
        event: SyncEvent,
        originSessionId: Uuid?,
    ) {
        val message = mapper.toMessage(event, originSessionId)
        val targets =
            synchronized(lock) {
                connections[userId]?.filter { originSessionId == null || it.sessionId != originSessionId } ?: emptyList()
            }
        targets.forEach { connection ->
            val sent = runCatching { connection.send(message) }.getOrDefault(false)
            if (!sent) {
                log.debug(
                    "Closing slow sync connection (userId={}, sessionId={})",
                    connection.userId,
                    connection.sessionId,
                )
                runCatching { connection.close(PushCloseCodes.OVERLOADED, "Client too slow") }
                    .onFailure { log.warn("Failed to close slow sync connection", it) }
            }
        }
    }

    private fun closeSession(
        userId: Uuid,
        sessionId: Uuid,
        reason: SessionRevokeReason,
    ) {
        val targets =
            synchronized(lock) {
                connections[userId]?.filter { it.sessionId == sessionId } ?: emptyList()
            }
        if (targets.isEmpty()) return
        val message = mapper.toMessage(SyncEvent.SessionRevoked(sessionId, reason), originSessionId = null)
        targets.forEach { connection ->
            runCatching {
                connection.closeAfter(message, PushCloseCodes.SESSION_INVALID, "Session invalid")
            }.onFailure { log.warn("Failed to revoke sync connection", it) }
        }
    }
}
