package com.yoke.gainful.server.service

import com.yoke.gainful.api.AuthResponse
import com.yoke.gainful.api.RefreshTokenResponse
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.plugins.ConflictException
import com.yoke.gainful.server.plugins.UnauthorizedException
import com.yoke.gainful.server.plugins.ValidationException
import com.yoke.gainful.server.security.token.TokenClaim
import com.yoke.gainful.server.security.token.TokenConfig
import com.yoke.gainful.server.security.token.TokenService
import com.yoke.gainful.server.util.PasswordUtils
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.slf4j.LoggerFactory
import kotlin.uuid.Uuid

class AuthService(
    private val tokenConfig: TokenConfig,
    private val sessionService: SessionService,
    private val tokenService: TokenService,
) {
    private val log = LoggerFactory.getLogger(AuthService::class.java)

    fun register(username: String, email: String, password: String, deviceInfo: String? = null, ipAddress: String? = null): AuthResponse {
        if (password.length < 6) throw ValidationException("Password must be at least 6 characters")

        val existing =
            transaction {
                Users.selectAll().where { (Users.username eq username) or (Users.email eq email) }.toList()
            }

        if (existing.any { it[Users.username] == username }) {
            log.warn("Registration failed: username already exists (username={})", username)
            throw ConflictException("Username already exists")
        }
        if (existing.any { it[Users.email] == email }) {
            log.warn("Registration failed: email already exists (email={})", email)
            throw ConflictException("Email already exists")
        }
        val userId = Uuid.random()
        transaction {
            Users.insert {
                it[Users.id] = userId
                it[Users.username] = username
                it[Users.email] = email
                it[Users.passwordHash] = PasswordUtils.hashPassword(password)
            }
        }

        val sessionId = Uuid.random()
        val session =
            sessionService.createSession(
                sessionId = sessionId,
                userId = userId,
                expiresInMs = tokenConfig.refreshExpiresIn,
                deviceInfo = deviceInfo,
                ipAddress = ipAddress,
            )
        val refreshToken = generateRefreshToken(userId, session)
        val accessToken = generateAccessToken(userId, session.id, username)

        log.info(
            "Registration success (userId={}, sessionId={}, username={}, ip={})",
            userId,
            sessionId,
            username,
            ipAddress,
        )
        return AuthResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            userId = userId.toString(),
            username = username,
        )
    }

    fun login(username: String, password: String, deviceInfo: String?, ipAddress: String?): AuthResponse {
        val user =
            transaction {
                Users.selectAll().where { Users.username eq username }.singleOrNull()
            } ?: run {
                log.warn("Login failed: user not found (username={}, ip={})", username, ipAddress)
                throw UnauthorizedException("Invalid username or password")
            }

        if (!PasswordUtils.verifyPassword(password, user[Users.passwordHash])) {
            log.warn("Login failed: wrong password (userId={}, ip={})", user[Users.id], ipAddress)
            throw UnauthorizedException("Invalid username or password")
        }

        val sessionId = Uuid.random()
        val session =
            sessionService.createSession(
                sessionId = sessionId,
                userId = user[Users.id],
                expiresInMs = tokenConfig.refreshExpiresIn,
                deviceInfo = deviceInfo,
                ipAddress = ipAddress,
            )
        val refreshToken = generateRefreshToken(user[Users.id], session)
        val accessToken = generateAccessToken(user[Users.id], session.id, user[Users.username])

        log.info(
            "Login success (userId={}, sessionId={}, device={}, ip={})",
            user[Users.id],
            session.id,
            deviceInfo,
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
}
