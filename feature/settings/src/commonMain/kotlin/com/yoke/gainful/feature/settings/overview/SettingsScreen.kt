package com.yoke.gainful.feature.settings.overview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.BuildConfig
import com.yoke.gainful.data.repository.ProfileSyncState
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.pageBottomPadding
import com.yoke.gainful.feature.settings.import.ImportIntent
import com.yoke.gainful.feature.settings.import.ImportSheet
import com.yoke.gainful.feature.settings.import.ImportViewModel
import com.yoke.gainful.feature.settings.import.lastImportTime
import com.yoke.gainful.feature.settings.model.ImportPresentation
import com.yoke.gainful.feature.settings.model.rememberCsvConfig
import com.yoke.gainful.file.rememberCsvFileUtil
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.ui.FailureMessage
import com.yoke.gainful.ui.LocalTimeZone
import com.yoke.gainful.ui.TimePickerSheet
import com.yoke.gainful.ui.formatMonthDayText
import gainful.core.designsystem.generated.resources.ic_clock
import gainful.core.designsystem.generated.resources.ic_download
import gainful.core.designsystem.generated.resources.ic_palette
import gainful.core.designsystem.generated.resources.ic_refresh
import gainful.core.designsystem.generated.resources.ic_upload
import gainful.core.designsystem.generated.resources.ic_user
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.about_app_name
import gainful.feature.settings.generated.resources.about_group
import gainful.feature.settings.generated.resources.about_slogan
import gainful.feature.settings.generated.resources.close_time
import gainful.feature.settings.generated.resources.close_time_desc
import gainful.feature.settings.generated.resources.color_green_up
import gainful.feature.settings.generated.resources.color_red_up
import gainful.feature.settings.generated.resources.export_transactions
import gainful.feature.settings.generated.resources.export_transactions_desc
import gainful.feature.settings.generated.resources.export_transactions_desc_just_now
import gainful.feature.settings.generated.resources.export_transactions_desc_last
import gainful.feature.settings.generated.resources.gain_loss_color
import gainful.feature.settings.generated.resources.gain_loss_color_desc
import gainful.feature.settings.generated.resources.import_settings_subtitle
import gainful.feature.settings.generated.resources.import_transactions
import gainful.feature.settings.generated.resources.import_transactions_desc
import gainful.feature.settings.generated.resources.minutes_format
import gainful.feature.settings.generated.resources.nickname_desc
import gainful.feature.settings.generated.resources.nickname_label
import gainful.feature.settings.generated.resources.open_time
import gainful.feature.settings.generated.resources.open_time_desc
import gainful.feature.settings.generated.resources.profile_refreshing
import gainful.feature.settings.generated.resources.refresh_frequency
import gainful.feature.settings.generated.resources.refresh_frequency_desc
import gainful.feature.settings.generated.resources.retry
import gainful.feature.settings.generated.resources.save
import gainful.feature.settings.generated.resources.set_close_time_title
import gainful.feature.settings.generated.resources.set_open_time_title
import gainful.feature.settings.generated.resources.settings_account_group
import gainful.feature.settings.generated.resources.settings_data_group
import gainful.feature.settings.generated.resources.settings_preferences_group
import gainful.feature.settings.generated.resources.settings_title
import gainful.feature.settings.generated.resources.time_picker_close_subtitle
import gainful.feature.settings.generated.resources.time_picker_open_subtitle
import gainful.feature.settings.generated.resources.trading_hours_group
import gainful.feature.settings.generated.resources.user_sync_date
import gainful.feature.settings.generated.resources.user_sync_hours_ago
import gainful.feature.settings.generated.resources.user_sync_idle
import gainful.feature.settings.generated.resources.user_sync_just_now
import gainful.feature.settings.generated.resources.user_sync_minutes_ago
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    importViewModel: ImportViewModel,
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    onNavigateToAvatar: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val importUiState by importViewModel.uiState.collectAsState()
    val fileUtil = rememberCsvFileUtil()
    val csvConfig = rememberCsvConfig()

    LaunchedEffect(uiState.exportRequestId, uiState.exportCsvContent) {
        uiState.exportCsvContent?.let { csv ->
            val requestId = uiState.exportRequestId
            fileUtil.saveFile(
                fileName = "${uiState.exportFileName}.csv",
                content = csv,
            ) { success ->
                viewModel.onExportFileSaved(success, requestId)
            }
        }
    }

    SettingsScreen(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onOpenImport = { importViewModel.onIntent(ImportIntent.OpenEntry) },
        lastImport = importUiState.lastImport,
        onNavigateToLogin = onNavigateToLogin,
        onNavigateToAvatar = onNavigateToAvatar,
    )

    if (importUiState.presentation != ImportPresentation.CLOSED) {
        ImportSheet(
            uiState = importUiState,
            onIntent = importViewModel::onIntent,
            csvConfig = csvConfig,
            onNavigateToTransactions = onNavigateToTransactions,
        )
    }

    if (uiState.showTimePicker) {
        val (initHour, initMinute) =
            when (uiState.timePickerTarget) {
                TimePickerTarget.OPEN -> uiState.openHour to uiState.openMinute
                TimePickerTarget.CLOSE -> uiState.closeHour to uiState.closeMinute
            }
        val initMillis =
            LocalDateTime(
                Clock.System.now().toLocalDateTime(LocalTimeZone.current).date,
                LocalTime(initHour, initMinute),
            ).toInstant(LocalTimeZone.current).toEpochMilliseconds()

        TimePickerSheet(
            initialSelectedTimeMillis = initMillis,
            title =
                when (uiState.timePickerTarget) {
                    TimePickerTarget.OPEN -> stringResource(Res.string.set_open_time_title)
                    TimePickerTarget.CLOSE -> stringResource(Res.string.set_close_time_title)
                },
            subtitle =
                when (uiState.timePickerTarget) {
                    TimePickerTarget.OPEN -> stringResource(Res.string.time_picker_open_subtitle)
                    TimePickerTarget.CLOSE -> stringResource(Res.string.time_picker_close_subtitle)
                },
            confirmLabel = stringResource(Res.string.save),
            onTimeSelected = { hour, minute ->
                when (uiState.timePickerTarget) {
                    TimePickerTarget.OPEN -> viewModel.onIntent(SettingsIntent.SetOpenTime(hour, minute))
                    TimePickerTarget.CLOSE -> viewModel.onIntent(SettingsIntent.SetCloseTime(hour, minute))
                }
                viewModel.onIntent(SettingsIntent.DismissTimePicker)
            },
            onDismiss = { viewModel.onIntent(SettingsIntent.DismissTimePicker) },
        )
    }

    if (uiState.showFreqPicker) {
        RefreshOptionSheet(
            selected = uiState.refreshMinutes,
            onSave = { viewModel.onIntent(SettingsIntent.SetRefreshMinutes(it)) },
            onDismiss = { viewModel.onIntent(SettingsIntent.ShowFreqPicker(false)) },
        )
    }

    if (uiState.showColorPicker) {
        ColorOptionSheet(
            selected = uiState.gainLossColorScheme,
            onSave = { viewModel.onIntent(SettingsIntent.SetGainLossColorScheme(it)) },
            onDismiss = { viewModel.onIntent(SettingsIntent.ShowColorPicker(false)) },
        )
    }

    if (uiState.showExportSheet) {
        ExportSheet(
            recordCount = uiState.transactionCount,
            fileName = uiState.exportFileName,
            result = uiState.exportResult,
            inProgress = uiState.exportInProgress,
            error = uiState.exportError,
            onExport = { viewModel.onIntent(SettingsIntent.ConfirmExport(csvConfig)) },
            onDismiss = { viewModel.onIntent(SettingsIntent.DismissExportSheet) },
        )
    }

    if (uiState.showLogoutConfirm) {
        LogoutSheet(
            nickname = uiState.userNickname,
            pendingSyncCount = uiState.pendingSyncCount,
            pendingSyncUnknown = uiState.pendingSyncUnknown,
            inProgress = uiState.logoutInProgress,
            error = uiState.logoutError,
            onSignOutOnly = { viewModel.onIntent(SettingsIntent.Logout(clearLocalData = false)) },
            onSignOutAndClear = { viewModel.onIntent(SettingsIntent.Logout(clearLocalData = true)) },
            onDismiss = { viewModel.onIntent(SettingsIntent.DismissLogoutConfirm) },
        )
    }

    if (uiState.showNicknameEditor) {
        NicknameEditDialog(
            nickname = uiState.nicknameDraft,
            saving = uiState.nicknameSaving,
            error = uiState.nicknameError,
            onNicknameChange = { viewModel.onIntent(SettingsIntent.SetNicknameDraft(it)) },
            onSave = { viewModel.onIntent(SettingsIntent.SaveNickname) },
            onDismiss = { viewModel.onIntent(SettingsIntent.DismissNicknameEditor) },
        )
    }
}

@Composable
private fun SettingsScreen(
    uiState: SettingsUiState,
    onIntent: (SettingsIntent) -> Unit,
    onOpenImport: () -> Unit,
    lastImport: LastImportSummary,
    onNavigateToLogin: () -> Unit,
    onNavigateToAvatar: () -> Unit,
) {
    val nowMillis = rememberMinuteNow()

    GainfulScaffold(
        contentMaxWidth = PageContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(Res.string.settings_title),
            )
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            UserCard(
                isLoggedIn = uiState.isLoggedIn,
                nickname = uiState.userNickname,
                avatarEmoji = uiState.avatarEmoji,
                avatarUrl = uiState.avatarUrl,
                lastSyncAt = uiState.lastSyncAt,
                nowMillis = nowMillis,
                onClickLogin = onNavigateToLogin,
                onClickAvatar = onNavigateToAvatar,
                onClickLogout = { onIntent(SettingsIntent.ShowLogoutConfirm) },
            )

            ProfileRefreshFailureBanner(
                profileSync = uiState.profileSync,
                onRetry = { onIntent(SettingsIntent.RetryProfile) },
            )

            if (uiState.isLoggedIn) {
                SettingsSection(
                    title = stringResource(Res.string.settings_account_group),
                    first = true,
                ) {
                    SettingsRow(
                        leading = {
                            Icon(
                                painter = painterResource(DsRes.drawable.ic_user),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        title = stringResource(Res.string.nickname_label),
                        subtitle = stringResource(Res.string.nickname_desc),
                        value = uiState.userNickname,
                        showDivider = false,
                        onClick =
                            if (uiState.userNickname != null) {
                                { onIntent(SettingsIntent.ShowNicknameEditor) }
                            } else {
                                null
                            },
                    )
                }
            }

            SettingsSection(
                title = stringResource(Res.string.trading_hours_group),
                first = !uiState.isLoggedIn,
            ) {
                SettingsRow(
                    leading = {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_clock),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    title = stringResource(Res.string.open_time),
                    subtitle = stringResource(Res.string.open_time_desc),
                    value = uiState.openTimeDisplay,
                    monoValue = true,
                    onClick = { onIntent(SettingsIntent.ShowTimePicker(TimePickerTarget.OPEN)) },
                )
                SettingsRow(
                    leading = {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_clock),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    title = stringResource(Res.string.close_time),
                    subtitle = stringResource(Res.string.close_time_desc),
                    value = uiState.closeTimeDisplay,
                    monoValue = true,
                    showDivider = false,
                    onClick = { onIntent(SettingsIntent.ShowTimePicker(TimePickerTarget.CLOSE)) },
                )
            }

            SettingsSection(title = stringResource(Res.string.settings_preferences_group)) {
                SettingsRow(
                    leading = {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_palette),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    title = stringResource(Res.string.gain_loss_color),
                    subtitle = stringResource(Res.string.gain_loss_color_desc),
                    value =
                        stringResource(
                            if (uiState.gainLossColorScheme == GainLossColorScheme.RED_UP) {
                                Res.string.color_red_up
                            } else {
                                Res.string.color_green_up
                            },
                        ),
                    onClick = { onIntent(SettingsIntent.ShowColorPicker(true)) },
                )
                SettingsRow(
                    leading = {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_refresh),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    title = stringResource(Res.string.refresh_frequency),
                    subtitle = stringResource(Res.string.refresh_frequency_desc),
                    value = stringResource(Res.string.minutes_format, uiState.refreshMinutes),
                    showDivider = false,
                    onClick = { onIntent(SettingsIntent.ShowFreqPicker(true)) },
                )
            }

            SettingsSection(title = stringResource(Res.string.settings_data_group)) {
                ExportTransactionsRow(
                    transactionCount = uiState.transactionCount,
                    lastExportAt = uiState.lastExportAt,
                    nowMillis = nowMillis,
                    onClick = { onIntent(SettingsIntent.ShowExportSheet) },
                )
                SettingsRow(
                    leading = {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_upload),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    title = stringResource(Res.string.import_transactions),
                    subtitle =
                        if (lastImport.at > 0) {
                            stringResource(
                                Res.string.import_settings_subtitle,
                                lastImportTime(lastImport.at),
                                lastImport.imported,
                            )
                        } else {
                            stringResource(Res.string.import_transactions_desc)
                        },
                    meta = "CSV",
                    showDivider = false,
                    onClick = onOpenImport,
                )
            }

            SettingsSection(title = stringResource(Res.string.about_group)) {
                SettingsRow(
                    leading = {
                        Text(
                            text = "G",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    title = stringResource(Res.string.about_app_name),
                    subtitle = stringResource(Res.string.about_slogan),
                    value = "v${BuildConfig.APP_VERSION}",
                    monoValue = true,
                    showChevron = false,
                    showDivider = false,
                    onClick = null,
                )
            }

            Spacer(modifier = Modifier.pageBottomPadding())
        }
    }
}

@Composable
private fun ProfileRefreshFailureBanner(
    profileSync: ProfileSyncState,
    onRetry: () -> Unit,
) {
    when (profileSync) {
        ProfileSyncState.Synced -> {
            return
        }

        ProfileSyncState.Refreshing -> {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LoadingDots()
                Text(
                    text = stringResource(Res.string.profile_refreshing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        is ProfileSyncState.Offline, is ProfileSyncState.Error -> {
            val failure = profileSync.failure ?: return
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FailureMessage(
                    failure = failure,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(Res.string.retry),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier
                            .clickable(onClick = onRetry)
                            .padding(4.dp),
                )
            }
        }
    }
}

/**
 * Wall clock that only advances once a minute. Callers pass the state down and read it in a
 * leaf scope, so the ticker never recomposes the whole settings page.
 */
@Composable
private fun rememberMinuteNow(): State<Long> =
    produceState(Clock.System.now().toEpochMilliseconds()) {
        while (true) {
            delay(60_000L)
            value = Clock.System.now().toEpochMilliseconds()
        }
    }

@Composable
private fun ExportTransactionsRow(
    transactionCount: Int,
    lastExportAt: Long,
    nowMillis: State<Long>,
    onClick: () -> Unit,
) {
    SettingsRow(
        leading = {
            Icon(
                painter = painterResource(DsRes.drawable.ic_download),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        title = stringResource(Res.string.export_transactions),
        subtitle = exportRowSubtitle(transactionCount, lastExportAt, nowMillis.value),
        meta = "CSV",
        onClick = onClick,
    )
}

@Composable
internal fun syncStatusText(lastSyncAt: Long, nowMillis: Long): String {
    if (lastSyncAt <= 0L) return stringResource(Res.string.user_sync_idle)

    val elapsed = (nowMillis - lastSyncAt).coerceAtLeast(0L)
    return when {
        elapsed < 60_000L -> {
            stringResource(Res.string.user_sync_just_now)
        }

        elapsed < 3_600_000L -> {
            stringResource(
                Res.string.user_sync_minutes_ago,
                (elapsed / 60_000L).toInt(),
            )
        }

        elapsed < 86_400_000L -> {
            stringResource(
                Res.string.user_sync_hours_ago,
                (elapsed / 3_600_000L).toInt(),
            )
        }

        else -> {
            stringResource(Res.string.user_sync_date, formatMonthDay(lastSyncAt))
        }
    }
}

@Composable
private fun exportRowSubtitle(
    transactionCount: Int,
    lastExportAt: Long,
    nowMillis: Long,
): String {
    if (lastExportAt <= 0L) {
        return stringResource(Res.string.export_transactions_desc, transactionCount)
    }

    val elapsed = (nowMillis - lastExportAt).coerceAtLeast(0L)
    return if (elapsed < 60_000L) {
        stringResource(Res.string.export_transactions_desc_just_now, transactionCount)
    } else {
        stringResource(
            Res.string.export_transactions_desc_last,
            transactionCount,
            formatMonthDay(lastExportAt),
        )
    }
}

@Composable
private fun formatMonthDay(epochMillis: Long): String {
    val date =
        Instant
            .fromEpochMilliseconds(epochMillis)
            .toLocalDateTime(LocalTimeZone.current)
            .date
    return date.formatMonthDayText()
}
