package com.yoke.gainful.network.server

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.FailureResponse
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import com.yoke.gainful.network.platformLanguageTag
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpRequestRetryConfig
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.takeFrom
import io.ktor.serialization.ContentConvertException
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val REQUEST_ID_HEADER = "X-Request-Id"

internal data class ServerClientTimeouts(
    val connectTimeoutMillis: Long = 10_000,
    val requestTimeoutMillis: Long = 30_000,
    val socketTimeoutMillis: Long = 30_000,
)

internal data class ServerRetryPolicy(
    val maxRetries: Int = 2,
    val baseDelayMillis: Long = 1_000,
    val maxDelayMillis: Long = 10_000,
    val jitterMillis: Long = 1_000,
)

internal fun HttpClientConfig<*>.configureServerClient(
    json: Json,
    baseUrl: String,
    timeouts: ServerClientTimeouts = ServerClientTimeouts(),
    retryPolicy: ServerRetryPolicy = ServerRetryPolicy(),
    userAgent: String? = null,
) {
    expectSuccess = true
    if (userAgent != null) {
        install(UserAgent) {
            agent = userAgent
        }
    }
    install(ContentNegotiation) {
        json(json)
    }
    // This plugin must stay outside the retry and timeout plugins so it validates the final
    // response after retries and maps request/timeout failures exactly once.
    HttpResponseValidator {
        handleResponseExceptionWithRequest { cause, _ ->
            // A rejected refresh token is a session outcome, not a transport failure.
            if (cause is RefreshTokenExpiredException || cause is StaleSessionRefreshException) throw cause
            throw cause.toFailure(json)
        }
    }
    if (retryPolicy.maxRetries > 0) {
        install(HttpRequestRetry) {
            configureRetryPolicy(retryPolicy)
        }
    }
    // Ktor only retries timeout exceptions when HttpTimeout is installed after HttpRequestRetry.
    install(HttpTimeout) {
        connectTimeoutMillis = timeouts.connectTimeoutMillis
        requestTimeoutMillis = timeouts.requestTimeoutMillis
        socketTimeoutMillis = timeouts.socketTimeoutMillis
    }
    defaultRequest {
        url.takeFrom(baseUrl)
        header(HttpHeaders.AcceptLanguage, platformLanguageTag())
    }
}

internal fun HttpClientConfig<*>.installBearerAuth(
    tokenStorage: SessionTokens,
    publicApi: PublicApi,
) {
    // Auth must be inside the response validator so it can refresh a rejected access token
    // before the validator turns the 401 into a Failure.
    install(Auth) {
        bearer {
            loadTokens {
                val tokens = tokenStorage.currentTokens() ?: return@loadTokens null
                BearerTokens(tokens.accessToken, tokens.refreshToken)
            }
            refreshTokens {
                // Only renew when the rejected request still belongs to the committed session.
                // After logout/account switch the holder may be empty while storage already has
                // the next account's tokens; refreshing then would replay the old request under
                // the new account.
                val failedAccessToken =
                    response.call.request.headers[HttpHeaders.Authorization]
                        ?.removePrefix("Bearer ")
                        ?.takeIf { it.isNotBlank() }
                val currentTokens = tokenStorage.currentTokens()
                if (failedAccessToken == null || currentTokens == null || currentTokens.accessToken != failedAccessToken) {
                    throw StaleSessionRefreshException(failedAccessToken)
                }
                val refreshToken =
                    currentTokens.refreshToken.takeIf { it.isNotEmpty() }
                        ?: oldTokens?.refreshToken.orEmpty()
                val newAuth = publicApi.refreshToken(refreshToken)
                BearerTokens(newAuth.accessToken, newAuth.refreshToken)
            }
            sendWithoutRequest { true }
            nonCancellableRefresh = true
        }
    }
}

private fun HttpRequestRetryConfig.configureRetryPolicy(policy: ServerRetryPolicy) {
    retryIf(maxRetries = policy.maxRetries) { request, response ->
        if (request.method != HttpMethod.Get) return@retryIf false
        when (response.status) {
            HttpStatusCode.TooManyRequests -> retryCount == 1
            else -> response.status.value in 500..599
        }
    }
    retryOnExceptionIf(maxRetries = policy.maxRetries) { request, cause ->
        request.method == HttpMethod.Get && cause.isRetryableNetworkFailure()
    }
    exponentialDelay(
        base = 2.0,
        baseDelayMs = policy.baseDelayMillis,
        maxDelayMs = policy.maxDelayMillis,
        randomizationMs = policy.jitterMillis,
        respectRetryAfterHeader = true,
    )
}

private fun Throwable.isRetryableNetworkFailure(): Boolean =
    this is HttpRequestTimeoutException ||
        this is ConnectTimeoutException ||
        this is SocketTimeoutException ||
        this is IOException

private suspend fun Throwable.toFailure(json: Json): Failure {
    if (this is CancellationException) throw this
    if (this is RefreshTokenExpiredException || this is StaleSessionRefreshException) throw this
    if (this is Failure) return this
    if (this is ResponseException) return response.toFailure(json, this)
    return when (this) {
        is HttpRequestTimeoutException, is ConnectTimeoutException, is SocketTimeoutException -> {
            Failure.Transport.Timeout(this)
        }

        is SerializationException, is ContentConvertException, is NoTransformationFoundException -> {
            Failure.Transport.Serialization(this)
        }

        is IOException -> {
            Failure.Transport.Network(this)
        }

        else -> {
            Failure.Transport.Unknown(this)
        }
    }
}

private suspend fun HttpResponse.toFailure(
    json: Json,
    cause: Throwable,
): Failure {
    val requestId = headers[REQUEST_ID_HEADER]
    val retryAfter = headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull()
    val error =
        try {
            json.decodeFromString<FailureResponse>(bodyAsText())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    return Failure.Http(
        status = status,
        message = error?.message ?: status.description,
        code = error?.code,
        requestId = requestId ?: error?.requestId,
        retryAfter = retryAfter,
        attemptsRemaining = error?.attemptsRemaining,
        conflict = error?.conflict,
        cause = cause,
    )
}
