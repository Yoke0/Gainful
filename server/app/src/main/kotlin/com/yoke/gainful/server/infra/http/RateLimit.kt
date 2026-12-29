package com.yoke.gainful.server.infra.http

import com.yoke.gainful.server.feature.auth.LoginAttemptService
import com.yoke.gainful.server.infra.config.RateLimitConfig
import com.yoke.gainful.server.infra.security.token.TokenConfig
import com.yoke.gainful.server.infra.util.MAX_CLIENT_IP_LENGTH
import com.yoke.gainful.server.infra.util.canonicalHostAddress
import com.yoke.gainful.server.infra.util.canonicalIpLiteral
import io.ktor.http.HttpHeaders
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.RateLimiter
import io.ktor.util.AttributeKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

internal val AuthRegisterRateLimit = RateLimitName("auth-register")
internal val AuthRefreshRateLimit = RateLimitName("auth-refresh")
internal val AuthVerificationRateLimit = RateLimitName("auth-verification")
internal val AuthPasswordResetRateLimit = RateLimitName("auth-password-reset")
internal val ApiRateLimit = RateLimitName("api")

private val TrustedProxiesKey = AttributeKey<Set<String>>("GainfulTrustedProxies")

fun Application.configureRateLimits(rateLimitConfig: RateLimitConfig, tokenConfig: TokenConfig) {
    install(RateLimit) {
        register(AuthRegisterRateLimit) {
            rateLimiter(
                limit = rateLimitConfig.register.limit,
                refillPeriod = rateLimitConfig.register.windowMillis.milliseconds,
            )
            requestKey { call -> IpRateLimitKey(call.clientIp()) }
        }
        register(AuthRefreshRateLimit) {
            rateLimiter(
                limit = rateLimitConfig.refresh.limit,
                refillPeriod = rateLimitConfig.refresh.windowMillis.milliseconds,
            )
            requestKey { call -> IpRateLimitKey(call.clientIp()) }
        }
        register(AuthVerificationRateLimit) {
            rateLimiter(
                limit = rateLimitConfig.verification.limit,
                refillPeriod = rateLimitConfig.verification.windowMillis.milliseconds,
            )
            requestKey { call -> IpRateLimitKey(call.clientIp()) }
        }
        register(AuthPasswordResetRateLimit) {
            rateLimiter(
                limit = rateLimitConfig.passwordReset.limit,
                refillPeriod = rateLimitConfig.passwordReset.windowMillis.milliseconds,
            )
            requestKey { call -> IpRateLimitKey(call.clientIp()) }
        }
        register(ApiRateLimit) {
            requestKey { call -> apiRateLimitKey(call, tokenConfig) }
            rateLimiter { _, key ->
                val rule =
                    if (key is UserRateLimitKey) {
                        rateLimitConfig.api.authenticated
                    } else {
                        rateLimitConfig.api.unauthenticated
                    }
                RateLimiter.default(
                    limit = rule.limit,
                    refillPeriod = rule.windowMillis.milliseconds,
                )
            }
        }
    }
}

fun Application.configureClientIp(trustedProxies: Set<String>) {
    val normalizedTrustedProxies = trustedProxies.mapNotNull { canonicalHostAddress(it) }.toSet()
    attributes.put(TrustedProxiesKey, normalizedTrustedProxies)
    if (normalizedTrustedProxies.isEmpty()) return

    install(XForwardedHeaders) {
        hostHeaders.clear()
        protoHeaders.clear()
        httpsFlagHeaders.clear()
        portHeaders.clear()
        extractEdgeProxy { connectionPoint, headers ->
            val peer = canonicalHostAddress(connectionPoint.remoteAddress) ?: return@extractEdgeProxy
            if (peer !in normalizedTrustedProxies) return@extractEdgeProxy
            val forwardedFor =
                headers.forHeader
                    ?.split(',')
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
            for (entry in forwardedFor.asReversed()) {
                val candidate = canonicalIpLiteral(entry) ?: return@extractEdgeProxy
                if (candidate !in normalizedTrustedProxies) {
                    connectionPoint.remoteHost = candidate
                    connectionPoint.remoteAddress = candidate
                    return@extractEdgeProxy
                }
            }
        }
    }
}

fun ApplicationCall.clientIp(): String {
    val localAddress =
        canonicalHostAddress(request.local.remoteAddress)
            ?.takeIf { it.length <= MAX_CLIENT_IP_LENGTH }
            ?: "unknown"
    val trustedProxies = application.attributes.getOrNull(TrustedProxiesKey).orEmpty()
    if (trustedProxies.isEmpty() || localAddress !in trustedProxies) {
        return localAddress
    }

    // Read every X-Forwarded-For header line rather than only the first one. Walk the
    // chain from the proxy inward, skipping trusted hops, and fail closed to the proxy
    // address when the chain contains an invalid entry.
    val forwardedFor =
        request.headers.getAll(HttpHeaders.XForwardedFor).orEmpty()
            .flatMap { it.split(',') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    for (entry in forwardedFor.asReversed()) {
        val candidate = canonicalIpLiteral(entry) ?: return localAddress
        if (candidate !in trustedProxies) {
            return candidate
        }
    }
    return localAddress
}

fun Application.configureLoginAttemptCleanup(service: LoginAttemptService, intervalMillis: Long) {
    launch {
        while (isActive) {
            delay(intervalMillis.milliseconds)
            try {
                val removed = service.cleanupExpired()
                if (removed > 0) {
                    environment.log.debug("Removed {} expired login attempt records", removed)
                }
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                environment.log.warn("Failed to clean up expired login attempt records", cause)
            }
        }
    }
}

private fun apiRateLimitKey(call: ApplicationCall, tokenConfig: TokenConfig): Any {
    val authorization = call.request.headers[HttpHeaders.Authorization]
    val token =
        authorization
            ?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
            ?.substringAfter(' ')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    val principal = token?.let { verifyAccessToken(it, tokenConfig) }
    return if (principal != null) {
        UserRateLimitKey(principal.userId)
    } else {
        IpRateLimitKey(call.clientIp())
    }
}

private data class IpRateLimitKey(val ip: String)

private data class UserRateLimitKey(val userId: Uuid)
