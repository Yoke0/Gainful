package com.yoke.gainful.server.feature.auth

import com.yoke.gainful.api.rest.AuthResponse
import com.yoke.gainful.api.rest.DeviceInfo
import com.yoke.gainful.api.rest.ForgotPasswordResponse
import com.yoke.gainful.api.rest.PasswordResetVerifyResponse
import com.yoke.gainful.api.rest.RefreshTokenResponse
import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.api.rest.RegistrationConflictDetails
import com.yoke.gainful.server.feature.account.SessionService
import com.yoke.gainful.server.infra.config.PasswordConfig
import com.yoke.gainful.server.infra.database.PasswordResetTickets
import com.yoke.gainful.server.infra.database.RegistrationIntents
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.email.EmailOutboxService
import com.yoke.gainful.server.infra.email.EmailTemplate
import com.yoke.gainful.server.infra.http.ConflictException
import com.yoke.gainful.server.infra.http.RateLimitedException
import com.yoke.gainful.server.infra.http.UnauthorizedException
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.infra.http.VerificationException
import com.yoke.gainful.server.infra.security.token.TokenClaim
import com.yoke.gainful.server.infra.security.token.TokenConfig
import com.yoke.gainful.server.infra.security.token.TokenService
import com.yoke.gainful.server.infra.util.DeviceInfoNormalizer
import com.yoke.gainful.server.infra.util.EmailMasking
import com.yoke.gainful.server.infra.util.PasswordStrengthEvaluator
import com.yoke.gainful.server.infra.util.PasswordUtils
import com.yoke.gainful.server.infra.util.UserValidation
import com.yoke.gainful.server.sync.NoOpSyncEventPublisher
import com.yoke.gainful.server.sync.SessionRevokeReason
import com.yoke.gainful.server.sync.SyncEventPublisher
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.vendors.ForUpdateOption
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

class AuthService(
    private val tokenConfig: TokenConfig,
    private val sessionService: SessionService,
    private val tokenService: TokenService,
    private val loginAttemptService: LoginAttemptService,
    private val verificationService: VerificationService,
    private val emailOutboxService: EmailOutboxService,
    private val passwordUtils: PasswordUtils = PasswordUtils(),
    private val passwordConfig: PasswordConfig = PasswordConfig(),
    private val syncEvents: SyncEventPublisher = NoOpSyncEventPublisher,
    private val clock: () -> Instant = { Clock.System.now() },
) {
    private val log = LoggerFactory.getLogger(AuthService::class.java)

    fun registerStart(
        username: String,
        email: String,
        password: String,
        device: DeviceInfo?,
        userAgent: String?,
        ipAddress: String?,
        locale: String = "zh",
    ): RegisterStartResponse {
        UserValidation.validateRegistrationUsername(username)
        val normalizedUsername = UserValidation.normalizeUsername(username)
        val normalizedEmail = UserValidation.validateEmail(email)
        validateRegistrationPassword(password)

        val conflict =
            transaction {
                queryRegistrationConflict(normalizedUsername, normalizedEmail)
            }
        if (conflict != null) {
            logRegistrationConflict("start", conflict, ipAddress)
            throw ConflictException(
                "Username or email already exists",
                code = "REGISTRATION_CONFLICT",
                conflict = conflict,
            )
        }

        verificationService.assertCanSend(normalizedEmail)

        val normalizedDevice = DeviceInfoNormalizer.normalize(device)
        val normalizedUserAgent = DeviceInfoNormalizer.normalizeUserAgent(userAgent)
        val now = clock()
        val nowUtc = now.toLocalDateTime(TimeZone.UTC)
        val intentId = Uuid.random()
        val passwordHash = passwordUtils.hashPassword(password)
        val passwordStrength = PasswordStrengthEvaluator.evaluate(password).name
        val expiresAt = now + verificationService.registrationIntentTtlMillis.milliseconds

        transaction {
            RegistrationIntents.insert {
                it[RegistrationIntents.id] = intentId
                it[RegistrationIntents.username] = username
                it[RegistrationIntents.usernameNormalized] = normalizedUsername
                it[RegistrationIntents.emailNormalized] = normalizedEmail
                it[RegistrationIntents.passwordHash] = passwordHash
                it[RegistrationIntents.passwordStrength] = passwordStrength
                it[RegistrationIntents.expiresAt] = expiresAt.toLocalDateTime(TimeZone.UTC)
                it[RegistrationIntents.createdAt] = nowUtc
                it[RegistrationIntents.requestIp] = ipAddress
                it[RegistrationIntents.deviceInfo] = normalizedUserAgent
                it[RegistrationIntents.devicePlatform] = normalizedDevice?.platform
                it[RegistrationIntents.deviceModel] = normalizedDevice?.model
                it[RegistrationIntents.deviceOsVersion] = normalizedDevice?.osVersion
                it[RegistrationIntents.deviceAppVersion] = normalizedDevice?.appVersion
                it[RegistrationIntents.deviceInstallationId] =
                    normalizedDevice?.installationId?.let { value ->
                        runCatching { Uuid.parse(value) }.getOrNull()
                    }
            }
        }
        val challenge =
            verificationService.createChallenge(
                purpose = VerificationPurpose.REGISTER,
                targetEmail = normalizedEmail,
                registrationIntentId = intentId,
                requestIp = ipAddress,
                locale = locale,
            )
        return RegisterStartResponse(
            challengeId = challenge.id.toString(),
            maskedEmail = challenge.maskedEmail,
            expiresAt = challenge.expiresAt.toEpochMilliseconds(),
            resendAfterSeconds = challenge.resendAfterSeconds,
        )
    }

    fun registerVerify(
        challengeId: Uuid,
        code: String,
    ): AuthResponse {
        val verified =
            verificationService.verifyCode(
                challengeId = challengeId,
                code = code,
                purpose = VerificationPurpose.REGISTER,
            )
        val intentId =
            verified.registrationIntentId
                ?: throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
        val now = clock()
        val nowUtc = now.toLocalDateTime(TimeZone.UTC)
        val nowLocal = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
        val intent =
            transaction {
                RegistrationIntents
                    .selectAll()
                    .where { RegistrationIntents.id eq intentId }
                    .singleOrNull()
            } ?: throw VerificationException("VERIFICATION_EXPIRED", "Registration has expired; start again")
        if (intent[RegistrationIntents.consumedAt] != null || intent[RegistrationIntents.expiresAt] <= nowUtc) {
            throw VerificationException("VERIFICATION_EXPIRED", "Registration has expired; start again")
        }

        val conflict =
            transaction {
                val details =
                    queryRegistrationConflict(
                        usernameNormalized = intent[RegistrationIntents.usernameNormalized],
                        emailNormalized = intent[RegistrationIntents.emailNormalized],
                    )
                if (details != null) {
                    RegistrationIntents.update({ RegistrationIntents.id eq intentId }) {
                        it[RegistrationIntents.consumedAt] = nowUtc
                    }
                }
                details
            }
        if (conflict != null) {
            logRegistrationConflict("verify", conflict, intent[RegistrationIntents.requestIp])
            throw ConflictException(
                "Username or email already exists",
                code = "REGISTRATION_CONFLICT",
                conflict = conflict,
            )
        }

        val userId = Uuid.random()
        val sessionId = Uuid.random()
        val device = intent.toDeviceInfo()
        var session: SessionService.SessionInfo? = null
        try {
            transaction {
                Users.insert {
                    it[Users.id] = userId
                    it[Users.username] = intent[RegistrationIntents.username]
                    it[Users.nickname] = intent[RegistrationIntents.username]
                    it[Users.usernameNormalized] = intent[RegistrationIntents.usernameNormalized]
                    it[Users.email] = intent[RegistrationIntents.emailNormalized]
                    it[Users.emailNormalized] = intent[RegistrationIntents.emailNormalized]
                    it[Users.passwordHash] = intent[RegistrationIntents.passwordHash]
                    it[Users.passwordStrength] = intent[RegistrationIntents.passwordStrength]
                    it[Users.emailVerifiedAt] = nowLocal
                    it[Users.passwordUpdatedAt] = nowLocal
                }
                RegistrationIntents.update({ RegistrationIntents.id eq intentId }) {
                    it[RegistrationIntents.consumedAt] = nowUtc
                }
                session =
                    sessionService.createSession(
                        sessionId = sessionId,
                        userId = userId,
                        expiresInMs = tokenConfig.refreshExpiresIn,
                        device = device,
                        userAgent = intent[RegistrationIntents.deviceInfo],
                        ipAddress = intent[RegistrationIntents.requestIp],
                    )
            }
        } catch (cause: ExposedSQLException) {
            if (cause.sqlState == UNIQUE_VIOLATION_SQL_STATE) {
                val conflict =
                    transaction {
                        RegistrationIntents.update({ RegistrationIntents.id eq intentId }) {
                            it[RegistrationIntents.consumedAt] = nowUtc
                        }
                        queryRegistrationConflict(
                            usernameNormalized = intent[RegistrationIntents.usernameNormalized],
                            emailNormalized = intent[RegistrationIntents.emailNormalized],
                        )
                    }
                if (conflict != null) {
                    logRegistrationConflict("verify", conflict, intent[RegistrationIntents.requestIp])
                }
                throw ConflictException(
                    "Username or email already exists",
                    code = "REGISTRATION_CONFLICT",
                    conflict = conflict,
                )
            }
            throw cause
        }

        val createdSession = checkNotNull(session)
        val refreshToken = generateRefreshToken(userId, createdSession)
        val accessToken = generateAccessToken(userId, createdSession.id, intent[RegistrationIntents.username])
        log.info(
            "Registration verified (userId={}, sessionId={}, username={}, ip={})",
            userId,
            sessionId,
            maskIdentifier(intent[RegistrationIntents.username]),
            intent[RegistrationIntents.requestIp],
        )
        return AuthResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            userId = userId.toString(),
            username = intent[RegistrationIntents.username],
        )
    }

    fun registerResend(
        challengeId: Uuid,
        locale: String = "zh",
    ): RegisterStartResponse {
        val challenge =
            verificationService.resendCode(
                challengeId = challengeId,
                purpose = VerificationPurpose.REGISTER,
                locale = locale,
            )
        return RegisterStartResponse(
            challengeId = challenge.id.toString(),
            maskedEmail = challenge.maskedEmail,
            expiresAt = challenge.expiresAt.toEpochMilliseconds(),
            resendAfterSeconds = challenge.resendAfterSeconds,
        )
    }

    fun forgotPassword(
        email: String,
        ipAddress: String?,
        locale: String = "zh",
    ): ForgotPasswordResponse {
        val normalizedEmail = UserValidation.validateEmail(email)
        val user =
            transaction {
                Users
                    .selectAll()
                    .where { Users.emailNormalized eq normalizedEmail }
                    .singleOrNull()
            }
        val challenge =
            verificationService.createChallenge(
                purpose = VerificationPurpose.RESET_PASSWORD,
                targetEmail = normalizedEmail,
                userId = user?.get(Users.id),
                requestIp = ipAddress,
                locale = locale,
                sendEmail = user != null,
            )
        return ForgotPasswordResponse(
            challengeId = challenge.id.toString(),
            maskedEmail = challenge.maskedEmail,
            expiresAt = challenge.expiresAt.toEpochMilliseconds(),
            resendAfterSeconds = challenge.resendAfterSeconds,
        )
    }

    fun verifyPasswordReset(
        challengeId: Uuid,
        code: String,
    ): PasswordResetVerifyResponse {
        val verified =
            verificationService.verifyCode(
                challengeId = challengeId,
                code = code,
                purpose = VerificationPurpose.RESET_PASSWORD,
            )
        val userId =
            verified.userId
                ?: throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
        val now = clock()
        val nowUtc = now.toLocalDateTime(TimeZone.UTC)
        val nowLocal = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
        val user =
            transaction {
                Users.selectAll().where { Users.id eq userId }.singleOrNull()
            } ?: throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
        if (user[Users.emailNormalized] != verified.targetEmail) {
            throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
        }
        val ticketId = Uuid.random()
        val expiresAt = now + verificationService.resetTicketTtlMillis.milliseconds
        transaction {
            if (user[Users.emailVerifiedAt] == null) {
                Users.update({ Users.id eq userId }) {
                    it[Users.emailVerifiedAt] = nowLocal
                    it[Users.updatedAt] = nowLocal
                }
            }
            PasswordResetTickets.update({
                (PasswordResetTickets.userId eq userId) and PasswordResetTickets.consumedAt.isNull()
            }) {
                it[PasswordResetTickets.consumedAt] = nowUtc
            }
            PasswordResetTickets.insert {
                it[PasswordResetTickets.id] = ticketId
                it[PasswordResetTickets.userId] = userId
                it[PasswordResetTickets.challengeId] = challengeId
                it[PasswordResetTickets.expiresAt] = expiresAt.toLocalDateTime(TimeZone.UTC)
                it[PasswordResetTickets.createdAt] = nowUtc
            }
        }
        return PasswordResetVerifyResponse(
            resetTicket = ticketId.toString(),
            expiresAt = expiresAt.toEpochMilliseconds(),
        )
    }

    fun resetPassword(
        ticketId: Uuid,
        newPassword: String,
        locale: String = "zh",
    ) {
        validateNewPassword(newPassword)
        val now = clock()
        val nowUtc = now.toLocalDateTime(TimeZone.UTC)
        val nowLocal = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
        val passwordHash = passwordUtils.hashPassword(newPassword)
        val passwordStrength = PasswordStrengthEvaluator.evaluate(newPassword).name
        val revokedSessions =
            transaction {
                val ticket =
                    PasswordResetTickets
                        .selectAll()
                        .where { PasswordResetTickets.id eq ticketId }
                        .forUpdate(ForUpdateOption.ForUpdate)
                        .singleOrNull()
                        ?: throw VerificationException("RESET_TICKET_INVALID", "Reset ticket is invalid or expired")
                if (
                    ticket[PasswordResetTickets.consumedAt] != null ||
                    ticket[PasswordResetTickets.expiresAt] <= nowUtc
                ) {
                    throw VerificationException("RESET_TICKET_INVALID", "Reset ticket is invalid or expired")
                }
                val userId = ticket[PasswordResetTickets.userId]
                val consumed =
                    PasswordResetTickets.update({
                        (PasswordResetTickets.id eq ticketId) and
                            PasswordResetTickets.consumedAt.isNull() and
                            (PasswordResetTickets.expiresAt greater nowUtc)
                    }) {
                        it[PasswordResetTickets.consumedAt] = nowUtc
                    }
                if (consumed == 0) {
                    throw VerificationException("RESET_TICKET_INVALID", "Reset ticket is invalid or expired")
                }
                val user =
                    Users.selectAll().where { Users.id eq userId }.singleOrNull()
                        ?: throw VerificationException("RESET_TICKET_INVALID", "Reset ticket is invalid or expired")
                Users.update({ Users.id eq userId }) {
                    it[Users.passwordHash] = passwordHash
                    it[Users.passwordUpdatedAt] = nowLocal
                    it[Users.passwordStrength] = passwordStrength
                    if (user[Users.emailVerifiedAt] == null) {
                        it[Users.emailVerifiedAt] = nowLocal
                    }
                    it[Users.updatedAt] = nowLocal
                }
                PasswordResetTickets.update({
                    (PasswordResetTickets.userId eq userId) and
                        PasswordResetTickets.consumedAt.isNull() and
                        (PasswordResetTickets.id neq ticketId)
                }) {
                    it[PasswordResetTickets.consumedAt] = nowUtc
                }
                val revoked = sessionService.revokeAllSessions(userId, SessionRevokeReason.PASSWORD_RESET)
                emailOutboxService.enqueue(
                    toEmail = user[Users.email],
                    template = EmailTemplate.PASSWORD_RESET_NOTICE,
                    code = null,
                    locale = locale,
                    now = now,
                )
                verificationService.invalidateChallenges(userId, setOf(VerificationPurpose.RESET_PASSWORD))
                revoked
            }
        revokedSessions.forEach { revoked ->
            syncEvents.sessionRevoked(revoked.userId, revoked.sessionId, SessionRevokeReason.PASSWORD_RESET)
        }
    }

    fun resendPasswordReset(
        challengeId: Uuid,
        locale: String = "zh",
    ): ForgotPasswordResponse {
        val challenge =
            verificationService.resendCode(
                challengeId = challengeId,
                purpose = VerificationPurpose.RESET_PASSWORD,
                locale = locale,
            )
        return ForgotPasswordResponse(
            challengeId = challenge.id.toString(),
            maskedEmail = challenge.maskedEmail,
            expiresAt = challenge.expiresAt.toEpochMilliseconds(),
            resendAfterSeconds = challenge.resendAfterSeconds,
        )
    }

    private fun queryRegistrationConflict(
        usernameNormalized: String,
        emailNormalized: String,
    ): RegistrationConflictDetails? {
        val emailRegistered =
            Users
                .selectAll()
                .where { Users.emailNormalized eq emailNormalized }
                .singleOrNull() != null
        val usernameRegistered =
            Users
                .selectAll()
                .where { Users.usernameNormalized eq usernameNormalized }
                .singleOrNull() != null
        return if (emailRegistered || usernameRegistered) {
            RegistrationConflictDetails(
                emailRegistered = emailRegistered,
                usernameRegistered = usernameRegistered,
            )
        } else {
            null
        }
    }

    private fun logRegistrationConflict(
        stage: String,
        conflict: RegistrationConflictDetails,
        ipAddress: String?,
    ) {
        log.warn(
            "Registration conflict (stage={}, emailRegistered={}, usernameRegistered={}, ip={})",
            stage,
            conflict.emailRegistered,
            conflict.usernameRegistered,
            ipAddress,
        )
    }

    internal fun maskIdentifier(value: String): String {
        val sanitized = logValue(value.trim())
        return when {
            sanitized.contains('@') -> EmailMasking.mask(sanitized)
            sanitized.length <= 2 -> "••••"
            else -> sanitized.take(2) + "••••"
        }
    }

    fun login(
        identifier: String,
        password: String,
        device: DeviceInfo?,
        userAgent: String?,
        ipAddress: String?,
    ): AuthResponse =
        loginAttemptService.withLoginIpLock(ipAddress) {
            loginWithIpLockHeld(identifier, password, device, userAgent, ipAddress)
        }

    private fun loginWithIpLockHeld(
        identifier: String,
        password: String,
        device: DeviceInfo?,
        userAgent: String?,
        ipAddress: String?,
    ): AuthResponse {
        val trimmedIdentifier = identifier.trim()
        val normalizedUsername = UserValidation.normalizeUsername(trimmedIdentifier)
        val normalizedEmail = UserValidation.normalizeEmail(trimmedIdentifier)
        val user =
            transaction {
                val emailUser =
                    if (trimmedIdentifier.contains('@')) {
                        Users
                            .selectAll()
                            .where { Users.emailNormalized eq normalizedEmail }
                            .singleOrNull()
                    } else {
                        null
                    }
                emailUser
                    ?: Users
                        .selectAll()
                        .where { Users.usernameNormalized eq normalizedUsername }
                        .singleOrNull()
            }
        val attemptKey = user?.get(Users.usernameNormalized) ?: normalizedUsername
        val decision = loginAttemptService.checkLoginAllowed(ipAddress, attemptKey)
        if (decision.isLocked) {
            log.warn(
                "Login blocked: too many attempts (identifier={}, ip={}, retryAfterSeconds={})",
                maskIdentifier(trimmedIdentifier),
                ipAddress,
                decision.retryAfterSeconds,
            )
            throw RateLimitedException("Too many login attempts. Try again later.", decision.retryAfterSeconds)
        }

        if (password.length > passwordConfig.maxLength) {
            loginAttemptService.recordFailure(ipAddress, attemptKey)
            log.warn("Login failed: password exceeds maximum length (ip={})", ipAddress)
            throw ValidationException("Password must be at most ${passwordConfig.maxLength} characters")
        }

        if (user == null) {
            passwordUtils.verifyDummy(password)
            loginAttemptService.recordFailure(ipAddress, attemptKey)
            log.warn("Login failed: invalid credentials (ip={})", ipAddress)
            throw UnauthorizedException(INVALID_CREDENTIALS_MESSAGE)
        }

        val storedHash = user[Users.passwordHash]
        if (!passwordUtils.verifyPassword(password, storedHash)) {
            loginAttemptService.recordFailure(ipAddress, attemptKey)
            log.warn("Login failed: wrong password (userId={}, ip={})", user[Users.id], ipAddress)
            throw UnauthorizedException(INVALID_CREDENTIALS_MESSAGE)
        }

        if (passwordUtils.needsRehash(storedHash)) {
            try {
                val rehashed = passwordUtils.hashPassword(password)
                transaction {
                    Users.update({ Users.id eq user[Users.id] }) {
                        it[Users.passwordHash] = rehashed
                    }
                }
            } catch (cause: Exception) {
                log.warn("Password rehash failed (userId={})", user[Users.id], cause)
            }
        }

        val normalizedDevice = DeviceInfoNormalizer.normalize(device)
        val normalizedUserAgent = DeviceInfoNormalizer.normalizeUserAgent(userAgent)
        val sessionId = Uuid.random()
        val session =
            sessionService.createSession(
                sessionId = sessionId,
                userId = user[Users.id],
                expiresInMs = tokenConfig.refreshExpiresIn,
                device = normalizedDevice,
                userAgent = normalizedUserAgent,
                ipAddress = ipAddress,
            )
        val refreshToken = generateRefreshToken(user[Users.id], session)
        val accessToken = generateAccessToken(user[Users.id], session.id, user[Users.username])
        loginAttemptService.recordSuccess(ipAddress, attemptKey)

        log.info(
            "Login success (userId={}, sessionId={}, device={}, ip={})",
            user[Users.id],
            session.id,
            logValue(normalizedUserAgent.orEmpty(), 120),
            ipAddress,
        )
        return AuthResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            userId = user[Users.id].toString(),
            username = user[Users.username],
        )
    }

    fun refreshAccessToken(refreshToken: String): RefreshTokenResponse =
        sessionService.rotateRefreshToken(
            refreshToken = refreshToken,
            onRevoked = { revoked ->
                syncEvents.sessionRevoked(revoked.userId, revoked.sessionId, SessionRevokeReason.TOKEN_REUSE)
            },
        ) { session ->
            val user =
                transaction {
                    Users.selectAll().where { Users.id eq session.userId }.singleOrNull()
                } ?: run {
                    log.warn("Token refresh failed: user not found (userId={})", session.userId)
                    throw UnauthorizedException("User not found")
                }

            val accessToken = generateAccessToken(session.userId, session.id, user[Users.username])
            val newRefreshToken = generateRefreshToken(session.userId, session)

            RefreshTokenResponse(accessToken = accessToken, refreshToken = newRefreshToken)
        }

    fun issueRefreshTokenForSession(
        userId: Uuid,
        sessionId: Uuid,
    ): String? {
        val session = sessionService.findActiveSession(userId, sessionId) ?: return null
        return generateRefreshToken(
            userId,
            SessionService.SessionInfo(
                id = session.sessionId,
                userId = session.userId,
                expiresAt = session.expiresAt,
                refreshTokenVersion = session.refreshTokenVersion,
            ),
        )
    }

    private fun generateAccessToken(
        userId: Uuid,
        sessionId: Uuid,
        username: String,
    ): String =
        tokenService.generateAccessToken(
            config = tokenConfig,
            claims =
                listOf(
                    TokenClaim("sub", userId.toString()),
                    TokenClaim("sid", sessionId.toString()),
                    TokenClaim("username", username),
                    TokenClaim("type", "access"),
                ),
        )

    private fun generateRefreshToken(
        userId: Uuid,
        session: SessionService.SessionInfo,
    ): String =
        tokenService.generateRefreshToken(
            config = tokenConfig,
            claims =
                listOf(
                    TokenClaim("sub", userId.toString()),
                    TokenClaim("type", "refresh"),
                    TokenClaim("sid", session.id.toString()),
                    TokenClaim("ver", session.refreshTokenVersion),
                ),
            expiresAt = session.expiresAt,
        )

    private fun validateRegistrationPassword(password: String) {
        if (password.length !in passwordConfig.minLength..passwordConfig.maxLength) {
            throw ValidationException(
                "Password must be ${passwordConfig.minLength}-${passwordConfig.maxLength} characters",
            )
        }
    }

    private fun validateNewPassword(password: String) {
        if (password.length !in passwordConfig.minLength..passwordConfig.maxLength) {
            throw ValidationException(
                "Password must be ${passwordConfig.minLength}-${passwordConfig.maxLength} characters",
            )
        }
    }

    private fun ResultRow.toDeviceInfo(): DeviceInfo? {
        val installationId = this[RegistrationIntents.deviceInstallationId]?.toString()
        val platform = this[RegistrationIntents.devicePlatform]
        val model = this[RegistrationIntents.deviceModel]
        val osVersion = this[RegistrationIntents.deviceOsVersion]
        val appVersion = this[RegistrationIntents.deviceAppVersion]
        return if (
            installationId == null &&
            platform == null &&
            model == null &&
            osVersion == null &&
            appVersion == null
        ) {
            null
        } else {
            DeviceInfo(
                installationId = installationId,
                platform = platform,
                model = model,
                osVersion = osVersion,
                appVersion = appVersion,
            )
        }
    }

    private fun logValue(
        value: String,
        maxLength: Int = 80,
    ): String {
        val sanitized =
            buildString {
                value.forEach { character ->
                    append(if (character.isISOControl()) '?' else character)
                }
            }
        return if (sanitized.length <= maxLength) sanitized else sanitized.take(maxLength - 3) + "..."
    }

    private companion object {
        const val INVALID_CREDENTIALS_MESSAGE = "Invalid username or password"
        const val UNIQUE_VIOLATION_SQL_STATE = "23505"
    }
}
