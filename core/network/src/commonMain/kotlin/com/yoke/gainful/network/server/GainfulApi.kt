package com.yoke.gainful.network.server

import com.yoke.gainful.api.AuthResponse
import com.yoke.gainful.api.ChangePasswordRequest
import com.yoke.gainful.api.EmailChangeStartRequest
import com.yoke.gainful.api.EmailChangeStartResponse
import com.yoke.gainful.api.ForgotPasswordRequest
import com.yoke.gainful.api.ForgotPasswordResponse
import com.yoke.gainful.api.LoginRequest
import com.yoke.gainful.api.PasswordResetRequest
import com.yoke.gainful.api.PasswordResetVerifyResponse
import com.yoke.gainful.api.RefreshTokenResponse
import com.yoke.gainful.api.RegisterRequest
import com.yoke.gainful.api.RegisterStartRequest
import com.yoke.gainful.api.RegisterStartResponse
import com.yoke.gainful.api.ResendCodeRequest
import com.yoke.gainful.api.SessionResponse
import com.yoke.gainful.api.UpdateProfileRequest
import com.yoke.gainful.api.UserResponse
import com.yoke.gainful.api.VerifyCodeRequest
import com.yoke.gainful.api.VerifyCurrentEmailStartResponse

interface PublicApi {
    suspend fun register(request: RegisterRequest): AuthResponse

    suspend fun startRegistration(request: RegisterStartRequest): RegisterStartResponse =
        error("Not implemented")

    suspend fun verifyRegistration(request: VerifyCodeRequest): AuthResponse =
        error("Not implemented")

    suspend fun resendRegistration(request: ResendCodeRequest): RegisterStartResponse =
        error("Not implemented")

    suspend fun login(request: LoginRequest): AuthResponse

    suspend fun forgotPassword(request: ForgotPasswordRequest): ForgotPasswordResponse =
        error("Not implemented")

    suspend fun verifyPasswordReset(request: VerifyCodeRequest): PasswordResetVerifyResponse =
        error("Not implemented")

    suspend fun resetPassword(request: PasswordResetRequest): Unit = error("Not implemented")

    suspend fun resendPasswordReset(request: ResendCodeRequest): ForgotPasswordResponse =
        error("Not implemented")

    suspend fun refreshToken(refreshToken: String): RefreshTokenResponse

    suspend fun logout()
}

interface AuthenticatedApi {
    suspend fun getProfile(): UserResponse

    suspend fun updateProfile(request: UpdateProfileRequest): UserResponse

    suspend fun startEmailChange(request: EmailChangeStartRequest): EmailChangeStartResponse =
        error("Not implemented")

    suspend fun verifyEmailChangeOld(request: VerifyCodeRequest): EmailChangeStartResponse =
        error("Not implemented")

    suspend fun verifyEmailChangeNew(request: VerifyCodeRequest): UserResponse =
        error("Not implemented")

    suspend fun resendEmailChange(request: ResendCodeRequest): EmailChangeStartResponse =
        error("Not implemented")

    suspend fun startVerifyCurrentEmail(): VerifyCurrentEmailStartResponse =
        error("Not implemented")

    suspend fun verifyCurrentEmail(request: VerifyCodeRequest): UserResponse =
        error("Not implemented")

    suspend fun resendVerifyCurrentEmail(request: ResendCodeRequest): VerifyCurrentEmailStartResponse =
        error("Not implemented")

    suspend fun changePassword(request: ChangePasswordRequest): Unit = error("Not implemented")

    suspend fun uploadAvatar(imageBytes: ByteArray, fileName: String): String

    /** Revokes the current session on the server (requires valid bearer credentials). */
    suspend fun logout()

    /** Lists active sessions for the signed-in account. */
    suspend fun getSessions(): List<SessionResponse>

    /** Revokes a non-current session by id. */
    suspend fun revokeSession(sessionId: String)

    /** Revokes a specific session using a one-off bearer token (used for staged logins). */
    suspend fun revokeStagedSession(accessToken: String)

    /** Clears tokens cached in-memory by the auth client, forcing a fresh read from storage. */
    suspend fun clearCachedTokens()
}
