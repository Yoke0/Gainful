package com.yoke.gainful.network.server

import com.yoke.gainful.api.push.v1.PushProtocol
import com.yoke.gainful.api.push.v1.ServerMessage
import com.yoke.gainful.api.rest.Failure
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

class KtorPushClient(
    private val client: HttpClient,
    private val tokenStorage: SessionTokens,
    private val baseUrl: String,
) : PushClient {
    override suspend fun connect(
        onConnected: suspend () -> Unit,
        onMessage: suspend (ServerMessage) -> Unit,
    ): PushConnectOutcome {
        val accessToken = tokenStorage.currentTokens()?.accessToken ?: return PushConnectOutcome.NoSession
        return try {
            var protocolMismatch = false
            var heartbeatTimedOut = false
            var finalCloseReason: CloseReason? = null
            client.webSocket(
                urlString = websocketUrl(),
                request = {
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                    header("Sec-WebSocket-Protocol", PushProtocol.SUBPROTOCOL)
                },
            ) {
                onConnected()
                var heartbeatSupported = false
                var heartbeatTimeoutMillis: Long? = PushProtocol.HEARTBEAT_PROBE_TIMEOUT_MS
                val probeStarted = TimeSource.Monotonic.markNow()
                while (true) {
                    val timeout: Duration? =
                        if (!heartbeatSupported && heartbeatTimeoutMillis != null) {
                            val remaining =
                                PushProtocol.HEARTBEAT_PROBE_TIMEOUT_MS.milliseconds - probeStarted.elapsedNow()
                            if (remaining <= Duration.ZERO) {
                                heartbeatTimeoutMillis = null
                                null
                            } else {
                                remaining
                            }
                        } else {
                            heartbeatTimeoutMillis?.milliseconds
                        }
                    val received =
                        if (timeout == null) {
                            incoming.receiveCatching()
                        } else {
                            withTimeoutOrNull(timeout) { incoming.receiveCatching() }
                        }
                    if (received == null) {
                        if (!heartbeatSupported) {
                            // The server did not advertise heartbeats. Stay connected in legacy mode;
                            // the scheduler keeps the 5-minute fallback polling path active.
                            heartbeatTimeoutMillis = null
                            continue
                        }
                        heartbeatTimedOut = true
                        close(CloseReason(CloseReason.Codes.GOING_AWAY, "Heartbeat timeout"))
                        break
                    }
                    val frame = received.getOrNull() ?: break
                    if (frame is Frame.Binary) {
                        val message =
                            try {
                                ServerMessage.ADAPTER.decode(frame.data)
                            } catch (_: Exception) {
                                continue
                            }
                        if (message.protocol_version != PushProtocol.VERSION) {
                            protocolMismatch = true
                            close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "Unsupported protocol"))
                            break
                        }
                        val heartbeat = message.heartbeat
                        if (heartbeat != null) {
                            heartbeatSupported = true
                            val interval = heartbeat.heartbeat_interval_ms.coerceAtLeast(1_000L)
                            heartbeatTimeoutMillis =
                                maxOf(
                                    interval * PushProtocol.HEARTBEAT_TIMEOUT_FACTOR,
                                    PushProtocol.HEARTBEAT_INTERVAL_MS,
                                )
                        }
                        onMessage(message)
                    }
                }
                finalCloseReason = closeReason.await()
            }
            if (protocolMismatch) {
                PushConnectOutcome.Unsupported
            } else if (heartbeatTimedOut) {
                PushConnectOutcome.Failed(IOException("Push heartbeat timed out"))
            } else {
                PushConnectOutcome.Closed(
                    code = finalCloseReason?.code?.toInt(),
                    reason = finalCloseReason?.message,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            when (e.findResponseStatus()) {
                HttpStatusCode.Unauthorized -> PushConnectOutcome.Unauthorized
                HttpStatusCode.NotFound, HttpStatusCode.UpgradeRequired -> PushConnectOutcome.Unsupported
                else -> PushConnectOutcome.Failed(e)
            }
        }
    }

    private fun websocketUrl(): String = pushWebSocketUrl(baseUrl)

    private fun Throwable.findResponseStatus(): HttpStatusCode? {
        var current: Throwable? = this
        while (current != null) {
            when (current) {
                is ResponseException -> return current.response.status
                is Failure -> return current.status
            }
            current = current.cause
        }
        return null
    }
}

internal fun pushWebSocketUrl(baseUrl: String): String {
    val normalized = baseUrl.trimEnd('/')
    val scheme =
        when {
            normalized.startsWith("https://") -> "wss://"
            normalized.startsWith("http://") -> "ws://"
            normalized.startsWith("wss://") -> "wss://"
            normalized.startsWith("ws://") -> "ws://"
            else -> ""
        }
    val hostAndPath =
        if (scheme.isEmpty()) {
            normalized
        } else {
            normalized.substringAfter("://")
        }
    return "$scheme$hostAndPath${PushProtocol.EVENTS_PATH}"
}
