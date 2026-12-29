package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.model.UserProfile
import kotlinx.coroutines.flow.StateFlow

sealed interface AccountVerificationResult {
    data class Success(
        val accountId: String,
        val username: String,
    ) : AccountVerificationResult

    data class Failed(val failure: Failure) : AccountVerificationResult
}

sealed interface AccountSessionResult {
    data class Success(val accountId: String) : AccountSessionResult

    data object SessionExpired : AccountSessionResult

    data class Failed(val failure: Failure) : AccountSessionResult
}

/**
 * Account-aware auth operations used by [com.yoke.gainful.data.account.AccountSessionManager].
 *
 * The legacy [AuthRepository] methods remain until the old entry points are removed. New code
 * must use these methods: they never inspect or clear local account data and they stage the target
 * session before the current one is committed.
 */
interface AccountSessionAuth {
    val authState: StateFlow<AuthState>

    val userProfile: StateFlow<UserProfile?>

    val isSessionRestored: Boolean

    val currentAccountId: String?

    /** Stops and joins account-scoped sync before a switch/logout changes the active account. */
    suspend fun stopSync()

    suspend fun verifyAccount(
        identifier: String,
        password: String,
    ): AccountVerificationResult

    suspend fun verifyRegistration(
        username: String,
        email: String,
        password: String,
    ): AccountVerificationResult

    suspend fun commitVerifiedAccount(): AccountSessionResult

    suspend fun cancelVerifiedAccount(): Boolean

    suspend fun restoreAccountSession(
        accountId: String,
        profileSnapshot: UserProfile,
    ): Boolean

    suspend fun logoutSession(): LogoutResult
}
