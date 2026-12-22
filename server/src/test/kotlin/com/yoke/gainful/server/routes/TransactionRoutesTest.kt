package com.yoke.gainful.server.routes

import com.yoke.gainful.api.TRANSACTIONS
import com.yoke.gainful.server.TEST_PASSWORD_CONFIG
import com.yoke.gainful.server.TEST_PASSWORD_UTILS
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
import com.yoke.gainful.server.testPasswordHash
import com.yoke.gainful.server.testRoutingConfig
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
import kotlin.uuid.Uuid

class TransactionRoutesTest {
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
                it[usernameNormalized] = "testuser"
                it[email] = "test@test.com"
                it[emailNormalized] = "test@test.com"
                it[passwordHash] = testPasswordHash()
            }
            UserSessions.insert {
                it[id] = testSessionId
                it[userId] = testUserId
            }
        }

        testToken =
            tokenService.generateAccessToken(
                tokenConfig,
                listOf(
                    TokenClaim("sub", testUserId.toString()),
                    TokenClaim("sid", testSessionId.toString()),
                    TokenClaim("username", "testuser"),
                    TokenClaim("type", "access"),
                ),
            )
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
                    single { TEST_PASSWORD_CONFIG }
                    single { TEST_PASSWORD_UTILS }
                    single { LoginAttemptService(routingConfig.rateLimit.login) }
                    single { AuthService(get(), get(), get(), get(), get(), get()) }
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
    fun `POST transactions creates record`() =
        testApplication {
            application { testModule() }

            val response =
                client.post(TRANSACTIONS) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody(
                        """{"assetCode":"600519","assetName":"贵州茅台","type":0,"quantity":100,"price":1800.0,"amount":180000.0,"tradeDate":1736955000000}""",
                    )
                }

            assertEquals(HttpStatusCode.Created, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("600519"))
        }

    @Test
    fun `GET transactions returns list`() =
        testApplication {
            application { testModule() }

            client.post(TRANSACTIONS) {
                header(HttpHeaders.Authorization, "Bearer $testToken")
                contentType(ContentType.Application.Json)
                setBody(
                    """{"assetCode":"600519","type":0,"quantity":100,"price":1800.0,"amount":180000.0,"tradeDate":1736955000000}""",
                )
            }

            val response =
                client.get(TRANSACTIONS) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("600519"))
        }

    @Test
    fun `GET transactions without token returns 401`() =
        testApplication {
            application { testModule() }

            val response = client.get(TRANSACTIONS)
            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET missing transaction returns unified not found error`() =
        testApplication {
            application { testModule() }

            val response =
                client.get("$TRANSACTIONS/${Uuid.random()}") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.NotFound, response.status)
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            assertEquals("NOT_FOUND", body["code"]?.jsonPrimitive?.content)
            assertEquals("Transaction not found", body["message"]?.jsonPrimitive?.content)
            assertEquals(response.headers[REQUEST_ID_HEADER], body["requestId"]?.jsonPrimitive?.content)
        }

    @Test
    fun `GET transaction with invalid id returns validation error`() =
        testApplication {
            application { testModule() }

            val response =
                client.get("$TRANSACTIONS/not-a-uuid") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.BadRequest, response.status)
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            assertEquals("VALIDATION_ERROR", body["code"]?.jsonPrimitive?.content)
            assertEquals("Invalid transaction id", body["message"]?.jsonPrimitive?.content)
            assertEquals(response.headers[REQUEST_ID_HEADER], body["requestId"]?.jsonPrimitive?.content)
        }

    @Test
    fun `DELETE transactions removes record`() =
        testApplication {
            application { testModule() }

            val createResponse =
                client.post(TRANSACTIONS) {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody(
                        """{"assetCode":"600519","type":0,"quantity":100,"price":1800.0,"amount":180000.0,"tradeDate":1736955000000}""",
                    )
                }

            val id =
                Json.parseToJsonElement(createResponse.bodyAsText())
                    .jsonObject["id"]!!.jsonPrimitive.content

            val deleteResponse =
                client.delete("$TRANSACTIONS/$id") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, deleteResponse.status)
        }
}
