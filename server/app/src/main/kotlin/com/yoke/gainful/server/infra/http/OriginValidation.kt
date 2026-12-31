package com.yoke.gainful.server.infra.http

import com.yoke.gainful.server.infra.config.WebSessionConfig
import com.yoke.gainful.server.infra.config.canonicalOrigin
import io.ktor.http.HttpHeaders
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.origin

internal fun ApplicationCall.requireSameOrigin(webSession: WebSessionConfig? = null) {
    val origin = request.headers[HttpHeaders.Origin] ?: throw ForbiddenException("Missing request origin")
    val actualOrigin =
        canonicalOrigin(origin) ?: throw ForbiddenException("Invalid request origin")
    val configuredOrigin = webSession?.publicOrigin?.let(::canonicalOrigin)
    if (configuredOrigin != null) {
        if (actualOrigin != configuredOrigin) {
            throw ForbiddenException("Cross-origin web session request")
        }
        return
    }
    val current = request.origin
    val defaultPort =
        (current.scheme == "https" && current.serverPort == 443) ||
            (current.scheme == "http" && current.serverPort == 80)
    val expected =
        buildString {
            append(current.scheme)
            append("://")
            append(current.serverHost)
            if (!defaultPort) {
                append(':')
                append(current.serverPort)
            }
        }
    val expectedOrigin =
        canonicalOrigin(expected) ?: throw ForbiddenException("Invalid request origin")
    if (actualOrigin != expectedOrigin) {
        throw ForbiddenException("Cross-origin web session request")
    }
}
