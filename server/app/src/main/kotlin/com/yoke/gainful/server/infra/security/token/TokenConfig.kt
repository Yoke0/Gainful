package com.yoke.gainful.server.infra.security.token

data class TokenConfig(
    val issuer: String,
    val audience: String,
    val realm: String,
    val secret: String,
    val expiresIn: Long,
    val refreshExpiresIn: Long,
)
