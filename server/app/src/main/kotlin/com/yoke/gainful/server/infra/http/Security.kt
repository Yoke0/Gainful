package com.yoke.gainful.server.infra.http

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.interfaces.Payload
import com.yoke.gainful.server.infra.security.token.TokenConfig
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.jwt.jwt
import kotlin.uuid.Uuid

data class UserPrincipal(val userId: Uuid, val sessionId: Uuid, val username: String)

fun Application.configureSecurity(config: TokenConfig) {
    install(Authentication) {
        jwt("auth-jwt") {
            realm = config.realm
            verifier(
                JWT
                    .require(Algorithm.HMAC256(config.secret))
                    .withAudience(config.audience)
                    .withIssuer(config.issuer)
                    .build(),
            )

            validate { credential ->
                principalFromPayload(credential.payload, config)
            }

            challenge { _, _ ->
                // The WWW-Authenticate: Bearer header is required by Ktor client's Auth plugin
                // to trigger automatic token refresh on 401. Without it, clients never refresh.
                call.respondUnauthorized("Invalid or expired token", config.realm)
            }
        }
    }
}

internal fun verifyAccessToken(token: String, config: TokenConfig): UserPrincipal? =
    try {
        val payload =
            JWT
                .require(Algorithm.HMAC256(config.secret))
                .withAudience(config.audience)
                .withIssuer(config.issuer)
                .build()
                .verify(token)
        principalFromPayload(payload, config)
    } catch (_: Exception) {
        null
    }

private fun principalFromPayload(payload: Payload, config: TokenConfig): UserPrincipal? =
    try {
        if (!payload.audience.contains(config.audience)) {
            null
        } else if (payload.getClaim("type").asString() != "access") {
            null
        } else {
            val subject = payload.subject
            val sessionId = payload.getClaim("sid").asString()
            val username = payload.getClaim("username").asString()
            if (subject == null || sessionId == null || username.isNullOrBlank()) {
                null
            } else {
                UserPrincipal(Uuid.parse(subject), Uuid.parse(sessionId), username)
            }
        }
    } catch (_: Exception) {
        null
    }
