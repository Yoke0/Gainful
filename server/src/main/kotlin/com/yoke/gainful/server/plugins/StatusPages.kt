package com.yoke.gainful.server.plugins

import com.yoke.gainful.api.ApiError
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

class NotFoundException(message: String) : Exception(message)

class ConflictException(message: String) : Exception(message)

class UnauthorizedException(message: String) : Exception(message)

class ForbiddenException(message: String) : Exception(message)

class ValidationException(message: String) : Exception(message)

class UnsupportedMediaTypeException(message: String) : Exception(message)

class PayloadTooLargeException(message: String) : Exception(message)

class RateLimitedException(
    message: String,
    val retryAfterSeconds: Long,
) : Exception(message)

private val ApiErrorRespondedKey = AttributeKey<Unit>("GainfulApiErrorResponded")

fun Application.configureStatusPages(realm: String) {
    install(StatusPages) {
        exception<NotFoundException> { call, cause ->
            call.respondApiError(HttpStatusCode.NotFound, "NOT_FOUND", cause.message ?: "Resource not found")
        }
        exception<ConflictException> { call, cause ->
            call.respondApiError(HttpStatusCode.Conflict, "CONFLICT", cause.message ?: "Resource already exists")
        }
        exception<UnauthorizedException> { call, cause ->
            call.respondUnauthorized(cause.message ?: "Authentication required", realm)
        }
        exception<ForbiddenException> { call, cause ->
            call.respondApiError(HttpStatusCode.Forbidden, "FORBIDDEN", cause.message ?: "Access denied")
        }
        exception<ValidationException> { call, cause ->
            call.application.environment.log.warn(
                "Validation failed [requestId=${call.requestId()}]: ${cause.message}",
            )
            call.respondApiError(
                HttpStatusCode.BadRequest,
                "VALIDATION_ERROR",
                cause.message ?: "Invalid input",
            )
        }
        exception<UnsupportedMediaTypeException> { call, cause ->
            call.respondApiError(
                HttpStatusCode.UnsupportedMediaType,
                "UNSUPPORTED_MEDIA_TYPE",
                cause.message ?: "Unsupported file type",
            )
        }
        exception<PayloadTooLargeException> { call, cause ->
            call.respondApiError(HttpStatusCode.PayloadTooLarge, "PAYLOAD_TOO_LARGE", cause.message ?: "File too large")
        }
        exception<RateLimitedException> { call, cause ->
            call.ensureHeader(HttpHeaders.RetryAfter, cause.retryAfterSeconds.coerceAtLeast(0).toString())
            call.respondApiError(HttpStatusCode.TooManyRequests, "RATE_LIMITED", cause.message ?: "Too many requests")
        }
        exception<KtorUnsupportedMediaTypeException> { call, _ ->
            call.respondApiError(
                HttpStatusCode.UnsupportedMediaType,
                "UNSUPPORTED_MEDIA_TYPE",
                "Unsupported media type",
            )
        }
        exception<KtorPayloadTooLargeException> { call, _ ->
            call.respondApiError(HttpStatusCode.PayloadTooLarge, "PAYLOAD_TOO_LARGE", "Request body too large")
        }
        exception<KtorBadRequestException> { call, _ ->
            call.respondApiError(HttpStatusCode.BadRequest, "BAD_REQUEST", "Malformed request")
        }
        exception<ContentTransformationException> { call, _ ->
            call.respondApiError(HttpStatusCode.BadRequest, "BAD_REQUEST", "Malformed request")
        }
        exception<CancellationException> { call, cause ->
            call.cancel(cause)
            throw cause
        }
        exception<Throwable> { call, cause ->
            call.application.environment.log.error("Unhandled exception [requestId=${call.requestId()}]", cause)
            call.respondApiError(HttpStatusCode.InternalServerError, "INTERNAL_ERROR", "Internal server error")
        }
        apiErrorStatus(HttpStatusCode.BadRequest, "BAD_REQUEST", "Malformed request")
        apiErrorStatus(HttpStatusCode.Forbidden, "FORBIDDEN", "Access denied")
        status(HttpStatusCode.Unauthorized) { call, _ ->
            if (call.attributes.getOrNull(ApiErrorRespondedKey) == null) {
                call.respondUnauthorized("Authentication required", realm)
            }
        }
        apiErrorStatus(HttpStatusCode.NotFound, "NOT_FOUND", "Resource not found")
        apiErrorStatus(HttpStatusCode.MethodNotAllowed, "METHOD_NOT_ALLOWED", "Method not allowed")
        apiErrorStatus(HttpStatusCode.Conflict, "CONFLICT", "Conflict")
        apiErrorStatus(HttpStatusCode.PayloadTooLarge, "PAYLOAD_TOO_LARGE", "Request body too large")
        apiErrorStatus(HttpStatusCode.UnsupportedMediaType, "UNSUPPORTED_MEDIA_TYPE", "Unsupported media type")
        apiErrorStatus(HttpStatusCode.TooManyRequests, "RATE_LIMITED", "Too many requests")
        apiErrorStatus(HttpStatusCode.InternalServerError, "INTERNAL_ERROR", "Internal server error")
    }
}

private fun StatusPagesConfig.apiErrorStatus(
    statusCode: HttpStatusCode,
    code: String,
    message: String,
) {
    status(statusCode) { call, _ ->
        if (call.attributes.getOrNull(ApiErrorRespondedKey) == null) {
            call.respondApiError(statusCode, code, message)
        }
    }
}

internal fun bearerChallenge(realm: String): String = "Bearer realm=\"$realm\""

internal suspend fun ApplicationCall.respondUnauthorized(message: String, realm: String) {
    ensureHeader(HttpHeaders.WWWAuthenticate, bearerChallenge(realm))
    respondApiError(HttpStatusCode.Unauthorized, "UNAUTHORIZED", message)
}

internal suspend fun ApplicationCall.respondApiError(
    status: HttpStatusCode,
    code: String,
    message: String,
) {
    val requestId = requestId()
    attributes.put(ApiErrorRespondedKey, Unit)
    ensureHeader(REQUEST_ID_HEADER, requestId)
    respond(
        status,
        ApiError(
            code = code,
            message = message,
            requestId = requestId,
        ),
    )
}

private fun ApplicationCall.ensureHeader(name: String, value: String) {
    if (response.headers[name] == null) {
        response.header(name, value)
    }
}
