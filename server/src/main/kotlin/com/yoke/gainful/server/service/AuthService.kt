package com.yoke.gainful.server.service

import com.yoke.gainful.api.AuthResponse
import com.yoke.gainful.api.DeviceInfo
import com.yoke.gainful.api.RefreshTokenResponse
import com.yoke.gainful.server.config.PasswordConfig
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.plugins.ConflictException
import com.yoke.gainful.server.plugins.RateLimitedException
import com.yoke.gainful.server.plugins.UnauthorizedException
import com.yoke.gainful.server.plugins.ValidationException
import com.yoke.gainful.server.security.token.TokenClaim
import com.yoke.gainful.server.security.token.TokenConfig
import com.yoke.gainful.server.security.token.TokenService
import com.yoke.gainful.server.util.DeviceInfoNormalizer
import com.yoke.gainful.server.util.PasswordUtils
import com.yoke.gainful.server.util.UserValidation
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import org.slf4j.LoggerFactory
import kotlin.uuid.Uuid

class AuthService(
    private val tokenConfig: TokenConfig,
    private val sessionService: SessionService,
    private val tokenService: TokenService,
    private val loginAttemptService: LoginAttemptService,
    private val passwordUtils: PasswordUtils = PasswordUtils(),
    private val passwordConfig: PasswordConfig = PasswordConfig(),
) {
    private val log = LoggerFactory.getLogger(AuthService::class.java)

    fun register(
        username: String,
        email: String,
        password: String,
        device: DeviceInfo? = null,
        userAgent: String? = null,
        ipAddress: String? = null,
    ): AuthResponse {
        UserValidation.validateRegistrationUsername(username)
        val normalizedUsername = UserValidation.normalizeUsername(username)
        val normalizedEmail = UserValidation.validateEmail(email)
        validateRegistrationPassword(password)

        val existing =
            transaction {
                Users
                    .selectAll()
                    .where {
                        (Users.usernameNormalized eq normalizedUsername) or
                            (Users.emailNormalized eq normalizedEmail)
                    }.limit(1)
                    .any()
            }

        if (existing) {
            log.warn("Registration failed: account already exists")
            throw ConflictException("Username or email already exists")
        }

        val passwordHash = passwordUtils.hashPassword(password)
        val userId = Uuid.random()
        try {
            transaction {
                Users.insert {
                    it[Users.id] = userId
                    it[Users.username] = username
                    it[Users.nickname] = username
                    it[Users.usernameNormalized] = normalizedUsername
                    it[Users.email] = normalizedEmail
                    it[Users.emailNormalized] = normalizedEmail
                    it[Users.passwordHash] = passwordHash
                }
            }
        } catch (cause: ExposedSQLException) {
            if (cause.sqlState == UNIQUE_VIOLATION_SQL_STATE) {
                log.warn("Registration failed: account already exists")
                throw ConflictException("Username or email already exists")
            }
            throw cause
        }

        val normalizedDevice = DeviceInfoNormalizer.normalize(device)
        val normalizedUserAgent = DeviceInfoNormalizer.normalizeUserAgent(userAgent)
        val sessionId = Uuid.random()
        val session =
            sessionService.createSession(
                sessionId = sessionId,
                userId = userId,
                expiresInMs = tokenConfig.refreshExpiresIn,
                device = normalizedDevice,
                userAgent = normalizedUserAgent,
                ipAddress = ipAddress,
            )
        val refreshToken = generateRefreshToken(userId, session)
        val accessToken = generateAccessToken(userId, session.id, username)

        log.info(
            "Registration success (userId={}, sessionId={}, username={}, ip={})",
            userId,
            sessionId,
            logValue(username),
            ipAddress,
        )
        return AuthResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            userId = userId.toString(),
            username = username,
        )
    }

    fun login(
        username: String,
        password: String,
        device: DeviceInfo?,
        userAgent: String?,
        ipAddress: String?,
    ): AuthResponse =
        loginAttemptService.withLoginIpLock(ipAddress) {
            loginWithIpLockHeld(username, password, device, userAgent, ipAddress)
        }

    private fun loginWithIpLockHeld(
        username: String,
        password: String,
        device: DeviceInfo?,
        userAgent: String?,
        ipAddress: String?,
    ): AuthResponse {
        val decision = loginAttemptService.checkLoginAllowed(ipAddress, username)
        if (decision.isLocked) {
            log.warn(
                "Login blocked: too many attempts (username={}, ip={}, retryAfterSeconds={})",
                logValue(username),
                ipAddress,
                decision.retryAfterSeconds,
            )
            throw RateLimitedException("Too many login attempts. Try again later.", decision.retryAfterSeconds)
        }

        if (password.length > passwordConfig.maxLength) {
            loginAttemptService.recordFailure(ipAddress, username)
            log.warn("Login failed: password exceeds maximum length (ip={})", ipAddress)
            throw ValidationException("Password must be at most ${passwordConfig.maxLength} characters")
        }

        val normalizedUsername = UserValidation.normalizeUsername(username)
        val user =
            transaction {
                Users.selectAll().where { Users.usernameNormalized eq normalizedUsername }.singleOrNull()
            } ?: run {
                passwordUtils.verifyDummy(password)
                loginAttemptService.recordFailure(ipAddress, username)
                log.warn("Login failed: invalid credentials (ip={})", ipAddress)
                throw UnauthorizedException(INVALID_CREDENTIALS_MESSAGE)
            }

        val storedHash = user[Users.passwordHash]
        if (!passwordUtils.verifyPassword(password, storedHash)) {
            loginAttemptService.recordFailure(ipAddress, username)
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
        loginAttemptService.recordSuccess(ipAddress, username)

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
        sessionService.rotateRefreshToken(refreshToken) { session ->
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

    private fun generateAccessToken(userId: Uuid, sessionId: Uuid, username: String): String =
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

    private fun generateRefreshToken(userId: Uuid, session: SessionService.SessionInfo): String =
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

    private fun logValue(value: String, maxLength: Int = 80): String {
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
