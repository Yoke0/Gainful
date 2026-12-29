package com.yoke.gainful.server.feature.auth

import com.yoke.gainful.server.infra.database.EmailVerificationChallenges
import com.yoke.gainful.server.infra.database.PasswordResetTickets
import com.yoke.gainful.server.infra.database.RegistrationIntents
import com.yoke.gainful.server.infra.email.EmailOutboxService
import com.yoke.gainful.server.infra.email.EmailTemplate
import com.yoke.gainful.server.infra.http.RateLimitedException
import com.yoke.gainful.server.infra.http.VerificationException
import com.yoke.gainful.server.infra.security.token.TokenConfig
import com.yoke.gainful.server.infra.util.EmailMasking
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.vendors.ForUpdateOption
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

enum class VerificationPurpose {
    REGISTER,
    CHANGE_EMAIL_OLD,
    CHANGE_EMAIL_NEW,
    VERIFY_EMAIL,
    RESET_PASSWORD,
}

data class VerificationConfig(
    val codeTtlMillis: Long = 600_000,
    val resendIntervalMillis: Long = 60_000,
    val maxAttempts: Int = 5,
    val registrationIntentTtlMillis: Long = 1_800_000,
    val resetTicketTtlMillis: Long = 300_000,
    val emailSendWindowMillis: Long = 900_000,
    val emailSendMax: Int = 5,
    val maxResends: Int = 3,
    val maxChallengeLifetimeMillis: Long = 1_800_000,
)

data class VerificationChallenge(
    val id: Uuid,
    val purpose: VerificationPurpose,
    val maskedEmail: String,
    val expiresAt: Instant,
    val resendAfterSeconds: Int,
)

data class VerifiedChallenge(
    val id: Uuid,
    val purpose: VerificationPurpose,
    val userId: Uuid?,
    val registrationIntentId: Uuid?,
    val targetEmail: String,
    val newEmail: String?,
    val sessionId: Uuid?,
)

private object VerificationCodeGenerator {
    private val random = SecureRandom()

    fun generate(): String = random.nextInt(1_000_000).toString().padStart(6, '0')
}

class VerificationService(
    private val tokenConfig: TokenConfig,
    private val emailOutboxService: EmailOutboxService,
    private val config: VerificationConfig = VerificationConfig(),
    private val clock: () -> Instant = { Clock.System.now() },
    private val codeGenerator: () -> String = VerificationCodeGenerator::generate,
) {
    val registrationIntentTtlMillis: Long
        get() = config.registrationIntentTtlMillis

    val resetTicketTtlMillis: Long
        get() = config.resetTicketTtlMillis

    fun assertCanSend(email: String) {
        val now = clock()
        val cutoff = (now - config.emailSendWindowMillis.milliseconds).toLocalDateTime(TimeZone.UTC)
        val count =
            transaction {
                EmailVerificationChallenges
                    .selectAll()
                    .where {
                        (EmailVerificationChallenges.targetEmailNormalized eq email) and
                            (EmailVerificationChallenges.createdAt greaterEq cutoff)
                    }.count()
            }
        if (count >= config.emailSendMax) {
            throw RateLimitedException(
                "Too many verification emails requested",
                retryAfterSeconds = (config.emailSendWindowMillis / 1_000).coerceAtLeast(1),
            )
        }
    }

    fun createChallenge(
        purpose: VerificationPurpose,
        targetEmail: String,
        userId: Uuid? = null,
        registrationIntentId: Uuid? = null,
        newEmail: String? = null,
        sessionId: Uuid? = null,
        requestIp: String? = null,
        locale: String = "zh",
        sendEmail: Boolean = true,
        invalidateExisting: Boolean = true,
    ): VerificationChallenge {
        val now = clock()
        val nowLocal = now.toLocalDateTime(TimeZone.UTC)
        val expiresAt = now + config.codeTtlMillis.milliseconds
        assertCanSend(targetEmail)

        val challengeId = Uuid.random()
        val code = codeGenerator()
        val codeHash = hashCode(challengeId, code)
        transaction {
            if (invalidateExisting) {
                if (userId != null) {
                    EmailVerificationChallenges.update({
                        (EmailVerificationChallenges.userId eq userId) and
                            (EmailVerificationChallenges.purpose eq purpose.name) and
                            EmailVerificationChallenges.consumedAt.isNull() and
                            EmailVerificationChallenges.invalidatedAt.isNull()
                    }) {
                        it[EmailVerificationChallenges.invalidatedAt] = nowLocal
                    }
                } else {
                    EmailVerificationChallenges.update({
                        EmailVerificationChallenges.userId.isNull() and
                            (EmailVerificationChallenges.purpose eq purpose.name) and
                            (EmailVerificationChallenges.targetEmailNormalized eq targetEmail) and
                            EmailVerificationChallenges.consumedAt.isNull() and
                            EmailVerificationChallenges.invalidatedAt.isNull()
                    }) {
                        it[EmailVerificationChallenges.invalidatedAt] = nowLocal
                    }
                }
            }

            EmailVerificationChallenges.insert {
                it[EmailVerificationChallenges.id] = challengeId
                it[EmailVerificationChallenges.purpose] = purpose.name
                it[EmailVerificationChallenges.userId] = userId
                it[EmailVerificationChallenges.registrationIntentId] = registrationIntentId
                it[EmailVerificationChallenges.targetEmailNormalized] = targetEmail
                it[EmailVerificationChallenges.newEmailNormalized] = newEmail
                it[EmailVerificationChallenges.sessionId] = sessionId
                it[EmailVerificationChallenges.codeHash] = codeHash
                it[EmailVerificationChallenges.expiresAt] = expiresAt.toLocalDateTime(TimeZone.UTC)
                it[EmailVerificationChallenges.attempts] = 0
                it[EmailVerificationChallenges.resendCount] = 0
                it[EmailVerificationChallenges.createdAt] = nowLocal
                it[EmailVerificationChallenges.lastSentAt] = nowLocal
                it[EmailVerificationChallenges.requestIp] = requestIp
            }
            if (sendEmail) {
                emailOutboxService.enqueue(
                    toEmail = targetEmail,
                    template = templateFor(purpose),
                    code = code,
                    locale = locale,
                    now = now,
                )
            }
        }
        return VerificationChallenge(
            id = challengeId,
            purpose = purpose,
            maskedEmail = EmailMasking.mask(targetEmail),
            expiresAt = expiresAt,
            resendAfterSeconds = (config.resendIntervalMillis / 1_000).toInt(),
        )
    }

    fun verifyCode(
        challengeId: Uuid,
        code: String,
        purpose: VerificationPurpose,
        userId: Uuid? = null,
        sessionId: Uuid? = null,
    ): VerifiedChallenge {
        val now = clock()
        val nowLocal = now.toLocalDateTime(TimeZone.UTC)
        val outcome =
            transaction {
                val row =
                    EmailVerificationChallenges
                        .selectAll()
                        .where { EmailVerificationChallenges.id eq challengeId }
                        .forUpdate(ForUpdateOption.ForUpdate)
                        .singleOrNull()
                        ?: return@transaction VerifyOutcome.Invalid
                if (
                    row[EmailVerificationChallenges.purpose] != purpose.name ||
                    row[EmailVerificationChallenges.consumedAt] != null ||
                    row[EmailVerificationChallenges.invalidatedAt] != null ||
                    (userId != null && row[EmailVerificationChallenges.userId] != userId) ||
                    (sessionId != null && row[EmailVerificationChallenges.sessionId] != sessionId)
                ) {
                    return@transaction VerifyOutcome.Invalid
                }
                if (row[EmailVerificationChallenges.attempts] >= config.maxAttempts) {
                    return@transaction VerifyOutcome.Locked
                }
                if (row[EmailVerificationChallenges.expiresAt] <= nowLocal) {
                    return@transaction VerifyOutcome.Expired
                }
                val expected = row[EmailVerificationChallenges.codeHash]
                val actual = hashCode(challengeId, code)
                val matches =
                    MessageDigest.isEqual(
                        expected.toByteArray(Charsets.UTF_8),
                        actual.toByteArray(Charsets.UTF_8),
                    )
                if (!matches) {
                    val attempts = row[EmailVerificationChallenges.attempts] + 1
                    EmailVerificationChallenges.update({
                        EmailVerificationChallenges.id eq challengeId
                    }) {
                        it[EmailVerificationChallenges.attempts] = attempts
                    }
                    if (attempts >= config.maxAttempts) {
                        VerifyOutcome.Locked
                    } else {
                        VerifyOutcome.InvalidWithAttempts(config.maxAttempts - attempts)
                    }
                } else {
                    val consumed =
                        EmailVerificationChallenges.update({
                            (EmailVerificationChallenges.id eq challengeId) and
                                EmailVerificationChallenges.consumedAt.isNull() and
                                EmailVerificationChallenges.invalidatedAt.isNull()
                        }) {
                            it[EmailVerificationChallenges.consumedAt] = nowLocal
                        }
                    if (consumed == 0) {
                        return@transaction VerifyOutcome.Invalid
                    }
                    VerifyOutcome.Valid(
                        VerifiedChallenge(
                            id = challengeId,
                            purpose = purpose,
                            userId = row[EmailVerificationChallenges.userId],
                            registrationIntentId = row[EmailVerificationChallenges.registrationIntentId],
                            targetEmail = row[EmailVerificationChallenges.targetEmailNormalized],
                            newEmail = row[EmailVerificationChallenges.newEmailNormalized],
                            sessionId = row[EmailVerificationChallenges.sessionId],
                        ),
                    )
                }
            }
        return when (outcome) {
            is VerifyOutcome.Valid -> {
                outcome.challenge
            }

            VerifyOutcome.Invalid -> {
                throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
            }

            is VerifyOutcome.InvalidWithAttempts -> {
                throw VerificationException(
                    "VERIFICATION_INVALID",
                    "Verification code is invalid",
                    attemptsRemaining = outcome.remaining,
                )
            }

            VerifyOutcome.Locked -> {
                throw VerificationException(
                    "VERIFICATION_LOCKED",
                    "Too many verification attempts; request a new code",
                    attemptsRemaining = 0,
                )
            }

            VerifyOutcome.Expired -> {
                throw VerificationException("VERIFICATION_EXPIRED", "Verification code has expired")
            }
        }
    }

    fun resendCode(
        challengeId: Uuid,
        purpose: VerificationPurpose,
        userId: Uuid? = null,
        sessionId: Uuid? = null,
        locale: String = "zh",
    ): VerificationChallenge {
        val now = clock()
        val nowLocal = now.toLocalDateTime(TimeZone.UTC)
        val outcome =
            transaction {
                val row =
                    EmailVerificationChallenges
                        .selectAll()
                        .where { EmailVerificationChallenges.id eq challengeId }
                        .forUpdate(ForUpdateOption.ForUpdate)
                        .singleOrNull()
                        ?: return@transaction ResendOutcome.Invalid
                if (
                    row[EmailVerificationChallenges.purpose] != purpose.name ||
                    row[EmailVerificationChallenges.consumedAt] != null ||
                    row[EmailVerificationChallenges.invalidatedAt] != null ||
                    (userId != null && row[EmailVerificationChallenges.userId] != userId) ||
                    (sessionId != null && row[EmailVerificationChallenges.sessionId] != sessionId)
                ) {
                    return@transaction ResendOutcome.Invalid
                }
                val registrationIntentId = row[EmailVerificationChallenges.registrationIntentId]
                if (registrationIntentId != null) {
                    val intent =
                        RegistrationIntents
                            .selectAll()
                            .where { RegistrationIntents.id eq registrationIntentId }
                            .singleOrNull()
                    if (
                        intent == null ||
                        intent[RegistrationIntents.consumedAt] != null ||
                        intent[RegistrationIntents.expiresAt] <= nowLocal
                    ) {
                        return@transaction ResendOutcome.Expired
                    }
                }
                val absoluteExpiry =
                    row[EmailVerificationChallenges.createdAt].toInstant(TimeZone.UTC, TransitionHandler.USE_OFFSET_BEFORE) +
                        config.maxChallengeLifetimeMillis.milliseconds
                if (now >= absoluteExpiry) {
                    return@transaction ResendOutcome.Expired
                }
                if (row[EmailVerificationChallenges.resendCount] >= config.maxResends) {
                    return@transaction ResendOutcome.Locked
                }
                val nextAllowed =
                    row[EmailVerificationChallenges.lastSentAt].toInstant(TimeZone.UTC, TransitionHandler.USE_OFFSET_BEFORE) +
                        config.resendIntervalMillis.milliseconds
                if (now < nextAllowed) {
                    val remaining = ((nextAllowed - now).inWholeSeconds + 1).toInt()
                    return@transaction ResendOutcome.TooSoon(remaining)
                }

                val expiresAt =
                    minOf(now + config.codeTtlMillis.milliseconds, absoluteExpiry)
                val code = codeGenerator()
                EmailVerificationChallenges.update({
                    EmailVerificationChallenges.id eq challengeId
                }) {
                    it[EmailVerificationChallenges.codeHash] = hashCode(challengeId, code)
                    it[EmailVerificationChallenges.expiresAt] = expiresAt.toLocalDateTime(TimeZone.UTC)
                    it[EmailVerificationChallenges.attempts] = 0
                    it[EmailVerificationChallenges.resendCount] = row[EmailVerificationChallenges.resendCount] + 1
                    it[EmailVerificationChallenges.lastSentAt] = nowLocal
                }
                if (row[EmailVerificationChallenges.userId] != null || registrationIntentId != null) {
                    emailOutboxService.enqueue(
                        toEmail = row[EmailVerificationChallenges.targetEmailNormalized],
                        template = templateFor(purpose),
                        code = code,
                        locale = locale,
                        now = now,
                    )
                }
                ResendOutcome.Success(
                    VerificationChallenge(
                        id = challengeId,
                        purpose = purpose,
                        maskedEmail = EmailMasking.mask(row[EmailVerificationChallenges.targetEmailNormalized]),
                        expiresAt = expiresAt,
                        resendAfterSeconds = (config.resendIntervalMillis / 1_000).toInt(),
                    ),
                )
            }
        return when (outcome) {
            is ResendOutcome.Success -> {
                outcome.challenge
            }

            ResendOutcome.Invalid -> {
                throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
            }

            ResendOutcome.Expired -> {
                throw VerificationException("VERIFICATION_EXPIRED", "Verification has expired; start again")
            }

            ResendOutcome.Locked -> {
                throw VerificationException(
                    "VERIFICATION_LOCKED",
                    "Too many verification code requests; start again",
                )
            }

            is ResendOutcome.TooSoon -> {
                throw RateLimitedException(
                    "Verification code was sent recently",
                    retryAfterSeconds = outcome.remainingSeconds.coerceAtLeast(1).toLong(),
                )
            }
        }
    }

    fun invalidateChallenges(
        userId: Uuid,
        purposes: Set<VerificationPurpose>,
    ) {
        if (purposes.isEmpty()) return
        val nowLocal = clock().toLocalDateTime(TimeZone.UTC)
        val purposeCondition =
            purposes
                .map { EmailVerificationChallenges.purpose eq it.name }
                .reduce { acc, condition -> acc or condition }
        transaction {
            EmailVerificationChallenges.update({
                (EmailVerificationChallenges.userId eq userId) and
                    purposeCondition and
                    EmailVerificationChallenges.consumedAt.isNull() and
                    EmailVerificationChallenges.invalidatedAt.isNull()
            }) {
                it[EmailVerificationChallenges.invalidatedAt] = nowLocal
            }
        }
    }

    fun getPurpose(
        challengeId: Uuid,
        userId: Uuid? = null,
        sessionId: Uuid? = null,
    ): VerificationPurpose {
        val purpose =
            transaction {
                val row =
                    EmailVerificationChallenges
                        .selectAll()
                        .where { EmailVerificationChallenges.id eq challengeId }
                        .singleOrNull()
                        ?: return@transaction null
                if (
                    row[EmailVerificationChallenges.consumedAt] != null ||
                    row[EmailVerificationChallenges.invalidatedAt] != null ||
                    (userId != null && row[EmailVerificationChallenges.userId] != userId) ||
                    (sessionId != null && row[EmailVerificationChallenges.sessionId] != sessionId)
                ) {
                    return@transaction null
                }
                row[EmailVerificationChallenges.purpose]
            } ?: throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
        return runCatching { VerificationPurpose.valueOf(purpose) }.getOrElse {
            throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
        }
    }

    fun cleanupExpired(): Int {
        val cutoff = (clock() - 1.days).toLocalDateTime(TimeZone.UTC)
        return transaction {
            var removed = 0
            removed +=
                PasswordResetTickets.deleteWhere {
                    (PasswordResetTickets.expiresAt less cutoff) or
                        (
                            PasswordResetTickets.consumedAt.isNotNull() and
                                (PasswordResetTickets.consumedAt less cutoff)
                        )
                }
            removed +=
                EmailVerificationChallenges.deleteWhere {
                    (EmailVerificationChallenges.expiresAt less cutoff) or
                        (
                            EmailVerificationChallenges.consumedAt.isNotNull() and
                                (EmailVerificationChallenges.consumedAt less cutoff)
                        ) or
                        (
                            EmailVerificationChallenges.invalidatedAt.isNotNull() and
                                (EmailVerificationChallenges.invalidatedAt less cutoff)
                        )
                }
            removed +=
                RegistrationIntents.deleteWhere {
                    (RegistrationIntents.expiresAt less cutoff) or
                        (
                            RegistrationIntents.consumedAt.isNotNull() and
                                (RegistrationIntents.consumedAt less cutoff)
                        )
                }
            removed
        }
    }

    private fun hashCode(
        challengeId: Uuid,
        code: String,
    ): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(tokenConfig.secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return Base64.getEncoder().encodeToString(mac.doFinal("$challengeId:$code".toByteArray(Charsets.UTF_8)))
    }

    private fun templateFor(purpose: VerificationPurpose): EmailTemplate =
        when (purpose) {
            VerificationPurpose.REGISTER -> EmailTemplate.REGISTER
            VerificationPurpose.CHANGE_EMAIL_OLD -> EmailTemplate.EMAIL_CHANGE_OLD
            VerificationPurpose.CHANGE_EMAIL_NEW -> EmailTemplate.EMAIL_CHANGE_NEW
            VerificationPurpose.VERIFY_EMAIL -> EmailTemplate.VERIFY_EMAIL
            VerificationPurpose.RESET_PASSWORD -> EmailTemplate.RESET_PASSWORD
        }

    private sealed interface VerifyOutcome {
        data class Valid(val challenge: VerifiedChallenge) : VerifyOutcome

        data object Invalid : VerifyOutcome

        data class InvalidWithAttempts(val remaining: Int) : VerifyOutcome

        data object Locked : VerifyOutcome

        data object Expired : VerifyOutcome
    }

    private sealed interface ResendOutcome {
        data class Success(val challenge: VerificationChallenge) : ResendOutcome

        data object Invalid : ResendOutcome

        data object Expired : ResendOutcome

        data object Locked : ResendOutcome

        data class TooSoon(val remainingSeconds: Int) : ResendOutcome
    }
}
