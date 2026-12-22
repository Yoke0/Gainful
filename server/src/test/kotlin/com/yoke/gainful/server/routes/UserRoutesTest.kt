package com.yoke.gainful.server.routes

import com.yoke.gainful.api.USERS_AVATAR
import com.yoke.gainful.api.USERS_ME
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
import com.yoke.gainful.server.security.token.TokenClaim
import com.yoke.gainful.server.security.token.TokenConfig
import com.yoke.gainful.server.security.token.TokenService
import com.yoke.gainful.server.service.AuthService
import com.yoke.gainful.server.service.AvatarService
import com.yoke.gainful.server.service.LoginAttemptService
import com.yoke.gainful.server.service.SessionService
import com.yoke.gainful.server.service.TransactionService
import com.yoke.gainful.server.service.UserService
import com.yoke.gainful.server.testRoutingConfig
import com.yoke.gainful.server.util.PasswordUtils
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.testApplication
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid

class UserRoutesTest {
    private lateinit var database: Database
    private lateinit var tokenService: TokenService
    private lateinit var tokenConfig: TokenConfig
    private lateinit var testUserId: Uuid
    private lateinit var testSessionId: Uuid
    private lateinit var testToken: String

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, Transactions, UserSessions, LoginAttempts)
        }

        tokenConfig = TEST_TOKEN_CONFIG
        tokenService = JwtTokenService()

        testUserId = Uuid.random()
        testSessionId = Uuid.random()

        transaction(database) {
            Users.insert {
                it[id] = testUserId
                it[username] = "testuser"
                it[email] = "test@test.com"
                it[passwordHash] = PasswordUtils.hashPassword("123456")
            }
            UserSessions.insert {
                it[id] = testSessionId
                it[userId] = testUserId
                it[expiresAt] = Clock.System.now().plus(1.days).toLocalDateTime(TimeZone.UTC)
            }
        }

        testToken = generateAccessToken()
    }

    private fun generateAccessToken(
        subject: String = testUserId.toString(),
        sessionId: String = testSessionId.toString(),
        username: String = "testuser",
        type: String? = "access",
        sessionIdClaim: String = "sid",
    ): String {
        val claims =
            mutableListOf(
                TokenClaim("sub", subject),
                TokenClaim(sessionIdClaim, sessionId),
                TokenClaim("username", username),
            )
        if (type != null) claims += TokenClaim("type", type)
        return tokenService.generateAccessToken(tokenConfig, claims)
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
                    single { LoginAttemptService(routingConfig.rateLimit.login) }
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
    fun `GET users me returns user info`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("testuser"))
            assertTrue(body.contains("test@test.com"))
        }

    @Test
    fun `GET users me without token returns 401`() =
        testApplication {
            application { testModule() }

            val response = client.get(USERS_ME)
            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `PUT users me updates profile`() =
        testApplication {
            application { testModule() }

            val response =
                client.put(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"nickname":"New Nickname"}""")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("New Nickname"))
        }

    @Test
    fun `GET users sessions returns session list`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_SESSIONS) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("id"))
        }

    @Test
    fun `DELETE users sessions revokes current session`() =
        testApplication {
            application { testModule() }

            val response =
                client.delete(USERS_SESSIONS) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, response.status)
        }

    @Test
    fun `DELETE session with invalid id returns validation error`() =
        testApplication {
            application { testModule() }

            val response =
                client.delete("$USERS_SESSIONS/not-a-uuid") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.BadRequest, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("\"code\":\"VALIDATION_ERROR\""))
            assertTrue(body.contains("\"message\":\"Invalid session id\""))
            assertTrue(body.contains("\"requestId\":\"${response.headers[REQUEST_ID_HEADER]}\""))
        }

    @Test
    fun `GET users me rejects token with legacy sessionId claim`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(sessionIdClaim = "sessionId")}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET users me rejects token without access type`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(type = null)}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET users me rejects refresh type token`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(type = "refresh")}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET users me rejects invalid sid`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(sessionId = "not-a-uuid")}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET users me rejects invalid subject`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer ${generateAccessToken(subject = "not-a-uuid")}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET users me remains valid after session revocation`() =
        testApplication {
            application { testModule() }

            client.delete(USERS_SESSIONS) {
                header(HttpHeaders.Authorization, "Bearer $testToken")
            }

            val response =
                client.get(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, response.status)
        }

    @Test
    fun `GET users me does not require the access token session to exist`() =
        testApplication {
            application { testModule() }

            val response =
                client.get(USERS_ME) {
                    header(
                        HttpHeaders.Authorization,
                        "Bearer ${generateAccessToken(sessionId = Uuid.random().toString())}",
                    )
                }

            assertEquals(HttpStatusCode.OK, response.status)
        }

    @Test
    fun `POST avatar rejects files over the 2MB file limit`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(2 * 1024 * 1024 + 1))
                }

            assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"PAYLOAD_TOO_LARGE\""))
        }

    @Test
    fun `POST avatar rejects multipart bodies over the request body limit`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(USERS_AVATAR) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    setBody(avatarMultipart(2 * 1024 * 1024 + 64 * 1024 + 1))
                }

            assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
            assertTrue(response.bodyAsText().contains("\"code\":\"PAYLOAD_TOO_LARGE\""))
        }

    private fun avatarMultipart(size: Int): MultiPartFormDataContent =
        MultiPartFormDataContent(
            formData {
                append(
                    "file",
                    ByteArray(size),
                    Headers.build {
                        append(HttpHeaders.ContentType, "image/jpeg")
                        append(HttpHeaders.ContentDisposition, "filename=\"avatar.jpg\"")
                    },
                )
            },
        )
}
