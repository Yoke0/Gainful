package com.yoke.gainful.data.account

import androidx.datastore.core.DataStore
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.RegisterStartResponse
import com.yoke.gainful.data.repository.AccountSessionAuth
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.AccountVerificationResult
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.FakeAvatarStore
import com.yoke.gainful.data.repository.LocalAccountRepository
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.data.repository.OfflineLocalAccountRepository
import com.yoke.gainful.datastore.AccountDataStore
import com.yoke.gainful.datastore.AccountDataStoreFactory
import com.yoke.gainful.datastore.ActiveSessionDataSource
import com.yoke.gainful.datastore.LocalAccountsDataSource
import com.yoke.gainful.model.LocalAccountState
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccountSessionManagerTest {
    @Test
    fun enterAccountRegistersTheAccountAndSetsTheActiveMarker() =
        runTest {
            val fixture = fixture()

            val result = fixture.manager.enterAccount("alice", "password")

            assertTrue(result is AccountSessionResult.Success)
            val account = fixture.localAccounts.get("user-a")
            assertEquals("alice", account?.username)
            assertEquals(LocalAccountState.ACTIVE, account?.state)
            assertEquals(100L, account?.lastUsedAt)
            assertEquals("user-a", fixture.activeSession.getActiveSession()?.accountId)
            assertEquals("user-a", fixture.manager.currentScope.value?.accountId)
        }

    @Test
    fun commitVerifiedAccountRegistersTheAccountAndSetsTheActiveMarker() =
        runTest {
            val fixture = fixture()
            fixture.auth.verifyAccount("alice", "password")

            val result = fixture.manager.commitVerifiedAccount()

            assertTrue(result is AccountSessionResult.Success)
            val account = fixture.localAccounts.get("user-a")
            assertEquals("alice", account?.username)
            assertEquals(LocalAccountState.ACTIVE, account?.state)
            assertEquals("user-a", fixture.activeSession.getActiveSession()?.accountId)
            assertEquals("user-a", fixture.manager.currentScope.value?.accountId)
        }

    @Test
    fun logoutDeletesAccountDataButKeepsTheRegistryAndReturnsToLocalMode() =
        runTest {
            val fixture = fixture()
            fixture.manager.enterAccount("alice", "password")
            fixture.accountData("user-a").update {
                it.copy(watchlist = WatchlistProto(quote_ids = listOf("600519")))
            }

            fixture.manager.logout()

            assertEquals(LOCAL_ACCOUNT_ID, fixture.activeSession.getActiveSession()?.accountId)
            assertEquals(LOCAL_ACCOUNT_ID, fixture.manager.currentScope.value?.accountId)
            assertEquals("alice", fixture.localAccounts.get("user-a")?.username)
            assertNull(fixture.accountData("user-a").data.first().watchlist)
        }

    @Test
    fun ensureLocalModeEndsTheAccountSessionWithoutDeletingData() =
        runTest {
            val fixture = fixture()
            fixture.manager.enterAccount("alice", "password")
            fixture.accountData("user-a").update {
                it.copy(watchlist = WatchlistProto(quote_ids = listOf("600519")))
            }

            fixture.manager.ensureLocalMode()

            assertEquals(LOCAL_ACCOUNT_ID, fixture.activeSession.getActiveSession()?.accountId)
            assertEquals(LOCAL_ACCOUNT_ID, fixture.manager.currentScope.value?.accountId)
            assertEquals("alice", fixture.localAccounts.get("user-a")?.username)
            assertEquals(
                listOf("600519"),
                fixture.accountData("user-a").data.first().watchlist?.quote_ids,
            )
        }

    @Test
    fun removeAccountClearsOnlyTheTargetAccount() =
        runTest {
            val fixture = fixture()
            fixture.manager.enterAccount("alice", "password")
            fixture.localAccounts.upsert(profile("user-b", "bob"), now = 20L, touchLastUsed = false)
            fixture.accountData("user-a").update {
                it.copy(watchlist = WatchlistProto(quote_ids = listOf("a")))
            }
            fixture.accountData("user-b").update {
                it.copy(watchlist = WatchlistProto(quote_ids = listOf("b")))
            }

            val removed = fixture.manager.removeAccount("user-b")

            assertTrue(removed)
            assertNull(fixture.localAccounts.get("user-b"))
            assertNull(fixture.accountData("user-b").data.first().watchlist?.quote_ids?.takeIf { it.isNotEmpty() })
            assertEquals("user-a", fixture.activeSession.getActiveSession()?.accountId)
            assertEquals(
                listOf("a"),
                fixture.accountData("user-a").data.first().watchlist?.quote_ids,
            )
        }

    @Test
    fun removeCurrentAccountReturnsToLocalMode() =
        runTest {
            val fixture = fixture()
            fixture.manager.enterAccount("alice", "password")

            val removed = fixture.manager.removeAccount("user-a")

            assertTrue(removed)
            assertEquals(LOCAL_ACCOUNT_ID, fixture.activeSession.getActiveSession()?.accountId)
            assertEquals(LOCAL_ACCOUNT_ID, fixture.manager.currentScope.value?.accountId)
            assertNull(fixture.localAccounts.get("user-a"))
        }

    @Test
    fun restoreUsesTheStoredMarkerAndRegistry() =
        runTest {
            val fixture = fixture()
            fixture.localAccounts.upsert(profile("user-a", "alice"), now = 10L, touchLastUsed = false)
            fixture.activeSession.setActive("user-a", now = 10L)

            val restored = fixture.manager.restore()

            assertTrue(restored)
            assertEquals("user-a", fixture.manager.currentScope.value?.accountId)
            assertEquals("user-a", fixture.auth.currentAccountId)
        }

    @Test
    fun restoreWithoutAnAccountMarkerActivatesLocalMode() =
        runTest {
            val fixture = fixture()

            val restored = fixture.manager.restore()

            assertTrue(restored)
            assertEquals(LOCAL_ACCOUNT_ID, fixture.activeSession.getActiveSession()?.accountId)
            assertEquals(LOCAL_ACCOUNT_ID, fixture.manager.currentScope.value?.accountId)
            assertNull(fixture.auth.currentAccountId)
        }

    @Test
    fun accountLoginFromLocalModeKeepsLocalDataIsolated() =
        runTest {
            val fixture = fixture()
            fixture.manager.restore()
            fixture.accountData(LOCAL_ACCOUNT_ID).update {
                it.copy(watchlist = WatchlistProto(quote_ids = listOf("local")))
            }

            fixture.manager.enterAccount("alice", "password")

            assertEquals("user-a", fixture.manager.currentScope.value?.accountId)
            assertEquals(
                listOf("local"),
                fixture.accountData(LOCAL_ACCOUNT_ID).data.first().watchlist?.quote_ids,
            )
        }

    @Test
    fun removeAccountReturnsFalseWhenMissing() =
        runTest {
            val fixture = fixture()

            val removed = fixture.manager.removeAccount("missing")

            assertFalse(removed)
        }

    @Test
    fun removeAccountDeletesTheLocalAvatarCache() =
        runTest {
            val avatarStore = FakeAvatarStore()
            val fixture = fixture(avatarStore)
            fixture.manager.enterAccount("alice", "password")
            assertTrue(avatarStore.save("user-a", "/avatars/alice.png", byteArrayOf(1)))

            val removed = fixture.manager.removeAccount("user-a")

            assertTrue(removed)
            assertEquals(listOf("user-a"), avatarStore.deletedAccountIds)
            assertNull(avatarStore.savedUrl)
        }

    @Test
    fun endSessionWithoutClearingDataKeepsAccountDataAndRegistry() =
        runTest {
            val fixture = fixture()
            fixture.manager.enterAccount("alice", "password")
            fixture.accountData("user-a").update {
                it.copy(watchlist = WatchlistProto(quote_ids = listOf("600519")))
            }
            val stopsBefore = fixture.auth.stopSyncCalls

            val result = fixture.manager.endSessionWithoutClearingData()

            assertEquals(1, fixture.auth.stopSyncCalls - stopsBefore)
            assertEquals(false, result.localDataCleared)
            assertEquals(LOCAL_ACCOUNT_ID, fixture.activeSession.getActiveSession()?.accountId)
            assertEquals(LOCAL_ACCOUNT_ID, fixture.manager.currentScope.value?.accountId)
            assertEquals("alice", fixture.localAccounts.get("user-a")?.username)
            assertEquals(
                listOf("600519"),
                fixture.accountData("user-a").data.first().watchlist?.quote_ids,
            )
        }

    @Test
    fun logoutStopsSyncOnceAndClearsAccountData() =
        runTest {
            val fixture = fixture()
            fixture.manager.enterAccount("alice", "password")
            fixture.accountData("user-a").update {
                it.copy(watchlist = WatchlistProto(quote_ids = listOf("600519")))
            }
            val stopsBefore = fixture.auth.stopSyncCalls

            val result = fixture.manager.logout()

            assertEquals(1, fixture.auth.stopSyncCalls - stopsBefore)
            assertEquals(true, result.localDataCleared)
            assertEquals(LOCAL_ACCOUNT_ID, fixture.manager.currentScope.value?.accountId)
            assertEquals("alice", fixture.localAccounts.get("user-a")?.username)
            assertNull(fixture.accountData("user-a").data.first().watchlist)
        }

    private fun fixture(avatarStore: FakeAvatarStore? = null): Fixture {
        val store = TestDataStore(GainfulDataProto())
        val localAccounts = OfflineLocalAccountRepository(LocalAccountsDataSource(store))
        val activeSession = ActiveSessionDataSource(store)
        val dataStoreFactory = AccountDataStoreFactory(store)
        val scopeProvider = AccountDataScopeProvider()
        val scopeFactory =
            AccountDataScopeFactory(
                accountDataStoreFactory = dataStoreFactory,
                transactionDao = FakeTransactionDao(),
                syncQueueDao = FakeSyncQueueDao(),
                pnlCacheDao = FakePnlCacheDao(),
                transactionMigrationDao = FakeTransactionMigrationDao(),
            )
        val auth = FakeAccountSessionAuth(localAccounts)
        val manager =
            AccountSessionManager(
                auth = auth,
                localAccounts = localAccounts,
                activeSession = activeSession,
                scopeFactory = scopeFactory,
                scopeProvider = scopeProvider,
                avatarStore = avatarStore,
                now = { 100L },
            )
        return Fixture(
            manager = manager,
            auth = auth,
            localAccounts = localAccounts,
            activeSession = activeSession,
            accountData = { id -> dataStoreFactory.forAccount(id) },
        )
    }

    private fun profile(
        id: String,
        username: String,
    ) = UserProfile(id = id, username = username, email = "", createdAt = 1L)

    private class Fixture(
        val manager: AccountSessionManager,
        val auth: FakeAccountSessionAuth,
        val localAccounts: LocalAccountRepository,
        val activeSession: ActiveSessionDataSource,
        val accountData: (String) -> AccountDataStore,
    )

    private class FakeAccountSessionAuth(
        private val localAccounts: LocalAccountRepository,
    ) : AccountSessionAuth {
        private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
        private val _userProfile = MutableStateFlow<UserProfile?>(null)
        override val userProfile: StateFlow<UserProfile?> = _userProfile
        override val currentAccountId: String?
            get() = (_authState.value as? AuthState.Authenticated)?.profile?.id

        private var pending: Pair<String, String>? = null
        private val accountIds = mapOf("alice" to "user-a", "bob" to "user-b")

        override suspend fun verifyAccount(
            identifier: String,
            password: String,
        ): AccountVerificationResult {
            if (password != "password") {
                return AccountVerificationResult.Failed(
                    Failure.Transport.Unknown(IllegalStateException("Invalid credentials")),
                )
            }
            val accountId = accountIds[identifier] ?: "user-a"
            pending = accountId to identifier
            return AccountVerificationResult.Success(accountId, identifier)
        }

        override suspend fun startRegistration(
            username: String,
            email: String,
            password: String,
        ): Result<RegisterStartResponse> =
            Result.failure(IllegalStateException("Registration is not supported in this test"))

        override suspend fun verifyRegistration(
            challengeId: String,
            code: String,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun resendRegistration(challengeId: String): Result<RegisterStartResponse> =
            Result.failure(IllegalStateException("Registration is not supported in this test"))

        override suspend fun commitVerifiedAccount(): AccountSessionResult {
            val (id, username) =
                pending ?: return AccountSessionResult.Failed(
                    Failure.Transport.Unknown(IllegalStateException("No verification")),
                )
            val profile = UserProfile(id = id, username = username, email = "")
            _userProfile.value = profile
            _authState.value = AuthState.Authenticated(profile = profile)
            localAccounts.upsert(profile, now = 1L, touchLastUsed = false)
            pending = null
            return AccountSessionResult.Success(id)
        }

        override suspend fun cancelVerifiedAccount(): Boolean {
            pending = null
            return true
        }

        var stopSyncCalls = 0
            private set

        override suspend fun stopSync() {
            stopSyncCalls++
        }

        override suspend fun restoreAccountSession(
            accountId: String,
            profileSnapshot: UserProfile,
        ): Boolean {
            _userProfile.value = profileSnapshot
            _authState.value = AuthState.Authenticated(profile = profileSnapshot)
            localAccounts.upsert(profileSnapshot, now = 1L, touchLastUsed = false)
            return true
        }

        override suspend fun restoreLegacySession() = Unit

        var advanceAccountDataGenerationCalls = 0
            private set

        override suspend fun advanceAccountDataGeneration() {
            advanceAccountDataGenerationCalls++
        }

        override suspend fun logoutSession(): LogoutResult {
            _userProfile.value = null
            _authState.value = AuthState.LoggedOut
            return LogoutResult(serverRevoked = false, localDataCleared = false)
        }
    }

    private class TestDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(
            transform: suspend (GainfulDataProto) -> GainfulDataProto,
        ): GainfulDataProto {
            val updated = transform(state.value)
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }
}
