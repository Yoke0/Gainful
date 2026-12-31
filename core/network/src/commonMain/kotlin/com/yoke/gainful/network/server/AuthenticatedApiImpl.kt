package com.yoke.gainful.network.server

import com.yoke.gainful.api.rest.ApiPaths
import com.yoke.gainful.api.rest.AvatarHistoryResponse
import com.yoke.gainful.api.rest.AvatarResponse
import com.yoke.gainful.api.rest.ChangePasswordRequest
import com.yoke.gainful.api.rest.EmailChangeStartRequest
import com.yoke.gainful.api.rest.EmailChangeStartResponse
import com.yoke.gainful.api.rest.ImageType
import com.yoke.gainful.api.rest.ResendCodeRequest
import com.yoke.gainful.api.rest.SessionResponse
import com.yoke.gainful.api.rest.USERS_AVATAR
import com.yoke.gainful.api.rest.USERS_AVATAR_HISTORY
import com.yoke.gainful.api.rest.USERS_ME
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_RESEND
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_START
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_NEW
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_OLD
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_RESEND
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_START
import com.yoke.gainful.api.rest.USERS_ME_PASSWORD
import com.yoke.gainful.api.rest.USERS_SESSIONS
import com.yoke.gainful.api.rest.UpdateProfileRequest
import com.yoke.gainful.api.rest.UserResponse
import com.yoke.gainful.api.rest.VerifyCodeRequest
import com.yoke.gainful.api.rest.VerifyCurrentEmailStartResponse
import com.yoke.gainful.api.rest.WEB_AUTH_COMMIT
import com.yoke.gainful.api.rest.WEB_AUTH_LOGOUT
import com.yoke.gainful.network.usesWebCookieAuth
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.auth.clearAuthTokens
import io.ktor.client.request.delete
import io.ktor.client.request.forms.FormPart
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException

internal class AuthenticatedApiImpl(
    private val client: HttpClient,
    private val rawClient: HttpClient = client,
) : AuthenticatedApi {
    override suspend fun getProfile(): UserResponse =
        client.get(USERS_ME).body()

    override suspend fun updateProfile(request: UpdateProfileRequest): UserResponse =
        client.put(USERS_ME) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun startEmailChange(request: EmailChangeStartRequest): EmailChangeStartResponse =
        client.post(USERS_ME_EMAIL_START) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun verifyEmailChangeOld(request: VerifyCodeRequest): EmailChangeStartResponse =
        client.post(USERS_ME_EMAIL_VERIFY_OLD) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun verifyEmailChangeNew(request: VerifyCodeRequest): UserResponse =
        client.post(USERS_ME_EMAIL_VERIFY_NEW) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun resendEmailChange(request: ResendCodeRequest): EmailChangeStartResponse =
        client.post(USERS_ME_EMAIL_RESEND) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun startVerifyCurrentEmail(): VerifyCurrentEmailStartResponse =
        client.post(USERS_ME_EMAIL_VERIFY_START).body()

    override suspend fun verifyCurrentEmail(request: VerifyCodeRequest): UserResponse =
        client.post(USERS_ME_EMAIL_VERIFY) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun resendVerifyCurrentEmail(request: ResendCodeRequest): VerifyCurrentEmailStartResponse =
        client.post(USERS_ME_EMAIL_VERIFY_RESEND) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun changePassword(request: ChangePasswordRequest) {
        client.post(USERS_ME_PASSWORD) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    override suspend fun uploadAvatar(imageBytes: ByteArray, fileName: String): String {
        val contentType = ImageType.detect(imageBytes)?.mimeType ?: "application/octet-stream"
        val formParts =
            formData {
                append(
                    FormPart(
                        key = "file",
                        value = imageBytes,
                        headers =
                            Headers.build {
                                append(HttpHeaders.ContentType, contentType)
                                append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                            },
                    ),
                )
            }
        val resp: AvatarResponse =
            client.submitFormWithBinaryData(
                url = USERS_AVATAR,
                formData = formParts,
            ).body()
        return resp.avatarUrl
    }

    override suspend fun getAvatarHistory(): AvatarHistoryResponse =
        client.get(USERS_AVATAR_HISTORY).body()

    override suspend fun restoreAvatar(fileId: String): String =
        client.post(ApiPaths.avatarHistoryRestore(fileId)).body<AvatarResponse>().avatarUrl

    override suspend fun logout() {
        // Revokes the current server session. The Auth plugin attaches (and refreshes if needed)
        // the bearer token, so this works even when the access token has already expired.
        var revokeFailure: Throwable? = null
        try {
            client.delete(USERS_SESSIONS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            revokeFailure = e
        }
        if (usesWebCookieAuth()) {
            try {
                client.post(WEB_AUTH_LOGOUT)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (revokeFailure == null) throw e
            }
        }
        revokeFailure?.let { throw it }
    }

    override suspend fun getSessions(): List<SessionResponse> =
        client.get(USERS_SESSIONS).body()

    override suspend fun revokeSession(sessionId: String) {
        client.delete(ApiPaths.session(sessionId))
    }

    override suspend fun revokeStagedSession(accessToken: String) {
        // Use the non-auth client with an explicit bearer token so a staged login can be
        // revoked without exposing its tokens to the authenticated client's cache.
        rawClient.delete(USERS_SESSIONS) {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
        }
    }

    override suspend fun commitWebSession(accessToken: String) {
        if (!usesWebCookieAuth()) return
        rawClient.post(WEB_AUTH_COMMIT) {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
        }
    }

    override suspend fun clearCachedTokens() {
        client.clearAuthTokens()
    }
}
