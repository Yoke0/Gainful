package com.yoke.gainful.server

import com.yoke.gainful.server.app.RoutingConfig
import com.yoke.gainful.server.app.configureRouting
import com.yoke.gainful.server.app.serverModule
import com.yoke.gainful.server.feature.auth.LoginAttemptService
import com.yoke.gainful.server.feature.auth.VerificationService
import com.yoke.gainful.server.infra.config.AppConfig
import com.yoke.gainful.server.infra.config.loadConfig
import com.yoke.gainful.server.infra.database.DatabaseFactory
import com.yoke.gainful.server.infra.email.EmailOutboxService
import com.yoke.gainful.server.infra.email.EmailOutboxWorker
import com.yoke.gainful.server.infra.http.configureCallLogging
import com.yoke.gainful.server.infra.http.configureLoginAttemptCleanup
import com.yoke.gainful.server.infra.http.configureRequestId
import com.yoke.gainful.server.infra.http.configureSecurity
import com.yoke.gainful.server.infra.http.configureSerialization
import com.yoke.gainful.server.infra.http.configureStatusPages
import com.yoke.gainful.server.infra.sync.SyncOutboxPoller
import com.yoke.gainful.server.sync.SyncEventHub
import com.yoke.gainful.server.sync.SyncPushConfig
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.websocket.WebSockets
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

    if (appConfig.syncPushEnabled) {
        val syncPushConfig by inject<SyncPushConfig>()
        install(WebSockets) {
            pingPeriodMillis = syncPushConfig.pingPeriod.inWholeMilliseconds
            timeoutMillis = syncPushConfig.timeout.inWholeMilliseconds
            maxFrameSize = syncPushConfig.maxFrameSizeBytes
        }
        val syncEventHub by inject<SyncEventHub>()
        monitor.subscribe(ApplicationStopped) { syncEventHub.closeAll() }
        val syncOutboxPoller by inject<SyncOutboxPoller>()
        syncOutboxPoller.initialize()
        launch { syncOutboxPoller.run() }
    }

    configureRouting(
        RoutingConfig(
            environment = appConfig.environment,
            cors = appConfig.cors,
            requestBody = appConfig.requestBody,
            rateLimit = appConfig.rateLimit,
            trustedProxies = appConfig.trustedProxies,
            syncPushEnabled = appConfig.syncPushEnabled,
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
