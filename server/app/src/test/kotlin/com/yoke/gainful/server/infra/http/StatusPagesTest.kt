package com.yoke.gainful.server.infra.http

import com.yoke.gainful.api.rest.FailureResponse
import com.yoke.gainful.server.infra.security.token.TokenConfig
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import io.ktor.server.plugins.BadRequestException as KtorBadRequestException
import io.ktor.server.plugins.PayloadTooLargeException as KtorPayloadTooLargeException
import io.ktor.server.plugins.UnsupportedMediaTypeException as KtorUnsupportedMediaTypeException

class StatusPagesTest {
    private val tokenConfig = TokenConfig("test-issuer", "test-audience", "test-realm", "test-secret", 600_000, 2_592_000_000)
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `responses include a generated request id and ignore client supplied id`() =
        testApplication {
            val logger = mockk<Logger>(relaxed = true)
            environment { log = logger }
            application { testModule() }

            val ok = client.get("/ok") { header(REQUEST_ID_HEADER, "client-supplied") }
            assertEquals(HttpStatusCode.OK, ok.status)
            val okRequestId = ok.headers[REQUEST_ID_HEADER]
            assertNotNull(okRequestId)
            assertNotEquals("client-supplied", okRequestId)
            val _ = Uuid.parse(okRequestId)
            verify { logger.info(match { it.contains(okRequestId) }) }

            val missing = client.get("/not-found") { header(REQUEST_ID_HEADER, "client-supplied") }
            val body = missing.bodyAsText()
            val error = json.decodeFromString<FailureResponse>(body)
            val headerId = missing.headers[REQUEST_ID_HEADER]
            assertNotNull(headerId)
            assertNotEquals("client-supplied", headerId)
            assertEquals(headerId, error.requestId)
            assertEquals("NOT_FOUND", error.code)
            assertEquals("Widget not found", error.message)
            assertTrue(!body.contains("\"details\""))
        }

    @Test
    fun `domain exceptions map to the unified error contract`() =
        testApplication {
            application { testModule() }

            val cases =
                listOf(
                    FailureCase("/conflict", HttpStatusCode.Conflict, "CONFLICT", "Widget exists"),
                    FailureCase("/forbidden", HttpStatusCode.Forbidden, "FORBIDDEN", "Access denied by policy"),
                    FailureCase(
                        "/unsupported",
                        HttpStatusCode.UnsupportedMediaType,
                        "UNSUPPORTED_MEDIA_TYPE",
                        "Only images are allowed",
                    ),
                    FailureCase("/too-large", HttpStatusCode.PayloadTooLarge, "PAYLOAD_TOO_LARGE", "File too large"),
                )

            for (case in cases) {
                val response = client.get(case.path)
                assertEquals(case.status, response.status, case.path)
                val error = response.failureResponse()
                assertEquals(case.code, error.code, case.path)
                assertEquals(case.message, error.message, case.path)
            }
        }

    @Test
    fun `validation exceptions use the unified error contract`() =
        testApplication {
            val logger = mockk<Logger>(relaxed = true)
            environment { log = logger }
            application { testModule() }

            val response = client.get("/validation")
            assertEquals(HttpStatusCode.BadRequest, response.status)
            val body = response.bodyAsText()
            val error = json.decodeFromString<FailureResponse>(body)
            assertEquals("VALIDATION_ERROR", error.code)
            assertEquals("Invalid input", error.message)
            assertEquals(response.headers[REQUEST_ID_HEADER], error.requestId)
            assertTrue(!body.contains("\"details\""))
            verify { logger.warn(match { it.contains("Validation failed") && it.contains(error.requestId) }) }
        }

    @Test
    fun `rate limited exceptions include retry after`() =
        testApplication {
            application { testModule() }

            val response = client.get("/rate-limited")
            assertEquals(HttpStatusCode.TooManyRequests, response.status)
            assertEquals("42", response.headers[HttpHeaders.RetryAfter])
            val error = response.failureResponse()
            assertEquals("RATE_LIMITED", error.code)
        }

    @Test
    fun `unauthorized responses include bearer challenge`() =
        testApplication {
            application { testModule() }

            val protectedResponse = client.get("/protected")
            assertEquals(HttpStatusCode.Unauthorized, protectedResponse.status)
            assertEquals("Bearer realm=\"test-realm\"", protectedResponse.headers[HttpHeaders.WWWAuthenticate])
            val protectedError = protectedResponse.failureResponse()
            assertEquals("UNAUTHORIZED", protectedError.code)
            assertEquals("Invalid or expired token", protectedError.message)

            val thrownResponse = client.get("/unauthorized")
            assertEquals(HttpStatusCode.Unauthorized, thrownResponse.status)
            assertEquals("Bearer realm=\"test-realm\"", thrownResponse.headers[HttpHeaders.WWWAuthenticate])
            val error = thrownResponse.failureResponse()
            assertEquals("UNAUTHORIZED", error.code)
            assertEquals("Bad credentials", error.message)

            val directResponse = client.get("/direct-401")
            assertEquals(HttpStatusCode.Unauthorized, directResponse.status)
            assertEquals("Bearer realm=\"test-realm\"", directResponse.headers[HttpHeaders.WWWAuthenticate])
            val directError = directResponse.failureResponse()
            assertEquals("UNAUTHORIZED", directError.code)
            assertEquals("Authentication required", directError.message)
        }

    @Test
    fun `unmatched routes and unsupported methods use the error contract`() =
        testApplication {
            application { testModule() }

            val missing = client.get("/missing")
            assertEquals(HttpStatusCode.NotFound, missing.status)
            assertEquals("NOT_FOUND", missing.failureResponse().code)

            val wrongMethod = client.post("/ok")
            assertEquals(HttpStatusCode.MethodNotAllowed, wrongMethod.status)
            val error = wrongMethod.failureResponse()
            assertEquals("METHOD_NOT_ALLOWED", error.code)
            assertEquals("Method not allowed", error.message)
        }

    @Test
    fun `malformed JSON returns bad request`() =
        testApplication {
            application { testModule() }

            val response =
                client.post("/receive") {
                    contentType(ContentType.Application.Json)
                    setBody("{not-json")
                }
            assertEquals(HttpStatusCode.BadRequest, response.status)
            val error = response.failureResponse()
            assertEquals("BAD_REQUEST", error.code)
            assertEquals("Malformed request", error.message)
        }

    @Test
    fun `ktor parsing exceptions map to client errors`() =
        testApplication {
            application { testModule() }

            val badRequest = client.get("/ktor-bad-request")
            assertEquals(HttpStatusCode.BadRequest, badRequest.status)
            assertEquals("BAD_REQUEST", badRequest.failureResponse().code)

            val tooLarge = client.get("/ktor-too-large")
            assertEquals(HttpStatusCode.PayloadTooLarge, tooLarge.status)
            assertEquals("PAYLOAD_TOO_LARGE", tooLarge.failureResponse().code)

            val unsupported = client.get("/ktor-unsupported")
            assertEquals(HttpStatusCode.UnsupportedMediaType, unsupported.status)
            assertEquals("UNSUPPORTED_MEDIA_TYPE", unsupported.failureResponse().code)
        }

    @Test
    fun `direct error status responses use the unified error contract`() =
        testApplication {
            application { testModule() }

            val cases =
                listOf(
                    FailureCase("/direct-400", HttpStatusCode.BadRequest, "BAD_REQUEST", "Malformed request"),
                    FailureCase("/direct-403", HttpStatusCode.Forbidden, "FORBIDDEN", "Access denied"),
                    FailureCase("/direct-409", HttpStatusCode.Conflict, "CONFLICT", "Conflict"),
                    FailureCase("/direct-413", HttpStatusCode.PayloadTooLarge, "PAYLOAD_TOO_LARGE", "Request body too large"),
                    FailureCase(
                        "/direct-415",
                        HttpStatusCode.UnsupportedMediaType,
                        "UNSUPPORTED_MEDIA_TYPE",
                        "Unsupported media type",
                    ),
                    FailureCase("/direct-429", HttpStatusCode.TooManyRequests, "RATE_LIMITED", "Too many requests"),
                    FailureCase(
                        "/direct-500",
                        HttpStatusCode.InternalServerError,
                        "INTERNAL_ERROR",
                        "Internal server error",
                    ),
                )

            for (case in cases) {
                val response = client.get(case.path)
                assertEquals(case.status, response.status, case.path)
                val error = response.failureResponse()
                assertEquals(case.code, error.code, case.path)
                assertEquals(case.message, error.message, case.path)
                if (case.path == "/direct-429") {
                    assertEquals("7", response.headers[HttpHeaders.RetryAfter])
                }
            }
        }

    @Test
    fun `unhandled exceptions return a generic internal error and log with request id`() =
        testApplication {
            val logger = mockk<Logger>(relaxed = true)
            environment { log = logger }
            application { testModule() }

            val response = client.get("/boom")
            assertEquals(HttpStatusCode.InternalServerError, response.status)
            val body = response.bodyAsText()
            assertTrue(!body.contains("secret database password"))
            val error = json.decodeFromString<FailureResponse>(body)
            assertEquals("INTERNAL_ERROR", error.code)
            assertEquals("Internal server error", error.message)
            val requestId = response.headers[REQUEST_ID_HEADER]
            assertNotNull(requestId)
            assertEquals(requestId, error.requestId)
            verify { logger.error(match { it.contains(requestId) }, any<Throwable>()) }
            verify { logger.info(match { it.contains(requestId) }) }
        }

    @Test
    fun `cancellation aborts the call instead of returning an internal error`() =
        testApplication {
            val logger = mockk<Logger>(relaxed = true)
            environment { log = logger }
            application { testModule() }

            val failure = runCatching { client.get("/cancel") }.exceptionOrNull()
            assertTrue(failure is CancellationException)
            verify(exactly = 0) { logger.error(match { it.contains("Unhandled exception") }, any<Throwable>()) }
        }

    private fun Application.testModule() {
        configureSerialization()
        configureRequestId()
        configureCallLogging()
        configureStatusPages(tokenConfig.realm)
        configureSecurity(tokenConfig)
        routing {
            get("/ok") { call.respondText("ok") }
            get("/not-found") { throw NotFoundException("Widget not found") }
            get("/conflict") { throw ConflictException("Widget exists") }
            get("/forbidden") { throw ForbiddenException("Access denied by policy") }
            get("/unauthorized") { throw UnauthorizedException("Bad credentials") }
            get("/validation") { throw ValidationException("Invalid input") }
            get("/unsupported") { throw UnsupportedMediaTypeException("Only images are allowed") }
            get("/too-large") { throw PayloadTooLargeException("File too large") }
            get("/rate-limited") { throw RateLimitedException("Slow down", 42) }
            get("/boom") { throw IllegalStateException("secret database password") }
            get("/ktor-bad-request") { throw KtorBadRequestException("bad") }
            get("/ktor-too-large") { throw KtorPayloadTooLargeException(1024L) }
            get("/ktor-unsupported") { throw KtorUnsupportedMediaTypeException(ContentType.Application.Json) }
            get("/cancel") { throw CancellationException("cancelled") }
            get("/direct-400") { call.respond(HttpStatusCode.BadRequest) }
            get("/direct-401") { call.respond(HttpStatusCode.Unauthorized) }
            get("/direct-403") { call.respond(HttpStatusCode.Forbidden) }
            get("/direct-409") { call.respond(HttpStatusCode.Conflict) }
            get("/direct-413") { call.respond(HttpStatusCode.PayloadTooLarge) }
            get("/direct-415") { call.respond(HttpStatusCode.UnsupportedMediaType) }
            get("/direct-429") {
                call.response.header(HttpHeaders.RetryAfter, "7")
                call.respond(HttpStatusCode.TooManyRequests)
            }
            get("/direct-500") { call.respond(HttpStatusCode.InternalServerError) }
            post("/receive") {
                call.receive<TestPayload>()
                call.respond(HttpStatusCode.OK)
            }
            authenticate("auth-jwt") {
                get("/protected") { call.respondText("secret") }
            }
        }
    }

    private suspend fun HttpResponse.failureResponse(): FailureResponse {
        val error = json.decodeFromString<FailureResponse>(bodyAsText())
        val requestId = headers[REQUEST_ID_HEADER]
        assertNotNull(requestId)
        assertEquals(requestId, error.requestId)
        return error
    }

    private data class FailureCase(
        val path: String,
        val status: HttpStatusCode,
        val code: String,
        val message: String,
    )

    @Serializable
    private data class TestPayload(val name: String)
}
