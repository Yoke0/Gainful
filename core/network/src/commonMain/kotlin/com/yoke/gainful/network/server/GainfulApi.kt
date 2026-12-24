package com.yoke.gainful.network.server

import com.yoke.gainful.api.AuthResponse
import com.yoke.gainful.api.LoginRequest
import com.yoke.gainful.api.RefreshTokenResponse
import com.yoke.gainful.api.RegisterRequest
import com.yoke.gainful.api.SessionResponse
import com.yoke.gainful.api.UpdateProfileRequest
import com.yoke.gainful.api.UserResponse

interface PublicApi {
    suspend fun register(request: RegisterRequest): AuthResponse

    suspend fun login(request: LoginRequest): AuthResponse

    suspend fun refreshToken(refreshToken: String): RefreshTokenResponse

    suspend fun logout()
}

interface AuthenticatedApi {
    suspend fun getProfile(): UserResponse

    suspend fun updateProfile(request: UpdateProfileRequest): UserResponse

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
