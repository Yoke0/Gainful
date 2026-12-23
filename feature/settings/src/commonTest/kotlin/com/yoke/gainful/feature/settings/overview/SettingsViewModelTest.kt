package com.yoke.gainful.feature.settings.overview

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.Failure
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
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.model.UserProfile
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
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
                vm.onExportFileSaved(true, oldRequest)
                assertEquals(newCsv, vm.uiState.value.exportCsvContent)
                assertEquals(newRequest, vm.uiState.value.exportRequestId)
                assertNull(vm.uiState.value.exportResult)
                vm.onExportFileSaved(true, newRequest)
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
                vm.onExportFileSaved(true, request)
                vm.onExportFileSaved(true, request)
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
                vm.onExportFileSaved(false, vm.uiState.value.exportRequestId)
                runCurrent()
                assertTrue(vm.uiState.value.showExportSheet)
                assertFalse(vm.uiState.value.exportInProgress)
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
                vm.onExportFileSaved(true, vm.uiState.value.exportRequestId)
                runCurrent()
                assertNotNull(vm.uiState.value.exportResult)
                assertTrue(vm.uiState.value.exportError)
                assertEquals(0L, vm.uiState.value.lastExportAt)
            }
        }

    @Test
    fun authenticatedState_mapsProfileFieldsAndProfileSync() =
        runTest {
            val failure = Failure.Transport.Network()
            val auth =
                FakeAuthRepository(
                    initialAuthState =
                        AuthState.Authenticated(
                            profile = profile,
                            profileSync = ProfileSyncState.Offline(failure),
                        ),
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                val state = vm.uiState.value
                assertTrue(state.isLoggedIn)
                assertEquals("Alice", state.userNickname)
                assertEquals("/avatars/alice.png", state.avatarUrl)
                assertEquals(ProfileSyncState.Offline(failure), state.profileSync)
                assertEquals(failure, state.profileFailure)

                auth.authStateFlow.value =
                    AuthState.Authenticated(
                        profile = profile.copy(nickname = null),
                        profileSync = ProfileSyncState.Synced,
                    )
                runCurrent()
                assertEquals("alice", vm.uiState.value.userNickname)
                assertEquals(ProfileSyncState.Synced, vm.uiState.value.profileSync)
                assertNull(vm.uiState.value.profileFailure)
            }
        }

    @Test
    fun lastSyncAtFlow_updatesDisplayTimestamp() =
        runTest {
            val lastSyncAt = MutableStateFlow(0L)
            withViewModel(lastSyncAt = lastSyncAt) { vm ->
                runCurrent()
                assertEquals(0L, vm.uiState.value.lastSyncAt)

                lastSyncAt.value = 1_700_000_000_000L
                runCurrent()
                assertEquals(1_700_000_000_000L, vm.uiState.value.lastSyncAt)
            }
        }

    @Test
    fun loggedOutAndExpired_clearProfileFieldsAndAvatarEmoji() =
        runTest {
            val auth =
                FakeAuthRepository(
                    initialAuthState =
                        AuthState.Authenticated(
                            profile = profile,
                            profileSync = ProfileSyncState.Synced,
                        ),
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                auth.avatarEmojiFlow.value = "\uD83D\uDE0E"
                runCurrent()
                assertEquals("\uD83D\uDE0E", vm.uiState.value.avatarEmoji)

                auth.authStateFlow.value = AuthState.Expired(lastUsername = "alice")
                // Production clears the profile, so the avatar emoji flow emits null.
                auth.avatarEmojiFlow.value = null
                runCurrent()
                val expired = vm.uiState.value
                assertFalse(expired.isLoggedIn)
                assertNull(expired.userNickname)
                assertNull(expired.avatarUrl)
                assertEquals(ProfileSyncState.Synced, expired.profileSync)
                assertNull(expired.avatarEmoji)

                auth.authStateFlow.value = AuthState.LoggedOut
                runCurrent()
                assertFalse(vm.uiState.value.isLoggedIn)
                assertNull(vm.uiState.value.avatarEmoji)
            }
        }

    @Test
    fun profileSyncOfflineAndError_areExposedAndRetryRefreshesProfile() =
        runTest {
            val offline = Failure.Transport.Network()
            val serverError = Failure.Http(HttpStatusCode.InternalServerError, "boom")
            val auth =
                FakeAuthRepository(
                    initialAuthState =
                        AuthState.Authenticated(
                            profile = profile,
                            profileSync = ProfileSyncState.Offline(offline),
                        ),
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                assertEquals(ProfileSyncState.Offline(offline), vm.uiState.value.profileSync)
                assertEquals(offline, vm.uiState.value.profileFailure)

                auth.authStateFlow.value =
                    AuthState.Authenticated(
                        profile = profile,
                        profileSync = ProfileSyncState.Error(serverError),
                    )
                runCurrent()
                assertEquals(ProfileSyncState.Error(serverError), vm.uiState.value.profileSync)
                assertEquals(serverError, vm.uiState.value.profileFailure)

                vm.onIntent(SettingsIntent.RetryProfile)
                runCurrent()
                assertEquals(1, auth.refreshCalls)
            }
        }

    @Test
    fun retryProfile_refreshesAndStateDrivesResult() =
        runTest {
            val offline = Failure.Transport.Network()
            val auth =
                FakeAuthRepository(
                    initialAuthState =
                        AuthState.Authenticated(
                            profile = profile,
                            profileSync = ProfileSyncState.Offline(offline),
                        ),
                    refreshProfileAction = {
                        authStateFlow.value =
                            AuthState.Authenticated(
                                profile = profile,
                                profileSync = ProfileSyncState.Synced,
                            )
                    },
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.RetryProfile)
                runCurrent()
                assertEquals(1, auth.refreshCalls)
                assertEquals(ProfileSyncState.Synced, vm.uiState.value.profileSync)
                assertNull(vm.uiState.value.profileFailure)
            }
        }

    @Test
    fun profileSyncRefreshing_blocksDuplicateRefresh() =
        runTest {
            val auth =
                FakeAuthRepository(
                    initialAuthState =
                        AuthState.Authenticated(
                            profile = profile,
                            profileSync = ProfileSyncState.Refreshing,
                        ),
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                assertEquals(ProfileSyncState.Refreshing, vm.uiState.value.profileSync)
                vm.onIntent(SettingsIntent.RetryProfile)
                runCurrent()
                assertEquals(0, auth.refreshCalls)
            }
        }

    @Test
    fun inFlightProfileRefresh_blocksDuplicateRetry() =
        runTest {
            val started = CompletableDeferred<Unit>()
            val finish = CompletableDeferred<Unit>()
            val auth =
                FakeAuthRepository(
                    initialAuthState =
                        AuthState.Authenticated(
                            profile = profile,
                            profileSync = ProfileSyncState.Offline(Failure.Transport.Network()),
                        ),
                    refreshProfileAction = {
                        started.complete(Unit)
                        finish.await()
                        authStateFlow.value =
                            AuthState.Authenticated(
                                profile = profile,
                                profileSync = ProfileSyncState.Synced,
                            )
                    },
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.RetryProfile)
                vm.onIntent(SettingsIntent.RetryProfile)
                runCurrent()
                started.await()
                assertEquals(1, auth.refreshCalls)
                finish.complete(Unit)
                runCurrent()
                assertEquals(ProfileSyncState.Synced, vm.uiState.value.profileSync)
            }
        }

    @Test
    fun retryProfileCancellation_isNotReportedAsFailure() =
        runTest {
            val offline = Failure.Transport.Network()
            var calls = 0
            val auth =
                FakeAuthRepository(
                    initialAuthState =
                        AuthState.Authenticated(
                            profile = profile,
                            profileSync = ProfileSyncState.Offline(offline),
                        ),
                    refreshProfileAction = {
                        calls++
                        if (calls == 1) throw CancellationException("cancelled")
                    },
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.RetryProfile)
                runCurrent()
                assertEquals(1, auth.refreshCalls)
                assertEquals(ProfileSyncState.Offline(offline), vm.uiState.value.profileSync)

                vm.onIntent(SettingsIntent.RetryProfile)
                runCurrent()
                assertEquals(2, auth.refreshCalls)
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

    @Test
    fun nicknameEditor_prefillsCurrentNameAndSavesTrimmedValue() =
        runTest {
            var savedNickname: String? = null
            val auth =
                FakeAuthRepository(
                    initialAuthState = AuthState.Authenticated(profile = profile),
                    updateProfileAction = { nickname ->
                        savedNickname = nickname
                        val currentState = authStateFlow.value
                        if (currentState is AuthState.Authenticated) {
                            val currentProfile = currentState.profile
                            if (currentProfile != null) {
                                authStateFlow.value =
                                    currentState.copy(profile = currentProfile.copy(nickname = nickname))
                            }
                        }
                        Result.success(Unit)
                    },
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowNicknameEditor)
                assertTrue(vm.uiState.value.showNicknameEditor)
                assertEquals("Alice", vm.uiState.value.nicknameDraft)

                vm.onIntent(SettingsIntent.SetNicknameDraft("  New Alice  "))
                vm.onIntent(SettingsIntent.SaveNickname)
                runCurrent()

                assertEquals("New Alice", savedNickname)
                assertEquals(1, auth.updateProfileCalls)
                assertFalse(vm.uiState.value.showNicknameEditor)
                assertEquals("New Alice", vm.uiState.value.userNickname)
            }
        }

    @Test
    fun nicknameEditor_rejectsEmptyAndTooLongDrafts() =
        runTest {
            val auth =
                FakeAuthRepository(
                    initialAuthState = AuthState.Authenticated(profile = profile),
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowNicknameEditor)
                vm.onIntent(SettingsIntent.SetNicknameDraft("   "))
                vm.onIntent(SettingsIntent.SaveNickname)
                assertEquals(NicknameEditError.Empty, vm.uiState.value.nicknameError)

                vm.onIntent(SettingsIntent.SetNicknameDraft("a".repeat(51)))
                vm.onIntent(SettingsIntent.SaveNickname)
                assertEquals(NicknameEditError.TooLong, vm.uiState.value.nicknameError)
                assertEquals(0, auth.updateProfileCalls)
            }
        }

    @Test
    fun nicknameEditor_keepsDialogOpenOnFailure() =
        runTest {
            val failure = Failure.Transport.Network()
            val auth =
                FakeAuthRepository(
                    initialAuthState = AuthState.Authenticated(profile = profile),
                    updateProfileAction = { Result.failure(failure) },
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowNicknameEditor)
                vm.onIntent(SettingsIntent.SetNicknameDraft("New Alice"))
                vm.onIntent(SettingsIntent.SaveNickname)
                runCurrent()

                val state = vm.uiState.value
                assertTrue(state.showNicknameEditor)
                assertFalse(state.nicknameSaving)
                assertEquals(NicknameEditError.Failed(failure), state.nicknameError)
                assertEquals("Alice", state.userNickname)
            }
        }

    @Test
    fun nicknameEditor_ignoresEditsAndDismissWhileSaving() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val auth =
                FakeAuthRepository(
                    initialAuthState = AuthState.Authenticated(profile = profile),
                    updateProfileAction = {
                        gate.await()
                        Result.success(Unit)
                    },
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowNicknameEditor)
                vm.onIntent(SettingsIntent.SetNicknameDraft("New Alice"))
                vm.onIntent(SettingsIntent.SaveNickname)
                runCurrent()
                assertTrue(vm.uiState.value.nicknameSaving)

                vm.onIntent(SettingsIntent.SetNicknameDraft("Ignored"))
                vm.onIntent(SettingsIntent.DismissNicknameEditor)
                vm.onIntent(SettingsIntent.SaveNickname)
                assertEquals("New Alice", vm.uiState.value.nicknameDraft)
                assertTrue(vm.uiState.value.showNicknameEditor)
                assertEquals(1, auth.updateProfileCalls)

                gate.complete(Unit)
                runCurrent()
                assertFalse(vm.uiState.value.showNicknameEditor)
                assertFalse(vm.uiState.value.nicknameSaving)
            }
        }

    @Test
    fun nicknameEditor_closesWhenSessionEnds() =
        runTest {
            val auth =
                FakeAuthRepository(
                    initialAuthState = AuthState.Authenticated(profile = profile),
                )
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowNicknameEditor)
                assertTrue(vm.uiState.value.showNicknameEditor)

                auth.authStateFlow.value = AuthState.Expired(lastUsername = "alice")
                runCurrent()

                assertFalse(vm.uiState.value.showNicknameEditor)
                assertFalse(vm.uiState.value.nicknameSaving)
                assertNull(vm.uiState.value.nicknameError)
            }
        }

    private suspend fun TestScope.withViewModel(
        repository: FakeSettingsRepository = FakeSettingsRepository(),
        auth: FakeAuthRepository = FakeAuthRepository(),
        accountDataChecker: FakeAccountDataChecker = FakeAccountDataChecker(),
        transactions: MutableStateFlow<List<Transaction>> = MutableStateFlow(emptyList()),
        export: suspend () -> List<TransactionWithAsset> = { listOf(item("a")) },
        lastSyncAt: MutableStateFlow<Long> = MutableStateFlow(0L),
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
                lastSyncAt = lastSyncAt,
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

    private class FakeSettingsRepository(private val failExportWrite: Boolean = false) : AppSettingsRepository {
        override val appSettings = MutableStateFlow(AppSettings())
        var exportWrites = 0

        override suspend fun setRefreshMinutes(minutes: Int) = Unit

        override suspend fun setOpenTime(hour: Int, minute: Int) = Unit

        override suspend fun setCloseTime(hour: Int, minute: Int) = Unit

        override suspend fun setGainLossColorScheme(scheme: GainLossColorScheme) = Unit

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
