package com.yoke.gainful.server.service

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.exceptions.TokenExpiredException
import com.yoke.gainful.api.DeviceInfo
import com.yoke.gainful.api.SessionResponse
import com.yoke.gainful.server.db.UserSessions
import com.yoke.gainful.server.plugins.ForbiddenException
import com.yoke.gainful.server.plugins.NotFoundException
import com.yoke.gainful.server.plugins.UnauthorizedException
import com.yoke.gainful.server.security.token.TokenConfig
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

class SessionService(
    private val tokenConfig: TokenConfig,
) {
    private val log = LoggerFactory.getLogger(SessionService::class.java)

    data class SessionInfo(
        val id: Uuid,
        val userId: Uuid,
        val expiresAt: Instant,
        val refreshTokenVersion: Int,
    )

    fun createSession(
        sessionId: Uuid,
        userId: Uuid,
        expiresInMs: Long,
        device: DeviceInfo?,
        userAgent: String?,
        ipAddress: String?,
    ): SessionInfo {
        val now = Clock.System.now()
        val expiresAt = Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + expiresInMs)
        val nowLocal = now.toLocalDateTime(TimeZoneContext.System.currentTimeZone())

        transaction {
            UserSessions.insert {
                it[UserSessions.id] = sessionId
                it[UserSessions.userId] = userId
                it[UserSessions.deviceInfo] = userAgent
                it[UserSessions.devicePlatform] = device?.platform
                it[UserSessions.deviceModel] = device?.model
                it[UserSessions.deviceOsVersion] = device?.osVersion
                it[UserSessions.deviceAppVersion] = device?.appVersion
                it[UserSessions.deviceInstallationId] =
                    device?.installationId?.let { value -> runCatching { Uuid.parse(value) }.getOrNull() }
                it[UserSessions.ipAddress] = ipAddress
                it[UserSessions.expiresAt] = expiresAt.toLocalDateTime(TimeZone.UTC)
                it[UserSessions.lastActiveAt] = nowLocal
                it[UserSessions.refreshTokenVersion] = INITIAL_REFRESH_TOKEN_VERSION
            }
        }

        log.info(
            "Session created (sessionId={}, userId={}, device={}, ip={})",
            sessionId,
            userId,
            userAgent,
            ipAddress,
        )
        return SessionInfo(
            id = sessionId,
            userId = userId,
            expiresAt = expiresAt,
            refreshTokenVersion = INITIAL_REFRESH_TOKEN_VERSION,
        )
    }

    fun getSessions(
        userId: Uuid,
        currentSessionId: Uuid,
    ): List<SessionResponse> {
        return transaction {
            val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
            UserSessions.selectAll().where {
                (UserSessions.userId eq userId) and
                    (UserSessions.isRevoked eq false) and
                    (UserSessions.expiresAt greater now)
            }.orderBy(
                UserSessions.lastActiveAt to SortOrder.DESC,
                UserSessions.id to SortOrder.DESC,
            ).map { row ->
                SessionResponse(
                    id = row[UserSessions.id].toString(),
                    deviceInfo = row[UserSessions.deviceInfo],
                    device = row.toDeviceInfo(),
                    ipAddress = row[UserSessions.ipAddress],
                    createdAt =
                        row[UserSessions.createdAt].toInstant(
                            TimeZoneContext.System.currentTimeZone(),
                            TransitionHandler.USE_OFFSET_BEFORE,
                        ).toEpochMilliseconds(),
                    lastActiveAt =
                        row[UserSessions.lastActiveAt].toInstant(
                            TimeZoneContext.System.currentTimeZone(),
                            TransitionHandler.USE_OFFSET_BEFORE,
                        ).toEpochMilliseconds(),
                    isRevoked = row[UserSessions.isRevoked],
                    isCurrent = row[UserSessions.id] == currentSessionId,
                )
            }
        }
    }

    private fun ResultRow.toDeviceInfo(): DeviceInfo? {
        val installationId = this[UserSessions.deviceInstallationId]?.toString()
        val platform = this[UserSessions.devicePlatform]
        val model = this[UserSessions.deviceModel]
        val osVersion = this[UserSessions.deviceOsVersion]
        val appVersion = this[UserSessions.deviceAppVersion]
        return if (installationId == null && platform == null && model == null && osVersion == null && appVersion == null) {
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

    fun revokeSession(userId: Uuid, sessionId: Uuid) {
        val session: ResultRow? =
            transaction {
                UserSessions.selectAll().where { UserSessions.id eq sessionId }.singleOrNull()
            }
        if (session == null) throw NotFoundException("Session not found")

        if (session[UserSessions.userId] != userId) {
            throw ForbiddenException("Cannot revoke another user's session")
        }

        transaction {
            UserSessions.update({ UserSessions.id eq sessionId }) {
                it[isRevoked] = true
            }
        }
        log.info("Session revoked (sessionId={}, userId={})", sessionId, userId)
    }

    fun revokeOtherSessions(
        userId: Uuid,
        currentSessionId: Uuid,
    ): Int {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
        val revoked =
            transaction {
                UserSessions.update({
                    (UserSessions.userId eq userId) and
                        (UserSessions.id neq currentSessionId) and
                        (UserSessions.isRevoked eq false) and
                        (UserSessions.expiresAt greater now)
                }) {
                    it[isRevoked] = true
                }
            }
        log.info(
            "Other sessions revoked (userId={}, currentSessionId={}, count={})",
            userId,
            currentSessionId,
            revoked,
        )
        return revoked
    }

    fun revokeAllSessions(userId: Uuid): Int {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
        val revoked =
            transaction {
                UserSessions.update({
                    (UserSessions.userId eq userId) and
                        (UserSessions.isRevoked eq false) and
                        (UserSessions.expiresAt greater now)
                }) {
                    it[isRevoked] = true
                }
            }
        log.info("All sessions revoked (userId={}, count={})", userId, revoked)
        return revoked
    }

    fun <T : Any> rotateRefreshToken(refreshToken: String, onRotated: (SessionInfo) -> T): T {
        val claims = verifyRefreshToken(refreshToken)
        var reuseDetected = false
        val result =
            transaction {
                val nowInstant = Clock.System.now()
                val now = nowInstant.toLocalDateTime(TimeZone.UTC)
                val nowLocal = nowInstant.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
                val session =
                    UserSessions.selectAll().where {
                        UserSessions.id eq claims.sessionId
                    }.singleOrNull()
                if (session == null) {
                    log.warn("Token refresh rejected: session not found (sessionId={})", claims.sessionId)
                    return@transaction null
                }
                val sessionExpiresAt = session[UserSessions.expiresAt]

                when {
                    session[UserSessions.userId] != claims.userId -> {
                        log.warn(
                            "Token refresh rejected: subject does not match session (sessionId={}, userId={})",
                            claims.sessionId,
                            claims.userId,
                        )
                        null
                    }

                    session[UserSessions.isRevoked] -> {
                        log.warn(
                            "Token refresh rejected: session revoked (sessionId={}, userId={})",
                            claims.sessionId,
                            claims.userId,
                        )
                        null
                    }

                    sessionExpiresAt == null || sessionExpiresAt <= now -> {
                        log.warn(
                            "Token refresh rejected: session expired (sessionId={}, userId={})",
                            claims.sessionId,
                            claims.userId,
                        )
                        null
                    }

                    session[UserSessions.refreshTokenVersion] != claims.version -> {
                        revokeForReuse(claims.sessionId)
                        reuseDetected = true
                        null
                    }

                    else -> {
                        val updated =
                            UserSessions.update({
                                (UserSessions.id eq claims.sessionId) and
                                    (UserSessions.userId eq claims.userId) and
                                    (UserSessions.refreshTokenVersion eq claims.version) and
                                    (UserSessions.isRevoked eq false) and
                                    (UserSessions.expiresAt greater now)
                            }) {
                                it[refreshTokenVersion] = claims.version + 1
                                it[lastActiveAt] = nowLocal
                            }
                        if (updated == 0) {
                            revokeForReuse(claims.sessionId)
                            reuseDetected = true
                            null
                        } else {
                            onRotated(
                                SessionInfo(
                                    id = claims.sessionId,
                                    userId = claims.userId,
                                    expiresAt = sessionExpiresAt.toInstant(TimeZone.UTC, TransitionHandler.USE_OFFSET_BEFORE),
                                    refreshTokenVersion = claims.version + 1,
                                ),
                            )
                        }
                    }
                }
            }

        if (reuseDetected) {
            log.warn(
                "Refresh token reuse detected; session revoked (sessionId={}, userId={})",
                claims.sessionId,
                claims.userId,
            )
        }
        return result ?: throw UnauthorizedException("Invalid refresh token")
    }

    private fun verifyRefreshToken(refreshToken: String): RefreshClaims {
        val decoded =
            try {
                // Verify signature, expiry, issuer and audience — a forged/expired token is rejected here.
                JWT
                    .require(Algorithm.HMAC256(tokenConfig.secret))
                    .withAudience(tokenConfig.audience)
                    .withIssuer(tokenConfig.issuer)
                    .build()
                    .verify(refreshToken)
            } catch (e: TokenExpiredException) {
                log.warn("Token refresh rejected: refresh token expired")
                throw UnauthorizedException("Invalid refresh token")
            } catch (e: Exception) {
                log.warn("Token refresh rejected: invalid refresh token signature/claims")
                throw UnauthorizedException("Invalid refresh token")
            }

        return try {
            if (decoded.getClaim("type").asString() != "refresh") {
                throw IllegalArgumentException("Invalid token type")
            }
            val subject = decoded.subject ?: throw IllegalArgumentException("Missing subject")
            val sessionIdClaim = decoded.getClaim("sid").asString() ?: throw IllegalArgumentException("Missing sid")
            val version = decoded.getClaim("ver").asInt() ?: throw IllegalArgumentException("Missing ver")
            if (version <= 0) throw IllegalArgumentException("Invalid ver")
            RefreshClaims(
                sessionId = Uuid.parse(sessionIdClaim),
                userId = Uuid.parse(subject),
                version = version,
            )
        } catch (e: Exception) {
            log.warn("Token refresh rejected: missing or invalid claims")
            throw UnauthorizedException("Invalid refresh token")
        }
    }

    private fun revokeForReuse(sessionId: Uuid) {
        UserSessions.update({ UserSessions.id eq sessionId }) {
            it[isRevoked] = true
        }
    }

    private data class RefreshClaims(
        val sessionId: Uuid,
        val userId: Uuid,
        val version: Int,
    )

    companion object {
        private const val INITIAL_REFRESH_TOKEN_VERSION = 1
    }
}
