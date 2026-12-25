package com.yoke.gainful.data.account

import com.yoke.gainful.data.repository.AccountSessionAuth
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.AccountVerificationResult
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.LocalAccountRepository
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.datastore.ActiveSessionDataSource
import com.yoke.gainful.datastore.RecentAccountsDataSource
import com.yoke.gainful.model.LocalAccount
import com.yoke.gainful.model.LocalAccountState
import com.yoke.gainful.model.UserProfile
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlin.time.Clock

const val LOCAL_ACCOUNT_ID = "__local__"

/**
 * Coordinates the single active account session, the device-level account registry, and the
 * account-scoped data layer. Account switching never clears data; only [removeAccount] does.
 * When no account is signed in, the app uses a device-local scope with its own data.
 */
class AccountSessionManager(
    private val auth: AccountSessionAuth,
    private val localAccounts: LocalAccountRepository,
    private val activeSession: ActiveSessionDataSource,
    private val scopeFactory: AccountDataScopeFactory,
    private val scopeProvider: AccountDataScopeProvider,
    private val recentAccounts: RecentAccountsDataSource,
    private val legacyAuth: AuthRepository? = null,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    val currentScope: StateFlow<AccountDataScope?> = scopeProvider.current

    /** Restores the active account, or the device-local profile when no account is signed in. */
    suspend fun restore(): Boolean {
        val marker = activeSession.getActiveSession()
        if (marker?.accountId == LOCAL_ACCOUNT_ID) {
            setCurrentScope(LOCAL_ACCOUNT_ID)
            return true
        }
        if (marker == null) {
            val legacy = legacyAuth
            if (legacy != null) {
                legacy.restoreSession()
                val accountId = auth.currentAccountId
                if (accountId != null) {
                    val profile =
                        auth.userProfile.value
                            ?: localAccounts.get(accountId)?.toProfileSnapshot()
                    if (profile != null) {
                        localAccounts.upsert(profile, now(), touchLastUsed = false)
                        activeSession.setActive(accountId, now())
                        setCurrentScope(accountId)
                        return true
                    }
                }
            }
            activateLocalMode()
            return true
        }
        val local = localAccounts.get(marker.accountId)
        if (local == null || local.state != LocalAccountState.ACTIVE) {
            activateLocalMode()
            return true
        }
        val restored = auth.restoreAccountSession(marker.accountId, local.toProfileSnapshot())
        if (!restored) {
            activateLocalMode()
            return true
        }
        setCurrentScope(marker.accountId)
        return true
    }

    /** Switches to the device-local profile when no account session is active. */
    suspend fun ensureLocalMode() =
        withContext(NonCancellable) {
            if (auth.currentAccountId != null) {
                auth.stopSync()
                auth.logoutSession()
            }
            activateLocalMode()
        }

    suspend fun enterAccount(
        identifier: String,
        password: String,
    ): AccountSessionResult =
        withContext(NonCancellable) {
            val verification = auth.verifyAccount(identifier, password)
            if (verification is AccountVerificationResult.Failed) {
                return@withContext AccountSessionResult.Failed(verification.failure)
            }
            commitAndActivate()
        }

    suspend fun register(
        username: String,
        email: String,
        password: String,
    ): AccountSessionResult =
        withContext(NonCancellable) {
            val verification = auth.verifyRegistration(username, email, password)
            if (verification is AccountVerificationResult.Failed) {
                return@withContext AccountSessionResult.Failed(verification.failure)
            }
            commitAndActivate()
        }

    suspend fun switchAccount(
        identifier: String,
        password: String,
    ): AccountSessionResult = enterAccount(identifier, password)

    suspend fun cancelVerification(): Boolean = auth.cancelVerifiedAccount()

    /** Commits a staged verification (for example after the registration OTP step). */
    suspend fun commitVerifiedAccount(): AccountSessionResult = commitAndActivate()

    suspend fun logout(): LogoutResult =
        withContext(NonCancellable) {
            val marker = activeSession.getActiveSession()
            if (marker?.accountId == LOCAL_ACCOUNT_ID && auth.currentAccountId == null) {
                return@withContext LogoutResult(serverRevoked = false, localDataCleared = false)
            }
            val accountId = auth.currentAccountId ?: marker?.accountId
            if (accountId != null) {
                auth.stopSync()
                scopeFactory.create(accountId).dataManager.clearAccountData()
            }
            val result = auth.logoutSession()
            activateLocalMode()
            result
        }

    /**
     * Marks the account removing, clears only its data, and removes the registry entry last.
     * A failure leaves the entry hidden in the removing state for startup recovery/retry.
     */
    suspend fun removeAccount(
        accountId: String,
        password: String,
    ): Boolean =
        withContext(NonCancellable) {
            val account = localAccounts.get(accountId) ?: return@withContext false
            val verification = auth.verifyAccount(account.username, password)
            if (
                verification !is AccountVerificationResult.Success ||
                verification.accountId != accountId
            ) {
                auth.cancelVerifiedAccount()
                return@withContext false
            }
            auth.cancelVerifiedAccount()
            removeAccountInternal(accountId)
        }

    private suspend fun removeAccountInternal(accountId: String): Boolean {
        val currentAccountId = auth.currentAccountId ?: activeSession.getActiveSession()?.accountId
        if (currentAccountId == accountId) {
            logout()
        }
        localAccounts.markRemoving(accountId, now())
        val scope = scopeFactory.create(accountId)
        return try {
            scope.dataManager.clearAccountData()
            localAccounts.remove(accountId)
            recentAccounts.removeByUserId(accountId)
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun commitAndActivate(): AccountSessionResult {
        val result = auth.commitVerifiedAccount()
        if (result is AccountSessionResult.Success) {
            val profile = auth.userProfile.value
            if (profile != null) {
                localAccounts.upsert(profile, now())
            } else {
                localAccounts.get(result.accountId)?.let { local ->
                    localAccounts.upsert(local.toProfileSnapshot(), now())
                }
            }
            activeSession.setActive(result.accountId, now())
            setCurrentScope(result.accountId)
        } else {
            val currentAccountId = auth.currentAccountId
            if (currentAccountId != null) {
                activeSession.setActive(currentAccountId, now())
                setCurrentScope(currentAccountId)
            } else {
                activateLocalMode()
            }
        }
        return result
    }

    private suspend fun activateLocalMode() {
        activeSession.setActive(LOCAL_ACCOUNT_ID, now())
        setCurrentScope(LOCAL_ACCOUNT_ID)
    }

    private fun setCurrentScope(accountId: String) {
        scopeProvider.set(scopeFactory.create(accountId))
    }
}

private fun LocalAccount.toProfileSnapshot(): UserProfile =
    UserProfile(
        id = id,
        username = username,
        email = "",
        nickname = nickname,
        avatarUrl = avatarUrl,
        createdAt = createdAt,
    )
