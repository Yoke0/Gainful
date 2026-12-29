package com.yoke.gainful.server.infra.http

import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.infra.http.VerificationException
import io.ktor.http.HttpHeaders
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

internal fun ApplicationCall.requestLocale(): String =
    if (request.headers[HttpHeaders.AcceptLanguage]?.trim()?.lowercase()?.startsWith("en") == true) {
        "en"
    } else {
        "zh"
    }

internal fun parseChallengeId(value: String): Uuid =
    runCatching { Uuid.parse(value) }.getOrElse {
        throw VerificationException("VERIFICATION_INVALID", "Verification code is invalid")
    }

internal fun parseResetTicket(value: String): Uuid =
    runCatching { Uuid.parse(value) }.getOrElse {
        throw VerificationException("RESET_TICKET_INVALID", "Reset ticket is invalid or expired")
    }
