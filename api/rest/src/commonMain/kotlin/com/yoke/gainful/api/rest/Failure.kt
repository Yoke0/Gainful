package com.yoke.gainful.api.rest

import io.ktor.http.HttpStatusCode

sealed class Failure(
    override val message: String,
    val requestId: String? = null,
    val retryAfter: Long? = null,
    val attemptsRemaining: Int? = null,
    cause: Throwable? = null,
) : Exception(message, cause) {
    abstract val status: HttpStatusCode?

    open class Http(
        override val status: HttpStatusCode,
        message: String,
        val code: String? = null,
        requestId: String? = null,
        retryAfter: Long? = null,
        attemptsRemaining: Int? = null,
        val conflict: RegistrationConflictDetails? = null,
        cause: Throwable? = null,
    ) : Failure(message, requestId, retryAfter, attemptsRemaining, cause)

    sealed class Transport(
        message: String,
        cause: Throwable? = null,
    ) : Failure(message, null, null, null, cause) {
        override val status: HttpStatusCode? = null

        class Network(
            cause: Throwable? = null,
        ) : Transport("Network request failed", cause)

        class Timeout(
            cause: Throwable? = null,
        ) : Transport("Request timed out", cause)

        class Serialization(
            cause: Throwable? = null,
        ) : Transport("Invalid server response", cause)

        class Unknown(
            cause: Throwable? = null,
        ) : Transport("Request failed", cause)
    }
}

val Failure.canRetry: Boolean
    get() =
        when (this) {
            is Failure.Http -> status == HttpStatusCode.TooManyRequests || status.value >= 500
            is Failure.Transport -> this !is Failure.Transport.Unknown
        }

/** Wraps an unexpected throwable as a UI-mappable [Failure] without leaking its message. */
fun Throwable.toFailure(): Failure = this as? Failure ?: Failure.Transport.Unknown(this)
