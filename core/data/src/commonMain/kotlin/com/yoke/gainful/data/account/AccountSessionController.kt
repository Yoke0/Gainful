package com.yoke.gainful.data.account

import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.LogoutResult
import kotlinx.coroutines.flow.StateFlow

/**
 * Feature-facing session lifecycle entry point. [AccountSessionManager] is the only
 * implementation; feature code must not call session auth operations directly.
 */
interface AccountSessionController {
    val currentScope: StateFlow<AccountDataScope?>

    suspend fun enterAccount(
        identifier: String,
        password: String,
    ): AccountSessionResult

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

    suspend fun cancelVerification(): Boolean

    suspend fun commitVerifiedAccount(): AccountSessionResult

    suspend fun logout(): LogoutResult

    /** Ends the current session without deleting any account data. */
    suspend fun endSessionWithoutClearingData(): LogoutResult

    suspend fun removeAccount(accountId: String): Boolean
}
