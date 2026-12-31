package com.yoke.gainful.server.infra.http

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.interfaces.Payload
import com.yoke.gainful.server.feature.auth.WEB_ACCESS_COOKIE
import com.yoke.gainful.server.infra.config.WebSessionConfig
import com.yoke.gainful.server.infra.security.token.TokenConfig
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.AuthenticationContext
import io.ktor.server.auth.AuthenticationFailedCause
import io.ktor.server.auth.AuthenticationProvider
import io.ktor.server.auth.jwt.jwt
import kotlin.uuid.Uuid

data class UserPrincipal(val userId: Uuid, val sessionId: Uuid, val username: String)

internal const val WEB_COOKIE_AUTH = "web-cookie"

fun Application.configureSecurity(
    config: TokenConfig,
    webSession: WebSessionConfig = WebSessionConfig(),
) {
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
        register(WebCookieAuthProvider(WebCookieAuthProvider.Config(WEB_COOKIE_AUTH), config, webSession))
    }
}

private class WebCookieAuthProvider(
    config: Config,
    private val tokenConfig: TokenConfig,
    private val webSession: WebSessionConfig,
) : AuthenticationProvider(config) {
    class Config(name: String) : AuthenticationProvider.Config(name)

    override suspend fun onAuthenticate(context: AuthenticationContext) {
        val call = context.call
        val token = call.request.cookies[WEB_ACCESS_COOKIE] ?: return
        val principal =
            try {
                call.requireSameOrigin(webSession)
                verifyAccessToken(token, tokenConfig)
            } catch (_: Exception) {
                null
            }
        if (principal == null) {
            context.challenge(WEB_COOKIE_AUTH, AuthenticationFailedCause.InvalidCredentials) { challenge, challengeCall ->
                challengeCall.respondUnauthorized("Invalid or expired token", tokenConfig.realm)
                challenge.complete()
            }
            return
        }
        context.principal(WEB_COOKIE_AUTH, principal)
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
