package com.yoke.gainful.network.server

import com.yoke.gainful.api.rest.AUTH_LOGIN
import com.yoke.gainful.api.rest.AUTH_PASSWORD_FORGOT
import com.yoke.gainful.api.rest.AUTH_PASSWORD_RESET
import com.yoke.gainful.api.rest.AUTH_PASSWORD_RESET_RESEND
import com.yoke.gainful.api.rest.AUTH_PASSWORD_RESET_VERIFY
import com.yoke.gainful.api.rest.AUTH_REFRESH
import com.yoke.gainful.api.rest.AUTH_REGISTER
import com.yoke.gainful.api.rest.AUTH_REGISTER_RESEND
import com.yoke.gainful.api.rest.AUTH_REGISTER_START
import com.yoke.gainful.api.rest.AUTH_REGISTER_VERIFY
import com.yoke.gainful.api.rest.AuthResponse
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.ForgotPasswordRequest
import com.yoke.gainful.api.rest.ForgotPasswordResponse
import com.yoke.gainful.api.rest.LoginRequest
import com.yoke.gainful.api.rest.PasswordResetRequest
import com.yoke.gainful.api.rest.PasswordResetVerifyResponse
import com.yoke.gainful.api.rest.RefreshTokenRequest
import com.yoke.gainful.api.rest.RefreshTokenResponse
import com.yoke.gainful.api.rest.RegisterRequest
import com.yoke.gainful.api.rest.RegisterStartRequest
import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.api.rest.ResendCodeRequest
import com.yoke.gainful.api.rest.VerifyCodeRequest
import com.yoke.gainful.api.rest.WEB_AUTH_LOGIN
import com.yoke.gainful.api.rest.WEB_AUTH_REFRESH
import com.yoke.gainful.api.rest.WEB_AUTH_REGISTER_VERIFY
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import com.yoke.gainful.network.usesWebCookieAuth
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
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
        rejectedRefreshToken.value = null
        val resp: AuthResponse =
            client.post(AUTH_REGISTER) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()
        tokenStorage.savePendingTokens(resp.accessToken, resp.refreshToken)
        return resp
    }

    override suspend fun startRegistration(request: RegisterStartRequest): RegisterStartResponse =
        client.post(AUTH_REGISTER_START) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun verifyRegistration(request: VerifyCodeRequest): AuthResponse {
        rejectedRefreshToken.value = null
        val resp: AuthResponse =
            client.post(if (usesWebCookieAuth()) WEB_AUTH_REGISTER_VERIFY else AUTH_REGISTER_VERIFY) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()
        tokenStorage.savePendingTokens(resp.accessToken, resp.refreshToken)
        return resp
    }

    override suspend fun resendRegistration(request: ResendCodeRequest): RegisterStartResponse =
        client.post(AUTH_REGISTER_RESEND) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun login(request: LoginRequest): AuthResponse {
        rejectedRefreshToken.value = null
        val resp: AuthResponse =
            client.post(if (usesWebCookieAuth()) WEB_AUTH_LOGIN else AUTH_LOGIN) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()
        tokenStorage.savePendingTokens(resp.accessToken, resp.refreshToken)
        return resp
    }

    override suspend fun forgotPassword(request: ForgotPasswordRequest): ForgotPasswordResponse =
        client.post(AUTH_PASSWORD_FORGOT) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun verifyPasswordReset(request: VerifyCodeRequest): PasswordResetVerifyResponse =
        client.post(AUTH_PASSWORD_RESET_VERIFY) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun resetPassword(request: PasswordResetRequest) {
        client.post(AUTH_PASSWORD_RESET) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    override suspend fun resendPasswordReset(request: ResendCodeRequest): ForgotPasswordResponse =
        client.post(AUTH_PASSWORD_RESET_RESEND) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun refreshToken(refreshToken: String): RefreshTokenResponse {
        if (rejectedRefreshToken.value == refreshToken) {
            throw RefreshTokenExpiredException(refreshToken)
        }
        try {
            val resp: RefreshTokenResponse =
                if (usesWebCookieAuth()) {
                    client.post(WEB_AUTH_REFRESH).body()
                } else {
                    client.post(AUTH_REFRESH) {
                        contentType(ContentType.Application.Json)
                        setBody(RefreshTokenRequest(refreshToken))
                    }.body()
                }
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
        rejectedRefreshToken.value = null
        tokenStorage.clearTokens()
    }

    override suspend fun downloadAvatar(avatarUrl: String): ByteArray =
        client.get(avatarUrl).bodyAsBytes()
}
