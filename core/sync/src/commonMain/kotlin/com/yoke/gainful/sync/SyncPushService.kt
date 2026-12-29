package com.yoke.gainful.sync

import com.yoke.gainful.api.push.v1.PushCloseCodes
import com.yoke.gainful.api.push.v1.ServerMessage
import com.yoke.gainful.common.Logger
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.network.server.PushClient
import com.yoke.gainful.network.server.PushConnectOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource

data class PushRetryPolicy(
    val baseDelay: Duration = 1.seconds,
    val maxDelay: Duration = 60.seconds,
    val jitterMillis: Long = 1_000L,
)

/**
 * Owns the foreground WebSocket connection. Transport decoding lives in [PushClient]; this
 * service handles connection lifecycle, backoff, and event/heartbeat dispatch to the scheduler.
 */
class SyncPushService(
    private val pushClient: PushClient,
    private val authRepository: AuthRepository,
    private val scheduler: SyncHintSink,
    private val stateHolder: PushConnectionStateHolder,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val retryPolicy: PushRetryPolicy = PushRetryPolicy(),
    private val stableConnectionThreshold: Duration = 30.seconds,
    private val unsupportedReprobeDelay: Duration = 15.minutes,
    private val clock: () -> Instant = { Clock.System.now() },
    private val metrics: SyncMetrics = SyncMetrics(),
) {
    private var job: Job? = null
    private var closingJob: Job? = null
    private var probeJob: Job? = null
    private var unsupported = false
    private var unsupportedSince: Instant? = null

    fun start() {
        if (job?.isActive == true) return
        if (unsupported) {
            scheduleProbeIfNeeded()
            return
        }
        val previous = closingJob ?: job
        closingJob = null
        job =
            scope.launch {
                previous?.cancelAndJoin()
                runLoop()
            }
    }

    fun stop() {
        val current = job
        job = null
        current?.cancel()
        val previous = closingJob
        if (previous !== current) previous?.cancel()
        closingJob = current ?: previous
        probeJob?.cancel()
        probeJob = null
        stateHolder.set(PushConnectionState.Disconnected)
    }

    suspend fun stopAndAwait() {
        val current = job
        job = null
        current?.cancelAndJoin()
        val previous = closingJob
        closingJob = null
        if (previous !== current) previous?.cancelAndJoin()
        probeJob?.cancel()
        probeJob = null
        stateHolder.set(PushConnectionState.Disconnected)
    }

    fun retry() {
        unsupported = false
        unsupportedSince = null
        probeJob?.cancel()
        probeJob = null
        val current = job
        job = null
        current?.cancel()
        val previous = closingJob
        if (previous !== current) previous?.cancel()
        closingJob = current ?: previous
        start()
    }

    fun onForeground() {
        if (unsupported) {
            val elapsed = unsupportedSince?.let { clock() - it }
            if (elapsed == null || elapsed >= unsupportedReprobeDelay) {
                unsupported = false
                unsupportedSince = null
                probeJob?.cancel()
                probeJob = null
                start()
            } else {
                scheduleProbe(unsupportedReprobeDelay - elapsed)
            }
        } else if (job?.isActive != true) {
            start()
        }
    }

    private fun scheduleProbeIfNeeded() {
        if (unsupportedReprobeDelay == Duration.INFINITE) return
        if (probeJob?.isActive == true) return
        val elapsed = unsupportedSince?.let { clock() - it } ?: unsupportedReprobeDelay
        val remaining = (unsupportedReprobeDelay - elapsed).coerceAtLeast(Duration.ZERO)
        scheduleProbe(remaining)
    }

    private fun scheduleProbe(delay: Duration) {
        if (unsupportedReprobeDelay == Duration.INFINITE) return
        probeJob?.cancel()
        probeJob =
            scope.launch {
                delay(delay)
                if (unsupported) {
                    unsupported = false
                    unsupportedSince = null
                    start()
                }
            }
    }

    private suspend fun runLoop() {
        var attempt = 0
        try {
            while (currentCoroutineContext().isActive) {
                if (authRepository.authState.value !is AuthState.Authenticated) return
                var connectedAt: TimeMark? = null
                metrics.recordPushConnectAttempt()
                val outcome =
                    pushClient.connect(
                        onConnected = {
                            connectedAt = TimeSource.Monotonic.markNow()
                            stateHolder.set(PushConnectionState.Connected(heartbeatSupported = false))
                            metrics.recordPushConnected()
                            runHint { scheduler.onReconnected() }
                        },
                        onMessage = { message -> handleMessage(message) },
                    )
                val stable =
                    connectedAt?.let { mark ->
                        mark.elapsedNow() >= stableConnectionThreshold
                    } == true
                if (stable) attempt = 0
                when (outcome) {
                    is PushConnectOutcome.Closed -> {
                        metrics.recordPushCloseCode(outcome.code)
                        Logger.info(
                            TAG,
                            "Push connection closed (code=${outcome.code}, reason=${outcome.reason}, attempt=$attempt)",
                        )
                        if (outcome.code == PushCloseCodes.SESSION_INVALID) {
                            authRepository.currentSessionId()?.let { sessionId ->
                                authRepository.notifySessionRevoked(sessionId)
                            }
                            stateHolder.set(PushConnectionState.Disconnected)
                            return
                        }
                        attempt += 1
                        metrics.recordPushFailure()
                        metrics.recordPushReconnect()
                        stateHolder.set(PushConnectionState.Disconnected)
                        delay(backoff(attempt))
                    }

                    PushConnectOutcome.Unauthorized -> {
                        refreshSession()
                        attempt += 1
                        metrics.recordPushFailure()
                        metrics.recordPushReconnect()
                        stateHolder.set(PushConnectionState.Disconnected)
                        delay(backoff(attempt))
                    }

                    PushConnectOutcome.Unsupported -> {
                        unsupported = true
                        unsupportedSince = clock()
                        stateHolder.set(PushConnectionState.Unsupported)
                        scheduleProbe(unsupportedReprobeDelay)
                        return
                    }

                    PushConnectOutcome.NoSession -> {
                        stateHolder.set(PushConnectionState.Disconnected)
                        metrics.recordPushReconnect()
                        delay(1.seconds)
                    }

                    is PushConnectOutcome.Failed -> {
                        val cause = outcome.cause
                        val rootCause = generateSequence(cause) { it.cause }.last()
                        Logger.warn(
                            TAG,
                            "Push connection failed: ${cause.message ?: cause::class.simpleName} " +
                                "(${cause::class.simpleName}; " +
                                "root=${rootCause::class.simpleName}: ${rootCause.message})",
                        )
                        attempt += 1
                        metrics.recordPushFailure()
                        metrics.recordPushReconnect()
                        stateHolder.set(PushConnectionState.Disconnected)
                        delay(backoff(attempt))
                    }
                }
            }
        } finally {
            if (stateHolder.state.value is PushConnectionState.Connected) {
                stateHolder.set(PushConnectionState.Disconnected)
            }
        }
    }

    private suspend fun refreshSession(): Boolean =
        try {
            authRepository.refreshProfile()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warn(TAG, "Push handshake refresh failed: ${e.message ?: e::class.simpleName}")
            false
        }

    private suspend fun handleMessage(message: ServerMessage) {
        val currentSessionId = authRepository.currentSessionId()
        val fromCurrentSession = message.origin_session_id != null && message.origin_session_id == currentSessionId
        when {
            message.heartbeat != null -> {
                val heartbeat = message.heartbeat ?: return
                stateHolder.set(PushConnectionState.Connected(heartbeatSupported = true))
                runHint {
                    scheduler.onHeartbeat(
                        transactionCursor = heartbeat.transaction_cursor,
                        watchlistVersion = heartbeat.watchlist_version,
                    )
                }
            }

            message.transaction_changed != null -> {
                if (!fromCurrentSession) {
                    runHint { scheduler.onTransactionHint() }
                }
            }

            message.watchlist_changed != null -> {
                if (!fromCurrentSession) {
                    runHint { scheduler.onWatchlistHint(message.watchlist_changed?.version) }
                }
            }

            message.profile_changed != null -> {
                if (!fromCurrentSession) {
                    runHint { authRepository.refreshProfile() }
                }
            }

            message.session_revoked != null -> {
                val sessionId = message.session_revoked?.session_id ?: return
                authRepository.notifySessionRevoked(sessionId)
                if (authRepository.authState.value !is AuthState.Authenticated) {
                    throw CancellationException("Session revoked")
                }
            }

            message.force_resync != null -> {
                Logger.info(TAG, "Ignoring reserved force_resync event (${message.force_resync?.reason})")
            }

            else -> {
                Logger.debug(TAG, "Ignoring unknown push event type=${message.type}")
            }
        }
    }

    private suspend fun runHint(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warn(TAG, "Push hint handling failed: ${e.message ?: e::class.simpleName}")
        }
    }

    private fun backoff(failureCount: Int): Duration {
        val exponent = (failureCount - 1).coerceIn(0, 6)
        val base = (retryPolicy.baseDelay * (1 shl exponent)).coerceAtMost(retryPolicy.maxDelay)
        val jitter = if (retryPolicy.jitterMillis > 0) Random.nextLong(retryPolicy.jitterMillis + 1) else 0L
        return base + jitter.milliseconds
    }

    private companion object {
        const val TAG = "SyncPushService"
    }
}
