package com.yoke.gainful.server.app

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.yoke.gainful.api.push.v1.PushCloseCodes
import com.yoke.gainful.api.push.v1.PushEventTypes
import com.yoke.gainful.api.push.v1.PushProtocol
import com.yoke.gainful.api.push.v1.ServerMessage
import com.yoke.gainful.api.rest.ApiPaths
import com.yoke.gainful.api.rest.TRANSACTIONS
import com.yoke.gainful.api.rest.USERS_ME
import com.yoke.gainful.api.rest.WATCHLIST
import com.yoke.gainful.server.TEST_TOKEN_CONFIG
import com.yoke.gainful.server.feature.auth.WEB_ACCESS_COOKIE
import com.yoke.gainful.server.infra.config.CorsConfig
import com.yoke.gainful.server.infra.config.WebSessionConfig
import com.yoke.gainful.server.infra.database.SyncOutbox
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.UserWatchlists
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.WEB_COOKIE_AUTH
import com.yoke.gainful.server.infra.security.token.JwtTokenService
import com.yoke.gainful.server.infra.security.token.TokenClaim
import com.yoke.gainful.server.installTestServer
import com.yoke.gainful.server.testPasswordHash
import com.yoke.gainful.server.testRoutingConfig
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.auth.authenticate
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.util.Date
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

class SyncRoutesTest {
    private lateinit var database: Database
    private lateinit var userId: Uuid
    private lateinit var sessionA: Uuid
    private lateinit var sessionB: Uuid
    private lateinit var tokenA: String
    private lateinit var tokenB: String

    @BeforeTest
    fun setup() {
        database =
            Database.connect(
                "jdbc:h2:mem:sync_routes_${Uuid.random()};DB_CLOSE_DELAY=-1",
                driver = "org.h2.Driver",
            )
        transaction(database) {
            SchemaUtils.create(Users, UserSessions, Transactions, UserWatchlists, SyncOutbox)
        }
        userId = Uuid.random()
        sessionA = Uuid.random()
        sessionB = Uuid.random()
        val expiresAt = Clock.System.now().plus(1.days).toLocalDateTimeUtc()
        val ownerId = userId
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "sync-user"
                it[usernameNormalized] = "sync-user"
                it[email] = "sync@test.com"
                it[emailNormalized] = "sync@test.com"
                it[passwordHash] = testPasswordHash()
            }
            UserSessions.insert {
                it[id] = sessionA
                it[UserSessions.userId] = ownerId
                it[UserSessions.expiresAt] = expiresAt
                it[UserSessions.isRevoked] = false
            }
            UserSessions.insert {
                it[id] = sessionB
                it[UserSessions.userId] = ownerId
                it[UserSessions.expiresAt] = expiresAt
                it[UserSessions.isRevoked] = false
            }
        }
        tokenA = accessToken(sessionA)
        tokenB = accessToken(sessionB)
    }

    @Test
    fun `transaction event reaches other sessions but not the origin session`() =
        testApplication {
            application {
                installTestServer(routingConfig = testRoutingConfig(syncPushEnabled = true))
            }
            val wsClient = createClient { install(WebSockets) }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val connectedA = CompletableDeferred<Unit>()
            val connectedB = CompletableDeferred<Unit>()
            val receivedA = CompletableDeferred<ServerMessage>()
            val receivedB = CompletableDeferred<ServerMessage>()

            val jobA =
                scope.launch {
                    wsClient.webSocket(
                        urlString = PushProtocol.EVENTS_PATH,
                        request = { syncHeaders(tokenA) },
                    ) {
                        connectedA.complete(Unit)
                        for (frame in incoming) {
                            if (frame is Frame.Binary) {
                                val message = ServerMessage.ADAPTER.decode(frame.data)
                                if (message.heartbeat == null) {
                                    receivedA.complete(message)
                                }
                            }
                        }
                    }
                }
            val jobB =
                scope.launch {
                    wsClient.webSocket(
                        urlString = PushProtocol.EVENTS_PATH,
                        request = { syncHeaders(tokenB) },
                    ) {
                        connectedB.complete(Unit)
                        for (frame in incoming) {
                            if (frame is Frame.Binary) {
                                val message = ServerMessage.ADAPTER.decode(frame.data)
                                if (message.heartbeat == null) {
                                    receivedB.complete(message)
                                }
                            }
                        }
                    }
                }

            withTimeout(5.seconds) { connectedA.await() }
            withTimeout(5.seconds) { connectedB.await() }

            val response =
                client.post(TRANSACTIONS) {
                    header(HttpHeaders.Authorization, "Bearer $tokenA")
                    contentType(ContentType.Application.Json)
                    setBody(
                        """
                        {"id":"${Uuid.random()}","assetCode":"600519","assetName":"Moutai","type":0,
                        "quantity":100.0,"price":1800.0,"amount":180000.0,
                        "tradeDate":${Clock.System.now().toEpochMilliseconds()}}
                        """.trimIndent(),
                    )
                }
            assertEquals(HttpStatusCode.Created, response.status)

            val message = withTimeout(5.seconds) { receivedB.await() }
            assertEquals(PushEventTypes.TRANSACTION_CHANGED, message.type)
            assertEquals(sessionA.toString(), message.origin_session_id)
            assertNull(withTimeoutOrNull(300.milliseconds) { receivedA.await() })

            jobA.cancel()
            jobB.cancel()
            scope.cancel()
            wsClient.close()
        }

    @Test
    fun `profile event reaches other sessions but not the origin session`() =
        testApplication {
            application {
                installTestServer(routingConfig = testRoutingConfig(syncPushEnabled = true))
            }
            val wsClient = createClient { install(WebSockets) }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val connectedA = CompletableDeferred<Unit>()
            val connectedB = CompletableDeferred<Unit>()
            val receivedA = CompletableDeferred<ServerMessage>()
            val receivedB = CompletableDeferred<ServerMessage>()

            val jobA =
                scope.launch {
                    wsClient.webSocket(
                        urlString = PushProtocol.EVENTS_PATH,
                        request = { syncHeaders(tokenA) },
                    ) {
                        connectedA.complete(Unit)
                        for (frame in incoming) {
                            if (frame is Frame.Binary) {
                                val message = ServerMessage.ADAPTER.decode(frame.data)
                                if (message.heartbeat == null) {
                                    receivedA.complete(message)
                                }
                            }
                        }
                    }
                }
            val jobB =
                scope.launch {
                    wsClient.webSocket(
                        urlString = PushProtocol.EVENTS_PATH,
                        request = { syncHeaders(tokenB) },
                    ) {
                        connectedB.complete(Unit)
                        for (frame in incoming) {
                            if (frame is Frame.Binary) {
                                val message = ServerMessage.ADAPTER.decode(frame.data)
                                if (message.heartbeat == null) {
                                    receivedB.complete(message)
                                }
                            }
                        }
                    }
                }

            withTimeout(5.seconds) { connectedA.await() }
            withTimeout(5.seconds) { connectedB.await() }

            val response =
                client.put(USERS_ME) {
                    header(HttpHeaders.Authorization, "Bearer $tokenA")
                    contentType(ContentType.Application.Json)
                    setBody("""{"nickname":"Sync User"}""")
                }
            assertEquals(HttpStatusCode.OK, response.status)

            val message = withTimeout(5.seconds) { receivedB.await() }
            assertEquals(PushEventTypes.PROFILE_CHANGED, message.type)
            assertEquals("profile", message.subject)
            assertEquals(sessionA.toString(), message.origin_session_id)
            assertNotNull(message.profile_changed)
            assertNull(withTimeoutOrNull(300.milliseconds) { receivedA.await() })

            jobA.cancel()
            jobB.cancel()
            scope.cancel()
            wsClient.close()
        }

    @Test
    fun `revoked session is closed with 4401`() =
        testApplication {
            application {
                installTestServer(routingConfig = testRoutingConfig(syncPushEnabled = true))
            }
            val wsClient = createClient { install(WebSockets) }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val connected = CompletableDeferred<Unit>()
            val closed = CompletableDeferred<CloseReason?>()
            val revokedMessage = CompletableDeferred<ServerMessage>()

            val job =
                scope.launch {
                    wsClient.webSocket(
                        urlString = PushProtocol.EVENTS_PATH,
                        request = { syncHeaders(tokenB) },
                    ) {
                        connected.complete(Unit)
                        for (frame in incoming) {
                            if (frame is Frame.Binary) {
                                val message = ServerMessage.ADAPTER.decode(frame.data)
                                if (message.session_revoked != null) {
                                    revokedMessage.complete(message)
                                }
                            }
                        }
                        closed.complete(closeReason.await())
                    }
                }
            withTimeout(5.seconds) { connected.await() }

            val response =
                client.delete(ApiPaths.session(sessionB.toString())) {
                    header(HttpHeaders.Authorization, "Bearer $tokenA")
                }
            assertEquals(HttpStatusCode.OK, response.status)

            val reason = withTimeout(5.seconds) { closed.await() }
            assertEquals(PushCloseCodes.SESSION_INVALID.toShort(), reason?.code)
            val revoked = withTimeout(5.seconds) { revokedMessage.await() }
            assertEquals(sessionB.toString(), revoked.session_revoked?.session_id)

            job.cancel()
            scope.cancel()
            wsClient.close()
        }

    @Test
    fun `expired access token is rejected by the push auth chain`() =
        testApplication {
            application {
                installTestServer(routingConfig = testRoutingConfig(syncPushEnabled = true))
                routing {
                    authenticate("auth-jwt", WEB_COOKIE_AUTH) {
                        get("/test-auth") { call.respondText("ok") }
                    }
                }
            }
            val response =
                client.get("/test-auth") {
                    header(HttpHeaders.Authorization, "Bearer ${expiredAccessToken(sessionA)}")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
            assertNotNull(response.headers[HttpHeaders.WWWAuthenticate])
        }

    @Test
    fun `web cookie authenticates websocket with matching origin`() =
        testApplication {
            application {
                installTestServer(
                    routingConfig = testRoutingConfig(syncPushEnabled = true),
                    webSession = WebSessionConfig(publicOrigin = "http://localhost"),
                )
            }
            val wsClient = createClient { install(WebSockets) }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val connected = CompletableDeferred<Unit>()
            val job =
                scope.launch {
                    wsClient.webSocket(
                        urlString = PushProtocol.EVENTS_PATH,
                        request = {
                            header(HttpHeaders.Cookie, "$WEB_ACCESS_COOKIE=$tokenA")
                            header(HttpHeaders.Origin, "http://localhost")
                            header("Sec-WebSocket-Protocol", PushProtocol.SUBPROTOCOL)
                        },
                    ) {
                        connected.complete(Unit)
                    }
                }

            withTimeout(5.seconds) { connected.await() }
            job.cancel()
            scope.cancel()
            wsClient.close()
        }

    @Test
    fun `web cookie with mismatched origin is rejected by the push auth chain`() =
        testApplication {
            application {
                installTestServer(
                    routingConfig =
                        testRoutingConfig(
                            cors = CorsConfig(listOf("http://evil.example")),
                            syncPushEnabled = true,
                        ),
                    webSession = WebSessionConfig(publicOrigin = "http://localhost"),
                )
                routing {
                    authenticate("auth-jwt", WEB_COOKIE_AUTH) {
                        get("/test-auth") { call.respondText("ok") }
                    }
                }
            }
            val response =
                client.get("/test-auth") {
                    header(HttpHeaders.Cookie, "$WEB_ACCESS_COOKIE=$tokenA")
                    header(HttpHeaders.Origin, "http://evil.example")
                }

            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

    @Test
    fun `heartbeat carries the current transaction and watchlist watermarks`() =
        testApplication {
            application {
                installTestServer(routingConfig = testRoutingConfig(syncPushEnabled = true))
            }
            val wsClient = createClient { install(WebSockets) }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

            val transactionResponse =
                client.post(TRANSACTIONS) {
                    header(HttpHeaders.Authorization, "Bearer $tokenA")
                    contentType(ContentType.Application.Json)
                    setBody(
                        """
                        {"id":"${Uuid.random()}","assetCode":"600519","assetName":"Moutai","type":0,
                        "quantity":100.0,"price":1800.0,"amount":180000.0,
                        "tradeDate":${Clock.System.now().toEpochMilliseconds()}}
                        """.trimIndent(),
                    )
                }
            assertEquals(HttpStatusCode.Created, transactionResponse.status)
            val watchlistResponse =
                client.put(WATCHLIST) {
                    header(HttpHeaders.Authorization, "Bearer $tokenA")
                    contentType(ContentType.Application.Json)
                    setBody("""{"baseVersion":0,"items":[{"quoteId":"600519","followedAt":1}]}""")
                }
            assertEquals(HttpStatusCode.OK, watchlistResponse.status)

            val connected = CompletableDeferred<Unit>()
            val heartbeat = CompletableDeferred<ServerMessage>()
            val job =
                scope.launch {
                    wsClient.webSocket(
                        urlString = PushProtocol.EVENTS_PATH,
                        request = { syncHeaders(tokenA) },
                    ) {
                        connected.complete(Unit)
                        for (frame in incoming) {
                            if (frame is Frame.Binary) {
                                val message = ServerMessage.ADAPTER.decode(frame.data)
                                if (message.heartbeat != null) {
                                    heartbeat.complete(message)
                                    break
                                }
                            }
                        }
                    }
                }
            withTimeout(5.seconds) { connected.await() }
            val message = withTimeout(5.seconds) { heartbeat.await() }
            assertNotNull(message.heartbeat?.transaction_cursor)
            assertEquals(1L, message.heartbeat?.watchlist_version)

            job.cancel()
            scope.cancel()
            wsClient.close()
        }

    private fun HttpRequestBuilder.syncHeaders(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
        header("Sec-WebSocket-Protocol", PushProtocol.SUBPROTOCOL)
    }

    private fun accessToken(sessionId: Uuid): String =
        JwtTokenService().generateAccessToken(
            TEST_TOKEN_CONFIG,
            listOf(
                TokenClaim("sub", userId.toString()),
                TokenClaim("sid", sessionId.toString()),
                TokenClaim("username", "sync-user"),
                TokenClaim("type", "access"),
            ),
        )

    private fun expiredAccessToken(sessionId: Uuid): String =
        JWT
            .create()
            .withAudience(TEST_TOKEN_CONFIG.audience)
            .withIssuer(TEST_TOKEN_CONFIG.issuer)
            .withExpiresAt(Date(Clock.System.now().minus(1.minutes).toEpochMilliseconds()))
            .withSubject(userId.toString())
            .withClaim("sid", sessionId.toString())
            .withClaim("username", "sync-user")
            .withClaim("type", "access")
            .sign(Algorithm.HMAC256(TEST_TOKEN_CONFIG.secret))
}

private fun Instant.toLocalDateTimeUtc() = toLocalDateTime(TimeZone.UTC)
