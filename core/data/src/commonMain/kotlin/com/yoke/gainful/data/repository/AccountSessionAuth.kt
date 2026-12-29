package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.RegisterStartResponse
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
 * Internal session gateway used by the account session manager. It never inspects or clears
 * account data and it stages the target session before the current one is committed.
 */
internal interface AccountSessionAuth {
    val userProfile: StateFlow<UserProfile?>

    val currentAccountId: String?

    /** Stops and joins account-scoped sync before a switch/logout changes the active account. */
    suspend fun stopSync()

    suspend fun verifyAccount(
        identifier: String,
        password: String,
    ): AccountVerificationResult

    suspend fun startRegistration(
        username: String,
        email: String,
        password: String,
    ): Result<RegisterStartResponse>

    suspend fun verifyRegistration(
        challengeId: String,
        code: String,
    ): Result<Unit>

    suspend fun resendRegistration(challengeId: String): Result<RegisterStartResponse>

    suspend fun commitVerifiedAccount(): AccountSessionResult

    suspend fun cancelVerifiedAccount(): Boolean

    suspend fun restoreAccountSession(
        accountId: String,
        profileSnapshot: UserProfile,
    ): Boolean

    suspend fun restoreLegacySession()

    suspend fun logoutSession(): LogoutResult

    suspend fun advanceAccountDataGeneration()
}
