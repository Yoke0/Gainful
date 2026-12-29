package com.yoke.gainful.server.feature.account

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.ForbiddenException
import com.yoke.gainful.server.infra.http.NotFoundException
import com.yoke.gainful.server.infra.http.UnauthorizedException
import com.yoke.gainful.server.infra.security.token.TokenConfig
import com.yoke.gainful.server.testPasswordHash
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.util.Date
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid
import java.util.TimeZone as JvmTimeZone

class SessionServiceTest {
    private lateinit var database: Database
    private lateinit var sessionService: SessionService
    private lateinit var testUserId: Uuid

    private val tokenConfig =
        TokenConfig(
            issuer = "test-issuer",
            audience = "test-audience",
            realm = "test-realm",
            secret = "test-secret",
            expiresIn = 600_000,
            refreshExpiresIn = 2_592_000_000,
        )

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, Transactions, UserSessions)
        }

        sessionService = SessionService(tokenConfig)

        testUserId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = testUserId
                it[username] = "testuser"
                it[usernameNormalized] = "testuser"
                it[email] = "test@test.com"
                it[emailNormalized] = "test@test.com"
                it[passwordHash] = testPasswordHash()
            }
        }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(Users, Transactions, UserSessions)
        }
    }

    private fun createSession(expiresInMs: Long = tokenConfig.refreshExpiresIn): SessionService.SessionInfo =
        sessionService.createSession(
            Uuid.random(),
            testUserId,
            expiresInMs,
            device = null,
            userAgent = "Device",
            ipAddress = "127.0.0.1",
        )

    private fun generateRefreshToken(
        sessionId: Uuid,
        userId: Uuid = testUserId,
        version: Int = 1,
        secret: String = tokenConfig.secret,
        type: String? = "refresh",
        expiresAt: Date = Date(System.currentTimeMillis() + tokenConfig.refreshExpiresIn),
        includeSid: Boolean = true,
        includeVersion: Boolean = true,
    ): String {
        val builder =
            JWT
                .create()
                .withAudience(tokenConfig.audience)
                .withIssuer(tokenConfig.issuer)
                .withExpiresAt(expiresAt)
                .withSubject(userId.toString())
        if (includeSid) builder.withClaim("sid", sessionId.toString())
        if (includeVersion) builder.withClaim("ver", version)
        if (type != null) builder.withClaim("type", type)
        return builder.sign(Algorithm.HMAC256(secret))
    }

    private fun sessionRow(sessionId: Uuid) =
        transaction {
            UserSessions.selectAll().where { UserSessions.id eq sessionId }.single()
        }

    private fun rotate(refreshToken: String): SessionService.SessionInfo =
        sessionService.rotateRefreshToken(refreshToken) { it }

    @Test
    fun `createSession creates session record with initial version and UTC expiry`() {
        val sessionId = Uuid.random()
        val before = Clock.System.now()
        val session =
            sessionService.createSession(
                sessionId,
                testUserId,
                60_000,
                device = null,
                userAgent = "TestDevice",
                ipAddress = "127.0.0.1",
            )
        val after = Clock.System.now()

        assertEquals(sessionId, session.id)
        assertEquals(testUserId, session.userId)
        assertEquals(1, session.refreshTokenVersion)
        val minExpiry = Instant.fromEpochMilliseconds(before.toEpochMilliseconds() + 60_000)
        val maxExpiry = Instant.fromEpochMilliseconds(after.toEpochMilliseconds() + 60_000)
        assertTrue(session.expiresAt >= minExpiry && session.expiresAt <= maxExpiry)

        val stored = sessionRow(sessionId)
        assertEquals(session.expiresAt, stored[UserSessions.expiresAt]!!.toInstant(TimeZone.UTC, TransitionHandler.USE_OFFSET_BEFORE))
        assertEquals(1, stored[UserSessions.refreshTokenVersion])
        val storedLastActiveAt = stored[UserSessions.lastActiveAt]
        assertNotNull(storedLastActiveAt)
        assertTrue(
            storedLastActiveAt.toInstant(
                TimeZoneContext.System.currentTimeZone(),
                TransitionHandler.USE_OFFSET_BEFORE,
            ).toEpochMilliseconds() in
                before.toEpochMilliseconds()..after.toEpochMilliseconds(),
        )
    }

    @Test
    fun `createSession stores and returns structured device metadata`() {
        val sessionId = Uuid.random()
        val installationId = Uuid.random()
        val device =
            DeviceInfo(
                installationId = installationId.toString(),
                platform = "android",
                model = "Google Pixel 8",
                osVersion = "15",
                appVersion = "1.3.5",
            )

        sessionService.createSession(
            sessionId,
            testUserId,
            tokenConfig.refreshExpiresIn,
            device = device,
            userAgent = "Test UA",
            ipAddress = "127.0.0.1",
        )

        val row = sessionRow(sessionId)
        assertEquals("Test UA", row[UserSessions.deviceInfo])
        assertEquals("android", row[UserSessions.devicePlatform])
        assertEquals("Google Pixel 8", row[UserSessions.deviceModel])
        assertEquals("15", row[UserSessions.deviceOsVersion])
        assertEquals("1.3.5", row[UserSessions.deviceAppVersion])
        assertEquals(installationId, row[UserSessions.deviceInstallationId])

        val response = sessionService.getSessions(testUserId, sessionId).single()
        assertEquals(device, response.device)
        assertEquals("Test UA", response.deviceInfo)
    }

    @Test
    fun `getSessions returns user sessions`() {
        val current = Uuid.random()
        sessionService.createSession(
            current,
            testUserId,
            tokenConfig.refreshExpiresIn,
            device = null,
            userAgent = "Device1",
            ipAddress = "127.0.0.1",
        )
        sessionService.createSession(
            Uuid.random(),
            testUserId,
            tokenConfig.refreshExpiresIn,
            device = null,
            userAgent = "Device2",
            ipAddress = "192.168.1.1",
        )

        val sessions = sessionService.getSessions(testUserId, current)
        assertEquals(2, sessions.size)
    }

    @Test
    fun `getSessions marks only the current session`() {
        val current = Uuid.random()
        sessionService.createSession(
            current,
            testUserId,
            tokenConfig.refreshExpiresIn,
            device = null,
            userAgent = "Current",
            ipAddress = "127.0.0.1",
        )
        sessionService.createSession(
            Uuid.random(),
            testUserId,
            tokenConfig.refreshExpiresIn,
            device = null,
            userAgent = "Other",
            ipAddress = "192.168.1.1",
        )

        val sessions = sessionService.getSessions(testUserId, current)

        assertEquals(2, sessions.size)
        assertEquals(1, sessions.count { it.isCurrent })
        assertEquals(current.toString(), sessions.single { it.isCurrent }.id)
    }

    @Test
    fun `getSessions returns createdAt as epoch millis`() {
        val before = Clock.System.now().toEpochMilliseconds()
        val sessionId = Uuid.random()
        sessionService.createSession(
            sessionId,
            testUserId,
            tokenConfig.refreshExpiresIn,
            device = null,
            userAgent = "Device",
            ipAddress = "127.0.0.1",
        )
        val after = Clock.System.now().toEpochMilliseconds()

        val session = sessionService.getSessions(testUserId, sessionId).single()

        assertTrue(session.createdAt in before..after)
        val row = sessionRow(Uuid.parse(session.id))
        assertEquals(
            row[UserSessions.createdAt].toInstant(
                TimeZoneContext.System.currentTimeZone(),
                TransitionHandler.USE_OFFSET_BEFORE,
            ).toEpochMilliseconds(),
            session.createdAt,
        )
    }

    @Test
    fun `getSessions excludes expired sessions`() {
        val active =
            sessionService.createSession(
                Uuid.random(),
                testUserId,
                60_000,
                device = null,
                userAgent = "Active",
                ipAddress = "127.0.0.1",
            )
        sessionService.createSession(
            Uuid.random(),
            testUserId,
            -1_000,
            device = null,
            userAgent = "Expired",
            ipAddress = "127.0.0.1",
        )

        val sessions = sessionService.getSessions(testUserId, active.id)

        assertEquals(1, sessions.size)
        assertEquals(active.id.toString(), sessions.single().id)
    }

    @Test
    fun `revokeSession marks session as revoked`() {
        val session = createSession()
        sessionService.revokeSession(testUserId, session.id)

        val sessions = sessionService.getSessions(testUserId, session.id)
        assertEquals(0, sessions.size)
    }

    @Test
    fun `revokeSession for non-existent session throws NotFoundException`() {
        assertFailsWith<NotFoundException> {
            sessionService.revokeSession(testUserId, Uuid.random())
        }
    }

    @Test
    fun `revokeSession for other user's session throws ForbiddenException`() {
        val session = createSession()
        val otherUserId = Uuid.random()

        assertFailsWith<ForbiddenException> {
            sessionService.revokeSession(otherUserId, session.id)
        }
    }

    @Test
    fun `rotateRefreshToken increments version and keeps absolute expiry`() {
        val session = createSession()
        val refreshToken = generateRefreshToken(session.id)

        val rotated = rotate(refreshToken)

        assertEquals(session.id, rotated.id)
        assertEquals(session.userId, rotated.userId)
        assertEquals(session.expiresAt, rotated.expiresAt)
        assertEquals(2, rotated.refreshTokenVersion)
        assertEquals(2, sessionRow(session.id)[UserSessions.refreshTokenVersion])
    }

    @Test
    fun `rotateRefreshToken advances last active time and keeps sign-in time and expiry`() {
        val session = createSession()
        val oldActive = Instant.fromEpochMilliseconds(0).toLocalDateTime(TimeZoneContext.System.currentTimeZone())
        transaction {
            UserSessions.update({ UserSessions.id eq session.id }) {
                it[lastActiveAt] = oldActive
            }
        }
        val createdAtBefore = sessionRow(session.id)[UserSessions.createdAt]
        val expiresAtBefore = sessionRow(session.id)[UserSessions.expiresAt]
        val refreshToken = generateRefreshToken(session.id)
        val before = Clock.System.now().toEpochMilliseconds()

        rotate(refreshToken)

        val after = Clock.System.now().toEpochMilliseconds()
        val row = sessionRow(session.id)
        val lastActiveAt = row[UserSessions.lastActiveAt]
        assertNotNull(lastActiveAt)
        assertTrue(
            lastActiveAt.toInstant(
                TimeZoneContext.System.currentTimeZone(),
                TransitionHandler.USE_OFFSET_BEFORE,
            ).toEpochMilliseconds() in before..after,
        )
        assertEquals(createdAtBefore, row[UserSessions.createdAt])
        assertEquals(expiresAtBefore, row[UserSessions.expiresAt])
    }

    @Test
    fun `rotateRefreshToken rejects forged token with wrong signature`() {
        val session = createSession()
        val forgedToken = generateRefreshToken(session.id, secret = "attacker-secret")

        assertFailsWith<UnauthorizedException> {
            rotate(forgedToken)
        }
    }

    @Test
    fun `rotateRefreshToken rejects token without refresh type claim`() {
        val session = createSession()
        val token = generateRefreshToken(session.id, type = null)

        assertFailsWith<UnauthorizedException> {
            rotate(token)
        }
    }

    @Test
    fun `rotateRefreshToken rejects token with access type`() {
        val session = createSession()
        val token = generateRefreshToken(session.id, type = "access")

        assertFailsWith<UnauthorizedException> {
            rotate(token)
        }
    }

    @Test
    fun `rotateRefreshToken rejects expired token`() {
        val session = createSession()
        val expired =
            JWT
                .create()
                .withAudience(tokenConfig.audience)
                .withIssuer(tokenConfig.issuer)
                .withExpiresAt(Date(System.currentTimeMillis() - 1000))
                .withSubject(testUserId.toString())
                .withClaim("type", "refresh")
                .withClaim("sid", session.id.toString())
                .withClaim("ver", 1)
                .sign(Algorithm.HMAC256(tokenConfig.secret))

        assertFailsWith<UnauthorizedException> {
            rotate(expired)
        }
    }

    @Test
    fun `rotateRefreshToken rejects legacy jti token`() {
        val session = createSession()
        val legacy =
            JWT
                .create()
                .withAudience(tokenConfig.audience)
                .withIssuer(tokenConfig.issuer)
                .withExpiresAt(Date(System.currentTimeMillis() + tokenConfig.refreshExpiresIn))
                .withSubject(testUserId.toString())
                .withClaim("type", "refresh")
                .withClaim("jti", session.id.toString())
                .sign(Algorithm.HMAC256(tokenConfig.secret))

        assertFailsWith<UnauthorizedException> {
            rotate(legacy)
        }
    }

    @Test
    fun `rotateRefreshToken rejects token missing sid`() {
        val session = createSession()
        val token = generateRefreshToken(session.id, includeSid = false)

        assertFailsWith<UnauthorizedException> {
            rotate(token)
        }
    }

    @Test
    fun `rotateRefreshToken rejects token missing ver`() {
        val session = createSession()
        val token = generateRefreshToken(session.id, includeVersion = false)

        assertFailsWith<UnauthorizedException> {
            rotate(token)
        }
    }

    @Test
    fun `rotateRefreshToken rejects revoked session`() {
        val session = createSession()
        val refreshToken = generateRefreshToken(session.id)
        val lastActiveBefore = sessionRow(session.id)[UserSessions.lastActiveAt]
        sessionService.revokeSession(testUserId, session.id)

        assertFailsWith<UnauthorizedException> {
            rotate(refreshToken)
        }
        assertEquals(lastActiveBefore, sessionRow(session.id)[UserSessions.lastActiveAt])
    }

    @Test
    fun `rotateRefreshToken rejects expired session`() {
        val session = createSession(expiresInMs = -1000)
        val refreshToken = generateRefreshToken(session.id)
        val lastActiveBefore = sessionRow(session.id)[UserSessions.lastActiveAt]

        assertFailsWith<UnauthorizedException> {
            rotate(refreshToken)
        }
        assertEquals(lastActiveBefore, sessionRow(session.id)[UserSessions.lastActiveAt])
    }

    @Test
    fun `rotateRefreshToken rejects subject that does not match session`() {
        val session = createSession()
        val refreshToken = generateRefreshToken(session.id, userId = Uuid.random())

        assertFailsWith<UnauthorizedException> {
            rotate(refreshToken)
        }
    }

    @Test
    fun `rotateRefreshToken revokes session when old version is reused`() {
        val session = createSession()
        val firstToken = generateRefreshToken(session.id, version = 1)
        val rotated = rotate(firstToken)
        val secondToken = generateRefreshToken(session.id, version = rotated.refreshTokenVersion)
        val lastActiveBeforeReuse = sessionRow(session.id)[UserSessions.lastActiveAt]

        assertFailsWith<UnauthorizedException> {
            rotate(firstToken)
        }
        assertTrue(sessionRow(session.id)[UserSessions.isRevoked])
        assertEquals(lastActiveBeforeReuse, sessionRow(session.id)[UserSessions.lastActiveAt])
        assertFailsWith<UnauthorizedException> {
            rotate(secondToken)
        }
    }

    @Test
    fun `concurrent refresh with same token succeeds once and revokes session`() {
        val session = createSession()
        val refreshToken = generateRefreshToken(session.id)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)

        try {
            val futures =
                (1..2).map {
                    executor.submit<Result<SessionService.SessionInfo>> {
                        start.await()
                        runCatching { rotate(refreshToken) }
                    }
                }
            start.countDown()
            val results = futures.map { it.get(10, TimeUnit.SECONDS) }

            assertEquals(1, results.count { it.isSuccess })
            assertEquals(1, results.count { it.isFailure })
            assertTrue(sessionRow(session.id)[UserSessions.isRevoked])
            assertFailsWith<UnauthorizedException> {
                rotate(refreshToken)
            }
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `rotateRefreshToken rolls back version when token issuance fails`() {
        val session = createSession()
        val refreshToken = generateRefreshToken(session.id)
        val lastActiveBefore = sessionRow(session.id)[UserSessions.lastActiveAt]

        assertFailsWith<IllegalStateException> {
            sessionService.rotateRefreshToken(refreshToken) { error("token issuance failed") }
        }

        assertEquals(1, sessionRow(session.id)[UserSessions.refreshTokenVersion])
        assertEquals(lastActiveBefore, sessionRow(session.id)[UserSessions.lastActiveAt])
        assertEquals(2, rotate(refreshToken).refreshTokenVersion)
    }

    @Test
    fun `getSessions returns lastActiveAt and orders by recent activity`() {
        val older = createSession()
        val newer = createSession()
        val now = Clock.System.now()
        val olderActive = Instant.fromEpochMilliseconds(now.toEpochMilliseconds() - 60_000)
        transaction {
            UserSessions.update({ UserSessions.id eq older.id }) {
                it[lastActiveAt] = olderActive.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
            }
            UserSessions.update({ UserSessions.id eq newer.id }) {
                it[lastActiveAt] = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
            }
        }

        val sessions = sessionService.getSessions(testUserId, older.id)

        assertEquals(listOf(newer.id.toString(), older.id.toString()), sessions.map { it.id })
        assertEquals(olderActive.toEpochMilliseconds(), sessions.single { it.id == older.id.toString() }.lastActiveAt)
        assertEquals(now.toEpochMilliseconds(), sessions.single { it.id == newer.id.toString() }.lastActiveAt)
    }

    @Test
    fun `lastActiveAt round-trips with the system time zone`() {
        val originalTimeZone = JvmTimeZone.getDefault()
        try {
            JvmTimeZone.setDefault(JvmTimeZone.getTimeZone("Asia/Shanghai"))
            val session = createSession()

            val response = sessionService.getSessions(testUserId, session.id).single()
            val stored = sessionRow(session.id)[UserSessions.lastActiveAt]
            assertNotNull(stored)

            assertEquals(
                stored.toInstant(TimeZoneContext.System.currentTimeZone(), TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds(),
                response.lastActiveAt,
            )
        } finally {
            JvmTimeZone.setDefault(originalTimeZone)
        }
    }

    @Test
    fun `session expiry is stored as UTC regardless of system timezone`() {
        val originalTimeZone = JvmTimeZone.getDefault()
        try {
            JvmTimeZone.setDefault(JvmTimeZone.getTimeZone("Asia/Shanghai"))
            val session = createSession(expiresInMs = 60_000)
            val storedExpiresAt = sessionRow(session.id)[UserSessions.expiresAt]
            assertNotNull(storedExpiresAt)
            assertEquals(session.expiresAt, storedExpiresAt.toInstant(TimeZone.UTC, TransitionHandler.USE_OFFSET_BEFORE))
        } finally {
            JvmTimeZone.setDefault(originalTimeZone)
        }
    }
}
