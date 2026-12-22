package com.yoke.gainful.feature.settings.overview

import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.Failure
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.domain.usecase.transaction.TransactionWithAsset
import com.yoke.gainful.feature.settings.model.CsvConfig
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserState
import com.yoke.gainful.network.exception.RefreshProfileResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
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
    fun logout_disablesDuplicateRequestsUntilComplete() =
        runTest {
            val completed = CompletableDeferred<Unit>()
            val auth = FakeAuthRepository(logoutAction = { completed.await() })
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                vm.onIntent(SettingsIntent.Logout)
                vm.onIntent(SettingsIntent.Logout)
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
    fun logoutFailure_keepsConfirmationAndAllowsRetry() =
        runTest {
            var calls = 0
            val auth = FakeAuthRepository(logoutAction = { if (++calls == 1) error("logout failed") })
            withViewModel(auth = auth) { vm ->
                runCurrent()
                vm.onIntent(SettingsIntent.ShowLogoutConfirm)
                vm.onIntent(SettingsIntent.Logout)
                runCurrent()
                assertTrue(vm.uiState.value.logoutError)
                assertTrue(vm.uiState.value.showLogoutConfirm)
                assertFalse(vm.uiState.value.logoutInProgress)
                vm.onIntent(SettingsIntent.Logout)
                runCurrent()
                assertEquals(2, calls)
                assertFalse(vm.uiState.value.logoutError)
                assertFalse(vm.uiState.value.showLogoutConfirm)
            }
        }

    @Test
    fun `profile refresh failure is exposed and can be retried`() =
        runTest {
            val auth = FakeAuthRepository(loggedIn = true)
            auth.refreshResult = RefreshProfileResult.Error(Failure.Transport.Network())
            withViewModel(auth = auth) { vm ->
                runCurrent()
                assertTrue(vm.uiState.value.profileRefreshFailure is Failure.Transport.Network)

                auth.refreshResult = RefreshProfileResult.Success
                vm.onIntent(SettingsIntent.RetryProfile)
                runCurrent()

                assertNull(vm.uiState.value.profileRefreshFailure)
                assertEquals(2, auth.refreshCalls)
            }
        }

    private suspend fun TestScope.withViewModel(
        repository: FakeSettingsRepository = FakeSettingsRepository(),
        auth: FakeAuthRepository = FakeAuthRepository(),
        transactions: MutableStateFlow<List<Transaction>> = MutableStateFlow(emptyList()),
        export: suspend () -> List<TransactionWithAsset> = { listOf(item("a")) },
        block: suspend TestScope.(SettingsViewModel) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm =
            SettingsViewModel(
                repository = repository,
                authRepository = auth,
                getTransactionsWithAssets = export,
                getTransactions = { transactions },
                lastTransactionSyncTime = MutableStateFlow(0L),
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

    private class FakeAuthRepository(
        private val logoutAction: suspend () -> Unit = {},
        loggedIn: Boolean = false,
    ) : AuthRepository {
        override val userState =
            MutableStateFlow(
                UserState(
                    isLoggedIn = loggedIn,
                    userId = if (loggedIn) "user-1" else null,
                    username = if (loggedIn) "alice" else null,
                ),
            )
        override val userProfile = MutableStateFlow<UserProfile?>(null)
        override val avatarEmoji = MutableStateFlow<String?>(null)
        override val sessionExpired = MutableSharedFlow<String?>()
        var logoutCalls = 0
        var refreshCalls = 0
            private set
        var refreshResult: RefreshProfileResult = RefreshProfileResult.Success

        override suspend fun login(username: String, password: String) = Result.success(Unit)

        override suspend fun register(nickname: String, email: String, password: String) = Result.success(Unit)

        override suspend fun logout() {
            logoutCalls++
            logoutAction()
        }

        override suspend fun refreshProfile(): RefreshProfileResult {
            refreshCalls++
            return refreshResult
        }

        override suspend fun notifySessionExpired() = Unit

        override suspend fun setAvatarEmoji(emoji: String) = Unit

        override suspend fun uploadAvatar(imageBytes: ByteArray, fileName: String) = Result.success(Unit)
    }
}
