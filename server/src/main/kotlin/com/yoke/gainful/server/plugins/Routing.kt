package com.yoke.gainful.server.plugins

import com.yoke.gainful.api.USERS_AVATAR
import com.yoke.gainful.server.config.AppEnv
import com.yoke.gainful.server.config.CorsConfig
import com.yoke.gainful.server.config.RateLimitConfig
import com.yoke.gainful.server.config.RequestBodyConfig
import com.yoke.gainful.server.config.UploadConfig
import com.yoke.gainful.server.config.canonicalOrigin
import com.yoke.gainful.server.routes.authRoutes
import com.yoke.gainful.server.routes.transactionRoutes
import com.yoke.gainful.server.routes.userRoutes
import com.yoke.gainful.server.routes.watchlistRoutes
import com.yoke.gainful.server.security.token.TokenConfig
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.server.application.Application
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.http.content.staticFiles
import io.ktor.server.plugins.bodylimit.RequestBodyLimit
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.plugins.swagger.swaggerUI
import io.ktor.server.request.path
import io.ktor.server.response.header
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

fun Application.configureRouting(config: RoutingConfig) {
    val uploadConfig by inject<UploadConfig>()
    val tokenConfig by inject<TokenConfig>()

    configureRateLimits(config.rateLimit, tokenConfig)
    configureClientIp(config.trustedProxies)
    configureCors(config.cors)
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
        rateLimit(ApiRateLimit) {
            userRoutes()
            transactionRoutes()
            watchlistRoutes()
        }
        staticFiles("/avatars", File(uploadConfig.dir))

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

private fun Application.configureCors(config: CorsConfig) {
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
        if (config.allowedOrigins.isNotEmpty()) {
            allowOrigins { origin -> canonicalOrigin(origin) in config.allowedOrigins }
        }
    }
}
