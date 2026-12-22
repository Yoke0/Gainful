package com.yoke.gainful.server.routes

import com.yoke.gainful.api.AUTH_LOGIN
import com.yoke.gainful.api.AUTH_REFRESH
import com.yoke.gainful.api.AUTH_REGISTER
import com.yoke.gainful.api.USERS_SESSIONS
import com.yoke.gainful.server.TEST_TOKEN_CONFIG
import com.yoke.gainful.server.config.UploadConfig
import com.yoke.gainful.server.db.LoginAttempts
import com.yoke.gainful.server.db.Transactions
import com.yoke.gainful.server.db.UserSessions
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.plugins.REQUEST_ID_HEADER
import com.yoke.gainful.server.plugins.RoutingConfig
import com.yoke.gainful.server.plugins.configureRequestId
import com.yoke.gainful.server.plugins.configureRouting
import com.yoke.gainful.server.plugins.configureSecurity
import com.yoke.gainful.server.plugins.configureStatusPages
import com.yoke.gainful.server.security.token.JwtTokenService
import com.yoke.gainful.server.security.token.TokenService
import com.yoke.gainful.server.service.AuthService
import com.yoke.gainful.server.service.AvatarService
import com.yoke.gainful.server.service.LoginAttemptService
import com.yoke.gainful.server.service.SessionService
import com.yoke.gainful.server.service.TransactionService
import com.yoke.gainful.server.service.UserService
import com.yoke.gainful.server.testRoutingConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.testApplication
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeStringUtf8
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.uuid.Uuid

class AuthRoutesTest {
    private lateinit var database: Database
    private var now: Instant = Instant.parse("2026-01-01T00:00:00Z")

    @BeforeTest
    fun setup() {
        now = Instant.parse("2026-01-01T00:00:00Z")
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, Transactions, UserSessions, LoginAttempts)
        }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(Users, Transactions, UserSessions, LoginAttempts)
        }
    }

    private fun Application.testModule(routingConfig: RoutingConfig = testRoutingConfig()) {
        val sessionService = SessionService(TEST_TOKEN_CONFIG)

        install(ContentNegotiation) { json() }
        configureRequestId()
        configureStatusPages(TEST_TOKEN_CONFIG.realm)
        install(Koin) {
            modules(
                module {
                    single { UploadConfig("test-uploads", 2 * 1024 * 1024) }
                    single<TokenService> { JwtTokenService() }
                    single { TEST_TOKEN_CONFIG }
                    single { LoginAttemptService(routingConfig.rateLimit.login) { now } }
                    single { AuthService(get(), get(), get(), get()) }
                    single { UserService() }
                    single { sessionService }
                    single { TransactionService() }
                    single { AvatarService(get()) }
                },
            )
        }
        configureSecurity(TEST_TOKEN_CONFIG)
        configureRouting(routingConfig)
    }

    @Test
    fun `POST register creates user`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(AUTH_REGISTER) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","email":"test@test.com","password":"123456"}""")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("userId"))
        }

    @Test
    fun `POST register with duplicate username returns 409`() =
        testApplication {
            application { testModule() }

            client.post(AUTH_REGISTER) {
                contentType(ContentType.Application.Json)
                setBody("""{"username":"testuser","email":"test@test.com","password":"123456"}""")
            }

            val response =
                client.post(AUTH_REGISTER) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","email":"other@test.com","password":"123456"}""")
                }

            assertEquals(HttpStatusCode.Conflict, response.status)
        }

    @Test
    fun `POST login with valid credentials returns token`() =
        testApplication {
            application { testModule() }

            client.post(AUTH_REGISTER) {
                contentType(ContentType.Application.Json)
                setBody("""{"username":"testuser","email":"test@test.com","password":"123456"}""")
            }

            val response =
                client.post(AUTH_LOGIN) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","password":"123456"}""")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("accessToken"))
        }

    @Test
    fun `POST login with wrong password returns 401`() =
        testApplication {
            application { testModule() }

            client.post(AUTH_REGISTER) {
                contentType(ContentType.Application.Json)
                setBody("""{"username":"testuser","email":"test@test.com","password":"123456"}""")
            }

            val response =
                client.post(AUTH_LOGIN) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","password":"wrong"}""")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `POST refresh rotates tokens and rejects old token reuse`() =
        testApplication {
            application { testModule() }

            val registerResponse =
                client.post(AUTH_REGISTER) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","email":"test@test.com","password":"123456"}""")
                }
            val refreshToken =
                Json.parseToJsonElement(registerResponse.bodyAsText())
                    .jsonObject["refreshToken"]!!
                    .jsonPrimitive
                    .content

            val refreshResponse =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"$refreshToken"}""")
                }

            assertEquals(HttpStatusCode.OK, refreshResponse.status)
            val body = Json.parseToJsonElement(refreshResponse.bodyAsText()).jsonObject
            val newRefreshToken = body["refreshToken"]!!.jsonPrimitive.content
            assertTrue(newRefreshToken != refreshToken)

            val reuseResponse =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"$refreshToken"}""")
                }
            assertEquals(HttpStatusCode.Unauthorized, reuseResponse.status)

            val revokedResponse =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"$newRefreshToken"}""")
                }
            assertEquals(HttpStatusCode.Unauthorized, revokedResponse.status)
        }

    @Test
    fun `POST refresh with access token returns 401`() =
        testApplication {
            application { testModule() }

            val registerResponse =
                client.post(AUTH_REGISTER) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","email":"test@test.com","password":"123456"}""")
                }
            val accessToken =
                Json.parseToJsonElement(registerResponse.bodyAsText())
                    .jsonObject["accessToken"]!!
                    .jsonPrimitive
                    .content

            val response =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"$accessToken"}""")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `POST refresh after logout returns 401`() =
        testApplication {
            application { testModule() }

            val registerResponse =
                client.post(AUTH_REGISTER) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"testuser","email":"test@test.com","password":"123456"}""")
                }
            val body = Json.parseToJsonElement(registerResponse.bodyAsText()).jsonObject
            val accessToken = body["accessToken"]!!.jsonPrimitive.content
            val refreshToken = body["refreshToken"]!!.jsonPrimitive.content

            val logoutResponse =
                client.delete(USERS_SESSIONS) {
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                }
            assertEquals(HttpStatusCode.OK, logoutResponse.status)

            val refreshResponse =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"$refreshToken"}""")
                }
            assertEquals(HttpStatusCode.Unauthorized, refreshResponse.status)
        }

    @Test
    fun `login locks after five failures and unlocks after lock expiry`() =
        testApplication {
            application { testModule() }
            client.registerUser("testuser")

            repeat(5) {
                val response = client.login("TestUser", "wrong")
                assertEquals(HttpStatusCode.Unauthorized, response.status)
            }

            val locked = client.login("testuser", "123456")
            assertEquals(HttpStatusCode.TooManyRequests, locked.status)
            assertEquals("900", locked.headers[HttpHeaders.RetryAfter])
            val error = locked.apiError()
            assertEquals("RATE_LIMITED", error["code"]?.jsonPrimitive?.content)
            assertEquals(locked.headers[REQUEST_ID_HEADER], error["requestId"]?.jsonPrimitive?.content)
            assertEquals(1, sessionCount())
            assertEquals(5, accountFailureCount())

            now = now.plus(15.minutes)

            val unlocked = client.login("testuser", "123456")
            assertEquals(HttpStatusCode.OK, unlocked.status)
            assertEquals(0, accountFailureCount())
            assertEquals(2, sessionCount())
        }

    @Test
    fun `successful login resets account failure count`() =
        testApplication {
            application { testModule() }
            client.registerUser("testuser")

            repeat(4) {
                assertEquals(HttpStatusCode.Unauthorized, client.login("testuser", "wrong").status)
            }
            assertEquals(HttpStatusCode.OK, client.login("testuser", "123456").status)
            repeat(4) {
                assertEquals(HttpStatusCode.Unauthorized, client.login("testuser", "wrong").status)
            }
            assertEquals(HttpStatusCode.OK, client.login("testuser", "123456").status)
        }

    @Test
    fun `login IP total blocks all accounts and successful login does not reset it`() =
        testApplication {
            application { testModule() }
            client.registerUser("testuser")

            repeat(29) { index ->
                assertEquals(HttpStatusCode.Unauthorized, client.login("missing$index", "wrong").status)
            }
            assertEquals(HttpStatusCode.OK, client.login("testuser", "123456").status)
            assertEquals(HttpStatusCode.Unauthorized, client.login("another", "wrong").status)

            val locked = client.login("testuser", "123456")
            assertEquals(HttpStatusCode.TooManyRequests, locked.status)
            assertEquals("900", locked.headers[HttpHeaders.RetryAfter])
            assertEquals("RATE_LIMITED", locked.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `register is rate limited per IP`() =
        testApplication {
            application { testModule() }

            repeat(3) { index ->
                assertEquals(HttpStatusCode.OK, client.registerUser("user$index").status)
            }
            val limited = client.registerUser("user3")

            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
            assertEquals("RATE_LIMITED", limited.apiError()["code"]?.jsonPrimitive?.content)
            val retryAfter = limited.headers[HttpHeaders.RetryAfter]?.toLongOrNull()
            assertNotNull(retryAfter)
            assertTrue(retryAfter > 0)
        }

    @Test
    fun `refresh is rate limited per IP`() =
        testApplication {
            application { testModule() }

            repeat(30) {
                val response =
                    client.post(AUTH_REFRESH) {
                        contentType(ContentType.Application.Json)
                        setBody("""{"refreshToken":"invalid"}""")
                    }
                assertEquals(HttpStatusCode.Unauthorized, response.status)
            }
            val limited =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody("""{"refreshToken":"invalid"}""")
                }

            assertEquals(HttpStatusCode.TooManyRequests, limited.status)
            assertEquals("RATE_LIMITED", limited.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `JSON body over limit returns payload too large`() =
        testApplication {
            application { testModule() }
            val body = """{"username":"testuser","password":"${"a".repeat(256 * 1024)}"}"""

            val response =
                client.post(AUTH_LOGIN) {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }

            assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
            assertEquals("PAYLOAD_TOO_LARGE", response.apiError()["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `chunked JSON body over limit returns payload too large`() =
        testApplication {
            application { testModule() }
            val body = """{"username":"testuser","password":"${"a".repeat(256 * 1024)}"}"""

            val response =
                client.post(AUTH_LOGIN) {
                    contentType(ContentType.Application.Json)
                    setBody(
                        object : OutgoingContent.WriteChannelContent() {
                            override suspend fun writeTo(channel: ByteWriteChannel) {
                                channel.writeStringUtf8(body)
                            }
                        },
                    )
                }

            assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
            assertEquals("PAYLOAD_TOO_LARGE", response.apiError()["code"]?.jsonPrimitive?.content)
        }

    private suspend fun HttpClient.registerUser(
        username: String,
        password: String = "123456",
    ): HttpResponse =
        post(AUTH_REGISTER) {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"$username","email":"$username@test.com","password":"$password"}""")
        }

    private suspend fun HttpClient.login(username: String, password: String): HttpResponse =
        post(AUTH_LOGIN) {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"$username","password":"$password"}""")
        }

    private suspend fun HttpResponse.apiError(): JsonObject =
        Json.parseToJsonElement(bodyAsText()).jsonObject

    private fun sessionCount(): Int =
        transaction(database) {
            UserSessions.selectAll().toList().size
        }

    private fun accountFailureCount(): Int =
        transaction(database) {
            LoginAttempts.selectAll()
                .where { LoginAttempts.scope eq "login_account" }
                .toList()
                .sumOf { it[LoginAttempts.failureCount] }
        }
}
