package com.yoke.gainful.server.sync

import com.yoke.gainful.api.push.v1.PushCloseCodes
import com.yoke.gainful.api.push.v1.ServerMessage
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import org.slf4j.LoggerFactory
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.uuid.Uuid

class SyncPushHandler(
    private val hub: SyncEventHub,
    private val config: SyncPushConfig,
    private val watermarkProvider: SyncWatermarkProvider,
    private val clock: () -> Instant = { Clock.System.now() },
    private val mapper: ProtocolMapper = ProtocolMapper(),
) {
    private val log = LoggerFactory.getLogger(SyncPushHandler::class.java)

    suspend fun handle(
        session: DefaultWebSocketServerSession,
        userId: Uuid,
        sessionId: Uuid,
        expiresAt: Instant,
    ) {
        val connection = WebSocketSyncConnection(session, userId, sessionId, config)
        if (!hub.register(connection)) {
            session.close(CloseReason(PushCloseCodes.OVERLOADED.toShort(), "Too many connections"))
            return
        }
        try {
            coroutineScope {
                val writer = launch { connection.writeLoop() }
                val heartbeat =
                    launch {
                        while (isActive) {
                            val watermark =
                                try {
                                    watermarkProvider.current(userId)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    log.warn("Failed to read sync watermark for heartbeat", e)
                                    null
                                }
                            if (watermark != null) {
                                val message =
                                    mapper.toMessage(
                                        SyncEvent.Heartbeat(
                                            transactionCursor = watermark.transactionCursor,
                                            watchlistVersion = watermark.watchlistVersion,
                                            heartbeatIntervalMs = config.heartbeatInterval.inWholeMilliseconds,
                                        ),
                                        originSessionId = null,
                                    )
                                if (!connection.send(message)) {
                                    log.debug(
                                        "Closing sync connection after heartbeat enqueue failed (userId={}, sessionId={})",
                                        userId,
                                        sessionId,
                                    )
                                    connection.close(PushCloseCodes.OVERLOADED, "Client too slow")
                                    return@launch
                                }
                            }
                            delay(config.heartbeatInterval)
                        }
                    }
                val expiry =
                    launch {
                        val wait = expiresAt - clock()
                        if (wait > Duration.ZERO) delay(wait)
                        hub.expireSession(userId, sessionId)
                    }
                try {
                    for (ignored in session.incoming) {
                        // v1 is server -> client only. Client frames are reserved for future use.
                    }
                } catch (_: ClosedReceiveChannelException) {
                    // The peer closed the connection; cleanup happens in finally.
                } finally {
                    writer.cancel()
                    heartbeat.cancel()
                    expiry.cancel()
                }
            }
        } finally {
            hub.unregister(connection)
            connection.close(PushCloseCodes.NORMAL, "Closed")
        }
    }
}

private class WebSocketSyncConnection(
    private val session: DefaultWebSocketServerSession,
    override val userId: Uuid,
    override val sessionId: Uuid,
    config: SyncPushConfig,
) : SyncConnection {
    private val events = Channel<ServerMessage>(config.outboundQueueCapacity)
    private val closeSignal = CompletableDeferred<CloseReason>()

    @Volatile
    private var closeMessage: ServerMessage? = null

    override fun send(message: ServerMessage): Boolean = events.trySend(message).isSuccess

    override fun close(
        code: Int,
        reason: String,
    ) {
        closeSignal.complete(CloseReason(code.toShort(), reason))
    }

    override fun closeAfter(
        message: ServerMessage,
        code: Int,
        reason: String,
    ) {
        // Send the final message directly before closing so the select below cannot observe
        // the close signal first and drop it.
        closeMessage = message
        close(code, reason)
    }

    suspend fun writeLoop() {
        while (true) {
            val closeReason =
                select<CloseReason?> {
                    events.onReceive { message ->
                        session.send(Frame.Binary(true, ServerMessage.ADAPTER.encode(message)))
                        null
                    }
                    closeSignal.onAwait { it }
                }
            if (closeReason != null) {
                closeMessage?.let { message ->
                    session.send(Frame.Binary(true, ServerMessage.ADAPTER.encode(message)))
                }
                session.close(closeReason)
                return
            }
        }
    }
}
