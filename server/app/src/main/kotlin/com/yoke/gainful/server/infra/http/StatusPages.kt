package com.yoke.gainful.server.infra.http

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.FailureResponse
import com.yoke.gainful.api.rest.RegistrationConflictDetails
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.plugins.statuspages.StatusPagesConfig
import io.ktor.server.plugins.statuspages.exception
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.util.AttributeKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import io.ktor.server.plugins.BadRequestException as KtorBadRequestException
import io.ktor.server.plugins.PayloadTooLargeException as KtorPayloadTooLargeException
import io.ktor.server.plugins.UnsupportedMediaTypeException as KtorUnsupportedMediaTypeException

class NotFoundException(message: String) : Failure.Http(HttpStatusCode.NotFound, message)

class ConflictException(
    message: String,
    code: String? = null,
    conflict: RegistrationConflictDetails? = null,
) : Failure.Http(HttpStatusCode.Conflict, message, code = code, conflict = conflict)

class UnauthorizedException(message: String) : Failure.Http(HttpStatusCode.Unauthorized, message)

class ForbiddenException(message: String) : Failure.Http(HttpStatusCode.Forbidden, message)

class ValidationException(
    message: String,
    code: String? = null,
) : Failure.Http(HttpStatusCode.BadRequest, message, code = code)

class VerificationException(
    code: String,
    message: String,
    attemptsRemaining: Int? = null,
) : Failure.Http(
        HttpStatusCode.BadRequest,
        message,
        code = code,
        attemptsRemaining = attemptsRemaining,
    )

class ClientUpdateRequiredException(message: String) :
    Failure.Http(HttpStatusCode.Gone, message, code = "CLIENT_UPDATE_REQUIRED")

class UnsupportedMediaTypeException(message: String) : Failure.Http(HttpStatusCode.UnsupportedMediaType, message)

class PayloadTooLargeException(message: String) : Failure.Http(HttpStatusCode.PayloadTooLarge, message)

class RateLimitedException(
    message: String,
    retryAfterSeconds: Long,
) : Failure.Http(HttpStatusCode.TooManyRequests, message, retryAfter = retryAfterSeconds)

private val FailureRespondedKey = AttributeKey<Unit>("GainfulFailureResponded")

fun Application.configureStatusPages(realm: String) {
    install(StatusPages) {
        exception<Failure.Http> { call, cause ->
            when {
                cause.status == HttpStatusCode.Unauthorized -> {
                    call.respondUnauthorized(cause.message, realm)
                }

                cause is ValidationException -> {
                    call.application.environment.log.warn(
                        "Validation failed [requestId=${call.requestId()}]: ${cause.message}",
                    )
                    call.respondFailure(
                        cause.status,
                        cause.message,
                        validation = true,
                        code = cause.code,
                        attemptsRemaining = cause.attemptsRemaining,
                        conflict = cause.conflict,
                    )
                }

                else -> {
                    if (cause.status == HttpStatusCode.TooManyRequests) {
                        cause.retryAfter?.let { retryAfter ->
                            call.ensureHeader(HttpHeaders.RetryAfter, retryAfter.coerceAtLeast(0).toString())
                        }
                    }
                    call.respondFailure(
                        cause.status,
                        cause.message,
                        code = cause.code,
                        attemptsRemaining = cause.attemptsRemaining,
                        conflict = cause.conflict,
                    )
                }
            }
        }
        exception<KtorUnsupportedMediaTypeException> { call, _ ->
            call.respondFailure(HttpStatusCode.UnsupportedMediaType, "Unsupported media type")
        }
        exception<KtorPayloadTooLargeException> { call, _ ->
            call.respondFailure(HttpStatusCode.PayloadTooLarge, "Request body too large")
        }
        exception<KtorBadRequestException> { call, _ ->
            call.respondFailure(HttpStatusCode.BadRequest, "Malformed request")
        }
        exception<ContentTransformationException> { call, _ ->
            call.respondFailure(HttpStatusCode.BadRequest, "Malformed request")
        }
        exception<CancellationException> { call, cause ->
            call.cancel(cause)
            throw cause
        }
        exception<Throwable> { call, cause ->
            call.application.environment.log.error("Unhandled exception [requestId=${call.requestId()}]", cause)
            call.respondFailure(HttpStatusCode.InternalServerError, "Internal server error")
        }
        failureStatus(HttpStatusCode.BadRequest, "Malformed request")
        failureStatus(HttpStatusCode.Forbidden, "Access denied")
        status(HttpStatusCode.Unauthorized) { call, _ ->
            if (call.attributes.getOrNull(FailureRespondedKey) == null) {
                call.respondUnauthorized("Authentication required", realm)
            }
        }
        failureStatus(HttpStatusCode.NotFound, "Resource not found")
        failureStatus(HttpStatusCode.MethodNotAllowed, "Method not allowed")
        failureStatus(HttpStatusCode.Conflict, "Conflict")
        failureStatus(HttpStatusCode.PayloadTooLarge, "Request body too large")
        failureStatus(HttpStatusCode.UnsupportedMediaType, "Unsupported media type")
        failureStatus(HttpStatusCode.TooManyRequests, "Too many requests")
        failureStatus(HttpStatusCode.InternalServerError, "Internal server error")
    }
}

private fun StatusPagesConfig.failureStatus(
    statusCode: HttpStatusCode,
    message: String,
) {
    status(statusCode) { call, _ ->
        if (call.attributes.getOrNull(FailureRespondedKey) == null) {
            call.respondFailure(statusCode, message)
        }
    }
}

internal fun bearerChallenge(realm: String): String = "Bearer realm=\"$realm\""

internal suspend fun ApplicationCall.respondUnauthorized(message: String, realm: String) {
    ensureHeader(HttpHeaders.WWWAuthenticate, bearerChallenge(realm))
    respondFailure(HttpStatusCode.Unauthorized, message)
}

internal suspend fun ApplicationCall.respondFailure(
    status: HttpStatusCode,
    message: String,
    validation: Boolean = false,
    code: String? = null,
    attemptsRemaining: Int? = null,
    conflict: RegistrationConflictDetails? = null,
) {
    val requestId = requestId()
    attributes.put(FailureRespondedKey, Unit)
    ensureHeader(REQUEST_ID_HEADER, requestId)
    respond(
        status,
        FailureResponse(
            code = code ?: status.failureCode(validation),
            message = message,
            requestId = requestId,
            attemptsRemaining = attemptsRemaining,
            conflict = conflict,
        ),
    )
}

private fun HttpStatusCode.failureCode(validation: Boolean = false): String =
    when (this) {
        HttpStatusCode.BadRequest -> if (validation) "VALIDATION_ERROR" else "BAD_REQUEST"
        HttpStatusCode.Unauthorized -> "UNAUTHORIZED"
        HttpStatusCode.Forbidden -> "FORBIDDEN"
        HttpStatusCode.NotFound -> "NOT_FOUND"
        HttpStatusCode.MethodNotAllowed -> "METHOD_NOT_ALLOWED"
        HttpStatusCode.Conflict -> "CONFLICT"
        HttpStatusCode.PayloadTooLarge -> "PAYLOAD_TOO_LARGE"
        HttpStatusCode.UnsupportedMediaType -> "UNSUPPORTED_MEDIA_TYPE"
        HttpStatusCode.TooManyRequests -> "RATE_LIMITED"
        HttpStatusCode.InternalServerError -> "INTERNAL_ERROR"
        else -> "INTERNAL_ERROR"
    }

private fun ApplicationCall.ensureHeader(name: String, value: String) {
    if (response.headers[name] == null) {
        response.header(name, value)
    }
}
