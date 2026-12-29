package com.yoke.gainful.server.feature.auth

import com.yoke.gainful.server.TEST_JWT_SECRET
import com.yoke.gainful.server.TEST_TOKEN_CONFIG
import com.yoke.gainful.server.infra.database.EmailOutbox
import com.yoke.gainful.server.infra.database.EmailVerificationChallenges
import com.yoke.gainful.server.infra.database.PasswordResetTickets
import com.yoke.gainful.server.infra.database.RegistrationIntents
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.email.EmailOutboxService
import com.yoke.gainful.server.infra.http.RateLimitedException
import com.yoke.gainful.server.infra.http.VerificationException
import com.yoke.gainful.server.infra.util.CodeCipher
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

class VerificationServiceTest {
    private lateinit var database: Database
    private lateinit var emailOutboxService: EmailOutboxService
    private var now: Instant = Instant.parse("2026-01-01T00:00:00Z")

    @BeforeTest
    fun setup() {
        now = Instant.parse("2026-01-01T00:00:00Z")
        database = Database.connect("jdbc:h2:mem:verification_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(
                Users,
                RegistrationIntents,
                EmailVerificationChallenges,
                PasswordResetTickets,
                EmailOutbox,
            )
        }
        emailOutboxService =
            EmailOutboxService(
                codeCipher = CodeCipher(TEST_JWT_SECRET),
                sentRetentionDays = 7,
                failedRetentionDays = 30,
            )
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(EmailOutbox, PasswordResetTickets, EmailVerificationChallenges, RegistrationIntents, Users)
        }
    }

    private fun service(code: () -> String = { "123456" }) =
        VerificationService(
            tokenConfig = TEST_TOKEN_CONFIG,
            emailOutboxService = emailOutboxService,
            clock = { now },
            codeGenerator = code,
        )

    @Test
    fun `challenge stores HMAC hash and encrypts the outbox code`() {
        val challenge = service().createChallenge(VerificationPurpose.REGISTER, "user@test.com")

        assertEquals("use••••@test.com", challenge.maskedEmail)
        transaction(database) {
            val row = EmailVerificationChallenges.selectAll().single()
            assertNotEquals("123456", row[EmailVerificationChallenges.codeHash])
            assertFalse(row[EmailVerificationChallenges.codeHash].contains("123456"))
            val outbox = EmailOutbox.selectAll().single()
            assertFalse(outbox[EmailOutbox.payload].contains("123456"))
            assertTrue(outbox[EmailOutbox.payload].contains("codeCiphertext"))
        }
    }

    @Test
    fun `wrong codes decrement attempts and lock the challenge`() {
        val verification = service()
        val challenge = verification.createChallenge(VerificationPurpose.RESET_PASSWORD, "user@test.com")

        val failures =
            (1..4).map {
                assertFailsWith<VerificationException> {
                    verification.verifyCode(challenge.id, "000000", VerificationPurpose.RESET_PASSWORD)
                }
            }
        assertEquals(listOf(4, 3, 2, 1), failures.map { it.attemptsRemaining })
        assertTrue(failures.all { it.code == "VERIFICATION_INVALID" })

        val locked =
            assertFailsWith<VerificationException> {
                verification.verifyCode(challenge.id, "000000", VerificationPurpose.RESET_PASSWORD)
            }
        assertEquals("VERIFICATION_LOCKED", locked.code)
        assertEquals(0, locked.attemptsRemaining)
        val correctAfterLock =
            assertFailsWith<VerificationException> {
                verification.verifyCode(challenge.id, "123456", VerificationPurpose.RESET_PASSWORD)
            }
        assertEquals("VERIFICATION_LOCKED", correctAfterLock.code)
    }

    @Test
    fun `code expires after ten minutes`() {
        val verification = service()
        val challenge = verification.createChallenge(VerificationPurpose.RESET_PASSWORD, "user@test.com")
        now += 10.minutes + 1.seconds

        val expired =
            assertFailsWith<VerificationException> {
                verification.verifyCode(challenge.id, "123456", VerificationPurpose.RESET_PASSWORD)
            }
        assertEquals("VERIFICATION_EXPIRED", expired.code)
    }

    @Test
    fun `resend resets attempts and invalidates the previous code`() {
        var code = "111111"
        val verification = service(code = { code })
        val challenge = verification.createChallenge(VerificationPurpose.RESET_PASSWORD, "user@test.com")
        assertFailsWith<VerificationException> {
            verification.verifyCode(challenge.id, "000000", VerificationPurpose.RESET_PASSWORD)
        }
        now += 60.seconds
        code = "222222"
        verification.resendCode(challenge.id, VerificationPurpose.RESET_PASSWORD)

        val oldCode =
            assertFailsWith<VerificationException> {
                verification.verifyCode(challenge.id, "111111", VerificationPurpose.RESET_PASSWORD)
            }
        assertEquals("VERIFICATION_INVALID", oldCode.code)
        val verified = verification.verifyCode(challenge.id, "222222", VerificationPurpose.RESET_PASSWORD)
        assertEquals(VerificationPurpose.RESET_PASSWORD, verified.purpose)
    }

    @Test
    fun `resend enforces the sixty second cooldown`() {
        val verification = service()
        val challenge = verification.createChallenge(VerificationPurpose.RESET_PASSWORD, "user@test.com")

        val tooSoon =
            assertFailsWith<RateLimitedException> {
                verification.resendCode(challenge.id, VerificationPurpose.RESET_PASSWORD)
            }
        assertTrue(tooSoon.retryAfter != null && tooSoon.retryAfter!! > 0)
    }

    @Test
    fun `send rate limit is five challenges per email per fifteen minutes`() {
        val verification = service()
        repeat(5) {
            verification.createChallenge(VerificationPurpose.RESET_PASSWORD, "user@test.com")
        }
        assertFailsWith<RateLimitedException> {
            verification.createChallenge(VerificationPurpose.RESET_PASSWORD, "user@test.com")
        }
    }

    @Test
    fun `registration resend stops when the registration intent expires`() {
        val intentId = Uuid.random()
        transaction(database) {
            RegistrationIntents.insert {
                it[RegistrationIntents.id] = intentId
                it[RegistrationIntents.username] = "user"
                it[RegistrationIntents.usernameNormalized] = "user"
                it[RegistrationIntents.emailNormalized] = "user@test.com"
                it[RegistrationIntents.passwordHash] = "hash"
                it[RegistrationIntents.passwordStrength] = "STRONG"
                it[RegistrationIntents.expiresAt] = now.toLocalDateTime(TimeZone.UTC)
            }
        }
        val verification = service()
        val challenge =
            verification.createChallenge(
                purpose = VerificationPurpose.REGISTER,
                targetEmail = "user@test.com",
                registrationIntentId = intentId,
            )
        now += 60.seconds

        val expired =
            assertFailsWith<VerificationException> {
                verification.resendCode(challenge.id, VerificationPurpose.REGISTER)
            }
        assertEquals("VERIFICATION_EXPIRED", expired.code)
    }

    @Test
    fun `cleanup removes expired verification challenges`() {
        val verification = service()
        verification.createChallenge(VerificationPurpose.RESET_PASSWORD, "user@test.com")
        now += 2.days

        verification.cleanupExpired()

        transaction(database) {
            assertEquals(0, EmailVerificationChallenges.selectAll().count().toInt())
        }
    }

    @Test
    fun `resend is capped per challenge`() {
        val verification = service()
        val challenge = verification.createChallenge(VerificationPurpose.RESET_PASSWORD, "user@test.com")
        repeat(3) {
            now += 60.seconds
            verification.resendCode(challenge.id, VerificationPurpose.RESET_PASSWORD)
        }
        now += 60.seconds

        val locked =
            assertFailsWith<VerificationException> {
                verification.resendCode(challenge.id, VerificationPurpose.RESET_PASSWORD)
            }
        assertEquals("VERIFICATION_LOCKED", locked.code)
    }

    @Test
    fun `resend cannot extend a challenge past its absolute lifetime`() {
        val verification = service()
        val challenge = verification.createChallenge(VerificationPurpose.RESET_PASSWORD, "user@test.com")
        now += 30.minutes + 1.seconds

        val expired =
            assertFailsWith<VerificationException> {
                verification.resendCode(challenge.id, VerificationPurpose.RESET_PASSWORD)
            }
        assertEquals("VERIFICATION_EXPIRED", expired.code)
    }
}
