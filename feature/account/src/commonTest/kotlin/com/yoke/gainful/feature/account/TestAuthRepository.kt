package com.yoke.gainful.feature.account

import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserState
import com.yoke.gainful.network.exception.RefreshProfileResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

internal class TestAuthRepository : AuthRepository {
    override val userState = MutableStateFlow(UserState())
    override val userProfile = MutableStateFlow<UserProfile?>(null)
    override val avatarEmoji = MutableStateFlow<String?>(null)
    override val sessionExpired = MutableSharedFlow<String?>()

    var loginResult: Result<Unit> = Result.success(Unit)
    var registerResult: Result<Unit> = Result.success(Unit)
    var uploadResult: Result<Unit> = Result.success(Unit)
    var refreshResult: RefreshProfileResult = RefreshProfileResult.Success
    var logoutCalls = 0
        private set

    override suspend fun login(
        username: String,
        password: String,
    ): Result<Unit> = loginResult

    override suspend fun register(
        nickname: String,
        email: String,
        password: String,
    ): Result<Unit> = registerResult

    override suspend fun logout() {
        logoutCalls++
    }

    override suspend fun refreshProfile(): RefreshProfileResult = refreshResult

    override suspend fun notifySessionExpired() = Unit

    override suspend fun setAvatarEmoji(emoji: String) {
        avatarEmoji.value = emoji
    }

    override suspend fun uploadAvatar(
        imageBytes: ByteArray,
        fileName: String,
    ): Result<Unit> = uploadResult
}
