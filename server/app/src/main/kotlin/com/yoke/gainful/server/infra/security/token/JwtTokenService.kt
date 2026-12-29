package com.yoke.gainful.server.infra.security.token

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import java.util.Date
import kotlin.time.Clock
import kotlin.time.Instant

class JwtTokenService : TokenService {
    override fun generateAccessToken(config: TokenConfig, claims: List<TokenClaim>): String {
        val expiresAt = Clock.System.now().plusMillis(config.expiresIn)
        return sign(config, expiresAt, claims)
    }

    override fun generateRefreshToken(
        config: TokenConfig,
        claims: List<TokenClaim>,
        expiresAt: Instant?,
    ): String {
        val now = Clock.System.now()
        val maxExpiresAt = now.plusMillis(config.refreshExpiresIn)
        val tokenExpiresAt = expiresAt?.let { minOf(it, maxExpiresAt) } ?: maxExpiresAt
        return sign(config, tokenExpiresAt, claims)
    }

    private fun sign(config: TokenConfig, expiresAt: Instant, claims: List<TokenClaim>): String {
        var token =
            JWT.create()
                .withAudience(config.audience)
                .withIssuer(config.issuer)
                .withExpiresAt(Date(expiresAt.toEpochMilliseconds()))
        claims.forEach { claim ->
            token =
                when (val value = claim.value) {
                    is String -> token.withClaim(claim.name, value)
                    is Int -> token.withClaim(claim.name, value)
                    is Long -> token.withClaim(claim.name, value)
                    is Boolean -> token.withClaim(claim.name, value)
                    else -> token.withClaim(claim.name, value.toString())
                }
        }
        return token.sign(Algorithm.HMAC256(config.secret))
    }
}

private fun Instant.plusMillis(millis: Long): Instant =
    Instant.fromEpochMilliseconds(toEpochMilliseconds() + millis)
