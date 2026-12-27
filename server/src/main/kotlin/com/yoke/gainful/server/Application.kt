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
import com.yoke.gainful.server.service.EmailOutboxService
import com.yoke.gainful.server.service.EmailOutboxWorker
import com.yoke.gainful.server.service.LoginAttemptService
import com.yoke.gainful.server.service.VerificationService
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.ktor.ext.inject
import org.koin.ktor.plugin.Koin
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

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

    val emailOutboxWorker by inject<EmailOutboxWorker>()
    launch { emailOutboxWorker.run() }

    val verificationService by inject<VerificationService>()
    val emailOutboxService by inject<EmailOutboxService>()
    launch {
        while (isActive) {
            delay(appConfig.rateLimit.cleanupIntervalMillis.milliseconds)
            try {
                verificationService.cleanupExpired()
                emailOutboxService.cleanupExpired(Clock.System.now())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                environment.log.warn("Failed to clean up expired verification records", e)
            }
        }
    }
}
