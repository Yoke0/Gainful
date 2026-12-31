package com.yoke.gainful.server.app

import com.yoke.gainful.api.rest.AUTH_REGISTER_START
import com.yoke.gainful.api.rest.AUTH_REGISTER_VERIFY
import com.yoke.gainful.api.rest.USERS_ME
import com.yoke.gainful.server.DEFAULT_TEST_RATE_LIMIT_CONFIG
import com.yoke.gainful.server.TEST_VERIFICATION_CODE
import com.yoke.gainful.server.infra.config.AppEnv
import com.yoke.gainful.server.infra.config.CorsConfig
import com.yoke.gainful.server.infra.config.WebSessionConfig
import com.yoke.gainful.server.infra.database.EmailOutbox
import com.yoke.gainful.server.infra.database.EmailVerificationChallenges
import com.yoke.gainful.server.infra.database.LoginAttempts
import com.yoke.gainful.server.infra.database.PasswordResetTickets
import com.yoke.gainful.server.infra.database.RegistrationIntents
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.installTestServer
import com.yoke.gainful.server.testRoutingConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.options
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class RoutingSecurityTest {
    private lateinit var database: Database

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:routing_security_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(
                Users,
                Transactions,
                UserSessions,
                LoginAttempts,
                RegistrationIntents,
                EmailVerificationChallenges,
                PasswordResetTickets,
                EmailOutbox,
            )
        }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(
                EmailOutbox,
                PasswordResetTickets,
                EmailVerificationChallenges,
                RegistrationIntents,
                LoginAttempts,
                UserSessions,
                Transactions,
                Users,
            )
        }
    }

    @Test
    fun `health endpoint returns ok and is not rate limited`() =
        testApplication {
            val rateLimit =
                DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                    api =
                        DEFAULT_TEST_RATE_LIMIT_CONFIG.api.copy(
                            unauthenticated = DEFAULT_TEST_RATE_LIMIT_CONFIG.api.unauthenticated.copy(limit = 1),
                        ),
                )
            application { installTestServer(testRoutingConfig(rateLimit = rateLimit)) }

            repeat(5) {
                val response = client.get("/health")
                assertEquals(HttpStatusCode.OK, response.status)
                assertEquals("ok", response.bodyAsText())
            }
        }

    @Test
    fun `CORS rejects cross-origin requests by default`() =
        testApplication {
            application { installTestServer() }

            val response =
                client.get("/health") {
                    header(HttpHeaders.Origin, "https://evil.example")
                }

            assertEquals(HttpStatusCode.Forbidden, response.status)
            assertEquals("FORBIDDEN", response.apiError()["code"]?.jsonPrimitive?.content)
            assertNull(response.headers[HttpHeaders.AccessControlAllowOrigin])
        }

    @Test
    fun `CORS allows only configured origins`() =
        testApplication {
            application {
                installTestServer(
                    testRoutingConfig(cors = CorsConfig(listOf("https://allowed.example"))),
                )
            }

            val allowed =
                client.get("/health") {
                    header(HttpHeaders.Origin, "https://allowed.example")
                }
            assertEquals(HttpStatusCode.OK, allowed.status)
            assertEquals("https://allowed.example", allowed.headers[HttpHeaders.AccessControlAllowOrigin])

            val denied =
                client.get("/health") {
                    header(HttpHeaders.Origin, "https://evil.example")
                }
            assertEquals(HttpStatusCode.Forbidden, denied.status)

            val preflight =
                client.options("/health") {
                    header(HttpHeaders.Origin, "https://allowed.example")
                    header(HttpHeaders.AccessControlRequestMethod, "GET")
                }
            assertEquals(HttpStatusCode.OK, preflight.status)
            assertEquals("https://allowed.example", preflight.headers[HttpHeaders.AccessControlAllowOrigin])

            val putPreflight =
                client.options(USERS_ME) {
                    header(HttpHeaders.Origin, "https://allowed.example")
                    header(HttpHeaders.AccessControlRequestMethod, "PUT")
                    header(HttpHeaders.AccessControlRequestHeaders, "Authorization, Content-Type")
                }
            assertEquals(HttpStatusCode.OK, putPreflight.status)
            assertTrue(putPreflight.headers[HttpHeaders.AccessControlAllowHeaders].orEmpty().contains("Authorization"))
        }

    @Test
    fun `CORS allows the configured public web origin`() =
        testApplication {
            application {
                installTestServer(
                    webSession = WebSessionConfig(publicOrigin = "https://public.example"),
                )
            }

            val response =
                client.get("/health") {
                    header(HttpHeaders.Origin, "https://public.example")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals("https://public.example", response.headers[HttpHeaders.AccessControlAllowOrigin])
        }

    @Test
    fun `production responses include security headers`() =
        testApplication {
            application { installTestServer(testRoutingConfig(environment = AppEnv.PRODUCTION)) }

            val response = client.get("/health")

            assertEquals(HttpStatusCode.OK, response.status)
            assertTrue(response.headers[HttpHeaders.StrictTransportSecurity]?.contains("max-age=31536000") == true)
            assertEquals("nosniff", response.headers["X-Content-Type-Options"])
            assertEquals("DENY", response.headers["X-Frame-Options"])
            assertEquals("no-referrer", response.headers["Referrer-Policy"])

            val errorResponse = client.get("/missing")
            assertEquals(HttpStatusCode.NotFound, errorResponse.status)
            assertEquals("nosniff", errorResponse.headers["X-Content-Type-Options"])

            val corsRejected =
                client.get("/health") {
                    header(HttpHeaders.Origin, "https://evil.example")
                }
            assertEquals(HttpStatusCode.Forbidden, corsRejected.status)
            assertEquals("nosniff", corsRejected.headers["X-Content-Type-Options"])
        }

    @Test
    fun `Swagger and OpenAPI are disabled in production`() =
        testApplication {
            application { installTestServer(testRoutingConfig(environment = AppEnv.PRODUCTION)) }

            val swagger = client.get("/swagger")
            assertEquals(HttpStatusCode.NotFound, swagger.status)
            assertEquals("NOT_FOUND", swagger.apiError()["code"]?.jsonPrimitive?.content)

            val openApi = client.get("/openapi/documentation.yaml")
            assertEquals(HttpStatusCode.NotFound, openApi.status)
        }

    @Test
    fun `Swagger and OpenAPI remain available in development`() =
        testApplication {
            application { installTestServer(testRoutingConfig(environment = AppEnv.DEVELOPMENT)) }

            val swagger = client.get("/swagger")
            assertEquals(HttpStatusCode.OK, swagger.status)

            val openApi = client.get("/openapi/documentation.yaml")
            assertEquals(HttpStatusCode.OK, openApi.status)
            assertTrue(openApi.bodyAsText().contains("openapi"))
        }

    @Test
    fun `X-Forwarded-For is ignored by default`() =
        testApplication {
            val rateLimit =
                DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                    register = DEFAULT_TEST_RATE_LIMIT_CONFIG.register.copy(limit = 2),
                )
            application { installTestServer(testRoutingConfig(rateLimit = rateLimit)) }

            repeat(2) { index ->
                assertEquals(
                    HttpStatusCode.Created,
                    client.registerUser("default-proxy-$index", forwardedFor = "203.0.113.$index").status,
                )
            }
            val limited = client.registerUser("default-proxy-2", forwardedFor = "203.0.113.3")

            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        }

    @Test
    fun `X-Forwarded-For is used when a trusted proxy is configured`() =
        testApplication {
            val rateLimit =
                DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                    register = DEFAULT_TEST_RATE_LIMIT_CONFIG.register.copy(limit = 2),
                )
            application {
                installTestServer(
                    testRoutingConfig(rateLimit = rateLimit, trustedProxies = setOf("localhost")),
                )
            }

            repeat(2) { index ->
                assertEquals(
                    HttpStatusCode.Created,
                    client.registerUser("trusted-proxy-$index", forwardedFor = "203.0.113.1").status,
                )
            }
            val otherClient = client.registerUser("trusted-proxy-2", forwardedFor = "203.0.113.2")
            assertEquals(HttpStatusCode.Created, otherClient.status)

            val limited = client.registerUser("trusted-proxy-3", forwardedFor = "203.0.113.1")
            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        }

    @Test
    fun `X-Forwarded-For from an untrusted peer is ignored`() =
        testApplication {
            val rateLimit =
                DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                    register = DEFAULT_TEST_RATE_LIMIT_CONFIG.register.copy(limit = 2),
                )
            application {
                installTestServer(
                    testRoutingConfig(rateLimit = rateLimit, trustedProxies = setOf("10.0.0.1")),
                )
            }

            repeat(2) { index ->
                assertEquals(
                    HttpStatusCode.Created,
                    client.registerUser("untrusted-proxy-$index", forwardedFor = "203.0.113.$index").status,
                )
            }
            val limited = client.registerUser("untrusted-proxy-2", forwardedFor = "203.0.113.3")

            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        }

    @Test
    fun `trusted proxy XFF with port is normalized before rate limiting`() =
        testApplication {
            val rateLimit =
                DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                    register = DEFAULT_TEST_RATE_LIMIT_CONFIG.register.copy(limit = 1),
                )
            application {
                installTestServer(
                    testRoutingConfig(rateLimit = rateLimit, trustedProxies = setOf("localhost")),
                )
            }

            assertEquals(
                HttpStatusCode.Created,
                client.registerUser("xff-port-0", forwardedFor = "203.0.113.1:1111").status,
            )
            val limited = client.registerUser("xff-port-1", forwardedFor = "203.0.113.1:2222")

            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        }

    @Test
    fun `trusted proxy XFF IPv6 forms share a rate limit bucket`() =
        testApplication {
            val rateLimit =
                DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                    register = DEFAULT_TEST_RATE_LIMIT_CONFIG.register.copy(limit = 1),
                )
            application {
                installTestServer(
                    testRoutingConfig(rateLimit = rateLimit, trustedProxies = setOf("localhost")),
                )
            }

            assertEquals(
                HttpStatusCode.Created,
                client.registerUser("xff-ipv6-0", forwardedFor = "2001:db8::1").status,
            )
            val limited = client.registerUser("xff-ipv6-1", forwardedFor = "2001:db8:0:0:0:0:0:1")

            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        }

    @Test
    fun `malformed trusted proxy XFF falls back to the proxy address`() =
        testApplication {
            val rateLimit =
                DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                    register = DEFAULT_TEST_RATE_LIMIT_CONFIG.register.copy(limit = 1),
                )
            application {
                installTestServer(
                    testRoutingConfig(rateLimit = rateLimit, trustedProxies = setOf("localhost")),
                )
            }

            assertEquals(
                HttpStatusCode.Created,
                client.registerUser("xff-invalid-0", forwardedFor = "a".repeat(300)).status,
            )
            val limited = client.registerUser("xff-invalid-1", forwardedFor = "not-an-ip")

            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        }

    @Test
    fun `multiple XFF headers use the rightmost untrusted address`() =
        testApplication {
            val rateLimit =
                DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                    register = DEFAULT_TEST_RATE_LIMIT_CONFIG.register.copy(limit = 2),
                )
            application {
                installTestServer(
                    testRoutingConfig(rateLimit = rateLimit, trustedProxies = setOf("localhost")),
                )
            }

            repeat(2) { index ->
                assertEquals(
                    HttpStatusCode.Created,
                    client.registerUser(
                        "xff-multi-$index",
                        forwardedForHeaders = listOf("198.51.100.$index", "203.0.113.9"),
                    ).status,
                )
            }
            val limited =
                client.registerUser(
                    "xff-multi-2",
                    forwardedForHeaders = listOf("198.51.100.2", "203.0.113.9"),
                )

            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        }

    @Test
    fun `CORS exposes rate limit and request headers on errors`() =
        testApplication {
            val rateLimit =
                DEFAULT_TEST_RATE_LIMIT_CONFIG.copy(
                    api =
                        DEFAULT_TEST_RATE_LIMIT_CONFIG.api.copy(
                            unauthenticated = DEFAULT_TEST_RATE_LIMIT_CONFIG.api.unauthenticated.copy(limit = 1),
                        ),
                )
            application {
                installTestServer(
                    testRoutingConfig(
                        environment = AppEnv.PRODUCTION,
                        rateLimit = rateLimit,
                        cors = CorsConfig(listOf("https://allowed.example")),
                    ),
                )
            }

            val first =
                client.get(USERS_ME) {
                    header(HttpHeaders.Origin, "https://allowed.example")
                }
            assertEquals(HttpStatusCode.Unauthorized, first.status)

            val limited =
                client.get(USERS_ME) {
                    header(HttpHeaders.Origin, "https://allowed.example")
                }
            assertEquals(HttpStatusCode.TooManyRequests, limited.status)

            val exposed = limited.headers[HttpHeaders.AccessControlExposeHeaders].orEmpty().lowercase()
            assertTrue("retry-after" in exposed)
            assertTrue("x-request-id" in exposed)
            assertTrue("x-ratelimit-limit" in exposed)
            assertEquals("nosniff", limited.headers["X-Content-Type-Options"])
        }

    @Test
    fun `invalid tokens are limited by IP and valid tokens use a separate user bucket`() =
        testApplication {
            application { installTestServer() }
            val accessToken = client.registerUser("testuser").accessToken()

            repeat(60) {
                val response =
                    client.get(USERS_ME) {
                        header(HttpHeaders.Authorization, "Bearer invalid")
                    }
                assertEquals(HttpStatusCode.Unauthorized, response.status)
            }
            val ipLimited =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer invalid")
                }
            assertEquals(HttpStatusCode.TooManyRequests, ipLimited.status)
            assertEquals("RATE_LIMITED", ipLimited.apiError()["code"]?.jsonPrimitive?.content)
            assertNotNull(ipLimited.headers[HttpHeaders.RetryAfter])

            repeat(120) {
                val response =
                    client.get(USERS_ME) {
                        header(HttpHeaders.Authorization, "Bearer $accessToken")
                    }
                assertEquals(HttpStatusCode.OK, response.status)
            }
            val userLimited =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                }
            assertEquals(HttpStatusCode.TooManyRequests, userLimited.status)
        }

    private suspend fun HttpClient.registerUser(
        username: String,
        forwardedFor: String? = null,
        forwardedForHeaders: List<String> = emptyList(),
    ): HttpResponse {
        val start =
            post(AUTH_REGISTER_START) {
                contentType(ContentType.Application.Json)
                if (forwardedFor != null) {
                    header("X-Forwarded-For", forwardedFor)
                }
                forwardedForHeaders.forEach { value -> header("X-Forwarded-For", value) }
                setBody("""{"username":"$username","email":"$username@test.com","password":"12345678"}""")
            }
        if (start.status != HttpStatusCode.Accepted) return start
        val challengeId =
            Json.parseToJsonElement(start.bodyAsText())
                .jsonObject["challengeId"]!!
                .jsonPrimitive
                .content
        return post(AUTH_REGISTER_VERIFY) {
            contentType(ContentType.Application.Json)
            if (forwardedFor != null) {
                header("X-Forwarded-For", forwardedFor)
            }
            forwardedForHeaders.forEach { value -> header("X-Forwarded-For", value) }
            setBody("""{"challengeId":"$challengeId","code":"$TEST_VERIFICATION_CODE"}""")
        }
    }

    private suspend fun HttpResponse.accessToken(): String =
        Json.parseToJsonElement(bodyAsText())
            .jsonObject["accessToken"]!!
            .jsonPrimitive
            .content

    private suspend fun HttpResponse.apiError(): JsonObject =
        Json.parseToJsonElement(bodyAsText()).jsonObject
}
