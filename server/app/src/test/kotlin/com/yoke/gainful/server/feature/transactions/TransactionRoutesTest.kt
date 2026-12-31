package com.yoke.gainful.server.feature.transactions

import com.yoke.gainful.api.rest.TRANSACTIONS
import com.yoke.gainful.api.rest.TransactionPageResponse
import com.yoke.gainful.api.rest.TransactionResponse
import com.yoke.gainful.server.TEST_PASSWORD_CONFIG
import com.yoke.gainful.server.TEST_PASSWORD_UTILS
import com.yoke.gainful.server.TEST_TOKEN_CONFIG
import com.yoke.gainful.server.app.RoutingConfig
import com.yoke.gainful.server.app.configureRouting
import com.yoke.gainful.server.feature.account.AvatarImageProcessor
import com.yoke.gainful.server.feature.account.AvatarService
import com.yoke.gainful.server.feature.account.SessionService
import com.yoke.gainful.server.feature.account.UserService
import com.yoke.gainful.server.feature.auth.AuthService
import com.yoke.gainful.server.feature.auth.LoginAttemptService
import com.yoke.gainful.server.feature.transactions.TransactionService
import com.yoke.gainful.server.feature.watchlist.WatchlistService
import com.yoke.gainful.server.infra.config.TransactionPaginationConfig
import com.yoke.gainful.server.infra.config.UploadConfig
import com.yoke.gainful.server.infra.config.WebSessionConfig
import com.yoke.gainful.server.infra.database.LoginAttempts
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.REQUEST_ID_HEADER
import com.yoke.gainful.server.infra.http.configureRequestId
import com.yoke.gainful.server.infra.http.configureSecurity
import com.yoke.gainful.server.infra.http.configureStatusPages
import com.yoke.gainful.server.infra.security.token.JwtTokenService
import com.yoke.gainful.server.infra.security.token.TokenClaim
import com.yoke.gainful.server.infra.security.token.TokenConfig
import com.yoke.gainful.server.infra.security.token.TokenService
import com.yoke.gainful.server.infra.storage.FileStorage
import com.yoke.gainful.server.infra.storage.LocalFileStorage
import com.yoke.gainful.server.sync.NoOpSyncEventPublisher
import com.yoke.gainful.server.sync.SyncEventPublisher
import com.yoke.gainful.server.testPasswordHash
import com.yoke.gainful.server.testRoutingConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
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
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class TransactionRoutesTest {
    private lateinit var database: Database
    private lateinit var tokenService: TokenService
    private lateinit var tokenConfig: TokenConfig
    private lateinit var testUserId: Uuid
    private lateinit var otherUserId: Uuid
    private lateinit var testToken: String
    private lateinit var otherToken: String

    private val json = Json { ignoreUnknownKeys = true }

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, Transactions, UserSessions, LoginAttempts)
        }

        tokenConfig = TEST_TOKEN_CONFIG
        tokenService = JwtTokenService()

        testUserId = Uuid.random()
        otherUserId = Uuid.random()
        val testSessionId = Uuid.random()
        val otherSessionId = Uuid.random()

        transaction(database) {
            Users.insert {
                it[id] = testUserId
                it[username] = "testuser"
                it[usernameNormalized] = "testuser"
                it[email] = "test@test.com"
                it[emailNormalized] = "test@test.com"
                it[passwordHash] = testPasswordHash()
            }
            Users.insert {
                it[id] = otherUserId
                it[username] = "otheruser"
                it[usernameNormalized] = "otheruser"
                it[email] = "other@test.com"
                it[emailNormalized] = "other@test.com"
                it[passwordHash] = testPasswordHash()
            }
            UserSessions.insert {
                it[id] = testSessionId
                it[userId] = testUserId
            }
            UserSessions.insert {
                it[id] = otherSessionId
                it[userId] = otherUserId
            }
        }

        testToken = accessToken(testUserId, testSessionId, "testuser")
        otherToken = accessToken(otherUserId, otherSessionId, "otheruser")
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(Users, Transactions, UserSessions, LoginAttempts)
        }
    }

    private fun accessToken(userId: Uuid, sessionId: Uuid, username: String): String =
        tokenService.generateAccessToken(
            tokenConfig,
            listOf(
                TokenClaim("sub", userId.toString()),
                TokenClaim("sid", sessionId.toString()),
                TokenClaim("username", username),
                TokenClaim("type", "access"),
            ),
        )

    private fun Application.testModule(
        pagination: TransactionPaginationConfig = TransactionPaginationConfig(),
        routingConfig: RoutingConfig = testRoutingConfig(),
    ) {
        val sessionService = SessionService(TEST_TOKEN_CONFIG)

        install(ContentNegotiation) { json() }
        configureRequestId()
        configureStatusPages(TEST_TOKEN_CONFIG.realm)
        install(Koin) {
            modules(
                module {
                    single { UploadConfig("test-uploads", 2 * 1024 * 1024) }
                    single<FileStorage> { LocalFileStorage(get<UploadConfig>().dir) }
                    single { AvatarImageProcessor() }
                    single<TokenService> { JwtTokenService() }
                    single { TEST_TOKEN_CONFIG }
                    single { WebSessionConfig() }
                    single { TEST_PASSWORD_CONFIG }
                    single { TEST_PASSWORD_UTILS }
                    single { LoginAttemptService(routingConfig.rateLimit.login) }
                    single { AuthService(get(), get(), get(), get(), get(), get()) }
                    single { UserService() }
                    single { sessionService }
                    single { TransactionService(pagination) }
                    single { WatchlistService() }
                    single { AvatarService(get(), get(), get()) }
                    single<SyncEventPublisher> { NoOpSyncEventPublisher }
                },
            )
        }
        configureSecurity(TEST_TOKEN_CONFIG)
        configureRouting(routingConfig)
    }

    private fun transactionJson(
        id: String = Uuid.random().toString(),
        assetCode: String = "600519",
        assetName: String = "贵州茅台",
        type: Int = 0,
        quantity: Double = 100.0,
        price: Double = 1800.0,
        amount: Double = 180000.0,
        tradeDate: Long = 1736955000000L,
    ): String =
        """{"id":"$id","assetCode":"$assetCode","assetName":"$assetName","type":$type,"quantity":$quantity,"price":$price,"amount":$amount,"tradeDate":$tradeDate}"""

    private suspend fun HttpClient.createTransaction(
        body: String = transactionJson(),
        token: String = testToken,
    ): HttpResponse =
        post(TRANSACTIONS) {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private suspend fun HttpClient.updateTransaction(
        id: String,
        body: String,
        token: String = testToken,
    ): HttpResponse =
        put("$TRANSACTIONS/$id") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private suspend fun HttpClient.listTransactions(
        query: String = "",
        token: String = testToken,
    ): HttpResponse =
        get("$TRANSACTIONS$query") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }

    private suspend fun page(response: HttpResponse): TransactionPageResponse =
        json.decodeFromString(response.bodyAsText())

    private suspend fun transaction(response: HttpResponse): TransactionResponse =
        json.decodeFromString(response.bodyAsText())

    private suspend fun failure(response: HttpResponse) = Json.parseToJsonElement(response.bodyAsText()).jsonObject

    private fun countTransactions(): Long = transaction { Transactions.selectAll().count() }

    @Test
    fun `POST transactions creates record with client supplied id`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            val tradeDate = 1736955000000L

            val response = client.createTransaction(transactionJson(id = id, tradeDate = tradeDate))

            assertEquals(HttpStatusCode.Created, response.status)
            val body = transaction(response)
            assertEquals(id, body.id)
            assertEquals("600519", body.assetCode)
            assertEquals(tradeDate, body.tradeDate)
            assertNull(body.deletedAt)
            assertEquals(1, countTransactions())
        }

    @Test
    fun `POST transactions replays idempotently with 200`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            val body = transactionJson(id = id)

            val first = client.createTransaction(body)
            val second = client.createTransaction(body)

            assertEquals(HttpStatusCode.Created, first.status)
            assertEquals(HttpStatusCode.OK, second.status)
            assertEquals(transaction(first), transaction(second))
            assertEquals(1, countTransactions())
        }

    @Test
    fun `POST transactions rejects same id with different content`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            client.createTransaction(transactionJson(id = id))

            val response = client.createTransaction(transactionJson(id = id, quantity = 200.0))

            assertEquals(HttpStatusCode.Conflict, response.status)
            val body = failure(response)
            assertEquals("CONFLICT", body["code"]?.jsonPrimitive?.content)
            assertEquals("Transaction ID conflict", body["message"]?.jsonPrimitive?.content)
            assertEquals(response.headers[REQUEST_ID_HEADER], body["requestId"]?.jsonPrimitive?.content)
            assertEquals(1, countTransactions())
        }

    @Test
    fun `POST transactions rejects an id owned by another user with generic conflict`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            val body = transactionJson(id = id)
            client.createTransaction(body, token = testToken)

            val response = client.createTransaction(body, token = otherToken)

            assertEquals(HttpStatusCode.Conflict, response.status)
            assertEquals("Transaction ID conflict", failure(response)["message"]?.jsonPrimitive?.content)
            assertEquals(1, countTransactions())
        }

    @Test
    fun `POST transactions rejects invalid or missing id`() =
        testApplication {
            application { testModule() }

            val invalid =
                client.createTransaction(
                    """{"id":"not-a-uuid","assetCode":"600519","type":0,"quantity":100,"price":1800,"amount":180000,"tradeDate":1736955000000}""",
                )
            assertEquals(HttpStatusCode.BadRequest, invalid.status)
            val body = failure(invalid)
            assertEquals("VALIDATION_ERROR", body["code"]?.jsonPrimitive?.content)
            assertEquals("Invalid transaction id", body["message"]?.jsonPrimitive?.content)

            val missing =
                client.createTransaction(
                    """{"assetCode":"600519","type":0,"quantity":100,"price":1800,"amount":180000,"tradeDate":1736955000000}""",
                )
            assertEquals(HttpStatusCode.BadRequest, missing.status)
            assertEquals("BAD_REQUEST", failure(missing)["code"]?.jsonPrimitive?.content)
            assertEquals(0, countTransactions())
        }

    @Test
    fun `POST transactions validates asset code and amount`() =
        testApplication {
            application { testModule() }

            val blankAsset = client.createTransaction(transactionJson(assetCode = " "))
            assertEquals(HttpStatusCode.BadRequest, blankAsset.status)
            assertEquals("VALIDATION_ERROR", failure(blankAsset)["code"]?.jsonPrimitive?.content)

            val nonPositive = client.createTransaction(transactionJson(amount = 0.0))
            assertEquals(HttpStatusCode.BadRequest, nonPositive.status)
            assertEquals("VALIDATION_ERROR", failure(nonPositive)["code"]?.jsonPrimitive?.content)
            assertEquals(0, countTransactions())
        }

    @Test
    fun `POST transactions validates type and numeric fields`() =
        testApplication {
            application { testModule() }
            val invalidBodies =
                listOf(
                    transactionJson(type = 3),
                    transactionJson(type = -1),
                    transactionJson(quantity = 0.0),
                    transactionJson(quantity = -1.0),
                    transactionJson(quantity = 1.5),
                    transactionJson(price = 0.0),
                    transactionJson(price = -1.0),
                    transactionJson(amount = -1.0),
                    transactionJson(type = 2, quantity = 1.0, price = 0.0),
                    transactionJson(type = 2, quantity = 0.0, price = 1.0),
                    transactionJson(assetCode = "a".repeat(21)),
                    transactionJson(assetName = "a".repeat(101)),
                    transactionJson(quantity = 2.0, price = 1.7976931348623157e308),
                )

            invalidBodies.forEach { body ->
                val response = client.createTransaction(body)
                assertEquals(HttpStatusCode.BadRequest, response.status, body)
                assertEquals("VALIDATION_ERROR", failure(response)["code"]?.jsonPrimitive?.content, body)
            }
            assertEquals(0, countTransactions())
        }

    @Test
    fun `POST transactions validates before idempotency resolution`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            client.createTransaction(transactionJson(id = id))

            val response = client.createTransaction(transactionJson(id = id, amount = 0.0))

            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertEquals("VALIDATION_ERROR", failure(response)["code"]?.jsonPrimitive?.content)
            assertEquals(1, countTransactions())
        }

    @Test
    fun `GET transactions omits continuation cursor when all rows fit`() =
        testApplication {
            application { testModule() }
            client.createTransaction(transactionJson(id = Uuid.random().toString()))
            client.createTransaction(transactionJson(id = Uuid.random().toString()))

            val response = client.listTransactions()

            assertEquals(HttpStatusCode.OK, response.status)
            val page = page(response)
            assertEquals(2, page.items.size)
            assertNull(page.nextCursor)
        }

    @Test
    fun `GET transactions paginates with cursor until the last page`() =
        testApplication {
            application { testModule() }
            val ids = (1..3).map { Uuid.random().toString() }
            ids.forEach { client.createTransaction(transactionJson(id = it)) }

            val first = page(client.listTransactions("?limit=2"))
            assertEquals(2, first.items.size)
            assertNotNull(first.nextCursor)

            val second = page(client.listTransactions("?limit=2&cursor=${first.nextCursor}"))
            assertEquals(1, second.items.size)
            assertNull(second.nextCursor)

            assertEquals(ids.toSet(), (first.items + second.items).map { it.id }.toSet())
        }

    @Test
    fun `GET transactions includes soft deleted tombstones`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            client.createTransaction(transactionJson(id = id))
            val deleteResponse =
                client.delete("$TRANSACTIONS/$id") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }
            assertEquals(HttpStatusCode.OK, deleteResponse.status)

            val page = page(client.listTransactions())

            assertEquals(1, page.items.size)
            assertEquals(id, page.items.single().id)
            assertNotNull(page.items.single().deletedAt)
            assertNull(page.nextCursor)
        }

    @Test
    fun `GET transactions rejects invalid cursor and limits`() =
        testApplication {
            application { testModule() }

            val badCursor = client.listTransactions("?cursor=not-a-cursor")
            assertEquals(HttpStatusCode.BadRequest, badCursor.status)
            val badCursorBody = failure(badCursor)
            assertEquals("VALIDATION_ERROR", badCursorBody["code"]?.jsonPrimitive?.content)
            assertEquals("Invalid cursor", badCursorBody["message"]?.jsonPrimitive?.content)

            val nonNumericLimit = client.listTransactions("?limit=abc")
            assertEquals(HttpStatusCode.BadRequest, nonNumericLimit.status)
            assertEquals("VALIDATION_ERROR", failure(nonNumericLimit)["code"]?.jsonPrimitive?.content)

            val zeroLimit = client.listTransactions("?limit=0")
            assertEquals(HttpStatusCode.BadRequest, zeroLimit.status)
            assertEquals("VALIDATION_ERROR", failure(zeroLimit)["code"]?.jsonPrimitive?.content)

            val tooLargeLimit = client.listTransactions("?limit=501")
            assertEquals(HttpStatusCode.BadRequest, tooLargeLimit.status)
            assertEquals(
                "Limit must be between 1 and 500",
                failure(tooLargeLimit)["message"]?.jsonPrimitive?.content,
            )
        }

    @Test
    fun `GET transactions accepts blank cursor and limit as defaults`() =
        testApplication {
            application { testModule() }
            client.createTransaction(transactionJson(id = Uuid.random().toString()))

            val response = client.listTransactions("?cursor=&limit=")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(1, page(response).items.size)
        }

    @Test
    fun `GET transactions uses configured pagination limits`() =
        testApplication {
            application {
                testModule(pagination = TransactionPaginationConfig(defaultPageSize = 2, maxPageSize = 5))
            }
            repeat(3) { client.createTransaction(transactionJson(id = Uuid.random().toString())) }

            val defaultPage = page(client.listTransactions())
            assertEquals(2, defaultPage.items.size)
            assertNotNull(defaultPage.nextCursor)

            val maxPage = page(client.listTransactions("?limit=5"))
            assertEquals(3, maxPage.items.size)
            assertNull(maxPage.nextCursor)

            val overMax = client.listTransactions("?limit=6")
            assertEquals(HttpStatusCode.BadRequest, overMax.status)
            assertEquals(
                "Limit must be between 1 and 5",
                failure(overMax)["message"]?.jsonPrimitive?.content,
            )
        }

    @Test
    fun `GET transactions ignores the removed since parameter`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            client.createTransaction(transactionJson(id = id))

            val response = client.listTransactions("?since=9999999999999")

            assertEquals(HttpStatusCode.OK, response.status)
            val page = page(response)
            assertEquals(listOf(id), page.items.map { it.id })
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
            val body = failure(response)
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
            val body = failure(response)
            assertEquals("VALIDATION_ERROR", body["code"]?.jsonPrimitive?.content)
            assertEquals("Invalid transaction id", body["message"]?.jsonPrimitive?.content)
            assertEquals(response.headers[REQUEST_ID_HEADER], body["requestId"]?.jsonPrimitive?.content)
        }

    @Test
    fun `GET transaction by id returns 404 after soft delete`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            client.createTransaction(transactionJson(id = id))
            client.delete("$TRANSACTIONS/$id") {
                header(HttpHeaders.Authorization, "Bearer $testToken")
            }

            val response =
                client.get("$TRANSACTIONS/$id") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.NotFound, response.status)
        }

    @Test
    fun `PUT transaction updates fields and advances updatedAt`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            val created = transaction(client.createTransaction(transactionJson(id = id)))

            val response =
                client.put("$TRANSACTIONS/$id") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                    contentType(ContentType.Application.Json)
                    setBody("""{"assetName":"New Name","quantity":200.0,"amount":360000.0,"tradeDate":1737041400000}""")
                }

            assertEquals(HttpStatusCode.OK, response.status)
            val updated = transaction(response)
            assertEquals("New Name", updated.assetName)
            assertEquals(200.0, updated.quantity)
            assertEquals(1737041400000L, updated.tradeDate)
            assertTrue(updated.updatedAt > created.updatedAt)
            assertEquals(created.createdAt, updated.createdAt)
        }

    @Test
    fun `PUT transaction validates the merged final record`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            val created = transaction(client.createTransaction(transactionJson(id = id)))

            val invalid = client.updateTransaction(id, """{"type":2}""")

            assertEquals(HttpStatusCode.BadRequest, invalid.status)
            assertEquals("VALIDATION_ERROR", failure(invalid)["code"]?.jsonPrimitive?.content)
            val unchanged =
                transaction(
                    client.get("$TRANSACTIONS/$id") {
                        header(HttpHeaders.Authorization, "Bearer $testToken")
                    },
                )
            assertEquals(created.type, unchanged.type)
            assertEquals(created.quantity, unchanged.quantity)
            assertEquals(created.price, unchanged.price)
            assertEquals(created.updatedAt, unchanged.updatedAt)

            val valid =
                client.updateTransaction(
                    id,
                    """{"type":2,"quantity":0.0,"price":0.0,"amount":100.0}""",
                )

            assertEquals(HttpStatusCode.OK, valid.status)
            val updated = transaction(valid)
            assertEquals(2, updated.type)
            assertEquals(0.0, updated.quantity)
            assertEquals(0.0, updated.price)
            assertEquals(100.0, updated.amount)
            assertTrue(updated.updatedAt > created.updatedAt)
        }

    @Test
    fun `PUT transaction rejects invalid field values`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            client.createTransaction(transactionJson(id = id))

            val invalidBodies =
                listOf(
                    """{"quantity":1.5}""",
                    """{"price":0.0}""",
                    """{"amount":0.0}""",
                    """{"assetCode":"${"a".repeat(21)}"}""",
                    """{"assetName":"${"a".repeat(101)}"}""",
                )

            invalidBodies.forEach { body ->
                val response = client.updateTransaction(id, body)
                assertEquals(HttpStatusCode.BadRequest, response.status, body)
                assertEquals("VALIDATION_ERROR", failure(response)["code"]?.jsonPrimitive?.content, body)
            }
        }

    @Test
    fun `PUT transaction rejects missing foreign and deleted records`() =
        testApplication {
            application { testModule() }
            val deletedId = Uuid.random().toString()
            client.createTransaction(transactionJson(id = deletedId))
            client.delete("$TRANSACTIONS/$deletedId") {
                header(HttpHeaders.Authorization, "Bearer $testToken")
            }

            val foreignId = Uuid.random().toString()
            client.createTransaction(transactionJson(id = foreignId), token = otherToken)

            listOf(Uuid.random().toString(), deletedId, foreignId).forEach { id ->
                val response =
                    client.put("$TRANSACTIONS/$id") {
                        header(HttpHeaders.Authorization, "Bearer $testToken")
                        contentType(ContentType.Application.Json)
                        setBody("""{"quantity":1.0}""")
                    }
                assertEquals(HttpStatusCode.NotFound, response.status, "id=$id")
                assertEquals("NOT_FOUND", failure(response)["code"]?.jsonPrimitive?.content)
            }
        }

    @Test
    fun `DELETE transactions is idempotent and rejects missing or foreign records`() =
        testApplication {
            application { testModule() }
            val id = Uuid.random().toString()
            client.createTransaction(transactionJson(id = id))

            val firstDelete =
                client.delete("$TRANSACTIONS/$id") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }
            val secondDelete =
                client.delete("$TRANSACTIONS/$id") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }

            assertEquals(HttpStatusCode.OK, firstDelete.status)
            assertEquals(HttpStatusCode.OK, secondDelete.status)

            val missing =
                client.delete("$TRANSACTIONS/${Uuid.random()}") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }
            assertEquals(HttpStatusCode.NotFound, missing.status)

            val foreignId = Uuid.random().toString()
            client.createTransaction(transactionJson(id = foreignId), token = otherToken)
            val foreign =
                client.delete("$TRANSACTIONS/$foreignId") {
                    header(HttpHeaders.Authorization, "Bearer $testToken")
                }
            assertEquals(HttpStatusCode.NotFound, foreign.status)
            val foreignPage = page(client.listTransactions(token = otherToken))
            assertEquals(listOf(foreignId), foreignPage.items.map { it.id })
            assertNull(foreignPage.items.single().deletedAt)
        }
}
