package com.yoke.gainful.network

import com.yoke.gainful.api.Failure
import com.yoke.gainful.api.FailureResponse
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.server.PublicApiImpl
import com.yoke.gainful.network.server.ServerRetryPolicy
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
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class PublicApiImplTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `refresh 401 clears tokens and reports session expiry`() =
        runTest {
            val storage = FakeTokenStorage("old-access", "old-refresh")
            val api = createApi(errorEngine(HttpStatusCode.Unauthorized), storage)

            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("old-refresh") }

            assertNull(storage.accessToken)
            assertNull(storage.refreshToken)
        }

    @Test
    fun `refresh 403 clears tokens and reports session expiry`() =
        runTest {
            val storage = FakeTokenStorage("old-access", "old-refresh")
            val api = createApi(errorEngine(HttpStatusCode.Forbidden), storage)

            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("old-refresh") }

            assertNull(storage.accessToken)
            assertNull(storage.refreshToken)
        }

    @Test
    fun `refresh 401 with malformed body still reports session expiry`() =
        runTest {
            val storage = FakeTokenStorage("old-access", "old-refresh")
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
                    storage,
                )

            assertFailsWith<RefreshTokenExpiredException> { api.refreshToken("old-refresh") }

            assertNull(storage.accessToken)
            assertNull(storage.refreshToken)
        }

    @Test
    fun `refresh 500 keeps tokens and surfaces a temporary failure`() =
        runTest {
            val storage = FakeTokenStorage("old-access", "old-refresh")
            val api = createApi(errorEngine(HttpStatusCode.InternalServerError), storage)

            val failure = assertFailsWith<Failure> { api.refreshToken("old-refresh") }

            val http = assertIs<Failure.Http>(failure)
            assertEquals(HttpStatusCode.InternalServerError, http.status)
            assertEquals("old-access", storage.accessToken)
            assertEquals("old-refresh", storage.refreshToken)
        }

    @Test
    fun `refresh 429 keeps tokens and exposes retry after`() =
        runTest {
            val storage = FakeTokenStorage("old-access", "old-refresh")
            val api =
                createApi(
                    MockEngine { _ ->
                        respond(
                            content = errorBody("RATE_LIMITED", "Slow down", "req-rate"),
                            status = HttpStatusCode.TooManyRequests,
                            headers = headers("req-rate", retryAfter = 9),
                        )
                    },
                    storage,
                )

            val failure = assertFailsWith<Failure> { api.refreshToken("old-refresh") }

            val http = assertIs<Failure.Http>(failure)
            assertEquals(HttpStatusCode.TooManyRequests, http.status)
            assertEquals(9, http.retryAfter)
            assertEquals("old-access", storage.accessToken)
            assertEquals("old-refresh", storage.refreshToken)
        }

    @Test
    fun `refresh network failure keeps tokens`() =
        runTest {
            val storage = FakeTokenStorage("old-access", "old-refresh")
            val api =
                createApi(
                    MockEngine { _ ->
                        throw IOException("offline")
                    },
                    storage,
                )

            val failure = assertFailsWith<Failure> { api.refreshToken("old-refresh") }

            assertIs<Failure.Transport.Network>(failure)
            assertEquals("old-access", storage.accessToken)
            assertEquals("old-refresh", storage.refreshToken)
        }

    @Test
    fun `refresh timeout keeps tokens`() =
        runTest {
            val storage = FakeTokenStorage("old-access", "old-refresh")
            val api =
                createApi(
                    MockEngine { _ ->
                        throw HttpRequestTimeoutException("http://localhost/api/auth/refresh", 1_000)
                    },
                    storage,
                )

            val failure = assertFailsWith<Failure> { api.refreshToken("old-refresh") }

            assertIs<Failure.Transport.Timeout>(failure)
            assertEquals("old-access", storage.accessToken)
            assertEquals("old-refresh", storage.refreshToken)
        }

    @Test
    fun `refresh success stores both rotated tokens`() =
        runTest {
            val storage = FakeTokenStorage("old-access", "old-refresh")
            val api =
                createApi(
                    MockEngine { _ ->
                        respond(
                            content = """{"accessToken":"new-access","refreshToken":"new-refresh"}""",
                            status = HttpStatusCode.OK,
                            headers = headers(),
                        )
                    },
                    storage,
                )

            val response = api.refreshToken("old-refresh")

            assertEquals("new-access", response.accessToken)
            assertEquals("new-refresh", response.refreshToken)
            assertEquals("new-access", storage.accessToken)
            assertEquals("new-refresh", storage.refreshToken)
        }

    private fun createApi(
        engine: MockEngine,
        storage: FakeTokenStorage,
    ): PublicApiImpl {
        val client =
            HttpClient(engine) {
                configureServerClient(
                    json = json,
                    baseUrl = "http://localhost",
                    retryPolicy = ServerRetryPolicy(maxRetries = 0),
                )
            }
        return PublicApiImpl(client, storage)
    }

    private fun errorEngine(status: HttpStatusCode): MockEngine =
        MockEngine { _ ->
            respond(
                content = errorBody(status.description, status.description, "req-${status.value}"),
                status = status,
                headers = headers("req-${status.value}"),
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
}
