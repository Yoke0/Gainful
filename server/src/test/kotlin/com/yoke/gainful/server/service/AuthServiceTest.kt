package com.yoke.gainful.server.service

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.yoke.gainful.server.DEFAULT_TEST_RATE_LIMIT_CONFIG
import com.yoke.gainful.server.db.LoginAttempts
import com.yoke.gainful.server.db.Transactions
import com.yoke.gainful.server.db.UserSessions
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.plugins.ConflictException
import com.yoke.gainful.server.plugins.RateLimitedException
import com.yoke.gainful.server.plugins.UnauthorizedException
import com.yoke.gainful.server.plugins.ValidationException
import com.yoke.gainful.server.security.token.JwtTokenService
import com.yoke.gainful.server.security.token.TokenConfig
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

class AuthServiceTest {
    private lateinit var database: Database
    private lateinit var authService: AuthService
    private lateinit var sessionService: SessionService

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
            SchemaUtils.create(Users, Transactions, UserSessions, LoginAttempts)
        }

        sessionService = SessionService(tokenConfig)
        authService =
            AuthService(
                tokenConfig,
                sessionService,
                JwtTokenService(),
                LoginAttemptService(DEFAULT_TEST_RATE_LIMIT_CONFIG.login),
            )
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(Users, Transactions, UserSessions, LoginAttempts)
        }
    }

    private fun verifier() =
        JWT
            .require(Algorithm.HMAC256(tokenConfig.secret))
            .withAudience(tokenConfig.audience)
            .withIssuer(tokenConfig.issuer)
            .build()

    @Test
    fun `register creates user successfully`() {
        val response = authService.register("testuser", "test@test.com", "123456")
        assertNotNull(response.accessToken)
        assertTrue(response.accessToken.isNotEmpty())
        assertTrue(response.refreshToken.isNotEmpty())
        assertEquals("testuser", response.username)
    }

    @Test
    fun `register issues typed tokens with sid and version`() {
        val response = authService.register("testuser", "test@test.com", "123456")

        val access = verifier().verify(response.accessToken)
        assertEquals("access", access.getClaim("type").asString())
        assertEquals(response.userId, access.subject)
        assertNotNull(access.getClaim("sid").asString())

        val refresh = verifier().verify(response.refreshToken)
        assertEquals("refresh", refresh.getClaim("type").asString())
        assertEquals(response.userId, refresh.subject)
        assertEquals(1, refresh.getClaim("ver").asInt())
        assertNotNull(refresh.getClaim("sid").asString())
    }

    @Test
    fun `register with duplicate username throws ConflictException`() {
        authService.register("testuser", "test@test.com", "123456")
        assertFailsWith<ConflictException> {
            authService.register("testuser", "other@test.com", "123456")
        }
    }

    @Test
    fun `register with duplicate email throws ConflictException`() {
        authService.register("user1", "test@test.com", "123456")
        assertFailsWith<ConflictException> {
            authService.register("user2", "test@test.com", "123456")
        }
    }

    @Test
    fun `register with short password throws ValidationException`() {
        assertFailsWith<ValidationException> {
            authService.register("testuser", "test@test.com", "123")
        }
    }

    @Test
    fun `login with valid credentials returns token`() {
        authService.register("testuser", "test@test.com", "123456")
        val response = authService.login("testuser", "123456", "TestDevice", "127.0.0.1")
        assertTrue(response.accessToken.isNotEmpty())
        assertEquals("testuser", response.username)
    }

    @Test
    fun `login with wrong password throws UnauthorizedException`() {
        authService.register("testuser", "test@test.com", "123456")
        assertFailsWith<UnauthorizedException> {
            authService.login("testuser", "wrong", null, null)
        }
    }

    @Test
    fun `login with non-existent user throws UnauthorizedException`() {
        assertFailsWith<UnauthorizedException> {
            authService.login("nonexistent", "123456", null, null)
        }
    }

    @Test
    fun `concurrent login failures stop at the lockout threshold`() {
        authService.register("testuser", "test@test.com", "123456")
        val attempts = 20
        val executor = Executors.newFixedThreadPool(attempts)
        val ready = CountDownLatch(attempts)
        val start = CountDownLatch(1)
        val unauthorized = AtomicInteger()
        val rateLimited = AtomicInteger()
        try {
            val futures =
                (1..attempts).map {
                    executor.submit {
                        ready.countDown()
                        start.await()
                        try {
                            authService.login("testuser", "wrong", null, "127.0.0.1")
                        } catch (_: UnauthorizedException) {
                            unauthorized.incrementAndGet()
                        } catch (_: RateLimitedException) {
                            rateLimited.incrementAndGet()
                        }
                    }
                }

            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            futures.forEach { it.get(30, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }

        assertEquals(DEFAULT_TEST_RATE_LIMIT_CONFIG.login.maxFailures, unauthorized.get())
        assertEquals(attempts - DEFAULT_TEST_RATE_LIMIT_CONFIG.login.maxFailures, rateLimited.get())
        assertEquals(DEFAULT_TEST_RATE_LIMIT_CONFIG.login.maxFailures, accountFailureCount())
        assertEquals(DEFAULT_TEST_RATE_LIMIT_CONFIG.login.maxFailures, ipFailureCount())
    }

    @Test
    fun `refresh returns new access and refresh tokens`() {
        val registered = authService.register("testuser", "test@test.com", "123456")

        val refreshed = authService.refreshAccessToken(registered.refreshToken)

        assertTrue(refreshed.accessToken.isNotEmpty())
        assertTrue(refreshed.refreshToken.isNotEmpty())
        assertNotEquals(registered.refreshToken, refreshed.refreshToken)
        assertEquals(2, verifier().verify(refreshed.refreshToken).getClaim("ver").asInt())
    }

    @Test
    fun `refresh token expiry does not exceed session absolute expiry`() {
        val registered = authService.register("testuser", "test@test.com", "123456")
        val firstRefresh = verifier().verify(registered.refreshToken)
        val sessionId = Uuid.parse(firstRefresh.getClaim("sid").asString()!!)
        val sessionExpiresAt =
            transaction {
                UserSessions.selectAll().where { UserSessions.id eq sessionId }.single()[UserSessions.expiresAt]!!
                    .toInstant(TimeZone.UTC)
            }
        assertTrue(firstRefresh.expiresAt.time <= sessionExpiresAt.toEpochMilliseconds())

        val refreshed = authService.refreshAccessToken(registered.refreshToken)
        val secondRefresh = verifier().verify(refreshed.refreshToken)
        assertTrue(secondRefresh.expiresAt.time <= sessionExpiresAt.toEpochMilliseconds())
    }

    @Test
    fun `refresh with old token after rotation revokes session`() {
        val registered = authService.register("testuser", "test@test.com", "123456")
        val refreshed = authService.refreshAccessToken(registered.refreshToken)

        assertFailsWith<UnauthorizedException> {
            authService.refreshAccessToken(registered.refreshToken)
        }
        assertFailsWith<UnauthorizedException> {
            authService.refreshAccessToken(refreshed.refreshToken)
        }
    }

    @Test
    fun `refresh after session revocation fails`() {
        val registered = authService.register("testuser", "test@test.com", "123456")
        val userId = Uuid.parse(registered.userId)
        val session = sessionService.getSessions(userId).single()
        sessionService.revokeSession(userId, Uuid.parse(session.id))

        assertFailsWith<UnauthorizedException> {
            authService.refreshAccessToken(registered.refreshToken)
        }
    }

    @Test
    fun `refresh after session expiry fails`() {
        val registered = authService.register("testuser", "test@test.com", "123456")
        val userId = Uuid.parse(registered.userId)
        val session = sessionService.getSessions(userId).single()
        transaction {
            UserSessions.update({ UserSessions.id eq Uuid.parse(session.id) }) {
                it[expiresAt] = Clock.System.now().minus(1.seconds).toLocalDateTime(TimeZone.UTC)
            }
        }

        assertFailsWith<UnauthorizedException> {
            authService.refreshAccessToken(registered.refreshToken)
        }
    }

    private fun accountFailureCount(): Int =
        transaction(database) {
            LoginAttempts.selectAll()
                .where { LoginAttempts.scope eq "login_account" }
                .single()[LoginAttempts.failureCount]
        }

    private fun ipFailureCount(): Int =
        transaction(database) {
            LoginAttempts.selectAll()
                .where { LoginAttempts.scope eq "login_ip" }
                .single()[LoginAttempts.failureCount]
        }
}
