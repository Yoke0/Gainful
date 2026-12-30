package com.yoke.gainful.server.feature.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.yoke.gainful.api.rest.AuthResponse
import com.yoke.gainful.api.rest.RegistrationConflictDetails
import com.yoke.gainful.server.DEFAULT_TEST_RATE_LIMIT_CONFIG
import com.yoke.gainful.server.TEST_JWT_SECRET
import com.yoke.gainful.server.TEST_PASSWORD_CONFIG
import com.yoke.gainful.server.TEST_PASSWORD_UTILS
import com.yoke.gainful.server.TEST_VERIFICATION_CODE
import com.yoke.gainful.server.feature.account.SessionService
import com.yoke.gainful.server.feature.account.UserService
import com.yoke.gainful.server.infra.config.PasswordConfig
import com.yoke.gainful.server.infra.database.EmailOutbox
import com.yoke.gainful.server.infra.database.EmailVerificationChallenges
import com.yoke.gainful.server.infra.database.LoginAttempts
import com.yoke.gainful.server.infra.database.PasswordResetTickets
import com.yoke.gainful.server.infra.database.RegistrationIntents
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.email.EmailOutboxService
import com.yoke.gainful.server.infra.http.ConflictException
import com.yoke.gainful.server.infra.http.RateLimitedException
import com.yoke.gainful.server.infra.http.UnauthorizedException
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.infra.security.token.JwtTokenService
import com.yoke.gainful.server.infra.security.token.TokenConfig
import com.yoke.gainful.server.infra.util.CodeCipher
import com.yoke.gainful.server.infra.util.PasswordUtils
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.datetime.TimeZone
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
import kotlin.time.Instant
import kotlin.uuid.Uuid
import java.util.TimeZone as JvmTimeZone

class AuthServiceTest {
    private lateinit var database: Database
    private lateinit var authService: AuthService
    private lateinit var sessionService: SessionService
    private lateinit var emailOutboxService: EmailOutboxService
    private lateinit var verificationService: VerificationService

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
            SchemaUtils.create(
                Users,
                Transactions,
                UserSessions,
                LoginAttempts,
                RegistrationIntents,
                EmailVerificationChallenges,
                PasswordResetTickets,
                EmailOutbox,
            )
        }

        sessionService = SessionService(tokenConfig)
        emailOutboxService =
            EmailOutboxService(
                codeCipher = CodeCipher(TEST_JWT_SECRET),
                sentRetentionDays = 7,
                failedRetentionDays = 30,
            )
        verificationService =
            VerificationService(
                tokenConfig = tokenConfig,
                emailOutboxService = emailOutboxService,
                codeGenerator = { TEST_VERIFICATION_CODE },
            )
        authService =
            newAuthService()
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(
                EmailOutbox,
                PasswordResetTickets,
                EmailVerificationChallenges,
                RegistrationIntents,
                LoginAttempts,
                UserSessions,
                Transactions,
                Users,
            )
        }
    }

    private fun newAuthService(
        passwordUtils: PasswordUtils = TEST_PASSWORD_UTILS,
        passwordConfig: PasswordConfig = TEST_PASSWORD_CONFIG,
        clock: () -> Instant = { Clock.System.now() },
    ): AuthService =
        AuthService(
            tokenConfig = tokenConfig,
            sessionService = sessionService,
            tokenService = JwtTokenService(),
            loginAttemptService = LoginAttemptService(DEFAULT_TEST_RATE_LIMIT_CONFIG.login),
            verificationService = verificationService,
            emailOutboxService = emailOutboxService,
            passwordUtils = passwordUtils,
            passwordConfig = passwordConfig,
            clock = clock,
        )

    private fun registerVerified(
        username: String,
        email: String,
        password: String = "12345678",
    ): AuthResponse {
        val start =
            authService.registerStart(
                username = username,
                email = email,
                password = password,
                device = null,
                userAgent = null,
                ipAddress = null,
            )
        return authService.registerVerify(Uuid.parse(start.challengeId), TEST_VERIFICATION_CODE)
    }

    private fun verifier() =
        JWT
            .require(Algorithm.HMAC256(tokenConfig.secret))
            .withAudience(tokenConfig.audience)
            .withIssuer(tokenConfig.issuer)
            .build()

    @Test
    fun `register creates user successfully`() {
        val response = registerVerified("testuser", "test@test.com", "12345678")
        assertNotNull(response.accessToken)
        assertTrue(response.accessToken.isNotEmpty())
        assertTrue(response.refreshToken.isNotEmpty())
        assertEquals("testuser", response.username)
    }

    @Test
    fun `registration writes user timestamps as the same epoch read by profile`() {
        val originalTimeZone = JvmTimeZone.getDefault()
        try {
            JvmTimeZone.setDefault(JvmTimeZone.getTimeZone("Asia/Shanghai"))
            val fixedNow = Instant.parse("2026-02-03T04:05:06Z")
            val service = newAuthService(clock = { fixedNow })
            val start =
                service.registerStart(
                    username = "epochuser",
                    email = "epoch@test.com",
                    password = "12345678",
                    device = null,
                    userAgent = null,
                    ipAddress = null,
                )
            val response = service.registerVerify(Uuid.parse(start.challengeId), TEST_VERIFICATION_CODE)

            val profile = UserService().getProfile(Uuid.parse(response.userId))
            assertEquals(fixedNow.toEpochMilliseconds(), profile.emailVerifiedAt)
            assertEquals(fixedNow.toEpochMilliseconds(), profile.passwordUpdatedAt)
        } finally {
            JvmTimeZone.setDefault(originalTimeZone)
        }
    }

    @Test
    fun `register defaults nickname to username`() {
        val response = registerVerified("TestUser", "test@test.com", "12345678")

        val row =
            transaction(database) {
                Users.selectAll().where { Users.id eq Uuid.parse(response.userId) }.single()
            }
        assertEquals("TestUser", row[Users.username])
        assertEquals("TestUser", row[Users.nickname])
    }

    @Test
    fun `register issues typed tokens with sid and version`() {
        val response = registerVerified("testuser", "test@test.com", "12345678")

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
        registerVerified("testuser", "test@test.com", "12345678")
        assertFailsWith<ConflictException> {
            registerVerified("testuser", "other@test.com", "12345678")
        }
    }

    @Test
    fun `register with duplicate email throws ConflictException`() {
        registerVerified("user1", "test@test.com", "12345678")
        assertFailsWith<ConflictException> {
            registerVerified("user2", "test@test.com", "12345678")
        }
    }

    @Test
    fun `register with short password throws ValidationException`() {
        assertFailsWith<ValidationException> {
            registerVerified("testuser", "test@test.com", "123")
        }
    }

    @Test
    fun `register enforces password length bounds`() {
        assertFailsWith<ValidationException> {
            registerVerified("shortpw", "short@test.com", "1234567")
        }
        assertFailsWith<ValidationException> {
            registerVerified("longpw", "long@test.com", "a".repeat(129))
        }

        registerVerified("minpw", "min@test.com", "12345678")
        registerVerified("maxpw", "max@test.com", "a".repeat(128))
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
                "张三",
            )
        invalidUsernames.forEachIndexed { index, username ->
            assertFailsWith<ValidationException> {
                registerVerified(username, "invalid$index@test.com", "12345678")
            }
        }

        val invalidEmails = listOf("not-an-email", "a@b", "a b@c.com", "a@b.com".repeat(20))
        invalidEmails.forEachIndexed { index, email ->
            assertFailsWith<ValidationException> {
                registerVerified("emailuser$index", email, "12345678")
            }
        }

        val response = registerVerified("User123", "  User@Example.COM  ", "12345678")
        assertEquals("User123", response.username)
        val row =
            transaction(database) {
                Users.selectAll().where { Users.id eq Uuid.parse(response.userId) }.single()
            }
        assertEquals("User123", row[Users.username])
        assertEquals("user123", row[Users.usernameNormalized])
        assertEquals("user@example.com", row[Users.email])
        assertEquals("user@example.com", row[Users.emailNormalized])
    }

    @Test
    fun `register start reports normalized username and email conflicts before sending a code`() {
        registerVerified("TestUser", "Test@Test.com", "12345678")
        val intentsBefore = registrationIntentCount()
        val challengesBefore = verificationChallengeCount()
        val outboxBefore = emailOutboxCount()

        val usernameConflict =
            assertFailsWith<ConflictException> {
                registerVerified("testuser", "other@test.com", "12345678")
            }
        val emailConflict =
            assertFailsWith<ConflictException> {
                registerVerified("otheruser", " test@test.com ", "12345678")
            }

        assertEquals("Username or email already exists", usernameConflict.message)
        assertEquals(usernameConflict.message, emailConflict.message)
        assertEquals(
            RegistrationConflictDetails(emailRegistered = false, usernameRegistered = true),
            usernameConflict.conflict,
        )
        assertEquals(
            RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false),
            emailConflict.conflict,
        )
        assertEquals(intentsBefore, registrationIntentCount())
        assertEquals(challengesBefore, verificationChallengeCount())
        assertEquals(outboxBefore, emailOutboxCount())
    }

    @Test
    fun `register start reports both conflicts without creating registration state`() {
        registerVerified("testuser", "test@test.com", "12345678")

        val conflict =
            assertFailsWith<ConflictException> {
                authService.registerStart(
                    username = "testuser",
                    email = "test@test.com",
                    password = "12345678",
                    device = null,
                    userAgent = null,
                    ipAddress = "127.0.0.1",
                )
            }

        assertEquals(
            RegistrationConflictDetails(emailRegistered = true, usernameRegistered = true),
            conflict.conflict,
        )
        assertEquals(1, registrationIntentCount())
        assertEquals(1, verificationChallengeCount())
        assertEquals(1, emailOutboxCount())
    }

    @Test
    fun `register verify reports a conflict when another account wins the race`() {
        val start =
            authService.registerStart(
                username = "raceuser",
                email = "race@test.com",
                password = "12345678",
                device = null,
                userAgent = null,
                ipAddress = "127.0.0.1",
            )
        transaction(database) {
            Users.insert {
                it[id] = Uuid.random()
                it[username] = "winner"
                it[usernameNormalized] = "winner"
                it[email] = "race@test.com"
                it[emailNormalized] = "race@test.com"
                it[passwordHash] = TEST_PASSWORD_UTILS.hashPassword("12345678")
            }
        }

        val conflict =
            assertFailsWith<ConflictException> {
                authService.registerVerify(Uuid.parse(start.challengeId), TEST_VERIFICATION_CODE)
            }

        assertEquals(
            RegistrationConflictDetails(emailRegistered = true, usernameRegistered = false),
            conflict.conflict,
        )
        assertEquals(1, userCount())
    }

    @Test
    fun `register verify reports a username race conflict`() {
        val start =
            authService.registerStart(
                username = "raceuser",
                email = "race@test.com",
                password = "12345678",
                device = null,
                userAgent = null,
                ipAddress = "127.0.0.1",
            )
        transaction(database) {
            Users.insert {
                it[id] = Uuid.random()
                it[username] = "raceuser"
                it[usernameNormalized] = "raceuser"
                it[email] = "winner@test.com"
                it[emailNormalized] = "winner@test.com"
                it[passwordHash] = TEST_PASSWORD_UTILS.hashPassword("12345678")
            }
        }

        val conflict =
            assertFailsWith<ConflictException> {
                authService.registerVerify(Uuid.parse(start.challengeId), TEST_VERIFICATION_CODE)
            }

        assertEquals(
            RegistrationConflictDetails(emailRegistered = false, usernameRegistered = true),
            conflict.conflict,
        )
        assertEquals(1, userCount())
    }

    @Test
    fun `concurrent duplicate registration reports a username conflict`() {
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
                            registerVerified("raceuser", "race$index@test.com", "12345678")
                            successes.incrementAndGet()
                        } catch (cause: ConflictException) {
                            assertEquals("Username or email already exists", cause.message)
                            assertEquals(false, cause.conflict?.emailRegistered)
                            assertEquals(true, cause.conflict?.usernameRegistered)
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
        registerVerified("testuser", "test@test.com", "12345678")
        val response = authService.login("testuser", "12345678", device = null, userAgent = "TestDevice", ipAddress = "127.0.0.1")
        assertTrue(response.accessToken.isNotEmpty())
        assertEquals("testuser", response.username)
    }

    @Test
    fun `login with wrong password throws UnauthorizedException`() {
        registerVerified("testuser", "test@test.com", "12345678")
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
        val service = newAuthService(passwordUtils = passwordUtils)

        assertFailsWith<UnauthorizedException> {
            service.login("missing", "wrong", device = null, userAgent = null, ipAddress = "127.0.0.1")
        }
        assertFailsWith<UnauthorizedException> {
            service.login("missing@example.com", "wrong", device = null, userAgent = null, ipAddress = "127.0.0.1")
        }

        verify(exactly = 2) { passwordUtils.verifyDummy("wrong") }
    }

    @Test
    fun `login log identifiers are masked for usernames and emails`() {
        assertEquals("Al••••", authService.maskIdentifier("  Alice  "))
        assertEquals("••••", authService.maskIdentifier("al"))
        assertEquals("ali••••@example.com", authService.maskIdentifier("alice@example.com"))
    }

    @Test
    fun `login uses the same unauthorized message for missing user and wrong password`() {
        registerVerified("testuser", "test@test.com", "12345678")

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
        registerVerified("TestUser", "test@test.com", "12345678")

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
    fun `login accepts email as the identifier and returns the canonical username`() {
        registerVerified("emailuser", "Email@Example.com", "12345678")

        val response =
            authService.login(
                "  EMAIL@example.com  ",
                "12345678",
                device = null,
                userAgent = null,
                ipAddress = "127.0.0.1",
            )

        assertEquals("emailuser", response.username)
    }

    @Test
    fun `login prefers email over a colliding legacy username and falls back to username`() {
        registerVerified("emailowner", "shared@test.com", "12345678")
        transaction(database) {
            Users.insert {
                it[id] = Uuid.random()
                it[username] = "shared@test.com"
                it[usernameNormalized] = "shared@test.com"
                it[email] = "legacy-owner@test.com"
                it[emailNormalized] = "legacy-owner@test.com"
                it[passwordHash] = TEST_PASSWORD_UTILS.hashPassword("123456")
            }
            Users.insert {
                it[id] = Uuid.random()
                it[username] = "onlylegacy@test.com"
                it[usernameNormalized] = "onlylegacy@test.com"
                it[email] = "onlylegacy-owner@test.com"
                it[emailNormalized] = "onlylegacy-owner@test.com"
                it[passwordHash] = TEST_PASSWORD_UTILS.hashPassword("123456")
            }
        }

        val emailWinner =
            authService.login(
                "shared@test.com",
                "12345678",
                device = null,
                userAgent = null,
                ipAddress = "127.0.0.1",
            )
        val legacyFallback =
            authService.login(
                "onlylegacy@test.com",
                "123456",
                device = null,
                userAgent = null,
                ipAddress = "127.0.0.1",
            )

        assertEquals("emailowner", emailWinner.username)
        assertEquals("onlylegacy@test.com", legacyFallback.username)
    }

    @Test
    fun `login lockout is shared between username and email`() {
        registerVerified("lockuser", "lock@test.com", "12345678")
        val ipAddress = "127.0.0.1"

        repeat(DEFAULT_TEST_RATE_LIMIT_CONFIG.login.maxFailures) { index ->
            val identifier = if (index % 2 == 0) "lockuser" else "lock@test.com"
            assertFailsWith<UnauthorizedException> {
                authService.login(identifier, "wrong", device = null, userAgent = null, ipAddress = ipAddress)
            }
        }

        assertFailsWith<RateLimitedException> {
            authService.login("lock@test.com", "12345678", device = null, userAgent = null, ipAddress = ipAddress)
        }
    }

    @Test
    fun `login rejects passwords over the maximum length`() {
        registerVerified("testuser", "test@test.com", "12345678")

        assertFailsWith<ValidationException> {
            authService.login("testuser", "a".repeat(129), device = null, userAgent = null, ipAddress = "127.0.0.1")
        }
    }

    @Test
    fun `login accepts legacy six character password and rehashes old hash`() {
        val currentPasswordUtils = PasswordUtils(2_000)
        val service =
            newAuthService(
                passwordUtils = currentPasswordUtils,
                passwordConfig = PasswordConfig(iterations = 2_000),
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
        registerVerified("testuser", "test@test.com", "12345678")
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
        val registered = registerVerified("testuser", "test@test.com", "12345678")

        val refreshed = authService.refreshAccessToken(registered.refreshToken)

        assertTrue(refreshed.accessToken.isNotEmpty())
        assertTrue(refreshed.refreshToken.isNotEmpty())
        assertNotEquals(registered.refreshToken, refreshed.refreshToken)
        assertEquals(2, verifier().verify(refreshed.refreshToken).getClaim("ver").asInt())
    }

    @Test
    fun `refresh token expiry does not exceed session absolute expiry`() {
        val registered = registerVerified("testuser", "test@test.com", "12345678")
        val firstRefresh = verifier().verify(registered.refreshToken)
        val sessionId = Uuid.parse(firstRefresh.getClaim("sid").asString()!!)
        val sessionExpiresAt =
            transaction {
                UserSessions.selectAll().where { UserSessions.id eq sessionId }.single()[UserSessions.expiresAt]!!
                    .toInstant(TimeZone.UTC, TransitionHandler.USE_OFFSET_BEFORE)
            }
        assertTrue(firstRefresh.expiresAt.time <= sessionExpiresAt.toEpochMilliseconds())

        val refreshed = authService.refreshAccessToken(registered.refreshToken)
        val secondRefresh = verifier().verify(refreshed.refreshToken)
        assertTrue(secondRefresh.expiresAt.time <= sessionExpiresAt.toEpochMilliseconds())
    }

    @Test
    fun `refresh with old token after rotation revokes session`() {
        val registered = registerVerified("testuser", "test@test.com", "12345678")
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
        val registered = registerVerified("testuser", "test@test.com", "12345678")
        val userId = Uuid.parse(registered.userId)
        val session = sessionService.getSessions(userId, Uuid.random()).single()
        sessionService.revokeSession(userId, Uuid.parse(session.id))

        assertFailsWith<UnauthorizedException> {
            authService.refreshAccessToken(registered.refreshToken)
        }
    }

    @Test
    fun `refresh after session expiry fails`() {
        val registered = registerVerified("testuser", "test@test.com", "12345678")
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

    private fun registrationIntentCount(): Int =
        transaction(database) {
            RegistrationIntents.selectAll().count().toInt()
        }

    private fun verificationChallengeCount(): Int =
        transaction(database) {
            EmailVerificationChallenges.selectAll().count().toInt()
        }

    private fun emailOutboxCount(): Int =
        transaction(database) {
            EmailOutbox.selectAll().count().toInt()
        }

    private fun userCount(): Int =
        transaction(database) {
            Users.selectAll().count().toInt()
        }
}
