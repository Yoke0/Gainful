package com.yoke.gainful.server.routes

import com.yoke.gainful.server.plugins.ValidationException
import io.ktor.server.application.ApplicationCall
import kotlin.uuid.Uuid

internal fun ApplicationCall.pathUuid(name: String, label: String): Uuid {
    val raw = parameters[name] ?: throw ValidationException("Missing $label")
    return try {
        Uuid.parse(raw)
    } catch (_: IllegalArgumentException) {
        throw ValidationException("Invalid $label")
    }
}
