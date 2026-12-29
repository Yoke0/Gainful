package com.yoke.gainful.network

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.FailureResponse
import com.yoke.gainful.api.rest.RegistrationConflictDetails
import com.yoke.gainful.api.rest.canRetry
import com.yoke.gainful.network.server.ServerClientTimeouts
import com.yoke.gainful.network.server.ServerRetryPolicy
import com.yoke.gainful.network.server.configureServerClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerHttpClientTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `default client timeouts match the plan`() {
        val timeouts = ServerClientTimeouts()

        assertEquals(10_000, timeouts.connectTimeoutMillis)
        assertEquals(30_000, timeouts.requestTimeoutMillis)
        assertEquals(30_000, timeouts.socketTimeoutMillis)
    }

    @Test
    fun `maps API error responses to Failure with HttpStatusCode`() =
        runTest {
            val cases =
                listOf(
                    HttpStatusCode.BadRequest to "BAD_REQUEST",
                    HttpStatusCode.Unauthorized to "UNAUTHORIZED",
                    HttpStatusCode.Forbidden to "FORBIDDEN",
                    HttpStatusCode.NotFound to "NOT_FOUND",
                    HttpStatusCode.MethodNotAllowed to "METHOD_NOT_ALLOWED",
                    HttpStatusCode.Conflict to "CONFLICT",
                    HttpStatusCode.PayloadTooLarge to "PAYLOAD_TOO_LARGE",
                    HttpStatusCode.UnsupportedMediaType to "UNSUPPORTED_MEDIA_TYPE",
                    HttpStatusCode.TooManyRequests to "RATE_LIMITED",
                    HttpStatusCode.InternalServerError to "INTERNAL_ERROR",
                )

            for ((status, code) in cases) {
                val requestId = "request-${status.value}"
                val client =
                    createClient(
                        MockEngine { _ ->
                            respond(
                                content = failureResponse(code, "safe message", requestId),
                                status = status,
                                headers = jsonHeaders(requestId, retryAfter = if (status.value == 429) 7 else null),
                            )
                        },
                    )
                val failure = assertFailsWith<Failure> { client.get("/test") }

                val http = assertIs<Failure.Http>(failure)
                assertEquals(status, http.status)
                assertEquals(code, http.code)
                assertEquals("safe message", http.message)
                assertEquals(requestId, http.requestId)
                if (status == HttpStatusCode.TooManyRequests) {
                    assertEquals(7, http.retryAfter)
                }
            }
        }

    @Test
    fun `preserves validation code without creating a separate failure type`() =
        runTest {
            val client =
                createClient(
                    MockEngine { _ ->
                        respond(
                            content = failureResponse("VALIDATION_ERROR", "Invalid input", "req-validation"),
                            status = HttpStatusCode.BadRequest,
                            headers = jsonHeaders("req-validation"),
                        )
                    },
                )

            val failure = assertFailsWith<Failure> { client.get("/test") }

            val http = assertIs<Failure.Http>(failure)
            assertEquals(HttpStatusCode.BadRequest, http.status)
            assertEquals("VALIDATION_ERROR", http.code)
            assertEquals("req-validation", http.requestId)
        }

    @Test
    fun `maps registration conflict details from error responses`() =
        runTest {
            val conflict =
                RegistrationConflictDetails(
                    emailRegistered = true,
                    usernameRegistered = false,
                )
            val client =
                createClient(
                    MockEngine { _ ->
                        respond(
                            content =
                                json.encodeToString(
                                    FailureResponse(
                                        code = "REGISTRATION_CONFLICT",
                                        message = "Username or email already exists",
                                        requestId = "req-conflict",
                                        conflict = conflict,
                                    ),
                                ),
                            status = HttpStatusCode.Conflict,
                            headers = jsonHeaders("req-conflict"),
                        )
                    },
                )

            val failure = assertFailsWith<Failure> { client.get("/test") }

            val http = assertIs<Failure.Http>(failure)
            assertEquals("REGISTRATION_CONFLICT", http.code)
            assertEquals(conflict, http.conflict)
        }

    @Test
    fun `falls back to status when error body is malformed`() =
        runTest {
            val client =
                createClient(
                    MockEngine { _ ->
                        respond(
                            content = "<html>upstream failed</html>",
                            status = HttpStatusCode.BadGateway,
                            headers =
                                Headers.build {
                                    append(HttpHeaders.ContentType, ContentType.Text.Html.toString())
                                    append("X-Request-Id", "req-html")
                                },
                        )
                    },
                )

            val failure = assertFailsWith<Failure> { client.get("/test") }

            val http = assertIs<Failure.Http>(failure)
            assertEquals(HttpStatusCode.BadGateway, http.status)
            assertNull(http.code)
            assertEquals("Bad Gateway", http.message)
            assertEquals("req-html", http.requestId)
        }

    @Test
    fun `uses body request id when response header is missing`() =
        runTest {
            val client =
                createClient(
                    MockEngine { _ ->
                        respond(
                            content = failureResponse("CONFLICT", "Already exists", "req-body"),
                            status = HttpStatusCode.Conflict,
                            headers = jsonHeaders(),
                        )
                    },
                )

            val failure = assertFailsWith<Failure> { client.get("/test") }

            assertEquals("req-body", failure.requestId)
        }

    @Test
    fun `leaves request id and code null when no error metadata is available`() =
        runTest {
            val client =
                createClient(
                    MockEngine { _ ->
                        respond(
                            content = "not json",
                            status = HttpStatusCode.NotFound,
                            headers =
                                Headers.build {
                                    append(HttpHeaders.ContentType, ContentType.Text.Plain.toString())
                                },
                        )
                    },
                )

            val failure = assertFailsWith<Failure> { client.get("/test") }

            val http = assertIs<Failure.Http>(failure)
            assertNull(http.requestId)
            assertNull(http.code)
            assertEquals(HttpStatusCode.NotFound, http.status)
            assertEquals("Not Found", http.message)
        }

    @Test
    fun `maps network failures to Transport Network`() =
        runTest {
            val client =
                createClient(
                    MockEngine { _ ->
                        throw IOException("offline")
                    },
                )

            val failure = assertFailsWith<Failure> { client.get("/test") }

            assertIs<Failure.Transport.Network>(failure)
        }

    @Test
    fun `maps request timeouts to Transport Timeout`() =
        runTest {
            val client =
                createClient(
                    MockEngine { _ ->
                        throw HttpRequestTimeoutException("http://localhost/test", 1_000)
                    },
                )

            val failure = assertFailsWith<Failure> { client.get("/test") }

            assertIs<Failure.Transport.Timeout>(failure)
        }

    @Test
    fun `maps malformed successful bodies to Transport Serialization`() =
        runTest {
            val client =
                createClient(
                    MockEngine { _ ->
                        respond(
                            content = """{"accessToken": """,
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders(),
                        )
                    },
                )

            val failure = assertFailsWith<Failure> { client.get("/test").body<TestPayload>() }

            assertIs<Failure.Transport.Serialization>(failure)
        }

    @Test
    fun `rethrows cancellation instead of mapping it`() =
        runTest {
            val client =
                createClient(
                    MockEngine { _ ->
                        throw CancellationException("cancelled")
                    },
                )

            assertFailsWith<CancellationException> { client.get("/test") }
        }

    @Test
    fun `GET retries server errors at most twice`() =
        runTest {
            var attempts = 0
            val client =
                createClient(
                    MockEngine { _ ->
                        attempts++
                        respond(
                            content = failureResponse("INTERNAL_ERROR", "Server error", "req"),
                            status = HttpStatusCode.InternalServerError,
                            headers = jsonHeaders("req"),
                        )
                    },
                    retryPolicy = fastRetryPolicy(),
                )

            val failure = assertFailsWith<Failure> { client.get("/test") }

            val http = assertIs<Failure.Http>(failure)
            assertEquals(HttpStatusCode.InternalServerError, http.status)
            assertEquals(3, attempts)
        }

    @Test
    fun `GET retries 429 only once`() =
        runTest {
            var attempts = 0
            val client =
                createClient(
                    MockEngine { _ ->
                        attempts++
                        respond(
                            content = failureResponse("RATE_LIMITED", "Slow down", "req"),
                            status = HttpStatusCode.TooManyRequests,
                            headers = jsonHeaders("req", retryAfter = 0),
                        )
                    },
                    retryPolicy = fastRetryPolicy(),
                )

            val failure = assertFailsWith<Failure> { client.get("/test") }

            val http = assertIs<Failure.Http>(failure)
            assertEquals(HttpStatusCode.TooManyRequests, http.status)
            assertEquals(2, attempts)
        }

    @Test
    fun `does not retry ordinary 4xx responses`() =
        runTest {
            var attempts = 0
            val client =
                createClient(
                    MockEngine { _ ->
                        attempts++
                        respond(
                            content = failureResponse("BAD_REQUEST", "Bad request", "req"),
                            status = HttpStatusCode.BadRequest,
                            headers = jsonHeaders("req"),
                        )
                    },
                    retryPolicy = fastRetryPolicy(),
                )

            assertFailsWith<Failure> { client.get("/test") }

            assertEquals(1, attempts)
        }

    @Test
    fun `does not retry POST requests`() =
        runTest {
            var attempts = 0
            val client =
                createClient(
                    MockEngine { _ ->
                        attempts++
                        respond(
                            content = failureResponse("INTERNAL_ERROR", "Server error", "req"),
                            status = HttpStatusCode.InternalServerError,
                            headers = jsonHeaders("req"),
                        )
                    },
                    retryPolicy = fastRetryPolicy(),
                )

            assertFailsWith<Failure> {
                client.post("/test") {
                    contentType(ContentType.Application.Json)
                    setBody("{}")
                }
            }

            assertEquals(1, attempts)
        }

    @Test
    fun `canRetry is derived from HttpStatusCode and transport kind`() {
        assertFalse(Failure.Http(HttpStatusCode.Unauthorized, "nope").canRetry)
        assertFalse(Failure.Http(HttpStatusCode.Forbidden, "nope").canRetry)
        assertTrue(Failure.Http(HttpStatusCode.TooManyRequests, "slow").canRetry)
        assertTrue(Failure.Http(HttpStatusCode.InternalServerError, "boom").canRetry)
        assertTrue(Failure.Transport.Network().canRetry)
        assertTrue(Failure.Transport.Timeout().canRetry)
        assertFalse(Failure.Transport.Unknown().canRetry)
    }

    private fun createClient(
        engine: MockEngine,
        retryPolicy: ServerRetryPolicy = ServerRetryPolicy(maxRetries = 0),
    ): HttpClient =
        HttpClient(engine) {
            configureServerClient(
                json = json,
                baseUrl = "http://localhost",
                retryPolicy = retryPolicy,
            )
        }

    private fun fastRetryPolicy(): ServerRetryPolicy =
        ServerRetryPolicy(
            maxRetries = 2,
            baseDelayMillis = 1,
            maxDelayMillis = 10,
            jitterMillis = 0,
        )

    private fun failureResponse(
        code: String,
        message: String,
        requestId: String,
    ): String = json.encodeToString(FailureResponse(code, message, requestId))

    private fun jsonHeaders(
        requestId: String? = null,
        retryAfter: Long? = null,
    ): Headers =
        Headers.build {
            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            if (requestId != null) append("X-Request-Id", requestId)
            if (retryAfter != null) append(HttpHeaders.RetryAfter, retryAfter.toString())
        }

    @Serializable
    private data class TestPayload(val value: String = "")
}
