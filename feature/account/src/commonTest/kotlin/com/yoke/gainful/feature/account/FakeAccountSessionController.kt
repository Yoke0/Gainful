package com.yoke.gainful.feature.account

import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.data.account.AccountDataScope
import com.yoke.gainful.data.account.AccountSessionController
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.LocalAccountRepository
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.model.LocalAccount
import com.yoke.gainful.model.UserProfile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeAccountSessionController : AccountSessionController {
    override val currentScope: StateFlow<AccountDataScope?> = MutableStateFlow(null)

    var enterAccountResult: AccountSessionResult = AccountSessionResult.Success("user-1")
    var enterAccountGate: CompletableDeferred<Unit>? = null
    var enterAccountCalls = 0
        private set
    var lastEnterIdentifier: String? = null
        private set
    var lastEnterPassword: String? = null
        private set

    var startRegistrationResult: Result<RegisterStartResponse> =
        Result.success(
            RegisterStartResponse(
                challengeId = "challenge-1",
                maskedEmail = "t••••@test.com",
                expiresAt = 1_700_000_600_000L,
                resendAfterSeconds = 0,
            ),
        )
    var startRegistrationCalls = 0
        private set
    var verifyRegistrationResult: Result<Unit> = Result.success(Unit)
    var verifyRegistrationCalls = 0
        private set
    var resendRegistrationResult: Result<RegisterStartResponse> = startRegistrationResult
    var resendRegistrationCalls = 0
        private set
    var cancelVerificationResult: Boolean = true
    var cancelVerificationCalls = 0
        private set
    var commitVerifiedAccountResult: AccountSessionResult = AccountSessionResult.Success("user-1")
    var commitVerifiedAccountCalls = 0
        private set
    var logoutResult: LogoutResult = LogoutResult(serverRevoked = true, localDataCleared = true)
    var logoutCalls = 0
        private set
    var endSessionResult: LogoutResult = LogoutResult(serverRevoked = true, localDataCleared = false)
    var endSessionCalls = 0
        private set
    var removeAccountResult: Boolean = true
    var removeAccountCalls = 0
        private set
    var lastRemovedAccountId: String? = null
        private set

    override suspend fun enterAccount(
        identifier: String,
        password: String,
    ): AccountSessionResult {
        enterAccountCalls++
        lastEnterIdentifier = identifier
        lastEnterPassword = password
        enterAccountGate?.await()
        return enterAccountResult
    }

    override suspend fun startRegistration(
        username: String,
        email: String,
        password: String,
    ): Result<RegisterStartResponse> {
        startRegistrationCalls++
        return startRegistrationResult
    }

    override suspend fun verifyRegistration(
        challengeId: String,
        code: String,
    ): Result<Unit> {
        verifyRegistrationCalls++
        return verifyRegistrationResult
    }

    override suspend fun resendRegistration(challengeId: String): Result<RegisterStartResponse> {
        resendRegistrationCalls++
        return resendRegistrationResult
    }

    override suspend fun cancelVerification(): Boolean {
        cancelVerificationCalls++
        return cancelVerificationResult
    }

    override suspend fun commitVerifiedAccount(): AccountSessionResult {
        commitVerifiedAccountCalls++
        return commitVerifiedAccountResult
    }

    override suspend fun logout(): LogoutResult {
        logoutCalls++
        return logoutResult
    }

    override suspend fun endSessionWithoutClearingData(): LogoutResult {
        endSessionCalls++
        return endSessionResult
    }

    override suspend fun removeAccount(accountId: String): Boolean {
        removeAccountCalls++
        lastRemovedAccountId = accountId
        return removeAccountResult
    }
}

internal class FakeLocalAccountRepository(
    initial: List<LocalAccount> = emptyList(),
) : LocalAccountRepository {
    val accountsState = MutableStateFlow(initial)
    override val accounts: Flow<List<LocalAccount>> = accountsState
    override val allAccounts: Flow<List<LocalAccount>> = accountsState
    var upsertCalls = 0
        private set

    override suspend fun get(accountId: String): LocalAccount? =
        accountsState.value.firstOrNull { it.id == accountId }

    override suspend fun upsert(
        profile: UserProfile,
        now: Long,
        touchLastUsed: Boolean,
    ) {
        upsertCalls++
    }

    override suspend fun updateDisplay(profile: UserProfile) = Unit

    override suspend fun touchLastUsed(
        accountId: String,
        now: Long,
    ) = Unit

    override suspend fun markRemoving(
        accountId: String,
        now: Long,
    ) = Unit

    override suspend fun remove(accountId: String) {
        accountsState.value = accountsState.value.filterNot { it.id == accountId }
    }
}
