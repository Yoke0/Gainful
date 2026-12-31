package com.yoke.gainful.network

import com.yoke.gainful.api.rest.AUTH_LOGIN
import com.yoke.gainful.api.rest.AUTH_REFRESH
import com.yoke.gainful.api.rest.AUTH_REGISTER
import com.yoke.gainful.api.rest.AuthResponse
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.FailureResponse
import com.yoke.gainful.api.rest.LoginRequest
import com.yoke.gainful.api.rest.RegisterRequest
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import com.yoke.gainful.network.server.DefaultSessionTokens
import com.yoke.gainful.network.server.PublicApiImpl
import com.yoke.gainful.network.server.ServerRetryPolicy
import com.yoke.gainful.network.server.SessionExpiryNotifier
import com.yoke.gainful.network.server.configureServerClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PublicApiImplTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `download avatar returns raw image bytes`() =
        runTest {
            val bytes = byteArrayOf(1, 2, 3, 4)
            val engine =
                MockEngine { request ->
                    assertEquals("/avatars/test.jpg", request.url.encodedPath)
                    respond(
                        content = bytes,
                        status = HttpStatusCode.OK,
                        headers =
                            Headers.build {
                                append(HttpHeaders.ContentType, "image/jpeg")
                            },
                    )
                }
            val api = createApi(engine, DefaultSessionTokens(FakeTokenStorage()))

            assertContentEquals(bytes, api.downloadAvatar("/avatars/test.jpg"))
        }

    @Test
    fun `refresh 401 clears tokens and reports session expiry`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api = createApi(errorEngine(HttpStatusCode.Unauthorized), tokens, expiry.notifier)

            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("old-refresh") }

            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertEquals(1, expiry.notifications)
        }

    @Test
    fun `refresh 403 clears tokens and reports session expiry`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api = createApi(errorEngine(HttpStatusCode.Forbidden), tokens, expiry.notifier)

            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("old-refresh") }

            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertEquals(1, expiry.notifications)
        }

    @Test
    fun `refresh 401 with malformed body still reports session expiry`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api =
                createApi(
                    MockEngine { _ ->
                        respond(
                            content = "<html>unauthorized</html>",
                            status = HttpStatusCode.Unauthorized,
                            headers =
                                Headers.build {
                                    append(HttpHeaders.ContentType, ContentType.Text.Html.toString())
                                },
                        )
                    },
                    tokens,
                    expiry.notifier,
                )

            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("old-refresh") }

            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertEquals(1, expiry.notifications)
        }

    @Test
    fun `refresh 401 with no stored refresh token reports session expiry`() =
        runTest {
            val persistent = FakeTokenStorage()
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api = createApi(errorEngine(HttpStatusCode.Unauthorized), tokens, expiry.notifier)

            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("unknown-refresh") }

            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertNull(persistent.accessToken)
            assertEquals(1, persistent.clearCalls)
            assertEquals(1, expiry.notifications)
        }

    @Test
    fun `refresh 401 for a staged token keeps the pending session and does not notify`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")
            val expiry = ExpiryRecorder()
            val api = createApi(errorEngine(HttpStatusCode.Unauthorized), tokens, expiry.notifier)

            assertFailsWith<StaleSessionRefreshException> { api.refreshToken("pending-refresh") }

            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
            assertEquals("old-access", persistent.accessToken)
            assertEquals("old-refresh", persistent.refreshToken)
            assertEquals(0, persistent.clearCalls)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `stale refresh 401 keeps a newer persisted session and does not notify`() =
        runTest {
            val persistent = FakeTokenStorage("current-access", "current-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api = createApi(errorEngine(HttpStatusCode.Unauthorized), tokens, expiry.notifier)

            assertFailsWith<StaleSessionRefreshException> { api.refreshToken("stale-refresh") }

            assertEquals("current-access", tokens.accessToken)
            assertEquals("current-refresh", tokens.refreshToken)
            assertEquals("current-access", persistent.accessToken)
            assertEquals("current-refresh", persistent.refreshToken)
            assertEquals(0, persistent.clearCalls)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `refresh success for a stale token after logout does not resurrect tokens`() =
        runTest {
            val persistent = FakeTokenStorage()
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api = createApi(refreshSuccessEngine(), tokens, expiry.notifier)

            assertFailsWith<StaleSessionRefreshException> { api.refreshToken("old-refresh") }

            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertEquals(0, persistent.saveCalls)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `refresh success for a stale token keeps a newer committed session`() =
        runTest {
            val persistent = FakeTokenStorage("current-access", "current-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api = createApi(refreshSuccessEngine(), tokens, expiry.notifier)

            assertFailsWith<StaleSessionRefreshException> { api.refreshToken("old-refresh") }

            assertEquals("current-access", tokens.accessToken)
            assertEquals("current-refresh", tokens.refreshToken)
            assertEquals("current-access", persistent.accessToken)
            assertEquals("current-refresh", persistent.refreshToken)
            assertEquals(0, persistent.saveCalls)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `refresh success while a new session is staged rotates committed tokens and keeps staged tokens`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")
            val expiry = ExpiryRecorder()
            val api = createApi(refreshSuccessEngine(), tokens, expiry.notifier)

            val refreshed = api.refreshToken("old-refresh")

            assertEquals("new-access", refreshed.accessToken)
            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
            assertEquals("new-access", persistent.accessToken)
            assertEquals("new-refresh", persistent.refreshToken)
            assertEquals(1, persistent.saveCalls)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `repeated rejected refresh does not repeat the HTTP request`() =
        runTest {
            var calls = 0
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api =
                createApi(
                    MockEngine { _ ->
                        calls++
                        respond(
                            content = errorBody("UNAUTHORIZED", "Invalid refresh", "req-refresh"),
                            status = HttpStatusCode.Unauthorized,
                            headers = headers("req-refresh"),
                        )
                    },
                    tokens,
                    expiry.notifier,
                )

            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("old-refresh") }
            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("old-refresh") }

            assertEquals(1, calls)
            assertEquals(1, expiry.notifications)
        }

    @Test
    fun `refresh failure of the committed session keeps a staged session`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("new-access", "new-refresh")
            val expiry = ExpiryRecorder()
            val api = createApi(errorEngine(HttpStatusCode.Forbidden), tokens, expiry.notifier)

            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("old-refresh") }

            assertTrue(tokens.hasPendingTokens)
            assertEquals("new-access", tokens.pendingAccessToken)
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertEquals(1, persistent.clearCalls)
            assertEquals(1, expiry.notifications)
        }

    @Test
    fun `refresh 500 keeps tokens and surfaces a temporary failure`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api = createApi(errorEngine(HttpStatusCode.InternalServerError), tokens, expiry.notifier)

            val failure = assertFailsWith<Failure> { api.refreshToken("old-refresh") }

            val http = assertIs<Failure.Http>(failure)
            assertEquals(HttpStatusCode.InternalServerError, http.status)
            assertEquals("old-access", tokens.accessToken)
            assertEquals("old-refresh", tokens.refreshToken)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `refresh 500 keeps a staged session pending`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")
            val expiry = ExpiryRecorder()
            val api = createApi(errorEngine(HttpStatusCode.InternalServerError), tokens, expiry.notifier)

            val failure = assertFailsWith<Failure> { api.refreshToken("stored-refresh") }

            assertIs<Failure.Http>(failure)
            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
            assertEquals("stored-access", persistent.accessToken)
            assertEquals(0, persistent.saveCalls)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `refresh 429 keeps tokens and exposes retry after`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api =
                createApi(
                    MockEngine { _ ->
                        respond(
                            content = errorBody("RATE_LIMITED", "Slow down", "req-rate"),
                            status = HttpStatusCode.TooManyRequests,
                            headers = headers("req-rate", retryAfter = 9),
                        )
                    },
                    tokens,
                    expiry.notifier,
                )

            val failure = assertFailsWith<Failure> { api.refreshToken("old-refresh") }

            val http = assertIs<Failure.Http>(failure)
            assertEquals(HttpStatusCode.TooManyRequests, http.status)
            assertEquals(9, http.retryAfter)
            assertEquals("old-access", tokens.accessToken)
            assertEquals("old-refresh", tokens.refreshToken)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `refresh network failure keeps tokens`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api =
                createApi(
                    MockEngine { _ ->
                        throw IOException("offline")
                    },
                    tokens,
                    expiry.notifier,
                )

            val failure = assertFailsWith<Failure> { api.refreshToken("old-refresh") }

            assertIs<Failure.Transport.Network>(failure)
            assertEquals("old-access", tokens.accessToken)
            assertEquals("old-refresh", tokens.refreshToken)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `refresh timeout keeps tokens`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val expiry = ExpiryRecorder()
            val api =
                createApi(
                    MockEngine { _ ->
                        throw HttpRequestTimeoutException("http://localhost/api/auth/refresh", 1_000)
                    },
                    tokens,
                    expiry.notifier,
                )

            val failure = assertFailsWith<Failure> { api.refreshToken("old-refresh") }

            assertIs<Failure.Transport.Timeout>(failure)
            assertEquals("old-access", tokens.accessToken)
            assertEquals("old-refresh", tokens.refreshToken)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `refresh success stores both rotated tokens`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val api =
                createApi(
                    MockEngine { _ ->
                        respond(
                            content = """{"accessToken":"new-access","refreshToken":"new-refresh"}""",
                            status = HttpStatusCode.OK,
                            headers = headers(),
                        )
                    },
                    tokens,
                )

            val response = api.refreshToken("old-refresh")

            assertEquals("new-access", response.accessToken)
            assertEquals("new-refresh", response.refreshToken)
            assertFalse(tokens.hasPendingTokens)
            assertEquals("new-access", tokens.accessToken)
            assertEquals("new-refresh", tokens.refreshToken)
            assertEquals("new-access", persistent.accessToken)
            assertEquals("new-refresh", persistent.refreshToken)
        }

    @Test
    fun `refresh of a staged token is rejected without touching pending or stored session`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")
            val api =
                createApi(
                    MockEngine { _ ->
                        respond(
                            content = """{"accessToken":"rotated-access","refreshToken":"rotated-refresh"}""",
                            status = HttpStatusCode.OK,
                            headers = headers(),
                        )
                    },
                    tokens,
                )

            assertFailsWith<StaleSessionRefreshException> { api.refreshToken("pending-refresh") }

            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
            assertEquals("stored-access", persistent.accessToken)
            assertEquals("stored-refresh", persistent.refreshToken)
            assertEquals(0, persistent.saveCalls)
        }

    @Test
    fun `login stages tokens without persisting until commit`() =
        runTest {
            val persistent = FakeTokenStorage()
            val tokens = DefaultSessionTokens(persistent)
            val api = createApi(authSuccessEngine(AUTH_LOGIN), tokens)

            val response = api.login(LoginRequest("alice", "password123"))

            assertEquals("access-1", response.accessToken)
            assertEquals("refresh-1", response.refreshToken)
            assertTrue(tokens.hasPendingTokens)
            assertEquals("access-1", tokens.pendingAccessToken)
            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertEquals(0, persistent.saveCalls)

            tokens.commitPendingTokens()

            assertFalse(tokens.hasPendingTokens)
            assertEquals("access-1", persistent.accessToken)
            assertEquals("refresh-1", persistent.refreshToken)
            assertEquals(1, persistent.saveCalls)
        }

    @Test
    fun `register stages tokens without persisting until commit`() =
        runTest {
            val persistent = FakeTokenStorage()
            val tokens = DefaultSessionTokens(persistent)
            val api = createApi(authSuccessEngine(AUTH_REGISTER), tokens)

            val response = api.register(RegisterRequest("alice", "alice@example.com", "password123"))

            assertEquals("access-1", response.accessToken)
            assertEquals("refresh-1", response.refreshToken)
            assertTrue(tokens.hasPendingTokens)
            assertEquals("access-1", tokens.pendingAccessToken)
            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertEquals(0, persistent.saveCalls)

            tokens.commitPendingTokens()

            assertFalse(tokens.hasPendingTokens)
            assertEquals("access-1", persistent.accessToken)
            assertEquals("refresh-1", persistent.refreshToken)
            assertEquals(1, persistent.saveCalls)
        }

    @Test
    fun `login over a persisted session can be discarded without touching it`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            val api = createApi(authSuccessEngine(AUTH_LOGIN), tokens)

            api.login(LoginRequest("alice", "password123"))

            assertTrue(tokens.hasPendingTokens)
            assertEquals("access-1", tokens.pendingAccessToken)
            assertEquals("old-access", tokens.accessToken)
            assertEquals("old-refresh", tokens.refreshToken)
            assertEquals("old-access", persistent.accessToken)
            assertEquals("old-refresh", persistent.refreshToken)

            tokens.discardPendingTokens()

            assertFalse(tokens.hasPendingTokens)
            assertEquals("old-access", tokens.accessToken)
            assertEquals("old-refresh", tokens.refreshToken)
            assertEquals("old-access", persistent.accessToken)
            assertEquals("old-refresh", persistent.refreshToken)
            assertEquals(0, persistent.clearCalls)
        }

    @Test
    fun `logout clears pending and persisted tokens`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")
            val expiry = ExpiryRecorder()
            val api = createApi(MockEngine { error("unused") }, tokens, expiry.notifier)

            api.logout()

            assertFalse(tokens.hasPendingTokens)
            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertEquals(1, persistent.clearCalls)
            assertEquals(0, expiry.notifications)
        }

    @Test
    fun `login clears a previously rejected refresh token`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            var refreshCalls = 0
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        AUTH_REFRESH -> {
                            refreshCalls += 1
                            if (refreshCalls == 1) {
                                respond(
                                    content = errorBody("UNAUTHORIZED", "Invalid refresh", "req-refresh"),
                                    status = HttpStatusCode.Unauthorized,
                                    headers = headers("req-refresh"),
                                )
                            } else {
                                respond(
                                    content = """{"accessToken":"new-access","refreshToken":"new-refresh"}""",
                                    status = HttpStatusCode.OK,
                                    headers = headers(),
                                )
                            }
                        }

                        AUTH_LOGIN -> {
                            respond(
                                content =
                                    json.encodeToString(
                                        AuthResponse(
                                            accessToken = "access-1",
                                            refreshToken = "old-refresh",
                                            userId = "user-1",
                                            username = "alice",
                                        ),
                                    ),
                                status = HttpStatusCode.OK,
                                headers = headers(),
                            )
                        }

                        else -> {
                            error("Unexpected path: ${request.url.encodedPath}")
                        }
                    }
                }
            val api = createApi(engine, tokens)

            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("old-refresh") }
            api.login(LoginRequest(username = "alice", password = "password"))
            tokens.commitPendingTokens()

            val refreshed = api.refreshToken("old-refresh")

            assertEquals("new-access", refreshed.accessToken)
            assertEquals(2, refreshCalls)
        }

    private fun createApi(
        engine: MockEngine,
        tokens: DefaultSessionTokens,
        notifier: SessionExpiryNotifier = SessionExpiryNotifier(),
    ): PublicApiImpl {
        val client =
            HttpClient(engine) {
                configureServerClient(
                    json = json,
                    baseUrl = "http://localhost",
                    retryPolicy = ServerRetryPolicy(maxRetries = 0),
                )
            }
        return PublicApiImpl(client, tokens, notifier)
    }

    private fun authSuccessEngine(expectedPath: String): MockEngine =
        MockEngine { request ->
            assertEquals(expectedPath, request.url.encodedPath)
            respond(
                content =
                    json.encodeToString(
                        AuthResponse(
                            accessToken = "access-1",
                            refreshToken = "refresh-1",
                            userId = "user-1",
                            username = "alice",
                        ),
                    ),
                status = HttpStatusCode.OK,
                headers = headers(),
            )
        }

    private fun errorEngine(status: HttpStatusCode): MockEngine =
        MockEngine { _ ->
            respond(
                content = errorBody(status.description, status.description, "req-${status.value}"),
                status = status,
                headers = headers("req-${status.value}"),
            )
        }

    private fun refreshSuccessEngine(): MockEngine =
        MockEngine { _ ->
            respond(
                content = """{"accessToken":"new-access","refreshToken":"new-refresh"}""",
                status = HttpStatusCode.OK,
                headers = headers(),
            )
        }

    private fun errorBody(
        code: String,
        message: String,
        requestId: String,
    ): String = json.encodeToString(FailureResponse(code, message, requestId))

    private fun headers(
        requestId: String? = null,
        retryAfter: Long? = null,
    ): Headers =
        Headers.build {
            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            if (requestId != null) append("X-Request-Id", requestId)
            if (retryAfter != null) append(HttpHeaders.RetryAfter, retryAfter.toString())
        }

    private class ExpiryRecorder {
        var notifications: Int = 0
            private set
        val notifier: SessionExpiryNotifier =
            SessionExpiryNotifier().apply {
                register { _ -> notifications++ }
            }
    }
}
