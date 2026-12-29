package com.yoke.gainful.server.infra.security.token

import kotlin.time.Instant

interface TokenService {
    fun generateAccessToken(config: TokenConfig, claims: List<TokenClaim>): String

    fun generateRefreshToken(
        config: TokenConfig,
        claims: List<TokenClaim>,
        expiresAt: Instant? = null,
    ): String
}
