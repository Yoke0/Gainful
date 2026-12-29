package com.yoke.gainful.data.account

import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.data.repository.AccountSessionAuth
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.AccountVerificationResult
import com.yoke.gainful.data.repository.LocalAccountRepository
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.datastore.ActiveSessionDataSource
import com.yoke.gainful.file.AvatarStore
import com.yoke.gainful.model.LocalAccount
import com.yoke.gainful.model.LocalAccountState
import com.yoke.gainful.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock

const val LOCAL_ACCOUNT_ID = "__local__"

/**
 * Coordinates the single active account session, the device-level account registry, and the
 * account-scoped data layer. Account switching never clears data; only [removeAccount] does.
 * When no account is signed in, the app uses a device-local scope with its own data.
 */
class AccountSessionManager
    internal constructor(
        private val auth: AccountSessionAuth,
        private val localAccounts: LocalAccountRepository,
        private val activeSession: ActiveSessionDataSource,
        private val scopeFactory: AccountDataScopeFactory,
        private val scopeProvider: AccountDataScopeProvider,
        private val avatarStore: AvatarStore? = null,
        private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    ) : AccountSessionController {
        override val currentScope: StateFlow<AccountDataScope?> = scopeProvider.current
        private val sessionMutex = Mutex()

        /** Restores the active account, or the device-local profile when no account is signed in. */
        suspend fun restore(): Boolean =
            withContext(NonCancellable) {
                sessionMutex.withLock {
                    val marker = activeSession.getActiveSession()
                    if (marker?.accountId == LOCAL_ACCOUNT_ID) {
                        setCurrentScope(LOCAL_ACCOUNT_ID)
                        return@withLock true
                    }
                    if (marker == null) {
                        auth.restoreLegacySession()
                        val accountId = auth.currentAccountId
                        if (accountId != null) {
                            val profile =
                                auth.userProfile.value
                                    ?: localAccounts.get(accountId)?.toProfileSnapshot()
                            if (profile != null) {
                                activeSession.setActive(accountId, now())
                                setCurrentScope(accountId)
                                return@withLock true
                            }
                        }
                        activateLocalMode()
                        return@withLock true
                    }
                    val local = localAccounts.get(marker.accountId)
                    if (local == null || local.state != LocalAccountState.ACTIVE) {
                        activateLocalMode()
                        return@withLock true
                    }
                    val restored = auth.restoreAccountSession(marker.accountId, local.toProfileSnapshot())
                    if (!restored) {
                        activateLocalMode()
                        return@withLock true
                    }
                    setCurrentScope(marker.accountId)
                    true
                }
            }

        /** Switches to the device-local profile when no account session is active. */
        suspend fun ensureLocalMode() =
            withContext(NonCancellable) {
                if (auth.currentAccountId != null) {
                    endSessionWithoutClearingData()
                } else {
                    sessionMutex.withLock { activateLocalMode() }
                }
            }

        override suspend fun enterAccount(
            identifier: String,
            password: String,
        ): AccountSessionResult =
            withContext(NonCancellable) {
                sessionMutex.withLock {
                    val verification = auth.verifyAccount(identifier, password)
                    if (verification is AccountVerificationResult.Failed) {
                        return@withLock AccountSessionResult.Failed(verification.failure)
                    }
                    commitAndActivateLocked()
                }
            }

        override suspend fun startRegistration(
            username: String,
            email: String,
            password: String,
        ): Result<RegisterStartResponse> = auth.startRegistration(username, email, password)

        override suspend fun verifyRegistration(
            challengeId: String,
            code: String,
        ): Result<Unit> = auth.verifyRegistration(challengeId, code)

        override suspend fun resendRegistration(challengeId: String): Result<RegisterStartResponse> =
            auth.resendRegistration(challengeId)

        override suspend fun cancelVerification(): Boolean = auth.cancelVerifiedAccount()

        /** Commits a staged verification (for example after the registration OTP step). */
        override suspend fun commitVerifiedAccount(): AccountSessionResult =
            withContext(NonCancellable) {
                sessionMutex.withLock { commitAndActivateLocked() }
            }

        override suspend fun logout(): LogoutResult =
            withContext(NonCancellable) {
                sessionMutex.withLock { logoutLocked() }
            }

        override suspend fun endSessionWithoutClearingData(): LogoutResult =
            withContext(NonCancellable) {
                sessionMutex.withLock {
                    if (auth.currentAccountId == null) {
                        activateLocalMode()
                        return@withLock LogoutResult(serverRevoked = false, localDataCleared = false)
                    }
                    auth.stopSync()
                    val result = auth.logoutSession()
                    activateLocalMode()
                    result.copy(localDataCleared = false)
                }
            }

        /**
         * Marks the account removing, clears only its data, and removes the registry entry last.
         * A failure leaves the entry hidden in the removing state for startup recovery/retry.
         */
        override suspend fun removeAccount(accountId: String): Boolean =
            withContext(NonCancellable) {
                sessionMutex.withLock {
                    if (localAccounts.get(accountId) == null) return@withLock false
                    removeAccountLocked(accountId)
                }
            }

        private suspend fun removeAccountLocked(accountId: String): Boolean {
            val currentAccountId = auth.currentAccountId ?: activeSession.getActiveSession()?.accountId
            val isCurrent = currentAccountId == accountId
            if (isCurrent) {
                logoutLocked()
            }
            localAccounts.markRemoving(accountId, now())
            val scope = scopeFactory.create(accountId)
            return try {
                if (!isCurrent) {
                    scope.dataManager.clearAccountData()
                }
                localAccounts.remove(accountId)
                avatarStore?.deleteAccount(accountId)
                true
            } catch (_: Exception) {
                false
            }
        }

        private suspend fun logoutLocked(): LogoutResult {
            val marker = activeSession.getActiveSession()
            if (marker?.accountId == LOCAL_ACCOUNT_ID && auth.currentAccountId == null) {
                return LogoutResult(serverRevoked = false, localDataCleared = false)
            }
            val accountId = auth.currentAccountId ?: marker?.accountId
            var localDataCleared = false
            if (accountId != null) {
                auth.stopSync()
                auth.advanceAccountDataGeneration()
                scopeFactory.create(accountId).dataManager.clearAccountData()
                localDataCleared = true
            }
            val result = auth.logoutSession()
            activateLocalMode()
            return result.copy(localDataCleared = localDataCleared)
        }

        private suspend fun commitAndActivateLocked(): AccountSessionResult {
            auth.stopSync()
            val result = auth.commitVerifiedAccount()
            if (result is AccountSessionResult.Success) {
                try {
                    localAccounts.touchLastUsed(result.accountId, now())
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Display ordering is best-effort; session activation must still complete.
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
