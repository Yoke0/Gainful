package com.yoke.gainful.server.feature.watchlist

import com.yoke.gainful.api.rest.PutWatchlistRequest
import com.yoke.gainful.api.rest.WATCHLIST
import com.yoke.gainful.api.rest.WatchlistItemDto
import com.yoke.gainful.api.rest.WatchlistResponse
import com.yoke.gainful.server.TEST_TOKEN_CONFIG
import com.yoke.gainful.server.infra.database.UserWatchlists
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.security.token.JwtTokenService
import com.yoke.gainful.server.infra.security.token.TokenClaim
import com.yoke.gainful.server.installTestServer
import com.yoke.gainful.server.testPasswordHash
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

class WatchlistRoutesTest {
    private lateinit var database: Database
    private lateinit var userId: Uuid
    private lateinit var token: String
    private val json = Json { ignoreUnknownKeys = true }

    @BeforeTest
    fun setup() {
        database =
            Database.connect(
                "jdbc:h2:mem:watchlist_routes_${Uuid.random()};DB_CLOSE_DELAY=-1",
                driver = "org.h2.Driver",
            )
        transaction(database) {
            SchemaUtils.create(Users, UserWatchlists)
        }
        userId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "watchlist-routes"
                it[usernameNormalized] = "watchlist-routes"
                it[email] = "watchlist-routes@test.com"
                it[emailNormalized] = "watchlist-routes@test.com"
                it[passwordHash] = testPasswordHash()
            }
        }
        token =
            JwtTokenService().generateAccessToken(
                TEST_TOKEN_CONFIG,
                listOf(
                    TokenClaim("sub", userId.toString()),
                    TokenClaim("sid", Uuid.random().toString()),
                    TokenClaim("username", "watchlist-routes"),
                    TokenClaim("type", "access"),
                ),
            )
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(Users, UserWatchlists)
        }
    }

    private fun item(
        quoteId: String = "1.600519",
        followedAt: Long = 1_736_955_000_000L,
    ) = WatchlistItemDto(quoteId = quoteId, followedAt = followedAt)

    private suspend fun HttpClient.getWatchlist(token: String? = this@WatchlistRoutesTest.token): HttpResponse =
        get(WATCHLIST) {
            if (token != null) header(HttpHeaders.Authorization, "Bearer $token")
        }

    private suspend fun HttpClient.putWatchlist(
        request: PutWatchlistRequest,
        token: String? = this@WatchlistRoutesTest.token,
    ): HttpResponse =
        put(WATCHLIST) {
            if (token != null) header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(request))
        }

    @Test
    fun `GET requires authentication`() =
        testApplication {
            application { installTestServer() }

            val response = client.getWatchlist(token = null)

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `GET returns an empty snapshot for a new user`() =
        testApplication {
            application { installTestServer() }

            val response = client.getWatchlist()

            assertEquals(HttpStatusCode.OK, response.status)
            val body = json.decodeFromString<WatchlistResponse>(response.bodyAsText())
            assertEquals(0L, body.version)
            assertEquals(emptyList(), body.items)
            assertEquals(0L, body.updatedAt)
        }

    @Test
    fun `PUT creates and returns the canonical snapshot`() =
        testApplication {
            application { installTestServer() }

            val response =
                client.putWatchlist(
                    PutWatchlistRequest(
                        baseVersion = 0L,
                        items = listOf(item("1.600519"), item("0.000001", 0L)),
                    ),
                )

            assertEquals(HttpStatusCode.OK, response.status)
            val body = json.decodeFromString<WatchlistResponse>(response.bodyAsText())
            assertEquals(1L, body.version)
            assertEquals(listOf("1.600519", "0.000001"), body.items.map { it.quoteId })
            assertEquals(0L, body.items.last().followedAt)
        }

    @Test
    fun `stale version returns conflict`() =
        testApplication {
            application { installTestServer() }
            client.putWatchlist(PutWatchlistRequest(0L, listOf(item())))

            val response =
                client.putWatchlist(PutWatchlistRequest(0L, listOf(item("0.000001"))))

            assertEquals(HttpStatusCode.Conflict, response.status)
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            assertEquals("CONFLICT", body["code"]?.jsonPrimitive?.content)
        }

    @Test
    fun `too many items return validation error`() =
        testApplication {
            application { installTestServer() }

            val response =
                client.putWatchlist(
                    PutWatchlistRequest(0L, (1..101).map { item("q-$it") }),
                )

            assertEquals(HttpStatusCode.BadRequest, response.status)
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            assertEquals("VALIDATION_ERROR", body["code"]?.jsonPrimitive?.content)
        }
}
