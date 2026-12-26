package com.yoke.gainful.server.service

import com.yoke.gainful.api.EmailChangeStartResponse
import com.yoke.gainful.api.EmailChangeStep
import com.yoke.gainful.api.UserResponse
import com.yoke.gainful.api.VerifyCurrentEmailStartResponse
import com.yoke.gainful.server.config.PasswordConfig
import com.yoke.gainful.server.db.PasswordResetTickets
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.email.EmailTemplate
import com.yoke.gainful.server.plugins.ConflictException
import com.yoke.gainful.server.plugins.NotFoundException
import com.yoke.gainful.server.plugins.RateLimitedException
import com.yoke.gainful.server.plugins.ValidationException
import com.yoke.gainful.server.plugins.VerificationException
import com.yoke.gainful.server.util.PasswordStrengthEvaluator
import com.yoke.gainful.server.util.PasswordUtils
import com.yoke.gainful.server.util.UserValidation
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

class AccountSecurityService(
    private val sessionService: SessionService,
    private val loginAttemptService: LoginAttemptService,
    private val passwordUtils: PasswordUtils,
    private val passwordConfig: PasswordConfig,
    private val verificationService: VerificationService,
    private val emailOutboxService: EmailOutboxService,
    private val userService: UserService,
    private val clock: () -> Instant = { Clock.System.now() },
) {
    fun startEmailChange(
        userId: Uuid,
        currentSessionId: Uuid,
        username: String,
        currentPassword: String,
        newEmail: String,
        ipAddress: String?,
        locale: String,
    ): EmailChangeStartResponse =
        loginAttemptService.withLoginIpLock(ipAddress) {
            val decision = loginAttemptService.checkLoginAllowed(ipAddress, username)
            if (decision.isLocked) {
                throw RateLimitedException(
                    "Too many login attempts. Try again later.",
                    decision.retryAfterSeconds,
                )
            }
            val user = loadUser(userId)
            val normalizedNewEmail = UserValidation.validateEmail(newEmail)
            val currentEmail = user[Users.emailNormalized]
            if (normalizedNewEmail == currentEmail) {
                throw ValidationException("New email must be different from the current email")
            }
            if (currentPassword.length > passwordConfig.maxLength) {
                loginAttemptService.recordFailure(ipAddress, username)
                throw ValidationException("Password must be at most ${passwordConfig.maxLength} characters")
            }
            if (!passwordUtils.verifyPassword(currentPassword, user[Users.passwordHash])) {
                loginAttemptService.recordFailure(ipAddress, username)
                throw ValidationException(
                    "Current password is incorrect",
                    code = "CURRENT_PASSWORD_INVALID",
                )
            }
            loginAttemptService.recordSuccess(ipAddress, username)
            verificationService.invalidateChallenges(
                userId,
                setOf(VerificationPurpose.CHANGE_EMAIL_OLD, VerificationPurpose.CHANGE_EMAIL_NEW),
            )
            val verified = user[Users.emailVerifiedAt] != null
            val challenge =
                if (verified) {
                    verificationService.createChallenge(
                        purpose = VerificationPurpose.CHANGE_EMAIL_OLD,
                        targetEmail = currentEmail,
                        userId = userId,
                        newEmail = normalizedNewEmail,
                        sessionId = currentSessionId,
                        requestIp = ipAddress,
                        locale = locale,
                    )
                } else {
                    verificationService.createChallenge(
                        purpose = VerificationPurpose.CHANGE_EMAIL_NEW,
                        targetEmail = normalizedNewEmail,
                        userId = userId,
                        newEmail = normalizedNewEmail,
                        sessionId = currentSessionId,
                        requestIp = ipAddress,
                        locale = locale,
                    )
                }
            challenge.toEmailChangeResponse(
                nextStep =
                    if (verified) {
                        EmailChangeStep.VERIFY_OLD_EMAIL
                    } else {
                        EmailChangeStep.VERIFY_NEW_EMAIL
                    },
            )
        }

    fun verifyEmailChangeOld(
        userId: Uuid,
        currentSessionId: Uuid,
        challengeId: Uuid,
        code: String,
        ipAddress: String?,
        locale: String,
    ): EmailChangeStartResponse {
        val verified =
            verificationService.verifyCode(
                challengeId = challengeId,
                code = code,
                purpose = VerificationPurpose.CHANGE_EMAIL_OLD,
                userId = userId,
                sessionId = currentSessionId,
            )
        val newEmail =
            verified.newEmail
                ?: throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
        val user = loadUser(userId)
        if (user[Users.emailNormalized] != verified.targetEmail) {
            throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
        }
        val challenge =
            verificationService.createChallenge(
                purpose = VerificationPurpose.CHANGE_EMAIL_NEW,
                targetEmail = newEmail,
                userId = userId,
                newEmail = newEmail,
                sessionId = currentSessionId,
                requestIp = ipAddress,
                locale = locale,
            )
        return challenge.toEmailChangeResponse(EmailChangeStep.VERIFY_NEW_EMAIL)
    }

    fun verifyEmailChangeNew(
        userId: Uuid,
        currentSessionId: Uuid,
        challengeId: Uuid,
        code: String,
        ipAddress: String?,
        locale: String,
    ): UserResponse {
        val verified =
            verificationService.verifyCode(
                challengeId = challengeId,
                code = code,
                purpose = VerificationPurpose.CHANGE_EMAIL_NEW,
                userId = userId,
                sessionId = currentSessionId,
            )
        val newEmail = verified.targetEmail
        val user = loadUser(userId)
        val oldEmail = user[Users.email]
        val now = clock()
        val nowUtc = now.toLocalDateTime(TimeZone.UTC)
        val nowLocal = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())

        val conflict =
            transaction {
                Users
                    .selectAll()
                    .where {
                        (Users.emailNormalized eq newEmail) and (Users.id neq userId)
                    }.limit(1)
                    .any()
            }
        if (conflict) {
            throw ConflictException("Email is unavailable", code = "EMAIL_UNAVAILABLE")
        }

        try {
            transaction {
                Users.update({ Users.id eq userId }) {
                    it[Users.email] = newEmail
                    it[Users.emailNormalized] = newEmail
                    it[Users.emailVerifiedAt] = nowLocal
                    it[Users.updatedAt] = nowLocal
                }
                sessionService.revokeOtherSessions(userId, currentSessionId)
                emailOutboxService.enqueue(
                    toEmail = oldEmail,
                    template = EmailTemplate.EMAIL_CHANGED_NOTICE,
                    code = null,
                    locale = locale,
                    now = now,
                )
                PasswordResetTickets.update({
                    (PasswordResetTickets.userId eq userId) and
                        PasswordResetTickets.consumedAt.isNull()
                }) {
                    it[PasswordResetTickets.consumedAt] = nowUtc
                }
                verificationService.invalidateChallenges(
                    userId,
                    setOf(VerificationPurpose.RESET_PASSWORD, VerificationPurpose.VERIFY_EMAIL),
                )
            }
        } catch (cause: ExposedSQLException) {
            if (cause.sqlState == UNIQUE_VIOLATION_SQL_STATE) {
                throw ConflictException("Email is unavailable", code = "EMAIL_UNAVAILABLE")
            }
            throw cause
        }
        return userService.getProfile(userId)
    }

    fun resendEmailChange(
        userId: Uuid,
        currentSessionId: Uuid,
        challengeId: Uuid,
        ipAddress: String?,
        locale: String,
    ): EmailChangeStartResponse {
        val purpose = verificationService.getPurpose(challengeId, userId, currentSessionId)
        if (purpose != VerificationPurpose.CHANGE_EMAIL_OLD && purpose != VerificationPurpose.CHANGE_EMAIL_NEW) {
            throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
        }
        val challenge =
            verificationService.resendCode(
                challengeId = challengeId,
                purpose = purpose,
                userId = userId,
                sessionId = currentSessionId,
                locale = locale,
            )
        return challenge.toEmailChangeResponse(
            if (purpose == VerificationPurpose.CHANGE_EMAIL_OLD) {
                EmailChangeStep.VERIFY_OLD_EMAIL
            } else {
                EmailChangeStep.VERIFY_NEW_EMAIL
            },
        )
    }

    fun startVerifyCurrentEmail(
        userId: Uuid,
        currentSessionId: Uuid,
        ipAddress: String?,
        locale: String,
    ): VerifyCurrentEmailStartResponse {
        val user = loadUser(userId)
        if (user[Users.emailVerifiedAt] != null) {
            throw ValidationException("Email is already verified")
        }
        val challenge =
            verificationService.createChallenge(
                purpose = VerificationPurpose.VERIFY_EMAIL,
                targetEmail = user[Users.emailNormalized],
                userId = userId,
                sessionId = currentSessionId,
                requestIp = ipAddress,
                locale = locale,
            )
        return VerifyCurrentEmailStartResponse(
            challengeId = challenge.id.toString(),
            maskedEmail = challenge.maskedEmail,
            expiresAt = challenge.expiresAt.toEpochMilliseconds(),
            resendAfterSeconds = challenge.resendAfterSeconds,
        )
    }

    fun verifyCurrentEmail(
        userId: Uuid,
        currentSessionId: Uuid,
        challengeId: Uuid,
        code: String,
    ): UserResponse {
        val verified =
            verificationService.verifyCode(
                challengeId = challengeId,
                code = code,
                purpose = VerificationPurpose.VERIFY_EMAIL,
                userId = userId,
                sessionId = currentSessionId,
            )
        val user = loadUser(userId)
        if (user[Users.emailNormalized] != verified.targetEmail) {
            throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
        }
        val nowLocal = clock().toLocalDateTime(TimeZoneContext.System.currentTimeZone())
        transaction {
            Users.update({ Users.id eq userId }) {
                if (user[Users.emailVerifiedAt] == null) {
                    it[Users.emailVerifiedAt] = nowLocal
                }
                it[Users.updatedAt] = nowLocal
            }
        }
        return userService.getProfile(userId)
    }

    fun resendVerifyCurrentEmail(
        userId: Uuid,
        currentSessionId: Uuid,
        challengeId: Uuid,
        locale: String,
    ): VerifyCurrentEmailStartResponse {
        val challenge =
            verificationService.resendCode(
                challengeId = challengeId,
                purpose = VerificationPurpose.VERIFY_EMAIL,
                userId = userId,
                sessionId = currentSessionId,
                locale = locale,
            )
        return VerifyCurrentEmailStartResponse(
            challengeId = challenge.id.toString(),
            maskedEmail = challenge.maskedEmail,
            expiresAt = challenge.expiresAt.toEpochMilliseconds(),
            resendAfterSeconds = challenge.resendAfterSeconds,
        )
    }

    fun changePassword(
        userId: Uuid,
        currentSessionId: Uuid,
        username: String,
        currentPassword: String,
        newPassword: String,
        ipAddress: String?,
        locale: String,
    ) {
        loginAttemptService.withLoginIpLock(ipAddress) {
            val decision = loginAttemptService.checkLoginAllowed(ipAddress, username)
            if (decision.isLocked) {
                throw RateLimitedException(
                    "Too many login attempts. Try again later.",
                    decision.retryAfterSeconds,
                )
            }
            val user = loadUser(userId)
            if (currentPassword.length > passwordConfig.maxLength) {
                loginAttemptService.recordFailure(ipAddress, username)
                throw ValidationException("Password must be at most ${passwordConfig.maxLength} characters")
            }
            if (!passwordUtils.verifyPassword(currentPassword, user[Users.passwordHash])) {
                loginAttemptService.recordFailure(ipAddress, username)
                throw ValidationException(
                    "Current password is incorrect",
                    code = "CURRENT_PASSWORD_INVALID",
                )
            }
            if (newPassword == currentPassword) {
                throw ValidationException("New password must be different from the current password")
            }
            validateNewPassword(newPassword)
            loginAttemptService.recordSuccess(ipAddress, username)

            val now = clock()
            val nowUtc = now.toLocalDateTime(TimeZone.UTC)
            val nowLocal = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
            val passwordStrength = PasswordStrengthEvaluator.evaluate(newPassword).name
            val passwordHash = passwordUtils.hashPassword(newPassword)
            transaction {
                Users.update({ Users.id eq userId }) {
                    it[Users.passwordHash] = passwordHash
                    it[Users.passwordUpdatedAt] = nowLocal
                    it[Users.passwordStrength] = passwordStrength
                    it[Users.updatedAt] = nowLocal
                }
                PasswordResetTickets.update({
                    (PasswordResetTickets.userId eq userId) and
                        PasswordResetTickets.consumedAt.isNull()
                }) {
                    it[PasswordResetTickets.consumedAt] = nowUtc
                }
                sessionService.revokeOtherSessions(userId, currentSessionId)
                emailOutboxService.enqueue(
                    toEmail = user[Users.email],
                    template = EmailTemplate.PASSWORD_CHANGED_NOTICE,
                    code = null,
                    locale = locale,
                    now = now,
                )
            }
            verificationService.invalidateChallenges(userId, setOf(VerificationPurpose.RESET_PASSWORD))
        }
    }

    private fun loadUser(userId: Uuid) =
        transaction {
            Users.selectAll().where { Users.id eq userId }.singleOrNull()
        } ?: throw NotFoundException("User not found")

    private fun validateNewPassword(password: String) {
        if (password.length !in passwordConfig.minLength..passwordConfig.maxLength) {
            throw ValidationException(
                "Password must be ${passwordConfig.minLength}-${passwordConfig.maxLength} characters",
            )
        }
    }

    private fun VerificationChallenge.toEmailChangeResponse(nextStep: EmailChangeStep) =
        EmailChangeStartResponse(
            challengeId = id.toString(),
            maskedEmail = maskedEmail,
            expiresAt = expiresAt.toEpochMilliseconds(),
            resendAfterSeconds = resendAfterSeconds,
            nextStep = nextStep,
        )

    private companion object {
        const val UNIQUE_VIOLATION_SQL_STATE = "23505"
    }
}
