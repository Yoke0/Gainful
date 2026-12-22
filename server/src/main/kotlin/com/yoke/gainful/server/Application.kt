package com.yoke.gainful.server

import com.yoke.gainful.server.config.AppConfig
import com.yoke.gainful.server.config.DatabaseFactory
import com.yoke.gainful.server.config.loadConfig
import com.yoke.gainful.server.config.serverModule
import com.yoke.gainful.server.plugins.RoutingConfig
import com.yoke.gainful.server.plugins.configureCallLogging
import com.yoke.gainful.server.plugins.configureLoginAttemptCleanup
import com.yoke.gainful.server.plugins.configureRequestId
import com.yoke.gainful.server.plugins.configureRouting
import com.yoke.gainful.server.plugins.configureSecurity
import com.yoke.gainful.server.plugins.configureSerialization
import com.yoke.gainful.server.plugins.configureStatusPages
import com.yoke.gainful.server.service.LoginAttemptService
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import org.koin.ktor.ext.inject
import org.koin.ktor.plugin.Koin

fun main() {
    val appConfig = loadConfig()
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val host = System.getenv("HOST") ?: "0.0.0.0"
    embeddedServer(Netty, port = port, host = host) { module(appConfig) }
        .start(wait = true)
}

fun Application.module() {
    module(loadConfig())
}

fun Application.module(appConfig: AppConfig) {
    DatabaseFactory.init(appConfig.database)

    install(Koin) {
        modules(serverModule(appConfig))
    }

    configureRequestId()
    configureCallLogging()
    configureSerialization()
    configureSecurity(appConfig.jwt)
    configureStatusPages(appConfig.jwt.realm)
    configureRouting(
        RoutingConfig(
            environment = appConfig.environment,
            cors = appConfig.cors,
            requestBody = appConfig.requestBody,
            rateLimit = appConfig.rateLimit,
            trustedProxies = appConfig.trustedProxies,
        ),
    )

    val loginAttemptService by inject<LoginAttemptService>()
    configureLoginAttemptCleanup(loginAttemptService, appConfig.rateLimit.cleanupIntervalMillis)
}
