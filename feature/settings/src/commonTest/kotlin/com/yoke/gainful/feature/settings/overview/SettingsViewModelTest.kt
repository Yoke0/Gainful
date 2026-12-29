package com.yoke.gainful.feature.settings.overview

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.account.AccountDataChecker
import com.yoke.gainful.data.account.AccountDataSnapshot
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthNoticeMessage
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.data.repository.ProfileSyncState
import com.yoke.gainful.domain.usecase.transaction.TransactionWithAsset
import com.yoke.gainful.feature.settings.model.CsvConfig
import com.yoke.gainful.feature.settings.testing.FakeAuthRepository
import com.yoke.gainful.file.CsvSaveResult
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.sync.SyncStatusSnapshot
import com.yoke.gainful.sync.SyncStatusSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val config =
        CsvConfig(
            headers = listOf("Date", "Code", "Name", "Type", "Quantity", "Price", "Amount"),
            typeValues = listOf("Buy", "Sell", "Dividend"),
        )

    private val profile =
        UserProfile(
            id = "user-1",
            username = "alice",
            email = "alice@example.com",
            nickname = "Alice",
            avatarUrl = "/avatars/alice.png",
        )

    @Test
    fun dismiss_dropsLateGenerationEvenWhenQueryIgnoresCancellation() =
        runTest {
            val result = CompletableDeferred<List<TransactionWithAsset>>()
            withViewModel(export = { withContext(NonCancellable) { result.await() } }) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowExportSheet)
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                runCurrent()
                vm.onIntent(SettingsIntent.DismissExportSheet)
                result.complete(listOf(item("old")))
                runCurrent()
                assertFalse(vm.uiState.value.showExportSheet)
                assertFalse(vm.uiState.value.exportInProgress)
                assertNull(vm.uiState.value.exportCsvContent)
                assertFalse(vm.uiState.value.exportError)
            }
        }

    @Test
    fun sync_status_updates_and_retry_runs() =
        runTest {
            val status = MutableStateFlow(SyncStatusSnapshot(pendingUploads = 2, failedUploads = 1))
            val source =
                object : SyncStatusSource {
                    override fun observe(): Flow<SyncStatusSnapshot> = status
                }
            var retries = 0
            withViewModel(
                syncStatusSource = source,
                retrySync = { retries++ },
            ) { vm ->
                runCurrent()
                assertEquals(2, vm.uiState.value.syncStatus.pendingUploads)
                assertEquals(1, vm.uiState.value.syncStatus.failedUploads)

                vm.onIntent(SettingsIntent.ShowSyncStatusSheet(true))
                assertTrue(vm.uiState.value.showSyncStatusSheet)

                vm.onIntent(SettingsIntent.RetrySync)
                assertEquals(1, retries)

                vm.onIntent(SettingsIntent.ShowSyncStatusSheet(false))
                assertFalse(vm.uiState.value.showSyncStatusSheet)
            }
        }

    @Test
    fun reopenedSheet_ignoresOldQueryAndCallback() =
        runTest {
            val oldResult = CompletableDeferred<List<TransactionWithAsset>>()
            var calls = 0
            withViewModel(export = {
                calls++
                if (calls == 1) withContext(NonCancellable) { oldResult.await() } else listOf(item("new"))
            }) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowExportSheet)
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                val oldRequest = vm.uiState.value.exportRequestId
                runCurrent()
                vm.onIntent(SettingsIntent.DismissExportSheet)
                vm.onIntent(SettingsIntent.ShowExportSheet)
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                runCurrent()
                val newRequest = vm.uiState.value.exportRequestId
                val newCsv = vm.uiState.value.exportCsvContent
                assertNotNull(newCsv)
                assertTrue(newCsv.contains("new"))
                oldResult.complete(listOf(item("old")))
                runCurrent()
                vm.onExportFileSaved(CsvSaveResult.Saved, oldRequest)
                assertEquals(newCsv, vm.uiState.value.exportCsvContent)
                assertEquals(newRequest, vm.uiState.value.exportRequestId)
                assertNull(vm.uiState.value.exportResult)
                vm.onExportFileSaved(CsvSaveResult.Saved, newRequest)
                assertNotNull(vm.uiState.value.exportResult)
            }
        }

    @Test
    fun successfulSave_usesExportSnapshotAndPersistsOnlyOnce() =
        runTest {
            val repository = FakeSettingsRepository()
            val transactions = MutableStateFlow(listOf(item("a").transaction))
            withViewModel(repository = repository, transactions = transactions, export = { listOf(item("a")) }) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowExportSheet)
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                runCurrent()
                val request = vm.uiState.value.exportRequestId
                assertFalse(vm.uiState.value.showExportSheet)
                assertTrue(vm.uiState.value.exportInProgress)
                assertNotNull(vm.uiState.value.exportCsvContent)
                // An unrelated state update while the native picker is open must not change its payload.
                vm.onIntent(SettingsIntent.ShowExportSheet)
                assertEquals(request, vm.uiState.value.exportRequestId)
                transactions.value = listOf(item("a").transaction, item("b").transaction)
                runCurrent()
                vm.onExportFileSaved(CsvSaveResult.Saved, request)
                vm.onExportFileSaved(CsvSaveResult.Saved, request)
                runCurrent()
                assertEquals(1, vm.uiState.value.exportResult?.recordCount)
                assertEquals(2, vm.uiState.value.transactionCount)
                assertTrue(vm.uiState.value.showExportSheet)
                assertFalse(vm.uiState.value.exportInProgress)
                assertEquals(1, repository.exportWrites)
                assertTrue(vm.uiState.value.lastExportAt > 0)
            }
        }

    @Test
    fun cancelledNativeSave_reopensConfirmationWithoutTimestamp() =
        runTest {
            val repository = FakeSettingsRepository()
            withViewModel(repository = repository) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowExportSheet)
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                runCurrent()
                vm.onExportFileSaved(CsvSaveResult.Cancelled, vm.uiState.value.exportRequestId)
                runCurrent()
                assertTrue(vm.uiState.value.showExportSheet)
                assertFalse(vm.uiState.value.exportInProgress)
                assertFalse(vm.uiState.value.exportError)
                assertNull(vm.uiState.value.exportResult)
                assertNull(vm.uiState.value.exportCsvContent)
                assertEquals(0, repository.exportWrites)
            }
        }

    @Test
    fun failedNativeSave_reopensConfirmationWithError() =
        runTest {
            val repository = FakeSettingsRepository()
            withViewModel(repository = repository) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowExportSheet)
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                runCurrent()
                vm.onExportFileSaved(CsvSaveResult.Failed, vm.uiState.value.exportRequestId)
                runCurrent()
                assertTrue(vm.uiState.value.showExportSheet)
                assertFalse(vm.uiState.value.exportInProgress)
                assertTrue(vm.uiState.value.exportError)
                assertNull(vm.uiState.value.exportResult)
                assertNull(vm.uiState.value.exportCsvContent)
                assertEquals(0, repository.exportWrites)
            }
        }

    @Test
    fun exportFailure_isVisibleAndCanBeRetried() =
        runTest {
            var calls = 0
            withViewModel(export = {
                calls++
                if (calls == 1) error("query failed") else listOf(item("a"))
            }) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowExportSheet)
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                runCurrent()
                assertTrue(vm.uiState.value.exportError)
                assertTrue(vm.uiState.value.showExportSheet)
                assertFalse(vm.uiState.value.exportInProgress)
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                runCurrent()
                assertFalse(vm.uiState.value.exportError)
                assertNotNull(vm.uiState.value.exportCsvContent)
            }
        }

    @Test
    fun cancelledGeneration_isNotAnExportFailure() =
        runTest {
            withViewModel(export = { throw CancellationException("cancelled") }) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowExportSheet)
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                runCurrent()
                assertFalse(vm.uiState.value.exportError)
                assertFalse(vm.uiState.value.exportInProgress)
                assertNull(vm.uiState.value.exportCsvContent)
            }
        }

    @Test
    fun timestampWriteFailure_keepsSavedResultWithoutCrashing() =
        runTest {
            val repository = FakeSettingsRepository(failExportWrite = true)
            withViewModel(repository = repository) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowExportSheet)
                vm.onIntent(SettingsIntent.ConfirmExport(config))
                runCurrent()
                vm.onExportFileSaved(CsvSaveResult.Saved, vm.uiState.value.exportRequestId)
                runCurrent()
                assertNotNull(vm.uiState.value.exportResult)
                assertTrue(vm.uiState.value.exportError)
                assertEquals(0L, vm.uiState.value.lastExportAt)
            }
        }

    @Test
    fun settingsValues_flowIntoUiStateAndIntentsPersistToRepository() =
        runTest {
            val repository =
                FakeSettingsRepository(
                    initialSettings =
                        AppSettings(
                            refreshMinutes = 7,
                            openHour = 8,
                            openMinute = 5,
                            closeHour = 16,
                            closeMinute = 20,
                            gainLossColorScheme = GainLossColorScheme.GREEN_UP,
                        ),
                )
            withViewModel(repository = repository) { vm ->
                runCurrent()
                assertEquals(7, vm.uiState.value.refreshMinutes)
                assertEquals("08:05", vm.uiState.value.openTimeDisplay)
                assertEquals("16:20", vm.uiState.value.closeTimeDisplay)
                assertEquals(GainLossColorScheme.GREEN_UP, vm.uiState.value.gainLossColorScheme)

                vm.onIntent(SettingsIntent.SetRefreshMinutes(15))
                vm.onIntent(SettingsIntent.SetOpenTime(9, 45))
                vm.onIntent(SettingsIntent.SetCloseTime(14, 30))
                vm.onIntent(SettingsIntent.SetGainLossColorScheme(GainLossColorScheme.RED_UP))
                runCurrent()

                assertEquals(15, repository.appSettings.value.refreshMinutes)
                assertEquals(9, repository.appSettings.value.openHour)
                assertEquals(45, repository.appSettings.value.openMinute)
                assertEquals(14, repository.appSettings.value.closeHour)
                assertEquals(30, repository.appSettings.value.closeMinute)
                assertEquals(GainLossColorScheme.RED_UP, repository.appSettings.value.gainLossColorScheme)
                assertEquals(15, vm.uiState.value.refreshMinutes)
                assertEquals("09:45", vm.uiState.value.openTimeDisplay)
                assertEquals("14:30", vm.uiState.value.closeTimeDisplay)
                assertEquals(GainLossColorScheme.RED_UP, vm.uiState.value.gainLossColorScheme)
            }
        }

    @Test
    fun authenticatedState_mapsAccountEntryState() =
        runTest {
            val auth =
                FakeAuthRepository(
                    initialAuthState = AuthState.Authenticated(profile = profile),
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                val state = vm.uiState.value
                assertTrue(state.isLoggedIn)
                assertEquals("Alice", state.userNickname)
                assertEquals("/avatars/alice.png", state.avatarUrl)
                assertFalse(state.isOffline)

                auth.authStateFlow.value =
                    AuthState.Authenticated(profile = profile.copy(nickname = null))
                runCurrent()
                assertTrue(vm.uiState.value.isLoggedIn)
                assertEquals("alice", vm.uiState.value.userNickname)

                auth.authStateFlow.value =
                    AuthState.Authenticated(profile = profile.copy(nickname = "   "))
                runCurrent()
                assertTrue(vm.uiState.value.isLoggedIn)
                assertEquals("alice", vm.uiState.value.userNickname)

                auth.authStateFlow.value = AuthState.Authenticated(profile = null)
                runCurrent()
                assertTrue(vm.uiState.value.isLoggedIn)
                assertNull(vm.uiState.value.userNickname)
            }
        }

    @Test
    fun authenticatedState_marksOfflineFromProfileSync() =
        runTest {
            val auth =
                FakeAuthRepository(
                    initialAuthState =
                        AuthState.Authenticated(
                            profile = profile,
                            profileSync = ProfileSyncState.Offline(Failure.Transport.Network()),
                        ),
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                assertTrue(vm.uiState.value.isOffline)

                auth.authStateFlow.value =
                    AuthState.Authenticated(profile = profile, profileSync = ProfileSyncState.Synced)
                runCurrent()
                assertFalse(vm.uiState.value.isOffline)
            }
        }

    @Test
    fun loggedOutAndExpired_clearAccountEntryState() =
        runTest {
            val auth =
                FakeAuthRepository(
                    initialAuthState = AuthState.Authenticated(profile = profile),
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                assertTrue(vm.uiState.value.isLoggedIn)
                assertEquals("Alice", vm.uiState.value.userNickname)

                auth.authStateFlow.value = AuthState.Expired(lastUsername = "alice")
                runCurrent()
                assertFalse(vm.uiState.value.isLoggedIn)
                assertNull(vm.uiState.value.userNickname)

                auth.authStateFlow.value = AuthState.Authenticated(profile = profile)
                runCurrent()
                assertTrue(vm.uiState.value.isLoggedIn)
                assertEquals("Alice", vm.uiState.value.userNickname)

                auth.authStateFlow.value = AuthState.LoggedOut
                runCurrent()
                assertFalse(vm.uiState.value.isLoggedIn)
                assertNull(vm.uiState.value.userNickname)
            }
        }

    @Test
    fun showLogoutConfirm_loadsPendingSyncCount() =
        runTest {
            val checker = FakeAccountDataChecker(data = AccountDataSnapshot(pendingSyncCount = 3))
            withViewModel(accountDataChecker = checker) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                runCurrent()
                assertTrue(vm.uiState.value.showLogoutConfirm)
                assertEquals(3, vm.uiState.value.pendingSyncCount)
                assertEquals(1, checker.snapshotCalls)
            }
        }

    @Test
    fun showLogoutConfirm_marksPendingSyncUnknownWhenSnapshotFails() =
        runTest {
            val checker = FakeAccountDataChecker(error = IllegalStateException("snapshot failed"))
            withViewModel(accountDataChecker = checker) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                runCurrent()
                assertTrue(vm.uiState.value.showLogoutConfirm)
                assertEquals(0, vm.uiState.value.pendingSyncCount)
                assertTrue(vm.uiState.value.pendingSyncUnknown)
                assertEquals(1, checker.snapshotCalls)
            }
        }

    @Test
    fun showLogoutConfirm_ignoresDuplicateRequestsWhileLoadingSnapshot() =
        runTest {
            val snapshot = CompletableDeferred<AccountDataSnapshot>()
            val checker = FakeAccountDataChecker(snapshotAction = { snapshot.await() })
            withViewModel(accountDataChecker = checker) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                runCurrent()
                assertEquals(1, checker.snapshotCalls)
                assertFalse(vm.uiState.value.showLogoutConfirm)
                snapshot.complete(AccountDataSnapshot(pendingSyncCount = 2))
                runCurrent()
                assertTrue(vm.uiState.value.showLogoutConfirm)
                assertEquals(2, vm.uiState.value.pendingSyncCount)
            }
        }

    @Test
    fun logout_disablesDuplicateRequestsUntilComplete() =
        runTest {
            val completed = CompletableDeferred<Unit>()
            val auth =
                FakeAuthRepository(
                    logoutAction = {
                        completed.await()
                        LogoutResult(serverRevoked = true, localDataCleared = false)
                    },
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                runCurrent()
                vm.onIntent(SettingsIntent.Logout(clearLocalData = false))
                vm.onIntent(SettingsIntent.Logout(clearLocalData = false))
                runCurrent()
                assertEquals(1, auth.logoutCalls)
                assertTrue(vm.uiState.value.logoutInProgress)
                completed.complete(Unit)
                runCurrent()
                assertFalse(vm.uiState.value.logoutInProgress)
                assertFalse(vm.uiState.value.showLogoutConfirm)
                assertFalse(vm.uiState.value.logoutError)
            }
        }

    @Test
    fun logout_signOutOnly_callsRepositoryWithFalseAndCloses() =
        runTest {
            val auth = FakeAuthRepository()
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                runCurrent()
                vm.onIntent(SettingsIntent.Logout(clearLocalData = false))
                runCurrent()
                assertEquals(listOf(false), auth.logoutClearLocalDataArgs)
                assertFalse(vm.uiState.value.showLogoutConfirm)
                assertFalse(vm.uiState.value.logoutInProgress)
                assertFalse(vm.uiState.value.logoutError)
                assertEquals(0, vm.uiState.value.pendingSyncCount)
            }
        }

    @Test
    fun logout_clearAccountData_callsRepositoryWithTrueAndCloses() =
        runTest {
            val auth = FakeAuthRepository()
            val checker = FakeAccountDataChecker(data = AccountDataSnapshot(pendingSyncCount = 2))
            withViewModel(auth = auth, accountDataChecker = checker) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                runCurrent()
                assertEquals(2, vm.uiState.value.pendingSyncCount)
                vm.onIntent(SettingsIntent.Logout(clearLocalData = true))
                runCurrent()
                assertEquals(listOf(true), auth.logoutClearLocalDataArgs)
                assertFalse(vm.uiState.value.showLogoutConfirm)
                assertFalse(vm.uiState.value.logoutInProgress)
                assertEquals(0, vm.uiState.value.pendingSyncCount)
            }
        }

    @Test
    fun logoutFailure_keepsConfirmationAndAllowsRetry() =
        runTest {
            var calls = 0
            val auth =
                FakeAuthRepository(
                    logoutAction = { clearLocalData ->
                        calls++
                        if (calls == 1) error("logout failed")
                        LogoutResult(serverRevoked = true, localDataCleared = clearLocalData)
                    },
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                runCurrent()
                vm.onIntent(SettingsIntent.Logout(clearLocalData = false))
                runCurrent()
                assertTrue(vm.uiState.value.logoutError)
                assertTrue(vm.uiState.value.showLogoutConfirm)
                assertFalse(vm.uiState.value.logoutInProgress)
                vm.onIntent(SettingsIntent.Logout(clearLocalData = false))
                runCurrent()
                assertEquals(2, calls)
                assertFalse(vm.uiState.value.logoutError)
                assertFalse(vm.uiState.value.showLogoutConfirm)
            }
        }

    @Test
    fun dismissLogoutConfirm_doesNotLogout() =
        runTest {
            val auth = FakeAuthRepository()
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                runCurrent()
                assertTrue(vm.uiState.value.showLogoutConfirm)
                vm.onIntent(SettingsIntent.DismissLogoutConfirm)
                runCurrent()
                assertFalse(vm.uiState.value.showLogoutConfirm)
                assertEquals(0, auth.logoutCalls)
                assertTrue(auth.logoutClearLocalDataArgs.isEmpty())
            }
        }

    @Test
    fun dismissDuringLogout_isIgnoredAndFailureStaysVisible() =
        runTest {
            val completed = CompletableDeferred<Unit>()
            val auth =
                FakeAuthRepository(
                    logoutAction = {
                        completed.await()
                        error("logout failed")
                    },
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                runCurrent()
                vm.onIntent(SettingsIntent.Logout(clearLocalData = false))
                runCurrent()
                assertTrue(vm.uiState.value.logoutInProgress)
                vm.onIntent(SettingsIntent.DismissLogoutConfirm)
                runCurrent()
                assertTrue(vm.uiState.value.showLogoutConfirm)
                completed.complete(Unit)
                runCurrent()
                assertFalse(vm.uiState.value.logoutInProgress)
                assertTrue(vm.uiState.value.logoutError)
                assertTrue(vm.uiState.value.showLogoutConfirm)
                vm.onIntent(SettingsIntent.DismissLogoutConfirm)
                runCurrent()
                assertFalse(vm.uiState.value.showLogoutConfirm)
            }
        }

    @Test
    fun serverRevocationFailure_closesSheetAndLeavesNoticeToRepository() =
        runTest {
            val notice = AuthNotice(id = 1L, messages = listOf(AuthNoticeMessage.SERVER_SESSION_MAY_REMAIN))
            val auth =
                FakeAuthRepository(
                    logoutAction = { clearLocalData ->
                        noticeFlow.value = notice
                        LogoutResult(serverRevoked = false, localDataCleared = clearLocalData)
                    },
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                runCurrent()
                vm.onIntent(SettingsIntent.Logout(clearLocalData = false))
                runCurrent()
                assertFalse(vm.uiState.value.showLogoutConfirm)
                assertFalse(vm.uiState.value.logoutError)
                assertEquals(listOf(false), auth.logoutClearLocalDataArgs)
                assertEquals(notice, auth.notice.value)
            }
        }

    private suspend fun TestScope.withViewModel(
        repository: FakeSettingsRepository = FakeSettingsRepository(),
        auth: FakeAuthRepository = FakeAuthRepository(),
        accountDataChecker: FakeAccountDataChecker = FakeAccountDataChecker(),
        transactions: MutableStateFlow<List<Transaction>> = MutableStateFlow(emptyList()),
        export: suspend () -> List<TransactionWithAsset> = { listOf(item("a")) },
        syncStatusSource: SyncStatusSource? = null,
        retrySync: () -> Unit = {},
        block: suspend TestScope.(SettingsViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm =
            SettingsViewModel(
                repository = repository,
                authRepository = auth,
                accountDataSnapshot = { accountDataChecker.snapshot() },
                getTransactionsWithAssets = export,
                getTransactions = { transactions },
                syncStatusSource = syncStatusSource,
                retrySync = retrySync,
            )
        try {
            block(vm)
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private fun item(id: String) =
        TransactionWithAsset(
            transaction =
                Transaction(
                    id = id,
                    assetId = id,
                    type = TransactionType.BUY,
                    quantity = 10.0,
                    price = 10.0,
                    amount = 100.0,
                    tradeDate = 0L,
                    timestamp = 0L,
                ),
            code = id,
            name = id,
            pinYin = id,
        )

    private class FakeSettingsRepository(
        initialSettings: AppSettings = AppSettings(),
        private val failExportWrite: Boolean = false,
    ) : AppSettingsRepository {
        override val appSettings = MutableStateFlow(initialSettings)
        var exportWrites = 0

        override suspend fun setRefreshMinutes(minutes: Int) {
            appSettings.value = appSettings.value.copy(refreshMinutes = minutes)
        }

        override suspend fun setOpenTime(hour: Int, minute: Int) {
            appSettings.value = appSettings.value.copy(openHour = hour, openMinute = minute)
        }

        override suspend fun setCloseTime(hour: Int, minute: Int) {
            appSettings.value = appSettings.value.copy(closeHour = hour, closeMinute = minute)
        }

        override suspend fun setGainLossColorScheme(scheme: GainLossColorScheme) {
            appSettings.value = appSettings.value.copy(gainLossColorScheme = scheme)
        }

        override suspend fun setLastExportAt(epochMillis: Long) {
            exportWrites++
            if (failExportWrite) error("storage unavailable")
            appSettings.value = appSettings.value.copy(lastExportAt = epochMillis)
        }
    }

    private class FakeAccountDataChecker(
        var data: AccountDataSnapshot = AccountDataSnapshot(),
        var error: Throwable? = null,
        var snapshotAction: (suspend () -> AccountDataSnapshot)? = null,
    ) : AccountDataChecker {
        var snapshotCalls = 0
            private set

        override suspend fun snapshot(): AccountDataSnapshot {
            snapshotCalls++
            snapshotAction?.let { return it() }
            error?.let { throw it }
            return data
        }
    }
}
