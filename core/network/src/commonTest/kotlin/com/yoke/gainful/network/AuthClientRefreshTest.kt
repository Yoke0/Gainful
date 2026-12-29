package com.yoke.gainful.network

import com.yoke.gainful.api.rest.AUTH_REFRESH
import com.yoke.gainful.api.rest.AuthResponse
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.FailureResponse
import com.yoke.gainful.api.rest.LoginRequest
import com.yoke.gainful.api.rest.RefreshTokenResponse
import com.yoke.gainful.api.rest.RegisterRequest
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import com.yoke.gainful.network.server.DefaultSessionTokens
import com.yoke.gainful.network.server.PublicApi
import com.yoke.gainful.network.server.PublicApiImpl
import com.yoke.gainful.network.server.ServerRetryPolicy
import com.yoke.gainful.network.server.SessionExpiryNotifier
import com.yoke.gainful.network.server.configureServerClient
import com.yoke.gainful.network.server.installBearerAuth
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class AuthClientRefreshTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `concurrent 401 responses refresh only once`() =
        runTest {
            val publicApi = CountingPublicApi()
            val storage = DefaultSessionTokens(FakeTokenStorage("old-access", "old-refresh"))
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/api/protected" -> {
                            if (request.headers[HttpHeaders.Authorization] == "Bearer new-access") {
                                respond(
                                    content = "{}",
                                    status = HttpStatusCode.OK,
                                    headers = jsonHeaders(),
                                )
                            } else {
                                respond(
                                    content =
                                        json.encodeToString(
                                            FailureResponse("UNAUTHORIZED", "Invalid token", "req-unauthorized"),
                                        ),
                                    status = HttpStatusCode.Unauthorized,
                                    headers = jsonHeaders("req-unauthorized"),
                                )
                            }
                        }

                        else -> {
                            error("Unexpected request: ${request.url}")
                        }
                    }
                }
            val client =
                HttpClient(engine) {
                    configureServerClient(
                        json = json,
                        baseUrl = "http://localhost",
                        retryPolicy = ServerRetryPolicy(maxRetries = 0),
                    )
                    installBearerAuth(storage, publicApi)
                }

            val statuses =
                coroutineScope {
                    listOf(
                        async { client.get("/api/protected").status },
                        async { client.get("/api/protected").status },
                    ).awaitAll()
                }

            assertEquals(listOf(HttpStatusCode.OK, HttpStatusCode.OK), statuses)
            assertEquals(1, publicApi.refreshCalls)
        }

    @Test
    fun `refresh 401 propagates RefreshTokenExpiredException through the authenticated client`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            var notifications = 0
            val notifier = SessionExpiryNotifier()
            notifier.register { _ -> notifications++ }
            val publicClient = createPublicClient(refreshErrorEngine(HttpStatusCode.Unauthorized))
            val publicApi = PublicApiImpl(publicClient, tokens, notifier)
            val authClient = createAuthClient(protectedUnauthorizedEngine(), tokens, publicApi)

            assertFailsWith<RefreshTokenExpiredException> { authClient.get("/api/protected") }

            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertEquals(1, notifications)
        }

    @Test
    fun `refresh 500 propagates Failure Http through the authenticated client and keeps tokens`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            var notifications = 0
            val notifier = SessionExpiryNotifier()
            notifier.register { _ -> notifications++ }
            val publicClient = createPublicClient(refreshErrorEngine(HttpStatusCode.InternalServerError))
            val publicApi = PublicApiImpl(publicClient, tokens, notifier)
            val authClient = createAuthClient(protectedUnauthorizedEngine(), tokens, publicApi)

            val failure = assertFailsWith<Failure> { authClient.get("/api/protected") }

            val http = assertIs<Failure.Http>(failure)
            assertEquals(HttpStatusCode.InternalServerError, http.status)
            assertEquals("old-access", tokens.accessToken)
            assertEquals("old-refresh", tokens.refreshToken)
            assertEquals("old-access", persistent.accessToken)
            assertEquals("old-refresh", persistent.refreshToken)
            assertEquals(0, notifications)
        }

    @Test
    fun `stale request after session switch is not retried with new tokens`() =
        runTest {
            val publicApi = CountingPublicApi()
            val tokens = DefaultSessionTokens(FakeTokenStorage("old-access", "old-refresh"))
            val engine =
                MockEngine { request ->
                    assertEquals("/api/protected", request.url.encodedPath)
                    assertEquals("Bearer old-access", request.headers[HttpHeaders.Authorization])
                    tokens.clearCommittedTokens()
                    tokens.saveTokens("new-access", "new-refresh")
                    respond(
                        content =
                            json.encodeToString(
                                FailureResponse("UNAUTHORIZED", "Invalid token", "req-unauthorized"),
                            ),
                        status = HttpStatusCode.Unauthorized,
                        headers = jsonHeaders("req-unauthorized"),
                    )
                }
            val authClient = createAuthClient(engine, tokens, publicApi)

            assertFailsWith<StaleSessionRefreshException> { authClient.get("/api/protected") }

            assertEquals(0, publicApi.refreshCalls)
            assertEquals("new-access", tokens.accessToken)
            assertEquals("new-refresh", tokens.refreshToken)
        }

    @Test
    fun `request without committed tokens does not adopt a newly logged-in session`() =
        runTest {
            val publicApi = CountingPublicApi()
            val tokens = DefaultSessionTokens(FakeTokenStorage())
            val engine =
                MockEngine { request ->
                    assertEquals("/api/protected", request.url.encodedPath)
                    assertNull(request.headers[HttpHeaders.Authorization])
                    tokens.saveTokens("new-access", "new-refresh")
                    respond(
                        content =
                            json.encodeToString(
                                FailureResponse("UNAUTHORIZED", "Invalid token", "req-unauthorized"),
                            ),
                        status = HttpStatusCode.Unauthorized,
                        headers = jsonHeaders("req-unauthorized"),
                    )
                }
            val authClient = createAuthClient(engine, tokens, publicApi)

            assertFailsWith<StaleSessionRefreshException> { authClient.get("/api/protected") }

            assertEquals(0, publicApi.refreshCalls)
            assertEquals("new-access", tokens.accessToken)
            assertEquals("new-refresh", tokens.refreshToken)
        }

    @Test
    fun `authenticated client uses committed tokens rather than a staged session`() =
        runTest {
            val persistent = FakeTokenStorage("current-access", "current-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")
            val engine =
                MockEngine { request ->
                    assertEquals("Bearer current-access", request.headers[HttpHeaders.Authorization])
                    respond(
                        content = "{}",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
            val authClient = createAuthClient(engine, tokens, CountingPublicApi())

            assertEquals(HttpStatusCode.OK, authClient.get("/api/protected").status)
            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
        }

    private fun createPublicClient(engine: MockEngine): HttpClient =
        HttpClient(engine) {
            configureServerClient(
                json = json,
                baseUrl = "http://localhost",
                retryPolicy = ServerRetryPolicy(maxRetries = 0),
            )
        }

    private fun createAuthClient(
        engine: MockEngine,
        tokens: DefaultSessionTokens,
        publicApi: PublicApi,
    ): HttpClient =
        HttpClient(engine) {
            configureServerClient(
                json = json,
                baseUrl = "http://localhost",
                retryPolicy = ServerRetryPolicy(maxRetries = 0),
            )
            installBearerAuth(tokens, publicApi)
        }

    private fun refreshErrorEngine(status: HttpStatusCode): MockEngine =
        MockEngine { request ->
            assertEquals(AUTH_REFRESH, request.url.encodedPath)
            respond(
                content = json.encodeToString(FailureResponse("UNAUTHORIZED", "Invalid refresh", "req-refresh")),
                status = status,
                headers = jsonHeaders("req-refresh"),
            )
        }

    private fun protectedUnauthorizedEngine(): MockEngine =
        MockEngine { request ->
            assertEquals("/api/protected", request.url.encodedPath)
            respond(
                content = json.encodeToString(FailureResponse("UNAUTHORIZED", "Invalid token", "req-unauthorized")),
                status = HttpStatusCode.Unauthorized,
                headers = jsonHeaders("req-unauthorized"),
            )
        }

    private fun jsonHeaders(requestId: String? = null): Headers =
        Headers.build {
            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            if (requestId != null) append("X-Request-Id", requestId)
        }

    private class CountingPublicApi : PublicApi {
        var refreshCalls = 0
            private set

        override suspend fun register(request: RegisterRequest): AuthResponse = error("not used")

        override suspend fun login(request: LoginRequest): AuthResponse = error("not used")

        override suspend fun refreshToken(refreshToken: String): RefreshTokenResponse {
            refreshCalls++
            delay(10.milliseconds)
            return RefreshTokenResponse("new-access", "new-refresh")
        }

        override suspend fun logout() = Unit
    }
}
