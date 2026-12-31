package com.yoke.gainful.feature.settings.overview

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.BuildConfig
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.pageBottomPadding
import com.yoke.gainful.feature.legal.LegalDocument
import com.yoke.gainful.feature.settings.import.ImportIntent
import com.yoke.gainful.feature.settings.import.ImportSheet
import com.yoke.gainful.feature.settings.import.ImportViewModel
import com.yoke.gainful.feature.settings.import.lastImportTime
import com.yoke.gainful.feature.settings.model.ImportPresentation
import com.yoke.gainful.feature.settings.model.rememberCsvConfig
import com.yoke.gainful.file.rememberCsvFileUtil
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.ui.LocalTimeZone
import com.yoke.gainful.ui.TimePickerSheet
import com.yoke.gainful.ui.formatMonthDayText
import gainful.core.designsystem.generated.resources.ic_clock
import gainful.core.designsystem.generated.resources.ic_download
import gainful.core.designsystem.generated.resources.ic_info
import gainful.core.designsystem.generated.resources.ic_palette
import gainful.core.designsystem.generated.resources.ic_refresh
import gainful.core.designsystem.generated.resources.ic_shield
import gainful.core.designsystem.generated.resources.ic_upload
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.about_app_name
import gainful.feature.settings.generated.resources.about_group
import gainful.feature.settings.generated.resources.about_privacy_policy
import gainful.feature.settings.generated.resources.about_slogan
import gainful.feature.settings.generated.resources.about_terms_of_service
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
import gainful.feature.settings.generated.resources.open_time
import gainful.feature.settings.generated.resources.open_time_desc
import gainful.feature.settings.generated.resources.refresh_frequency
import gainful.feature.settings.generated.resources.refresh_frequency_desc
import gainful.feature.settings.generated.resources.save
import gainful.feature.settings.generated.resources.set_close_time_title
import gainful.feature.settings.generated.resources.set_open_time_title
import gainful.feature.settings.generated.resources.settings_data_group
import gainful.feature.settings.generated.resources.settings_preferences_group
import gainful.feature.settings.generated.resources.settings_title
import gainful.feature.settings.generated.resources.sync_status_title
import gainful.feature.settings.generated.resources.time_picker_close_subtitle
import gainful.feature.settings.generated.resources.time_picker_open_subtitle
import gainful.feature.settings.generated.resources.trading_hours_group
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    importViewModel: ImportViewModel,
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToLegal: (LegalDocument) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val importUiState by importViewModel.uiState.collectAsState()
    val fileUtil = rememberCsvFileUtil(uiState.accountId)
    val csvConfig = rememberCsvConfig()

    LaunchedEffect(uiState.exportRequestId, uiState.exportCsvContent) {
        uiState.exportCsvContent?.let { csv ->
            val requestId = uiState.exportRequestId
            fileUtil.saveFile(
                fileName = "${uiState.exportFileName}.csv",
                content = csv,
            ) { result ->
                viewModel.onExportFileSaved(result, requestId)
            }
        }
    }

    SettingsScreen(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onOpenImport = { importViewModel.onIntent(ImportIntent.OpenEntry) },
        lastImport = importUiState.lastImport,
        onNavigateToLogin = onNavigateToLogin,
        onNavigateToProfile = onNavigateToProfile,
        onNavigateToLegal = onNavigateToLegal,
    )

    if (importUiState.presentation != ImportPresentation.CLOSED && csvConfig != null) {
        ImportSheet(
            uiState = importUiState,
            onIntent = importViewModel::onIntent,
            csvConfig = csvConfig,
            accountId = uiState.accountId,
            onNavigateToTransactions = onNavigateToTransactions,
        )
    }

    if (uiState.showSyncStatusSheet && uiState.isLoggedIn) {
        SyncStatusSheet(
            status = uiState.syncStatus,
            onRetry = { viewModel.onIntent(SettingsIntent.RetrySync) },
            onDismiss = { viewModel.onIntent(SettingsIntent.ShowSyncStatusSheet(false)) },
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
            ).toInstant(LocalTimeZone.current, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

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

    if (uiState.showExportSheet && csvConfig != null) {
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
}

@Composable
private fun SettingsScreen(
    uiState: SettingsUiState,
    onIntent: (SettingsIntent) -> Unit,
    onOpenImport: () -> Unit,
    lastImport: LastImportSummary,
    onNavigateToLogin: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToLegal: (LegalDocument) -> Unit,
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

            SettingsUserCard(
                isLoggedIn = uiState.isLoggedIn,
                nickname = uiState.userNickname,
                username = uiState.username,
                avatarUrl = uiState.avatarUrl,
                avatarAccountId = uiState.accountId,
                isOffline = uiState.isOffline,
                onClickLogin = onNavigateToLogin,
                onClickProfile = onNavigateToProfile,
            )

            SettingsSection(
                title = stringResource(Res.string.trading_hours_group),
                first = true,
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
                    showDivider = uiState.isLoggedIn,
                    onClick = onOpenImport,
                )
                if (uiState.isLoggedIn) {
                    SettingsRow(
                        leading = {
                            Icon(
                                painter = painterResource(DsRes.drawable.ic_refresh),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        title = stringResource(Res.string.sync_status_title),
                        subtitle = syncStatusSummary(uiState.syncStatus),
                        showDivider = false,
                        onClick = { onIntent(SettingsIntent.ShowSyncStatusSheet(true)) },
                    )
                }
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
                    showDivider = true,
                    onClick = null,
                )
                SettingsRow(
                    leading = {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_info),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    title = stringResource(Res.string.about_terms_of_service),
                    showDivider = true,
                    onClick = { onNavigateToLegal(LegalDocument.TERMS_OF_SERVICE) },
                )
                SettingsRow(
                    leading = {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_shield),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    title = stringResource(Res.string.about_privacy_policy),
                    showDivider = false,
                    onClick = { onNavigateToLegal(LegalDocument.PRIVACY_POLICY) },
                )
            }

            Spacer(modifier = Modifier.pageBottomPadding())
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
            delay(60_000L.milliseconds)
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
