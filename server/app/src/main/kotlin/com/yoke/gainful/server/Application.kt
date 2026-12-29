package com.yoke.gainful.server

import com.yoke.gainful.server.app.configureServer
import com.yoke.gainful.server.infra.config.AppConfig
import com.yoke.gainful.server.infra.config.loadConfig
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty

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
    configureServer(appConfig)
}
