package com.yoke.gainful.feature.settings.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.Failure
import com.yoke.gainful.common.extensions.formatCompactDateTime
import com.yoke.gainful.common.extensions.formatTimeText
import com.yoke.gainful.data.account.AccountDataChecker
import com.yoke.gainful.data.account.AccountDataSnapshot
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.ProfileSyncState
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsWithAssetsOnceUseCase
import com.yoke.gainful.domain.usecase.transaction.TransactionWithAsset
import com.yoke.gainful.feature.settings.model.CsvConfig
import com.yoke.gainful.feature.settings.util.CsvUtil
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

class SettingsViewModel internal constructor(
    private val repository: AppSettingsRepository,
    private val authRepository: AuthRepository,
    private val accountDataSnapshot: suspend () -> AccountDataSnapshot,
    private val getTransactionsWithAssets: suspend () -> List<TransactionWithAsset>,
    private val getTransactions: () -> Flow<List<Transaction>>,
    private val lastTransactionSyncTime: Flow<Long>,
) : ViewModel() {
    constructor(
        repository: AppSettingsRepository,
        getTransactionsWithAssetsOnceUseCase: GetTransactionsWithAssetsOnceUseCase,
        authRepository: AuthRepository,
        getTransactionsUseCase: GetTransactionsUseCase,
        syncDataSource: SyncDataSource,
        accountDataChecker: AccountDataChecker,
    ) : this(
        repository = repository,
        authRepository = authRepository,
        accountDataSnapshot = { accountDataChecker.snapshot() },
        getTransactionsWithAssets = { getTransactionsWithAssetsOnceUseCase() },
        getTransactions = { getTransactionsUseCase() },
        lastTransactionSyncTime = syncDataSource.lastTransactionSyncTime,
    )

    private var exportJob: Job? = null
    private var profileRefreshJob: Job? = null
    private var logoutSheetJob: Job? = null
    private var exportedRecordCount = 0
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.appSettings.collect { prefs ->
                _uiState.update {
                    it.copy(
                        refreshMinutes = prefs.refreshMinutes,
                        openHour = prefs.openHour,
                        openMinute = prefs.openMinute,
                        closeHour = prefs.closeHour,
                        closeMinute = prefs.closeMinute,
                        gainLossColorScheme = prefs.gainLossColorScheme,
                        lastExportAt = prefs.lastExportAt,
                    )
                }
            }
        }

        viewModelScope.launch {
            authRepository.authState.collect { authState ->
                _uiState.update { state ->
                    when (authState) {
                        is AuthState.Authenticated -> {
                            state.copy(
                                isLoggedIn = true,
                                userId = authState.profile?.id,
                                userNickname = authState.profile?.displayName,
                                avatarUrl = authState.profile?.avatarUrl,
                                profileSync = authState.profileSync,
                            )
                        }

                        is AuthState.LoggedOut, is AuthState.Expired -> {
                            state.copy(
                                isLoggedIn = false,
                                userId = null,
                                userNickname = null,
                                avatarUrl = null,
                                profileSync = ProfileSyncState.Synced,
                            )
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            authRepository.avatarEmoji.collect { emoji ->
                _uiState.update { it.copy(avatarEmoji = emoji) }
            }
        }

        viewModelScope.launch {
            getTransactions().collect { transactions ->
                _uiState.update { it.copy(transactionCount = transactions.size) }
            }
        }

        viewModelScope.launch {
            lastTransactionSyncTime.collect { timestamp ->
                _uiState.update { it.copy(lastSyncAt = timestamp) }
            }
        }
    }

    fun onIntent(intent: SettingsIntent) {
        when (intent) {
            is SettingsIntent.SetRefreshMinutes -> {
                viewModelScope.launch {
                    repository.setRefreshMinutes(intent.minutes)
                }
            }

            is SettingsIntent.SetOpenTime -> {
                viewModelScope.launch {
                    repository.setOpenTime(intent.hour, intent.minute)
                }
            }

            is SettingsIntent.SetCloseTime -> {
                viewModelScope.launch {
                    repository.setCloseTime(intent.hour, intent.minute)
                }
            }

            is SettingsIntent.ShowTimePicker -> {
                _uiState.update {
                    it.copy(timePickerTarget = intent.target, showTimePicker = true)
                }
            }

            SettingsIntent.DismissTimePicker -> {
                _uiState.update {
                    it.copy(showTimePicker = false)
                }
            }

            is SettingsIntent.ShowFreqPicker -> {
                _uiState.update {
                    it.copy(showFreqPicker = intent.show)
                }
            }

            is SettingsIntent.SetGainLossColorScheme -> {
                viewModelScope.launch {
                    repository.setGainLossColorScheme(intent.scheme)
                }
            }

            is SettingsIntent.ShowColorPicker -> {
                _uiState.update {
                    it.copy(showColorPicker = intent.show)
                }
            }

            SettingsIntent.ShowExportSheet -> {
                openExportSheet()
            }

            is SettingsIntent.ConfirmExport -> {
                confirmExport(intent.csvConfig)
            }

            SettingsIntent.DismissExportSheet -> {
                dismissExportSheet()
            }

            SettingsIntent.ShowLogoutConfirm -> {
                openLogoutSheet()
            }

            SettingsIntent.DismissLogoutConfirm -> {
                dismissLogoutSheet()
            }

            is SettingsIntent.Logout -> {
                logout(intent.clearLocalData)
            }

            SettingsIntent.RetryProfile -> {
                retryProfile()
            }
        }
    }

    private fun retryProfile() {
        val state = _uiState.value
        if (!state.isLoggedIn || state.profileSync is ProfileSyncState.Refreshing) return
        if (profileRefreshJob?.isActive == true) return
        profileRefreshJob =
            viewModelScope.launch {
                try {
                    authRepository.refreshProfile()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // AuthRepository owns profileSync; failures are rendered from authState.
                }
            }
    }

    private fun openLogoutSheet() {
        val state = _uiState.value
        if (state.logoutInProgress || state.showLogoutConfirm || logoutSheetJob?.isActive == true) return
        _uiState.update { it.copy(logoutError = false, pendingSyncUnknown = false) }
        logoutSheetJob =
            viewModelScope.launch {
                val pendingSyncCount: Int?
                var snapshotFailed = false
                pendingSyncCount =
                    try {
                        accountDataSnapshot().pendingSyncCount
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        snapshotFailed = true
                        null
                    }
                if (!isActive || _uiState.value.logoutInProgress) return@launch
                _uiState.update {
                    it.copy(
                        showLogoutConfirm = true,
                        pendingSyncCount = pendingSyncCount ?: 0,
                        pendingSyncUnknown = snapshotFailed,
                    )
                }
            }
    }

    private fun dismissLogoutSheet() {
        if (_uiState.value.logoutInProgress) return
        logoutSheetJob?.cancel()
        logoutSheetJob = null
        _uiState.update { it.copy(showLogoutConfirm = false, logoutError = false, pendingSyncUnknown = false) }
    }

    private fun generateFileName(): String {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        return "trades_${now.formatCompactDateTime()}"
    }

    private fun openExportSheet() {
        // A native save dialog cannot be cancelled through this screen. Do not start a
        // second request while it owns the pending callback.
        if (_uiState.value.exportInProgress && !_uiState.value.showExportSheet) return
        exportJob?.cancel()
        _uiState.update {
            it.copy(
                showExportSheet = true,
                exportRequestId = it.exportRequestId + 1,
                exportFileName = generateFileName(),
                exportCsvContent = null,
                exportInProgress = false,
                exportResult = null,
                exportError = false,
            )
        }
    }

    private fun dismissExportSheet() {
        exportJob?.cancel()
        exportJob = null
        _uiState.update {
            it.copy(
                showExportSheet = false,
                exportRequestId = it.exportRequestId + 1,
                exportCsvContent = null,
                exportInProgress = false,
                exportResult = null,
                exportError = false,
            )
        }
    }

    private fun confirmExport(csvConfig: CsvConfig) {
        val state = _uiState.value
        if (state.exportInProgress || !state.showExportSheet) return

        val requestId = state.exportRequestId + 1
        val fileName = state.exportFileName.ifBlank { generateFileName() }
        _uiState.update {
            it.copy(exportInProgress = true, exportRequestId = requestId, exportError = false)
        }
        exportJob =
            viewModelScope.launch {
                try {
                    val transactions = getTransactionsWithAssets()
                    val csv = CsvUtil.generateCsv(transactions, csvConfig)
                    if (_uiState.value.exportRequestId != requestId) return@launch
                    exportedRecordCount = transactions.size
                    _uiState.update {
                        it.copy(
                            // Remove the Compose dialog before presenting the native save UI.
                            showExportSheet = false,
                            exportCsvContent = csv,
                            exportFileName = fileName,
                        )
                    }
                } catch (e: CancellationException) {
                    if (_uiState.value.exportRequestId == requestId) {
                        _uiState.update { it.copy(exportInProgress = false) }
                    }
                    throw e
                } catch (_: Exception) {
                    if (_uiState.value.exportRequestId == requestId) {
                        _uiState.update { it.copy(exportInProgress = false, exportError = true) }
                    }
                }
            }
    }

    fun onExportFileSaved(success: Boolean, requestId: Long) {
        val state = _uiState.value
        if (state.exportRequestId != requestId || !state.exportInProgress || state.exportCsvContent == null) return
        _uiState.update {
            it.copy(
                showExportSheet = true,
                exportCsvContent = null,
                exportInProgress = false,
                exportResult = if (success) ExportResult(state.exportFileName, exportedRecordCount) else null,
            )
        }
        if (success) {
            viewModelScope.launch {
                try {
                    repository.setLastExportAt(Clock.System.now().toEpochMilliseconds())
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (_uiState.value.exportRequestId == requestId) {
                        _uiState.update { it.copy(exportError = true) }
                    }
                }
            }
        }
    }

    private fun logout(clearLocalData: Boolean) {
        if (_uiState.value.logoutInProgress) return
        logoutSheetJob?.cancel()
        logoutSheetJob = null
        _uiState.update { it.copy(logoutInProgress = true, logoutError = false) }
        viewModelScope.launch {
            try {
                authRepository.logout(clearLocalData)
                _uiState.update {
                    it.copy(
                        logoutInProgress = false,
                        logoutError = false,
                        showLogoutConfirm = false,
                        pendingSyncCount = 0,
                        pendingSyncUnknown = false,
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(logoutInProgress = false) }
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    // Keep the sheet open only if it is still composed; never force it back.
                    it.copy(logoutInProgress = false, logoutError = true)
                }
            }
        }
    }
}

data class SettingsUiState(
    val refreshMinutes: Int = 3,
    val openHour: Int = 9,
    val openMinute: Int = 30,
    val closeHour: Int = 15,
    val closeMinute: Int = 0,
    val gainLossColorScheme: GainLossColorScheme = GainLossColorScheme.RED_UP,
    val showTimePicker: Boolean = false,
    val timePickerTarget: TimePickerTarget = TimePickerTarget.OPEN,
    val showFreqPicker: Boolean = false,
    val showColorPicker: Boolean = false,
    val showExportSheet: Boolean = false,
    val exportFileName: String = "",
    val exportCsvContent: String? = null,
    val exportInProgress: Boolean = false,
    val exportRequestId: Long = 0L,
    val exportError: Boolean = false,
    val exportResult: ExportResult? = null,
    val transactionCount: Int = 0,
    val lastSyncAt: Long = 0L,
    val lastExportAt: Long = 0L,
    val showLogoutConfirm: Boolean = false,
    val logoutInProgress: Boolean = false,
    val logoutError: Boolean = false,
    val pendingSyncCount: Int = 0,
    val pendingSyncUnknown: Boolean = false,
    val profileSync: ProfileSyncState = ProfileSyncState.Synced,
    val isLoggedIn: Boolean = false,
    val userId: String? = null,
    val userNickname: String? = null,
    val avatarEmoji: String? = null,
    val avatarUrl: String? = null,
) {
    val openTimeDisplay: String get() = formatTimeText(openHour, openMinute)
    val closeTimeDisplay: String get() = formatTimeText(closeHour, closeMinute)
    val profileFailure: Failure? get() = profileSync.failure
}

data class ExportResult(
    val fileName: String,
    val recordCount: Int,
)

private val UserProfile.displayName: String
    get() = nickname?.takeIf { it.isNotBlank() } ?: username
