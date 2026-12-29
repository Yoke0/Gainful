package com.yoke.gainful.server.feature.auth

import com.yoke.gainful.server.DEFAULT_TEST_RATE_LIMIT_CONFIG
import com.yoke.gainful.server.infra.database.LoginAttempts
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.uuid.Uuid

class LoginAttemptServiceTest {
    private lateinit var database: Database
    private lateinit var service: LoginAttemptService
    private var now = Instant.parse("2026-01-01T00:00:00Z")

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:login_attempt_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(LoginAttempts)
        }
        now = Instant.parse("2026-01-01T00:00:00Z")
        service = LoginAttemptService(DEFAULT_TEST_RATE_LIMIT_CONFIG.login) { now }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(LoginAttempts)
        }
    }

    @Test
    fun `account locks after five failures and normalizes username`() {
        repeat(4) {
            service.recordFailure("127.0.0.1", " Alice ")
        }
        assertFalse(service.checkLoginAllowed("127.0.0.1", "alice").isLocked)

        service.recordFailure("127.0.0.1", "ALICE")

        val decision = service.checkLoginAllowed("127.0.0.1", "  alice  ")
        assertTrue(decision.isLocked)
        assertEquals(900, decision.retryAfterSeconds)
        assertEquals(5, accountFailureCount())
    }

    @Test
    fun `locked account resets after lock expiry`() {
        repeat(5) {
            service.recordFailure("127.0.0.1", "alice")
        }
        assertTrue(service.checkLoginAllowed("127.0.0.1", "alice").isLocked)

        now = now.plus(15.minutes)

        assertFalse(service.checkLoginAllowed("127.0.0.1", "alice").isLocked)
        service.recordFailure("127.0.0.1", "alice")
        assertEquals(1, accountFailureCount())
    }

    @Test
    fun `successful login resets account failures`() {
        repeat(4) {
            service.recordFailure("127.0.0.1", "alice")
        }
        service.recordSuccess("127.0.0.1", "alice")
        repeat(4) {
            service.recordFailure("127.0.0.1", "alice")
        }

        assertFalse(service.checkLoginAllowed("127.0.0.1", "alice").isLocked)
        assertEquals(4, accountFailureCount())
    }

    @Test
    fun `success does not reset IP failure total`() {
        service =
            LoginAttemptService(
                DEFAULT_TEST_RATE_LIMIT_CONFIG.login.copy(ipMaxFailures = 3),
            ) { now }
        repeat(2) { index ->
            service.recordFailure("127.0.0.1", "user$index")
        }
        service.recordSuccess("127.0.0.1", "user0")
        service.recordFailure("127.0.0.1", "user2")

        val decision = service.checkLoginAllowed("127.0.0.1", "user3")
        assertTrue(decision.isLocked)
        assertEquals(900, decision.retryAfterSeconds)
    }

    @Test
    fun `IP total lock expires at window end`() {
        service =
            LoginAttemptService(
                DEFAULT_TEST_RATE_LIMIT_CONFIG.login.copy(ipMaxFailures = 2),
            ) { now }
        service.recordFailure("127.0.0.1", "alice")
        service.recordFailure("127.0.0.1", "bob")
        assertTrue(service.checkLoginAllowed("127.0.0.1", "carol").isLocked)

        now = now.plus(15.minutes)

        assertFalse(service.checkLoginAllowed("127.0.0.1", "carol").isLocked)
    }

    @Test
    fun `cleanup removes expired records`() {
        service.recordFailure("127.0.0.1", "alice")
        assertEquals(0, service.cleanupExpired())

        now = now.plus(15.minutes)

        assertEquals(2, service.cleanupExpired())
        val remaining =
            transaction(database) {
                LoginAttempts.selectAll().toList().size
            }
        assertEquals(0, remaining)
    }

    @Test
    fun `IPv6 and port variants normalize to the same lockout keys`() {
        repeat(4) {
            service.recordFailure("2001:db8::1", "alice")
        }
        service.recordFailure("2001:db8:0:0:0:0:0:1", "alice")

        assertTrue(service.checkLoginAllowed("2001:db8::1", "alice").isLocked)
        assertEquals(5, accountFailureCount())

        service = LoginAttemptService(DEFAULT_TEST_RATE_LIMIT_CONFIG.login.copy(ipMaxFailures = 2)) { now }
        service.recordFailure("203.0.113.1:1111", "bob")
        service.recordFailure("203.0.113.1:2222", "carol")

        assertTrue(service.checkLoginAllowed("203.0.113.1", "dave").isLocked)
    }

    private fun accountFailureCount(): Int =
        transaction(database) {
            LoginAttempts.selectAll().where { LoginAttempts.scope eq "login_account" }.single()[LoginAttempts.failureCount]
        }
}
