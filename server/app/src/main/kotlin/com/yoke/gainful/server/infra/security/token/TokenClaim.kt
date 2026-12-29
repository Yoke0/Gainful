package com.yoke.gainful.server.infra.security.token

data class TokenClaim(
    val name: String,
    val value: Any,
)
