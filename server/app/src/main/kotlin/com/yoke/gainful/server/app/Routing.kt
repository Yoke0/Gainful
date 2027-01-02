package com.yoke.gainful.server.app

import com.yoke.gainful.api.rest.USERS_AVATAR
import com.yoke.gainful.server.feature.account.userRoutes
import com.yoke.gainful.server.feature.admin.adminRoutes
import com.yoke.gainful.server.feature.auth.authRoutes
import com.yoke.gainful.server.feature.auth.webAuthRoutes
import com.yoke.gainful.server.feature.market.marketProxyRoutes
import com.yoke.gainful.server.feature.transactions.transactionRoutes
import com.yoke.gainful.server.feature.watchlist.watchlistRoutes
import com.yoke.gainful.server.infra.config.AppEnv
import com.yoke.gainful.server.infra.config.CorsConfig
import com.yoke.gainful.server.infra.config.RateLimitConfig
import com.yoke.gainful.server.infra.config.RequestBodyConfig
import com.yoke.gainful.server.infra.config.UploadConfig
import com.yoke.gainful.server.infra.config.WebSessionConfig
import com.yoke.gainful.server.infra.config.canonicalOrigin
import com.yoke.gainful.server.infra.http.ApiRateLimit
import com.yoke.gainful.server.infra.http.REQUEST_ID_HEADER
import com.yoke.gainful.server.infra.http.configureClientIp
import com.yoke.gainful.server.infra.http.configureRateLimits
import com.yoke.gainful.server.infra.security.token.TokenConfig
import io.ktor.http.CacheControl
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.server.application.Application
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.http.content.ETagProvider
import io.ktor.server.http.content.staticFiles
import io.ktor.server.http.content.staticResources
import io.ktor.server.plugins.bodylimit.RequestBodyLimit
import io.ktor.server.plugins.conditionalheaders.ConditionalHeaders
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.plugins.swagger.swaggerUI
import io.ktor.server.request.path
import io.ktor.server.response.header
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import org.koin.ktor.ext.inject
import java.io.File

data class RoutingConfig(
    val environment: AppEnv,
    val cors: CorsConfig,
    val requestBody: RequestBodyConfig,
    val rateLimit: RateLimitConfig,
    val trustedProxies: Set<String>,
    val syncPushEnabled: Boolean = false,
)

private val SecurityHeadersPlugin =
    createApplicationPlugin(name = "GainfulSecurityHeaders") {
        onCall { call ->
            call.response.header("Strict-Transport-Security", "max-age=31536000; includeSubDomains")
            call.response.header("X-Content-Type-Options", "nosniff")
            call.response.header("X-Frame-Options", "DENY")
            call.response.header("Referrer-Policy", "no-referrer")
        }
    }

private const val ADMIN_CONSOLE_CSP =
    "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self'; " +
        "connect-src 'self'; font-src 'self'; object-src 'none'; base-uri 'none'; " +
        "frame-ancestors 'none'; form-action 'self'"

private val AdminConsoleHeadersPlugin =
    createApplicationPlugin(name = "GainfulAdminConsoleHeaders") {
        onCall { call ->
            val path = call.request.path()
            val isAdminConsole = path == "/admin" || path.startsWith("/admin/")
            val isAdminApi = path == "/api/admin" || path.startsWith("/api/admin/")
            if (isAdminConsole) {
                call.response.header("Content-Security-Policy", ADMIN_CONSOLE_CSP)
                call.response.header("X-Content-Type-Options", "nosniff")
                call.response.header("X-Frame-Options", "DENY")
                call.response.header("Referrer-Policy", "no-referrer")
            }
            if (isAdminConsole || isAdminApi) {
                call.response.header(HttpHeaders.CacheControl, "no-store")
            }
        }
    }

private object ImmutablePublicCacheControl : CacheControl(CacheControl.Visibility.Public) {
    override fun toString(): String = "public, max-age=31536000, immutable"
}

fun Application.configureRouting(config: RoutingConfig) {
    val uploadConfig by inject<UploadConfig>()
    val tokenConfig by inject<TokenConfig>()
    val webSession by inject<WebSessionConfig>()

    configureRateLimits(config.rateLimit, tokenConfig)
    configureClientIp(config.trustedProxies)
    configureCors(config.cors, webSession.publicOrigin)
    install(ConditionalHeaders)
    install(AdminConsoleHeadersPlugin)
    if (config.environment == AppEnv.PRODUCTION) {
        install(SecurityHeadersPlugin)
    }

    routing {
        install(RequestBodyLimit) {
            bodyLimit { call ->
                if (call.request.path() == USERS_AVATAR) {
                    uploadConfig.maxRequestSizeBytes
                } else {
                    config.requestBody.jsonMaxBytes
                }
            }
        }

        get("/health") {
            call.respondText("ok")
        }

        authRoutes()
        webAuthRoutes()
        if (config.syncPushEnabled) {
            syncRoutes()
        }
        rateLimit(ApiRateLimit) {
            marketProxyRoutes()
            userRoutes()
            transactionRoutes()
            watchlistRoutes()
            adminRoutes()
        }

        get("/admin") {
            call.respondRedirect("/admin/")
        }
        staticResources("/admin/", "admin") {
            default("index.html")
            enableAutoHeadResponse()
        }
        staticFiles("/avatars", File(uploadConfig.dir)) {
            cacheControl { listOf(ImmutablePublicCacheControl) }
            etag(ETagProvider.StrongSha256)
        }

        if (config.environment != AppEnv.PRODUCTION) {
            get("/openapi/documentation.yaml") {
                val resourceText =
                    this::class.java.classLoader.getResource("openapi/documentation.yaml")?.readText()
                        ?: error("openapi/documentation.yaml not found in classpath")
                call.respondText(
                    resourceText,
                    ContentType("text", "yaml"),
                )
            }

            swaggerUI(path = "swagger", swaggerFile = "openapi/documentation.yaml")
        }
    }
}

private fun Application.configureCors(
    config: CorsConfig,
    publicOrigin: String?,
) {
    val allowedOrigins = config.allowedOrigins + listOfNotNull(publicOrigin?.let(::canonicalOrigin))
    install(CORS) {
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Authorization)
        exposeHeader(HttpHeaders.RetryAfter)
        exposeHeader(REQUEST_ID_HEADER)
        exposeHeader("X-RateLimit-Limit")
        exposeHeader("X-RateLimit-Remaining")
        exposeHeader("X-RateLimit-Reset")
        if (allowedOrigins.isNotEmpty()) {
            allowOrigins { origin -> canonicalOrigin(origin) in allowedOrigins }
        }
    }
}
