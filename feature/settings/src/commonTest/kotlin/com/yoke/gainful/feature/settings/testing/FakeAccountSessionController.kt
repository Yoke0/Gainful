package com.yoke.gainful.feature.settings.testing

import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.data.account.AccountDataScope
import com.yoke.gainful.data.account.AccountSessionController
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.LogoutResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeAccountSessionController(
    private val logoutAction: suspend () -> LogoutResult = {
        LogoutResult(serverRevoked = true, localDataCleared = true)
    },
) : AccountSessionController {
    override val currentScope: StateFlow<AccountDataScope?> = MutableStateFlow(null)
    var logoutCalls = 0
        private set

    override suspend fun logout(): LogoutResult {
        logoutCalls++
        return logoutAction()
    }

    override suspend fun enterAccount(
        identifier: String,
        password: String,
    ): AccountSessionResult = error("Not used in settings tests")

    override suspend fun startRegistration(
        username: String,
        email: String,
        password: String,
    ): Result<RegisterStartResponse> = error("Not used in settings tests")

    override suspend fun verifyRegistration(
        challengeId: String,
        code: String,
    ): Result<Unit> = error("Not used in settings tests")

    override suspend fun resendRegistration(challengeId: String): Result<RegisterStartResponse> =
        error("Not used in settings tests")

    override suspend fun cancelVerification(): Boolean = error("Not used in settings tests")

    override suspend fun commitVerifiedAccount(): AccountSessionResult =
        error("Not used in settings tests")

    override suspend fun endSessionWithoutClearingData(): LogoutResult =
        error("Not used in settings tests")

    override suspend fun removeAccount(accountId: String): Boolean =
        error("Not used in settings tests")
}
