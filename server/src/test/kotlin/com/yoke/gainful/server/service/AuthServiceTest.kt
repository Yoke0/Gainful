package com.yoke.gainful.server.service

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.yoke.gainful.server.DEFAULT_TEST_RATE_LIMIT_CONFIG
import com.yoke.gainful.server.TEST_PASSWORD_CONFIG
import com.yoke.gainful.server.TEST_PASSWORD_UTILS
import com.yoke.gainful.server.config.PasswordConfig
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
import com.yoke.gainful.server.util.PasswordUtils
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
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
                TEST_PASSWORD_UTILS,
                TEST_PASSWORD_CONFIG,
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
        val response = authService.register("testuser", "test@test.com", "12345678")
        assertNotNull(response.accessToken)
        assertTrue(response.accessToken.isNotEmpty())
        assertTrue(response.refreshToken.isNotEmpty())
        assertEquals("testuser", response.username)
    }

    @Test
    fun `register defaults nickname to username`() {
        val response = authService.register("TestUser", "test@test.com", "12345678")

        val row =
            transaction(database) {
                Users.selectAll().where { Users.id eq Uuid.parse(response.userId) }.single()
            }
        assertEquals("TestUser", row[Users.username])
        assertEquals("TestUser", row[Users.nickname])
    }

    @Test
    fun `register issues typed tokens with sid and version`() {
        val response = authService.register("testuser", "test@test.com", "12345678")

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
        authService.register("testuser", "test@test.com", "12345678")
        assertFailsWith<ConflictException> {
            authService.register("testuser", "other@test.com", "12345678")
        }
    }

    @Test
    fun `register with duplicate email throws ConflictException`() {
        authService.register("user1", "test@test.com", "12345678")
        assertFailsWith<ConflictException> {
            authService.register("user2", "test@test.com", "12345678")
        }
    }

    @Test
    fun `register with short password throws ValidationException`() {
        assertFailsWith<ValidationException> {
            authService.register("testuser", "test@test.com", "123")
        }
    }

    @Test
    fun `register enforces password length bounds`() {
        assertFailsWith<ValidationException> {
            authService.register("shortpw", "short@test.com", "1234567")
        }
        assertFailsWith<ValidationException> {
            authService.register("longpw", "long@test.com", "a".repeat(129))
        }

        authService.register("minpw", "min@test.com", "12345678")
        authService.register("maxpw", "max@test.com", "a".repeat(128))
    }

    @Test
    fun `register validates username and email and stores normalized values`() {
        val invalidUsernames =
            listOf(
                "a",
                "a".repeat(21),
                "bad name",
                "bad@name",
                "bad\u0000name",
                "emoji\uD83D\uDE00",
            )
        invalidUsernames.forEachIndexed { index, username ->
            assertFailsWith<ValidationException> {
                authService.register(username, "invalid$index@test.com", "12345678")
            }
        }

        val invalidEmails = listOf("not-an-email", "a@b", "a b@c.com", "a@b.com".repeat(20))
        invalidEmails.forEachIndexed { index, email ->
            assertFailsWith<ValidationException> {
                authService.register("emailuser$index", email, "12345678")
            }
        }

        val response = authService.register("张三", "  User@Example.COM  ", "12345678")
        assertEquals("张三", response.username)
        val row =
            transaction(database) {
                Users.selectAll().where { Users.id eq Uuid.parse(response.userId) }.single()
            }
        assertEquals("张三", row[Users.username])
        assertEquals("张三", row[Users.usernameNormalized])
        assertEquals("user@example.com", row[Users.email])
        assertEquals("user@example.com", row[Users.emailNormalized])
    }

    @Test
    fun `register treats normalized username and email duplicates generically`() {
        authService.register("TestUser", "Test@Test.com", "12345678")

        val usernameConflict =
            assertFailsWith<ConflictException> {
                authService.register("testuser", "other@test.com", "12345678")
            }
        val emailConflict =
            assertFailsWith<ConflictException> {
                authService.register("otheruser", " test@test.com ", "12345678")
            }

        assertEquals("Username or email already exists", usernameConflict.message)
        assertEquals(usernameConflict.message, emailConflict.message)
    }

    @Test
    fun `concurrent duplicate registration returns a generic conflict`() {
        val attempts = 2
        val executor = Executors.newFixedThreadPool(attempts)
        val ready = CountDownLatch(attempts)
        val start = CountDownLatch(1)
        val conflicts = AtomicInteger()
        val successes = AtomicInteger()
        try {
            val futures =
                (0 until attempts).map { index ->
                    executor.submit {
                        ready.countDown()
                        start.await()
                        try {
                            authService.register("raceuser", "race$index@test.com", "12345678")
                            successes.incrementAndGet()
                        } catch (cause: ConflictException) {
                            assertEquals("Username or email already exists", cause.message)
                            conflicts.incrementAndGet()
                        }
                    }
                }

            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            futures.forEach { it.get(30, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }

        assertEquals(1, successes.get())
        assertEquals(1, conflicts.get())
    }

    @Test
    fun `login with valid credentials returns token`() {
        authService.register("testuser", "test@test.com", "12345678")
        val response = authService.login("testuser", "12345678", device = null, userAgent = "TestDevice", ipAddress = "127.0.0.1")
        assertTrue(response.accessToken.isNotEmpty())
        assertEquals("testuser", response.username)
    }

    @Test
    fun `login with wrong password throws UnauthorizedException`() {
        authService.register("testuser", "test@test.com", "12345678")
        assertFailsWith<UnauthorizedException> {
            authService.login("testuser", "wrong", device = null, userAgent = null, ipAddress = null)
        }
    }

    @Test
    fun `login with non-existent user throws UnauthorizedException`() {
        assertFailsWith<UnauthorizedException> {
            authService.login("nonexistent", "12345678", device = null, userAgent = null, ipAddress = null)
        }
    }

    @Test
    fun `login verifies a dummy hash for missing users`() {
        val passwordUtils = mockk<PasswordUtils>()
        every { passwordUtils.verifyDummy(any()) } returns false
        val service =
            AuthService(
                tokenConfig,
                sessionService,
                JwtTokenService(),
                LoginAttemptService(DEFAULT_TEST_RATE_LIMIT_CONFIG.login),
                passwordUtils,
                TEST_PASSWORD_CONFIG,
            )

        assertFailsWith<UnauthorizedException> {
            service.login("missing", "wrong", device = null, userAgent = null, ipAddress = "127.0.0.1")
        }

        verify(exactly = 1) { passwordUtils.verifyDummy("wrong") }
    }

    @Test
    fun `login uses the same unauthorized message for missing user and wrong password`() {
        authService.register("testuser", "test@test.com", "12345678")

        val wrongPassword =
            assertFailsWith<UnauthorizedException> {
                authService.login("testuser", "wrong", device = null, userAgent = null, ipAddress = null)
            }
        val missingUser =
            assertFailsWith<UnauthorizedException> {
                authService.login("missing", "wrong", device = null, userAgent = null, ipAddress = null)
            }

        assertEquals("Invalid username or password", wrongPassword.message)
        assertEquals(wrongPassword.message, missingUser.message)
    }

    @Test
    fun `login matches normalized username and preserves display name`() {
        authService.register("TestUser", "test@test.com", "12345678")

        val response = authService.login("  testuser  ", "12345678", device = null, userAgent = null, ipAddress = "127.0.0.1")

        assertEquals("TestUser", response.username)
    }

    @Test
    fun `login accepts legacy usernames outside registration rules`() {
        val userId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "Legacy.Name"
                it[usernameNormalized] = "legacy.name"
                it[email] = "legacy.name@test.com"
                it[emailNormalized] = "legacy.name@test.com"
                it[passwordHash] = TEST_PASSWORD_UTILS.hashPassword("123456")
            }
        }

        val response = authService.login("  legacy.name  ", "123456", device = null, userAgent = null, ipAddress = "127.0.0.1")

        assertEquals("Legacy.Name", response.username)
    }

    @Test
    fun `login rejects passwords over the maximum length`() {
        authService.register("testuser", "test@test.com", "12345678")

        assertFailsWith<ValidationException> {
            authService.login("testuser", "a".repeat(129), device = null, userAgent = null, ipAddress = "127.0.0.1")
        }
    }

    @Test
    fun `login accepts legacy six character password and rehashes old hash`() {
        val currentPasswordUtils = PasswordUtils(2_000)
        val service =
            AuthService(
                tokenConfig,
                sessionService,
                JwtTokenService(),
                LoginAttemptService(DEFAULT_TEST_RATE_LIMIT_CONFIG.login),
                currentPasswordUtils,
                PasswordConfig(iterations = 2_000),
            )
        val userId = Uuid.random()
        val oldHash = PasswordUtils(1_000).hashPassword("123456")
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "legacy"
                it[usernameNormalized] = "legacy"
                it[email] = "legacy@test.com"
                it[emailNormalized] = "legacy@test.com"
                it[passwordHash] = oldHash
            }
        }

        val response = service.login("legacy", "123456", device = null, userAgent = null, ipAddress = "127.0.0.1")

        assertTrue(response.accessToken.isNotEmpty())
        val storedHash =
            transaction(database) {
                Users.selectAll().where { Users.id eq userId }.single()[Users.passwordHash]
            }
        assertNotEquals(oldHash, storedHash)
        assertEquals(2_000, storedHash.split(":")[0].toInt())
        assertTrue(currentPasswordUtils.verifyPassword("123456", storedHash))
    }

    @Test
    fun `concurrent login failures stop at the lockout threshold`() {
        authService.register("testuser", "test@test.com", "12345678")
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
                            authService.login("testuser", "wrong", device = null, userAgent = null, ipAddress = "127.0.0.1")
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
        val registered = authService.register("testuser", "test@test.com", "12345678")

        val refreshed = authService.refreshAccessToken(registered.refreshToken)

        assertTrue(refreshed.accessToken.isNotEmpty())
        assertTrue(refreshed.refreshToken.isNotEmpty())
        assertNotEquals(registered.refreshToken, refreshed.refreshToken)
        assertEquals(2, verifier().verify(refreshed.refreshToken).getClaim("ver").asInt())
    }

    @Test
    fun `refresh token expiry does not exceed session absolute expiry`() {
        val registered = authService.register("testuser", "test@test.com", "12345678")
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
        val registered = authService.register("testuser", "test@test.com", "12345678")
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
        val registered = authService.register("testuser", "test@test.com", "12345678")
        val userId = Uuid.parse(registered.userId)
        val session = sessionService.getSessions(userId, Uuid.random()).single()
        sessionService.revokeSession(userId, Uuid.parse(session.id))

        assertFailsWith<UnauthorizedException> {
            authService.refreshAccessToken(registered.refreshToken)
        }
    }

    @Test
    fun `refresh after session expiry fails`() {
        val registered = authService.register("testuser", "test@test.com", "12345678")
        val userId = Uuid.parse(registered.userId)
        val session = sessionService.getSessions(userId, Uuid.random()).single()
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
