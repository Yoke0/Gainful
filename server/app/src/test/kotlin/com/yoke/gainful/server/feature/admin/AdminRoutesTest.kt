package com.yoke.gainful.server.feature.admin

import com.yoke.gainful.server.TEST_TOKEN_CONFIG
import com.yoke.gainful.server.feature.auth.WEB_ACCESS_COOKIE
import com.yoke.gainful.server.infra.database.AdminAuditLogs
import com.yoke.gainful.server.infra.database.EmailOutbox
import com.yoke.gainful.server.infra.database.LoginAttempts
import com.yoke.gainful.server.infra.database.SyncOutbox
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.security.token.JwtTokenService
import com.yoke.gainful.server.infra.security.token.TokenClaim
import com.yoke.gainful.server.infra.security.token.TokenService
import com.yoke.gainful.server.installTestServer
import com.yoke.gainful.server.testPasswordHash
import com.yoke.gainful.server.testRoutingConfig
import io.ktor.client.HttpClient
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
import io.ktor.server.testing.testApplication
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.uuid.Uuid

class AdminRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }
    private var now: Instant = Clock.System.now()
    private lateinit var database: Database
    private lateinit var tokenService: TokenService
    private lateinit var adminId: Uuid
    private lateinit var adminSessionId: Uuid
    private lateinit var otherId: Uuid
    private lateinit var otherSessionId: Uuid
    private lateinit var adminToken: String
    private lateinit var otherToken: String

    @BeforeTest
    fun setup() {
        now = Clock.System.now()
        database = Database.connect("jdbc:h2:mem:admin_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        tokenService = JwtTokenService()
        adminId = Uuid.random()
        adminSessionId = Uuid.random()
        otherId = Uuid.random()
        otherSessionId = Uuid.random()
        transaction(database) {
            SchemaUtils.create(Users, UserSessions, Transactions, EmailOutbox, SyncOutbox, AdminAuditLogs, LoginAttempts)
            insertUser(adminId, "admin", "admin@test.com", verified = true)
            insertUser(otherId, "other", "other@test.com", verified = true)
            insertSession(adminSessionId, adminId, "web", "Chrome 143", "10.24.8.17")
            insertSession(otherSessionId, otherId, "ios", "iPhone 16", "10.24.8.16")
        }
        adminToken = tokenFor(adminId, adminSessionId, "admin")
        otherToken = tokenFor(otherId, otherSessionId, "other")
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(LoginAttempts, AdminAuditLogs, SyncOutbox, EmailOutbox, Transactions, UserSessions, Users)
        }
    }

    private fun insertUser(
        id: Uuid,
        username: String,
        email: String,
        verified: Boolean,
        password: String = "password-1234",
    ) {
        val local = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
        Users.insert {
            it[Users.id] = id
            it[Users.username] = username
            it[usernameNormalized] = username.lowercase()
            it[Users.email] = email
            it[emailNormalized] = email.lowercase()
            it[passwordHash] = testPasswordHash(password)
            it[nickname] = username + "-nick"
            it[createdAt] = local
            it[updatedAt] = local
            it[emailVerifiedAt] = if (verified) local else null
            it[passwordStrength] = "STRONG"
        }
    }

    private fun insertSession(
        id: Uuid,
        userId: Uuid,
        platform: String,
        model: String,
        ip: String,
        expiresInDays: Long = 10,
        revoked: Boolean = false,
    ) {
        val local = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
        UserSessions.insert {
            it[UserSessions.id] = id
            it[UserSessions.userId] = userId
            it[devicePlatform] = platform
            it[deviceModel] = model
            it[deviceOsVersion] = "18.0"
            it[ipAddress] = ip
            it[createdAt] = local
            it[lastActiveAt] = local
            it[expiresAt] = now.plus(expiresInDays.days).toLocalDateTime(TimeZone.UTC)
            it[isRevoked] = revoked
        }
    }

    private fun tokenFor(
        userId: Uuid,
        sessionId: Uuid,
        username: String,
    ): String =
        tokenService.generateAccessToken(
            TEST_TOKEN_CONFIG,
            listOf(
                TokenClaim("sub", userId.toString()),
                TokenClaim("sid", sessionId.toString()),
                TokenClaim("username", username),
                TokenClaim("type", "access"),
            ),
        )

    private fun Application.testModule(
        adminEmails: Set<String> = setOf("admin@test.com"),
        syncPushEnabled: Boolean = false,
    ) {
        installTestServer(
            routingConfig = testRoutingConfig(syncPushEnabled = syncPushEnabled),
            clock = { now },
            adminEmails = adminEmails,
        )
    }

    private suspend fun HttpClient.adminGet(path: String, token: String = "") =
        get(path) {
            if (token.isNotEmpty()) header(HttpHeaders.Authorization, "Bearer $token")
        }

    private suspend fun HttpClient.revokeSession(
        sessionId: Uuid,
        body: String,
        token: String = "",
    ): HttpResponse =
        post("/api/admin/sessions/$sessionId/revoke") {
            if (token.isNotEmpty()) header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private suspend fun HttpClient.revokeAll(
        userId: Uuid,
        body: String,
        token: String = "",
    ): HttpResponse =
        post("/api/admin/users/$userId/sessions/revoke-all") {
            if (token.isNotEmpty()) header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    @Test
    fun `admin endpoints require an allowlisted verified account and active session`() =
        testApplication {
            application { testModule() }

            val unauthorized = client.adminGet("/api/admin/me")
            assertEquals(HttpStatusCode.Unauthorized, unauthorized.status)
            assertTrue(unauthorized.headers[HttpHeaders.CacheControl].orEmpty().contains("no-store"))
            assertEquals(HttpStatusCode.Forbidden, client.adminGet("/api/admin/me", otherToken).status)

            val me = client.adminGet("/api/admin/me", adminToken)
            assertEquals(HttpStatusCode.OK, me.status)
            val body = me.bodyAsText()
            assertTrue(body.contains("adm••••@test.com"))
            assertFalse(body.contains("admin@test.com"))
            assertTrue(body.contains("\"mode\":\"single_allowlist\""))

            val unverifiedId = Uuid.random()
            val unverifiedSession = Uuid.random()
            transaction(database) {
                insertUser(unverifiedId, "pending", "pending@test.com", verified = false)
                insertSession(unverifiedSession, unverifiedId, "web", "Firefox", "10.24.8.20")
            }
            val unverifiedToken = tokenFor(unverifiedId, unverifiedSession, "pending")
            assertEquals(HttpStatusCode.Forbidden, client.adminGet("/api/admin/me", unverifiedToken).status)
        }

    @Test
    fun `empty allowlist and revoked admin session are rejected`() {
        testApplication {
            application { testModule(adminEmails = emptySet()) }
            assertEquals(HttpStatusCode.Forbidden, client.adminGet("/api/admin/me", adminToken).status)
        }

        testApplication {
            application { testModule() }
            transaction(database) {
                UserSessions.update({ UserSessions.id eq adminSessionId }) {
                    it[isRevoked] = true
                }
            }
            assertEquals(HttpStatusCode.Forbidden, client.adminGet("/api/admin/me", adminToken).status)
        }
    }

    @Test
    fun `users list is server paginated, filtered and masked`() =
        testApplication {
            application { testModule() }

            val page = client.adminGet("/api/admin/users?page=1&pageSize=1", adminToken)
            assertEquals(HttpStatusCode.OK, page.status)
            val body = page.bodyAsText()
            assertTrue(body.contains("\"total\":2"))
            assertTrue(body.contains("\"pageSize\":1"))
            assertTrue(body.contains("\"totalPages\":2"))
            assertFalse(body.contains("admin@test.com"))
            assertFalse(body.contains("other@test.com"))
            assertFalse(body.contains("passwordHash"))
            assertFalse(body.contains("password_hash"))

            val search = client.adminGet("/api/admin/users?q=other", adminToken).bodyAsText()
            assertTrue(search.contains("oth••••@test.com"))
            assertTrue(search.contains("\"total\":1"))

            val unverified = client.adminGet("/api/admin/users?verified=unverified", adminToken).bodyAsText()
            assertTrue(unverified.contains("\"total\":0"))

            assertEquals(
                HttpStatusCode.BadRequest,
                client.adminGet("/api/admin/users?pageSize=51", adminToken).status,
            )
            assertEquals(
                HttpStatusCode.BadRequest,
                client.adminGet("/api/admin/users?page=0", adminToken).status,
            )

            val clamped = client.adminGet("/api/admin/users?page=999&pageSize=1", adminToken)
            assertEquals(HttpStatusCode.OK, clamped.status)
            val clampedBody = clamped.bodyAsText()
            assertTrue(clampedBody.contains("\"page\":2"))
            assertTrue(clampedBody.contains("\"totalPages\":2"))
            assertTrue(clampedBody.contains("\"total\":2"))
            assertTrue(clampedBody.contains("\"items\":[{"))

            val maxPage = client.adminGet("/api/admin/users?page=2147483647&pageSize=50", adminToken)
            assertEquals(HttpStatusCode.OK, maxPage.status)
            assertTrue(maxPage.bodyAsText().contains("\"page\":1"))
        }

    @Test
    fun `user detail writes user viewed audit and omits transaction rows`() =
        testApplication {
            application { testModule() }
            val transactionId = Uuid.random()
            transaction(database) {
                val local = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
                Transactions.insert {
                    it[id] = transactionId
                    it[userId] = otherId
                    it[assetCode] = "600519"
                    it[assetName] = "贵州茅台"
                    it[type] = 0
                    it[quantity] = 100.0
                    it[price] = 9876.5432
                    it[amount] = 987654.32
                    it[tradeDate] = local
                    it[createdAt] = local
                    it[updatedAt] = local
                    it[deletedAt] = null
                }
            }

            val response = client.adminGet("/api/admin/users/$otherId", adminToken)
            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("oth••••@test.com"))
            assertTrue(body.contains("iPhone 16"))
            assertTrue(body.contains("10.24.*.*"))
            assertTrue(body.contains("\"transactionCount\":1"))
            assertFalse(body.contains(transactionId.toString()))
            assertFalse(body.contains("987654.32"))
            assertFalse(body.contains("\"amount\""))
            assertFalse(body.contains("other@test.com"))

            transaction(database) {
                val audits = AdminAuditLogs.selectAll().where { AdminAuditLogs.action eq "user.viewed" }.toList()
                assertEquals(1, audits.size)
                assertEquals("user", audits.single()[AdminAuditLogs.targetType])
                assertEquals(otherId.toString(), audits.single()[AdminAuditLogs.targetId])
                assertEquals(adminId, audits.single()[AdminAuditLogs.actorUserId])
            }

            val randomUser = Uuid.random()
            assertEquals(HttpStatusCode.NotFound, client.adminGet("/api/admin/users/$randomUser", adminToken).status)
        }

    @Test
    fun `session revoke requires a reason, writes audit, sync hint and protects current session`() =
        testApplication {
            application { testModule(syncPushEnabled = true) }

            val missingReason = client.revokeSession(otherSessionId, "{}", adminToken)
            assertEquals(HttpStatusCode.BadRequest, missingReason.status)
            transaction(database) {
                val session = UserSessions.selectAll().where { UserSessions.id eq otherSessionId }.single()
                assertFalse(session[UserSessions.isRevoked])
                assertEquals(0, AdminAuditLogs.selectAll().count())
            }

            val current = client.revokeSession(adminSessionId, "{\"reason\":\"test\"}", adminToken)
            assertEquals(HttpStatusCode.Conflict, current.status)

            val ok = client.revokeSession(otherSessionId, "{\"reason\":\"device lost\"}", adminToken)
            assertEquals(HttpStatusCode.NoContent, ok.status)
            assertTrue(ok.headers[HttpHeaders.CacheControl]?.contains("no-store") == true)
            transaction(database) {
                val session = UserSessions.selectAll().where { UserSessions.id eq otherSessionId }.single()
                assertTrue(session[UserSessions.isRevoked])
                val audit = AdminAuditLogs.selectAll().where { AdminAuditLogs.action eq "session.revoked" }.single()
                assertEquals("device lost", audit[AdminAuditLogs.reason])
                assertEquals(otherSessionId.toString(), audit[AdminAuditLogs.targetId])
                assertEquals("session", audit[AdminAuditLogs.targetType])
                val hints = SyncOutbox.selectAll().where { SyncOutbox.kind eq "session_revoked" }.toList()
                assertEquals(1, hints.size)
            }

            val again = client.revokeSession(otherSessionId, "{\"reason\":\"again\"}", adminToken)
            assertEquals(HttpStatusCode.Conflict, again.status)
        }

    @Test
    fun `revoke all excludes the caller current session when target is self`() =
        testApplication {
            application { testModule() }
            val secondAdminSession = Uuid.random()
            transaction(database) {
                insertSession(secondAdminSession, adminId, "desktop", "MacBook Pro", "10.24.8.18")
            }

            val selfResult = client.revokeAll(adminId, "{\"reason\":\"security review\"}", adminToken)
            assertEquals(HttpStatusCode.OK, selfResult.status)
            assertTrue(selfResult.bodyAsText().contains("\"revokedCount\":1"))
            transaction(database) {
                val current = UserSessions.selectAll().where { UserSessions.id eq adminSessionId }.single()
                val other = UserSessions.selectAll().where { UserSessions.id eq secondAdminSession }.single()
                assertFalse(current[UserSessions.isRevoked])
                assertTrue(other[UserSessions.isRevoked])
                val audit = AdminAuditLogs.selectAll().where { AdminAuditLogs.action eq "user.sessions_revoked" }.single()
                assertEquals("security review", audit[AdminAuditLogs.reason])
                assertEquals(adminId.toString(), audit[AdminAuditLogs.targetId])
            }

            val otherResult = client.revokeAll(otherId, "{\"reason\":\"user request\"}", adminToken)
            assertTrue(otherResult.bodyAsText().contains("\"revokedCount\":1"))
            val randomUser = Uuid.random()
            assertEquals(HttpStatusCode.NotFound, client.revokeAll(randomUser, "{\"reason\":\"x\"}", adminToken).status)
            assertEquals(HttpStatusCode.BadRequest, client.revokeAll(otherId, "{}", adminToken).status)
        }

    @Test
    fun `transaction summary exposes only aggregates`() =
        testApplication {
            application { testModule() }
            val txIds = List(3) { Uuid.random() }
            transaction(database) {
                val local = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
                Transactions.insert {
                    it[id] = txIds[0]
                    it[userId] = otherId
                    it[assetCode] = "AAA111"
                    it[assetName] = "Asset A"
                    it[type] = 0
                    it[quantity] = 10.0
                    it[price] = 55555.55
                    it[amount] = 555555.5
                    it[tradeDate] = local
                    it[createdAt] = local
                    it[updatedAt] = local
                    it[deletedAt] = null
                }
                Transactions.insert {
                    it[id] = txIds[1]
                    it[userId] = otherId
                    it[assetCode] = "BBB222"
                    it[assetName] = "Asset B"
                    it[type] = 1
                    it[quantity] = 5.0
                    it[price] = 10.0
                    it[amount] = 50.0
                    it[tradeDate] = local
                    it[createdAt] = local
                    it[updatedAt] = local
                    it[deletedAt] = null
                }
                Transactions.insert {
                    it[id] = txIds[2]
                    it[userId] = otherId
                    it[assetCode] = "CCC333"
                    it[assetName] = "Asset C"
                    it[type] = 2
                    it[quantity] = 0.0
                    it[price] = 0.0
                    it[amount] = 77.77
                    it[tradeDate] = local
                    it[createdAt] = local
                    it[updatedAt] = local
                    it[deletedAt] = local
                }
            }

            val response = client.adminGet("/api/admin/transactions/summary", adminToken)
            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("\"activeCount\":2"))
            assertTrue(body.contains("\"deletedCount\":1"))
            assertTrue(body.contains("\"todayCount\":2"))
            assertTrue(body.contains("\"assetCount\":2"))
            assertTrue(body.contains("\"type\":0"))
            assertFalse(body.contains("555555.5"))
            assertFalse(body.contains("\"amount\""))
            assertFalse(body.contains("\"price\""))
            assertFalse(body.contains("\"userId\""))
            assertFalse(body.contains(txIds[0].toString()))
            assertFalse(body.contains("other@test.com"))
        }

    @Test
    fun `email outbox masks recipient and error and never returns payload`() =
        testApplication {
            application { testModule() }
            val firstId = Uuid.random()
            val failedId = Uuid.random()
            transaction(database) {
                val utc = now.toLocalDateTime(TimeZone.UTC)
                EmailOutbox.insert {
                    it[id] = firstId
                    it[toEmail] = "victim@example.com"
                    it[template] = "REGISTER"
                    it[payload] = "SECRET_PAYLOAD"
                    it[status] = "PENDING"
                    it[attempts] = 3
                    it[nextAttemptAt] = utc
                    it[createdAt] = utc
                    it[sentAt] = null
                    it[lastError] = null
                }
                EmailOutbox.insert {
                    it[id] = failedId
                    it[toEmail] = "failed@example.com"
                    it[template] = "RESET_PASSWORD"
                    it[payload] = "SECRET_PAYLOAD_2"
                    it[status] = "FAILED"
                    it[attempts] = 10
                    it[nextAttemptAt] = utc
                    it[createdAt] = utc
                    it[sentAt] = null
                    it[lastError] = "SMTP 550 failed@example.com from 10.24.8.16"
                }
            }

            val response = client.adminGet("/api/admin/email-outbox", adminToken)
            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("vic••••@example.com"))
            assertTrue(body.contains("\"status\":\"pending\""))
            assertTrue(body.contains("\"attempts\":3"))
            assertFalse(body.contains("victim@example.com"))
            assertFalse(body.contains("SECRET_PAYLOAD"))
            assertFalse(body.contains("failed@example.com"))
            assertTrue(body.contains("fai••••@example.com"))
            assertTrue(body.contains("10.24.*.*"))
            assertFalse(body.contains("10.24.8.16"))

            val byRecipient = client.adminGet("/api/admin/email-outbox?q=victim@example.com", adminToken).bodyAsText()
            assertTrue(byRecipient.contains("\"total\":0"))
            val byTemplate = client.adminGet("/api/admin/email-outbox?q=REGISTER", adminToken).bodyAsText()
            assertTrue(byTemplate.contains("\"total\":1"))
        }

    @Test
    fun `audit list is masked, filterable and validates input`() =
        testApplication {
            application { testModule() }
            transaction(database) {
                AdminAuditLogs.insert {
                    it[actorUserId] = adminId
                    it[actorUsername] = "admin"
                    it[action] = "session.revoked"
                    it[targetType] = "session"
                    it[targetId] = otherSessionId.toString()
                    it[reason] = "review ticket 42"
                    it[sourceIp] = "10.24.8.16"
                    it[createdAt] = now.toLocalDateTime(TimeZone.UTC)
                }
            }
            val response = client.adminGet("/api/admin/audit", adminToken)
            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("session.revoked"))
            assertTrue(body.contains("review ticket 42"))
            assertTrue(body.contains("10.24.*.*"))
            assertFalse(body.contains("10.24.8.16"))

            assertTrue(client.adminGet("/api/admin/audit?category=account", adminToken).bodyAsText().contains("\"total\":1"))
            assertTrue(client.adminGet("/api/admin/audit?category=system", adminToken).bodyAsText().contains("\"total\":0"))
            assertTrue(client.adminGet("/api/admin/audit?q=review", adminToken).bodyAsText().contains("\"total\":1"))
            assertEquals(HttpStatusCode.BadRequest, client.adminGet("/api/admin/audit?category=bad", adminToken).status)
            assertEquals(HttpStatusCode.BadRequest, client.adminGet("/api/admin/audit?pageSize=100", adminToken).status)
        }

    @Test
    fun `system and overview expose only safe configuration and aggregates`() =
        testApplication {
            application { testModule() }
            val system = client.adminGet("/api/admin/system", adminToken)
            assertEquals(HttpStatusCode.OK, system.status)
            val systemBody = system.bodyAsText()
            assertTrue(systemBody.contains("\"version\":\"test\""))
            assertTrue(systemBody.contains("\"environment\":\"development\""))
            assertTrue(systemBody.contains("\"dbDriver\":\"org.h2.Driver\""))
            assertTrue(systemBody.contains("\"adminMode\":\"single_allowlist\""))
            assertFalse(systemBody.contains("test-secret"))
            assertFalse(systemBody.contains("password"))

            val overview = client.adminGet("/api/admin/overview", adminToken)
            assertEquals(HttpStatusCode.OK, overview.status)
            val overviewBody = overview.bodyAsText()
            val obj = json.parseToJsonElement(overviewBody).jsonObject
            val counts = obj["counts"]!!.jsonObject
            assertEquals("2", counts["totalUsers"]!!.jsonPrimitive.content)
            assertEquals("2", counts["verifiedUsers"]!!.jsonPrimitive.content)
            assertEquals("2", counts["activeSessions"]!!.jsonPrimitive.content)
            val trend = obj["registrationTrend"]!!.toString()
            assertEquals(14, trend.split("\"date\"").size - 1)
            assertTrue(overviewBody.contains("\"syncPushEnabled\":false"))
            assertTrue(overviewBody.contains("\"syncOutboxWrites24h\":0"))
            assertFalse(overviewBody.contains("admin@test.com"))
            assertFalse(overviewBody.contains("other@test.com"))
        }

    @Test
    fun `admin login and logout are written to the audit log`() =
        testApplication {
            application { testModule() }
            val origin = "http://localhost"
            val login =
                client.post("/api/web/auth/login") {
                    header(HttpHeaders.Origin, origin)
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"admin","password":"password-1234"}""")
                }
            assertEquals(HttpStatusCode.OK, login.status)
            val accessToken =
                json
                    .parseToJsonElement(login.bodyAsText())
                    .jsonObject["accessToken"]!!
                    .jsonPrimitive
                    .content
            transaction(database) {
                assertEquals(
                    1,
                    AdminAuditLogs.selectAll().where { AdminAuditLogs.action eq "admin.login" }.count().toInt(),
                )
            }

            val logout =
                client.post("/api/web/auth/logout") {
                    header(HttpHeaders.Origin, origin)
                    header(HttpHeaders.Cookie, "$WEB_ACCESS_COOKIE=$accessToken")
                }
            assertEquals(HttpStatusCode.NoContent, logout.status)
            transaction(database) {
                val actions = AdminAuditLogs.selectAll().map { it[AdminAuditLogs.action] }
                assertTrue(actions.contains("admin.login"))
                assertTrue(actions.contains("admin.logout"))
            }
        }

    @Test
    fun `logout accepts a bearer token without cookies and revokes only that session`() =
        testApplication {
            application { testModule() }
            val origin = "http://localhost"
            val login =
                client.post("/api/web/auth/login") {
                    header(HttpHeaders.Origin, origin)
                    contentType(ContentType.Application.Json)
                    setBody("""{"username":"admin","password":"password-1234"}""")
                }
            assertEquals(HttpStatusCode.OK, login.status)
            val accessToken =
                json
                    .parseToJsonElement(login.bodyAsText())
                    .jsonObject["accessToken"]!!
                    .jsonPrimitive
                    .content

            val logout =
                client.post("/api/web/auth/logout") {
                    header(HttpHeaders.Origin, origin)
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                }
            assertEquals(HttpStatusCode.NoContent, logout.status)
            transaction(database) {
                val active =
                    UserSessions
                        .selectAll()
                        .where { (UserSessions.userId eq adminId) and (UserSessions.isRevoked eq false) }
                        .map { it[UserSessions.id] }
                assertEquals(listOf(adminSessionId), active)
                assertEquals(
                    1L,
                    AdminAuditLogs.selectAll().where { AdminAuditLogs.action eq "admin.logout" }.count(),
                )
            }
        }

    @Test
    fun `admin console assets are served with CSP, no-store and no inline styles`() =
        testApplication {
            application { testModule() }

            val response = client.get("/admin/")
            assertEquals(HttpStatusCode.OK, response.status)
            val csp = response.headers["Content-Security-Policy"].orEmpty()
            assertTrue(csp.contains("default-src 'self'"))
            assertTrue(csp.contains("script-src 'self'"))
            assertTrue(csp.contains("style-src 'self'"))
            val cacheControl = response.headers[HttpHeaders.CacheControl].orEmpty()
            assertTrue(cacheControl.contains("no-store"))
            val body = response.bodyAsText()
            assertTrue(body.contains("盈迹管理台"))
            assertTrue(body.contains("<script type=\"module\" src=\"app.js\"></script>"))
            assertFalse(body.contains("<style"))
            assertFalse(body.contains("style="))

            val script = client.get("/admin/app.js")
            assertEquals(HttpStatusCode.OK, script.status)
            assertTrue(script.headers[HttpHeaders.ContentType].orEmpty().contains("javascript"))
            assertTrue(script.headers["Content-Security-Policy"].orEmpty().contains("script-src 'self'"))

            val noRedirectClient = createClient { followRedirects = false }
            val redirect = noRedirectClient.get("/admin")
            assertTrue(
                redirect.status == HttpStatusCode.Found || redirect.status == HttpStatusCode.MovedPermanently,
            )
            assertEquals("/admin/", redirect.headers[HttpHeaders.Location])
        }
}
