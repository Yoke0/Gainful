package com.yoke.gainful.server.feature.auth

import com.yoke.gainful.api.rest.LoginRequest
import com.yoke.gainful.api.rest.RefreshTokenResponse
import com.yoke.gainful.api.rest.VerifyCodeRequest
import com.yoke.gainful.api.rest.WEB_AUTH_COMMIT
import com.yoke.gainful.api.rest.WEB_AUTH_LOGIN
import com.yoke.gainful.api.rest.WEB_AUTH_LOGOUT
import com.yoke.gainful.api.rest.WEB_AUTH_REFRESH
import com.yoke.gainful.api.rest.WEB_AUTH_REGISTER_VERIFY
import com.yoke.gainful.api.rest.WEB_COOKIE_REFRESH_PLACEHOLDER
import com.yoke.gainful.server.feature.account.SessionService
import com.yoke.gainful.server.feature.admin.ADMIN_ACTION_LOGIN
import com.yoke.gainful.server.feature.admin.ADMIN_ACTION_LOGOUT
import com.yoke.gainful.server.feature.admin.AdminAuditService
import com.yoke.gainful.server.infra.config.AppEnv
import com.yoke.gainful.server.infra.config.WebSessionConfig
import com.yoke.gainful.server.infra.http.AuthRefreshRateLimit
import com.yoke.gainful.server.infra.http.AuthVerificationRateLimit
import com.yoke.gainful.server.infra.http.NotFoundException
import com.yoke.gainful.server.infra.http.UnauthorizedException
import com.yoke.gainful.server.infra.http.UserPrincipal
import com.yoke.gainful.server.infra.http.clientIp
import com.yoke.gainful.server.infra.http.parseChallengeId
import com.yoke.gainful.server.infra.http.requireSameOrigin
import com.yoke.gainful.server.infra.http.verifyAccessToken
import com.yoke.gainful.server.infra.security.token.TokenConfig
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.receive
import io.ktor.server.request.userAgent
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import org.koin.ktor.ext.inject
import kotlin.uuid.Uuid

const val WEB_ACCESS_COOKIE = "gainful_access"
const val WEB_REFRESH_COOKIE = "gainful_refresh"

fun Route.webAuthRoutes() {
    val authService by inject<AuthService>()
    val tokenConfig by inject<TokenConfig>()
    val environment by inject<AppEnv>()
    val webSession by inject<WebSessionConfig>()
    val sessionService by inject<SessionService>()
    val adminAuditService by inject<AdminAuditService>()

    post(WEB_AUTH_LOGIN) {
        call.requireSameOrigin(webSession)
        val request = call.receive<LoginRequest>()
        val response =
            authService.login(
                identifier = request.username,
                password = request.password,
                device = request.device,
                userAgent = call.request.userAgent(),
                ipAddress = call.clientIp(),
            )
        adminAuditService.recordIfAdmin(
            userId = Uuid.parse(response.userId),
            action = ADMIN_ACTION_LOGIN,
            targetType = "admin",
            targetId = response.userId,
            sourceIp = call.clientIp(),
        )
        call.disableResponseCaching()
        call.respond(response.copy(refreshToken = WEB_COOKIE_REFRESH_PLACEHOLDER))
    }

    rateLimit(AuthVerificationRateLimit) {
        post(WEB_AUTH_REGISTER_VERIFY) {
            call.requireSameOrigin(webSession)
            val request = call.receive<VerifyCodeRequest>()
            val response =
                authService.registerVerify(
                    challengeId = parseChallengeId(request.challengeId),
                    code = request.code,
                )
            adminAuditService.recordIfAdmin(
                userId = Uuid.parse(response.userId),
                action = ADMIN_ACTION_LOGIN,
                targetType = "admin",
                targetId = response.userId,
                sourceIp = call.clientIp(),
            )
            call.disableResponseCaching()
            call.respond(HttpStatusCode.Created, response.copy(refreshToken = WEB_COOKIE_REFRESH_PLACEHOLDER))
        }
    }

    post(WEB_AUTH_COMMIT) {
        call.requireSameOrigin(webSession)
        val token = call.bearerToken() ?: throw UnauthorizedException("Missing bearer token")
        val principal = verifyAccessToken(token, tokenConfig) ?: throw UnauthorizedException("Invalid or expired token")
        val refreshToken =
            authService.issueRefreshTokenForSession(principal.userId, principal.sessionId)
                ?: throw UnauthorizedException("Session expired")
        call.setWebSessionCookies(
            token,
            refreshToken,
            tokenConfig,
            environment,
            webSession,
        )
        call.respond(HttpStatusCode.NoContent)
    }

    rateLimit(AuthRefreshRateLimit) {
        post(WEB_AUTH_REFRESH) {
            call.requireSameOrigin(webSession)
            val refreshToken =
                call.request.cookies[WEB_REFRESH_COOKIE]
                    ?: throw UnauthorizedException("Missing web session")
            val response = authService.refreshAccessToken(refreshToken)
            call.setWebSessionCookies(
                response.accessToken,
                response.refreshToken,
                tokenConfig,
                environment,
                webSession,
            )
            call.respond(
                RefreshTokenResponse(
                    accessToken = response.accessToken,
                    refreshToken = WEB_COOKIE_REFRESH_PLACEHOLDER,
                ),
            )
        }
    }

    post(WEB_AUTH_LOGOUT) {
        call.requireSameOrigin(webSession)
        var revokedPrincipal: UserPrincipal? = null
        try {
            revokedPrincipal = call.revokeWebSession(sessionService, authService, tokenConfig)
        } finally {
            call.clearWebSessionCookies(environment, webSession)
        }
        revokedPrincipal?.let { principal ->
            adminAuditService.recordIfAdmin(
                userId = principal.userId,
                action = ADMIN_ACTION_LOGOUT,
                targetType = "admin",
                targetId = principal.userId.toString(),
                sourceIp = call.clientIp(),
            )
        }
        call.respond(HttpStatusCode.NoContent)
    }
}

private fun ApplicationCall.setWebSessionCookies(
    accessToken: String,
    refreshToken: String,
    config: TokenConfig,
    environment: AppEnv,
    webSession: WebSessionConfig,
) {
    val secure =
        webSession.secureCookies &&
            (environment == AppEnv.PRODUCTION || request.origin.scheme == "https")
    response.headers.append(HttpHeaders.CacheControl, "no-store")
    response.cookies.append(
        Cookie(
            name = WEB_ACCESS_COOKIE,
            value = accessToken,
            encoding = CookieEncoding.RAW,
            maxAge = (config.expiresIn / 1_000).toInt(),
            path = "/api",
            secure = secure,
            httpOnly = true,
            extensions = mapOf("SameSite" to "Strict"),
        ),
    )
    response.cookies.append(
        Cookie(
            name = WEB_REFRESH_COOKIE,
            value = refreshToken,
            encoding = CookieEncoding.RAW,
            maxAge = (config.refreshExpiresIn / 1_000).toInt(),
            path = "/api/web/auth",
            secure = secure,
            httpOnly = true,
            extensions = mapOf("SameSite" to "Strict"),
        ),
    )
}

private fun ApplicationCall.disableResponseCaching() {
    response.headers.append(HttpHeaders.CacheControl, "no-store")
}

private fun ApplicationCall.bearerToken(): String? {
    val authorization = request.headers[HttpHeaders.Authorization] ?: return null
    if (!authorization.startsWith("Bearer ", ignoreCase = true)) return null
    return authorization.substring("Bearer ".length).trim().takeIf { it.isNotEmpty() }
}

private fun ApplicationCall.clearWebSessionCookies(
    environment: AppEnv,
    webSession: WebSessionConfig,
) {
    val secure =
        webSession.secureCookies &&
            (environment == AppEnv.PRODUCTION || request.origin.scheme == "https")
    response.cookies.append(
        Cookie(
            name = WEB_ACCESS_COOKIE,
            value = "",
            encoding = CookieEncoding.RAW,
            maxAge = 0,
            path = "/api",
            secure = secure,
            httpOnly = true,
            extensions = mapOf("SameSite" to "Strict"),
        ),
    )
    response.cookies.append(
        Cookie(
            name = WEB_REFRESH_COOKIE,
            value = "",
            encoding = CookieEncoding.RAW,
            maxAge = 0,
            path = "/api/web/auth",
            secure = secure,
            httpOnly = true,
            extensions = mapOf("SameSite" to "Strict"),
        ),
    )
}

private fun ApplicationCall.revokeWebSession(
    sessionService: SessionService,
    authService: AuthService,
    config: TokenConfig,
): UserPrincipal? {
    val bearerPrincipal = bearerToken()?.let { verifyAccessToken(it, config) }
    if (bearerPrincipal != null) {
        revokeSessionIfPresent(sessionService, bearerPrincipal)
        return bearerPrincipal
    }
    val accessToken = request.cookies[WEB_ACCESS_COOKIE]
    val principal = accessToken?.let { verifyAccessToken(it, config) }
    if (principal != null) {
        revokeSessionIfPresent(sessionService, principal)
        return principal
    }
    val refreshToken = request.cookies[WEB_REFRESH_COOKIE] ?: return null
    val refreshed =
        try {
            authService.refreshAccessToken(refreshToken)
        } catch (_: UnauthorizedException) {
            return null
        }
    val refreshedPrincipal = verifyAccessToken(refreshed.accessToken, config) ?: return null
    revokeSessionIfPresent(sessionService, refreshedPrincipal)
    return refreshedPrincipal
}

private fun revokeSessionIfPresent(
    sessionService: SessionService,
    principal: UserPrincipal,
) {
    try {
        sessionService.revokeSession(principal.userId, principal.sessionId)
    } catch (_: NotFoundException) {
        // The session is already gone; clearing cookies is still the logout outcome.
    }
}
