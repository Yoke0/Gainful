package com.yoke.gainful.sync

import com.yoke.gainful.api.push.v1.ProfileChanged
import com.yoke.gainful.api.push.v1.PushCloseCodes
import com.yoke.gainful.api.push.v1.PushEventTypes
import com.yoke.gainful.api.push.v1.PushProtocol
import com.yoke.gainful.api.push.v1.RevokeReason
import com.yoke.gainful.api.push.v1.ServerMessage
import com.yoke.gainful.api.push.v1.SessionRevoked
import com.yoke.gainful.api.push.v1.SyncHeartbeat
import com.yoke.gainful.api.push.v1.TransactionChanged
import com.yoke.gainful.api.push.v1.WatchlistChanged
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.model.AvatarHistory
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserSession
import com.yoke.gainful.model.UserState
import com.yoke.gainful.network.server.PushClient
import com.yoke.gainful.network.server.PushConnectOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class SyncPushServiceTest {
    @Test
    fun `connected push session triggers reconnect sync`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val client = FakePushClient(Step(closed(PushCloseCodes.SESSION_INVALID), connected = true))
            val (service, _) = service(client, auth, hints)

            service.start()
            advanceUntilIdle()

            assertEquals(1, client.connections)
            assertEquals(1, hints.reconnects)
            assertEquals(0, hints.transactionHints)
            assertEquals(1, auth.sessionRevokedCalls)
        }

    @Test
    fun `push metrics record close codes and reconnect attempts`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val metrics = SyncMetrics()
            val client =
                FakePushClient(
                    Step(closed(PushCloseCodes.OVERLOADED)),
                    Step(closed(PushCloseCodes.OVERLOADED)),
                    Step(closed(PushCloseCodes.SESSION_INVALID), connected = true),
                )
            val (service, _) = service(client, auth, hints, metrics = metrics)

            service.start()
            advanceUntilIdle()

            val state = metrics.state.value
            assertEquals(3L, state.pushConnectAttempts)
            assertEquals(1L, state.pushConnectedCount)
            assertEquals(2L, state.pushCloseCodeCounts[PushCloseCodes.OVERLOADED])
            assertEquals(1L, state.pushCloseCodeCounts[PushCloseCodes.SESSION_INVALID])
            assertEquals(2L, state.pushReconnects)
            assertEquals(2L, state.pushFailures)
        }

    @Test
    fun `remote transaction event triggers transaction hint`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val client =
                FakePushClient(
                    Step(
                        outcome = closed(PushCloseCodes.SESSION_INVALID),
                        connected = true,
                        messages =
                            listOf(
                                message(
                                    type = PushEventTypes.TRANSACTION_CHANGED,
                                    transactionChanged = TransactionChanged(transaction_id = "tx-1"),
                                ),
                            ),
                    ),
                )
            val (service, _) = service(client, auth, hints)

            service.start()
            advanceUntilIdle()

            assertEquals(1, hints.reconnects)
            assertEquals(1, hints.transactionHints)
        }

    @Test
    fun `own transaction event is ignored by origin filter`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val client =
                FakePushClient(
                    Step(
                        outcome = closed(PushCloseCodes.SESSION_INVALID),
                        connected = true,
                        messages =
                            listOf(
                                message(
                                    type = PushEventTypes.TRANSACTION_CHANGED,
                                    originSessionId = CURRENT_SESSION,
                                    transactionChanged = TransactionChanged(transaction_id = "tx-1"),
                                ),
                            ),
                    ),
                )
            val (service, _) = service(client, auth, hints)

            service.start()
            advanceUntilIdle()

            assertEquals(1, hints.reconnects)
            assertEquals(0, hints.transactionHints)
        }

    @Test
    fun `watchlist event triggers watchlist hint with version`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val client =
                FakePushClient(
                    Step(
                        outcome = closed(PushCloseCodes.SESSION_INVALID),
                        connected = true,
                        messages =
                            listOf(
                                message(
                                    type = PushEventTypes.WATCHLIST_CHANGED,
                                    watchlistChanged = WatchlistChanged(version = 3L),
                                ),
                            ),
                    ),
                )
            val (service, _) = service(client, auth, hints)

            service.start()
            advanceUntilIdle()

            assertEquals(1, hints.watchlistHints)
            assertEquals(3L, hints.lastWatchlistVersion)
        }

    @Test
    fun `remote profile event refreshes the profile`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val client =
                FakePushClient(
                    Step(
                        outcome = closed(PushCloseCodes.SESSION_INVALID),
                        connected = true,
                        messages =
                            listOf(
                                message(
                                    type = PushEventTypes.PROFILE_CHANGED,
                                    profileChanged = ProfileChanged(),
                                ),
                            ),
                    ),
                )
            val (service, _) = service(client, auth, hints)

            service.start()
            advanceUntilIdle()

            assertEquals(1, auth.refreshCalls)
        }

    @Test
    fun `own profile event is ignored by origin filter`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val client =
                FakePushClient(
                    Step(
                        outcome = closed(PushCloseCodes.SESSION_INVALID),
                        connected = true,
                        messages =
                            listOf(
                                message(
                                    type = PushEventTypes.PROFILE_CHANGED,
                                    originSessionId = CURRENT_SESSION,
                                    profileChanged = ProfileChanged(),
                                ),
                            ),
                    ),
                )
            val (service, _) = service(client, auth, hints)

            service.start()
            advanceUntilIdle()

            assertEquals(0, auth.refreshCalls)
        }

    @Test
    fun `heartbeat marks connection heartbeat-capable and reports watermarks`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val holder = PushConnectionStateHolder()
            val client =
                FakePushClient(
                    Step(
                        outcome = closed(PushCloseCodes.NORMAL),
                        connected = true,
                        messages =
                            listOf(
                                message(
                                    type = PushEventTypes.HEARTBEAT,
                                    heartbeat =
                                        SyncHeartbeat(
                                            transaction_cursor = "cursor-7",
                                            watchlist_version = 9L,
                                            heartbeat_interval_ms = 25_000L,
                                        ),
                                ),
                            ),
                    ),
                    Step(PushConnectOutcome.Unsupported),
                )
            val (service, _) = service(client, auth, hints, holder)

            service.start()
            advanceUntilIdle()

            assertEquals(1, hints.heartbeats)
            assertEquals("cursor-7", hints.lastTransactionCursor)
            assertEquals(9L, hints.lastWatchlistVersion)
            assertIs<PushConnectionState.Unsupported>(holder.state.value)
        }

    @Test
    fun `session revoked event expires the matching session`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val client =
                FakePushClient(
                    Step(
                        outcome = closed(PushCloseCodes.SESSION_INVALID),
                        connected = true,
                        messages =
                            listOf(
                                message(
                                    type = PushEventTypes.SESSION_REVOKED,
                                    sessionRevoked =
                                        SessionRevoked(
                                            session_id = CURRENT_SESSION,
                                            reason = RevokeReason.REVOKE_REASON_USER_REVOKED,
                                        ),
                                ),
                            ),
                    ),
                )
            val (service, _) = service(client, auth, hints)

            service.start()
            advanceUntilIdle()

            assertEquals(1, auth.sessionRevokedCalls)
            assertEquals(AuthState.Expired::class, auth.authState.value::class)
        }

    @Test
    fun `handshake 401 refreshes once and retries`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val client =
                FakePushClient(
                    Step(PushConnectOutcome.Unauthorized),
                    Step(PushConnectOutcome.Unsupported),
                )
            val (service, _) = service(client, auth, hints)

            service.start()
            advanceUntilIdle()

            assertEquals(2, client.connections)
            assertEquals(1, auth.refreshCalls)
        }

    @Test
    fun `unsupported server stops reconnecting`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val client = FakePushClient(Step(PushConnectOutcome.Unsupported))
            val holder = PushConnectionStateHolder()
            val (service, _) = service(client, auth, hints, holder)

            service.start()
            advanceUntilIdle()

            assertEquals(1, client.connections)
            assertEquals(0, hints.reconnects)
            assertIs<PushConnectionState.Unsupported>(holder.state.value)
        }

    @Test
    fun `immediate overload closes keep increasing backoff`() =
        runTest {
            val auth = FakeAuthRepository()
            val hints = Hints()
            val client =
                FakePushClient(
                    Step(closed(PushCloseCodes.OVERLOADED), connected = true),
                    Step(closed(PushCloseCodes.OVERLOADED), connected = true),
                    Step(closed(PushCloseCodes.OVERLOADED), connected = true),
                    Step(PushConnectOutcome.Unsupported),
                )
            val (service, _) = service(client, auth, hints)

            service.start()
            runCurrent()
            assertEquals(1, client.connections)

            advanceTimeBy(1_100.milliseconds)
            runCurrent()
            assertEquals(2, client.connections)

            advanceTimeBy(1_500.milliseconds)
            runCurrent()
            assertEquals(2, client.connections)

            advanceTimeBy(700.milliseconds)
            runCurrent()
            assertEquals(3, client.connections)

            advanceTimeBy(4_100.milliseconds)
            runCurrent()
            assertEquals(4, client.connections)
        }

    private fun TestScope.service(
        client: FakePushClient,
        auth: FakeAuthRepository,
        hints: Hints,
        holder: PushConnectionStateHolder = PushConnectionStateHolder(),
        metrics: SyncMetrics = SyncMetrics(),
    ): Pair<SyncPushService, PushConnectionStateHolder> {
        val service =
            SyncPushService(
                pushClient = client,
                authRepository = auth,
                scheduler = hints,
                stateHolder = holder,
                scope = this,
                retryPolicy = PushRetryPolicy(jitterMillis = 0L),
                unsupportedReprobeDelay = Duration.INFINITE,
                metrics = metrics,
            )
        return service to holder
    }

    private fun closed(code: Int) = PushConnectOutcome.Closed(code, "closed")

    private fun message(
        type: String,
        originSessionId: String? = null,
        transactionChanged: TransactionChanged? = null,
        watchlistChanged: WatchlistChanged? = null,
        profileChanged: ProfileChanged? = null,
        sessionRevoked: SessionRevoked? = null,
        heartbeat: SyncHeartbeat? = null,
    ) = ServerMessage(
        protocol_version = PushProtocol.VERSION,
        id = "event",
        source = PushProtocol.SOURCE,
        type = type,
        occurred_at_ms = 1L,
        origin_session_id = originSessionId,
        transaction_changed = transactionChanged,
        watchlist_changed = watchlistChanged,
        profile_changed = profileChanged,
        session_revoked = sessionRevoked,
        heartbeat = heartbeat,
    )

    private data class Step(
        val outcome: PushConnectOutcome,
        val connected: Boolean = false,
        val messages: List<ServerMessage> = emptyList(),
    )

    private class FakePushClient(
        vararg steps: Step,
    ) : PushClient {
        private val steps = ArrayDeque(steps.toList())
        var connections = 0

        override suspend fun connect(
            onConnected: suspend () -> Unit,
            onMessage: suspend (ServerMessage) -> Unit,
        ): PushConnectOutcome {
            connections++
            val step = steps.removeFirstOrNull() ?: return PushConnectOutcome.Unsupported
            if (step.connected) onConnected()
            step.messages.forEach { onMessage(it) }
            return step.outcome
        }
    }

    private class Hints : SyncHintSink {
        var transactionHints = 0
            private set
        var watchlistHints = 0
            private set
        var heartbeats = 0
            private set
        var reconnects = 0
            private set
        var lastWatchlistVersion: Long? = null
            private set
        var lastTransactionCursor: String? = null
            private set

        override suspend fun onTransactionHint() {
            transactionHints++
        }

        override suspend fun onWatchlistHint(version: Long?) {
            watchlistHints++
            lastWatchlistVersion = version
        }

        override suspend fun onHeartbeat(
            transactionCursor: String?,
            watchlistVersion: Long,
        ) {
            heartbeats++
            lastTransactionCursor = transactionCursor
            lastWatchlistVersion = watchlistVersion
        }

        override suspend fun onReconnected() {
            reconnects++
        }
    }

    private class FakeAuthRepository(
        initial: AuthState = AuthState.Authenticated(profile = null),
    ) : AuthRepository {
        override val authState = MutableStateFlow(initial)
        override val userState = MutableStateFlow(UserState())
        override val userProfile = MutableStateFlow<UserProfile?>(null)
        override val notice = MutableStateFlow<AuthNotice?>(null)
        override var accountDataGeneration: Long = 0L
        override val isSessionRestored = true
        var refreshCalls = 0
            private set
        var sessionRevokedCalls = 0
            private set

        override suspend fun refreshProfile() {
            refreshCalls++
        }

        override suspend fun refreshProfileIfStale() = Unit

        override suspend fun updateProfile(nickname: String): Result<Unit> = Result.success(Unit)

        override suspend fun notifySessionExpired(
            failedRefreshToken: String?,
            expectedSessionEpoch: Long?,
        ) = Unit

        override suspend fun currentSessionId(): String = CURRENT_SESSION

        override suspend fun notifySessionRevoked(sessionId: String) {
            sessionRevokedCalls++
            if (sessionId == CURRENT_SESSION) {
                authState.value = AuthState.Expired(lastUsername = "user")
            }
        }

        override suspend fun uploadAvatar(
            imageBytes: ByteArray,
            fileName: String,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun getAvatarHistory(): Result<AvatarHistory> =
            Result.success(AvatarHistory(null, emptyList()))

        override suspend fun restoreAvatar(fileId: String): Result<Unit> = Result.success(Unit)

        override suspend fun getSessions(): Result<List<UserSession>> = Result.success(emptyList())

        override suspend fun revokeSession(sessionId: String): Result<Unit> = Result.success(Unit)

        override fun consumeNotice(noticeId: Long?) = Unit
    }

    private companion object {
        const val CURRENT_SESSION = "session-1"
    }
}
