package com.yoke.gainful.server.app

import com.yoke.gainful.server.infra.config.AppConfig
import com.yoke.gainful.server.infra.database.DatabaseFactory
import com.yoke.gainful.server.infra.http.configureCallLogging
import com.yoke.gainful.server.infra.http.configureRequestId
import com.yoke.gainful.server.infra.http.configureSecurity
import com.yoke.gainful.server.infra.http.configureSerialization
import com.yoke.gainful.server.infra.http.configureStatusPages
import com.yoke.gainful.server.sync.SyncEventHub
import com.yoke.gainful.server.sync.SyncPushConfig
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.websocket.WebSockets
import org.koin.ktor.ext.inject
import org.koin.ktor.plugin.Koin

fun Application.configureServer(appConfig: AppConfig) {
    DatabaseFactory.init(appConfig.database)

    install(Koin) {
        modules(
            serverModule(appConfig),
            periodicTaskModule(appConfig),
        )
    }

    configureRequestId()
    configureCallLogging()
    configureSerialization()
    configureSecurity(appConfig.jwt, appConfig.webSession)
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

    startBackgroundWorkers(appConfig)
}
