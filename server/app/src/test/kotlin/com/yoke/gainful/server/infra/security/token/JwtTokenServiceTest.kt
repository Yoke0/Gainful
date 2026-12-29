package com.yoke.gainful.server.infra.security.token

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.yoke.gainful.server.infra.security.token.JwtTokenService
import com.yoke.gainful.server.infra.security.token.TokenClaim
import com.yoke.gainful.server.infra.security.token.TokenConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

class JwtTokenServiceTest {
    private val config =
        TokenConfig(
            secret = "test-secret-key-for-testing",
            issuer = "test-issuer",
            audience = "test-audience",
            realm = "test-realm",
            expiresIn = 86400000,
            refreshExpiresIn = 2592000000,
        )

    private val tokenService = JwtTokenService()

    private fun verifier(config: TokenConfig = this.config) =
        JWT
            .require(Algorithm.HMAC256(config.secret))
            .withAudience(config.audience)
            .withIssuer(config.issuer)
            .build()

    @Test
    fun `generateAccessToken produces valid JWT`() {
        val token =
            tokenService.generateAccessToken(
                config,
                listOf(
                    TokenClaim("sub", "user-id"),
                    TokenClaim("username", "testuser"),
                ),
            )

        assertTrue(token.isNotEmpty())
        assertTrue(token.split(".").size == 3)
    }

    @Test
    fun `generated token contains correct claims`() {
        val token =
            tokenService.generateAccessToken(
                config,
                listOf(
                    TokenClaim("sub", "user-id"),
                    TokenClaim("username", "testuser"),
                ),
            )

        val decoded = verifier().verify(token)
        assertEquals("user-id", decoded.subject)
        assertEquals("testuser", decoded.getClaim("username").asString())
        assertEquals("test-audience", decoded.audience.first())
    }

    @Test
    fun `generateRefreshToken produces valid JWT`() {
        val token =
            tokenService.generateRefreshToken(
                config,
                listOf(
                    TokenClaim("sub", "user-id"),
                    TokenClaim("type", "refresh"),
                ),
            )

        assertTrue(token.isNotEmpty())
        assertTrue(token.split(".").size == 3)
    }

    @Test
    fun `generateRefreshToken uses explicit expiry when earlier than configured maximum`() {
        val expiresAt = Clock.System.now() + 1.days
        val token =
            tokenService.generateRefreshToken(
                config,
                listOf(
                    TokenClaim("sub", "user-id"),
                    TokenClaim("type", "refresh"),
                ),
                expiresAt = expiresAt,
            )

        val decoded = verifier().verify(token)
        assertEquals(expiresAt.toEpochMilliseconds() / 1000 * 1000, decoded.expiresAt.time)
    }

    @Test
    fun `generateRefreshToken caps explicit expiry at configured maximum`() {
        val shortConfig = config.copy(refreshExpiresIn = 60_000)
        val before = Clock.System.now().toEpochMilliseconds()
        val token =
            tokenService.generateRefreshToken(
                shortConfig,
                listOf(
                    TokenClaim("sub", "user-id"),
                    TokenClaim("type", "refresh"),
                ),
                expiresAt = Clock.System.now() + 1.days,
            )
        val after = Clock.System.now().toEpochMilliseconds()

        val expiresAt = verifier(shortConfig).verify(token).expiresAt.time
        assertTrue(expiresAt in (before + 60_000 - 1000)..(after + 60_000))
    }

    @Test
    fun `invalid token throws verification exception`() {
        try {
            verifier().verify("invalid.token.here")
            throw AssertionError("Should have thrown")
        } catch (e: Exception) {
            // Expected
        }
    }
}
