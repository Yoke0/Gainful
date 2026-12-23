package com.yoke.gainful.network.server

import com.yoke.gainful.api.AUTH_LOGIN
import com.yoke.gainful.api.AUTH_REFRESH
import com.yoke.gainful.api.AUTH_REGISTER
import com.yoke.gainful.api.AuthResponse
import com.yoke.gainful.api.Failure
import com.yoke.gainful.api.LoginRequest
import com.yoke.gainful.api.RefreshTokenRequest
import com.yoke.gainful.api.RefreshTokenResponse
import com.yoke.gainful.api.RegisterRequest
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.flow.MutableStateFlow

internal class PublicApiImpl(
    private val client: HttpClient,
    private val tokenStorage: SessionTokens,
    private val sessionExpiryNotifier: SessionExpiryNotifier = SessionExpiryNotifier(),
) : PublicApi {
    private val rejectedRefreshToken = MutableStateFlow<String?>(null)

    override suspend fun register(request: RegisterRequest): AuthResponse {
        val resp: AuthResponse =
            client.post(AUTH_REGISTER) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()
        tokenStorage.savePendingTokens(resp.accessToken, resp.refreshToken)
        return resp
    }

    override suspend fun login(request: LoginRequest): AuthResponse {
        val resp: AuthResponse =
            client.post(AUTH_LOGIN) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()
        tokenStorage.savePendingTokens(resp.accessToken, resp.refreshToken)
        return resp
    }

    override suspend fun refreshToken(refreshToken: String): RefreshTokenResponse {
        if (rejectedRefreshToken.value == refreshToken) {
            throw RefreshTokenExpiredException(refreshToken)
        }
        try {
            val resp: RefreshTokenResponse =
                client.post(AUTH_REFRESH) {
                    contentType(ContentType.Application.Json)
                    setBody(RefreshTokenRequest(refreshToken))
                }.body()
            if (!tokenStorage.rotateTokens(refreshToken, resp.accessToken, resp.refreshToken)) {
                throw StaleSessionRefreshException(refreshToken)
            }
            rejectedRefreshToken.value = null
            return resp
        } catch (e: Failure.Http) {
            if (e.status == HttpStatusCode.Unauthorized || e.status == HttpStatusCode.Forbidden) {
                if (!tokenStorage.clearCommittedTokensIfCurrent(refreshToken)) {
                    throw StaleSessionRefreshException(refreshToken)
                }
                rejectedRefreshToken.value = refreshToken
                sessionExpiryNotifier.notifyExpired(refreshToken)
                throw RefreshTokenExpiredException(refreshToken)
            }
            throw e
        }
    }

    override suspend fun logout() {
        // Local logout only — server-side session revocation happens via the authenticated client.
        tokenStorage.clearTokens()
    }
}
