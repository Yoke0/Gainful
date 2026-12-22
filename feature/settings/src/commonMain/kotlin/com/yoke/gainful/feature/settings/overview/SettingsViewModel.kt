package com.yoke.gainful.feature.settings.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.Failure
import com.yoke.gainful.common.extensions.formatCompactDateTime
import com.yoke.gainful.common.extensions.formatTimeText
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsWithAssetsOnceUseCase
import com.yoke.gainful.domain.usecase.transaction.TransactionWithAsset
import com.yoke.gainful.feature.settings.model.CsvConfig
import com.yoke.gainful.feature.settings.util.CsvUtil
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.network.exception.RefreshProfileResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

class SettingsViewModel internal constructor(
    private val repository: AppSettingsRepository,
    private val authRepository: AuthRepository,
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
    ) : this(
        repository = repository,
        authRepository = authRepository,
        getTransactionsWithAssets = { getTransactionsWithAssetsOnceUseCase() },
        getTransactions = { getTransactionsUseCase() },
        lastTransactionSyncTime = syncDataSource.lastTransactionSyncTime,
    )

    private var exportJob: Job? = null
    private var profileRefreshJob: Job? = null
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
            authRepository.userState.collect { userState ->
                _uiState.update {
                    it.copy(
                        isLoggedIn = userState.isLoggedIn,
                        userId = userState.userId,
                        userNickname = userState.username,
                    )
                }
            }
        }

        viewModelScope.launch {
            authRepository.avatarEmoji.collect { emoji ->
                _uiState.update { it.copy(avatarEmoji = emoji) }
            }
        }

        viewModelScope.launch {
            authRepository.userProfile.collect { profile ->
                _uiState.update { it.copy(avatarUrl = profile?.avatarUrl) }
            }
        }

        viewModelScope.launch {
            authRepository.userState.first().let { userState ->
                if (userState.isLoggedIn) {
                    refreshProfile()
                }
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
                _uiState.update { it.copy(showLogoutConfirm = true, logoutError = false) }
            }

            SettingsIntent.DismissLogoutConfirm -> {
                _uiState.update { it.copy(showLogoutConfirm = false) }
            }

            SettingsIntent.Logout -> {
                logout()
            }

            SettingsIntent.RetryProfile -> {
                if (_uiState.value.isLoggedIn) {
                    refreshProfile()
                }
            }
        }
    }

    private fun refreshProfile() {
        if (profileRefreshJob?.isActive == true) return
        profileRefreshJob =
            viewModelScope.launch {
                _uiState.update {
                    it.copy(profileRefreshInProgress = true, profileRefreshFailure = null)
                }
                val failure =
                    try {
                        when (val result = authRepository.refreshProfile()) {
                            RefreshProfileResult.Success -> null
                            is RefreshProfileResult.Unauthorized -> result.failure
                            is RefreshProfileResult.Error -> result.cause
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Failure.Transport.Unknown(e)
                    }
                _uiState.update {
                    it.copy(profileRefreshInProgress = false, profileRefreshFailure = failure)
                }
            }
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

    private fun logout() {
        if (_uiState.value.logoutInProgress) return
        _uiState.update { it.copy(logoutInProgress = true, logoutError = false) }
        viewModelScope.launch {
            try {
                authRepository.logout()
                _uiState.update { it.copy(logoutInProgress = false, showLogoutConfirm = false) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(logoutInProgress = false) }
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(logoutInProgress = false, logoutError = true, showLogoutConfirm = true)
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
    val profileRefreshInProgress: Boolean = false,
    val profileRefreshFailure: Failure? = null,
    val isLoggedIn: Boolean = false,
    val userId: String? = null,
    val userNickname: String? = null,
    val avatarEmoji: String? = null,
    val avatarUrl: String? = null,
) {
    val openTimeDisplay: String get() = formatTimeText(openHour, openMinute)
    val closeTimeDisplay: String get() = formatTimeText(closeHour, closeMinute)
}

data class ExportResult(
    val fileName: String,
    val recordCount: Int,
)
