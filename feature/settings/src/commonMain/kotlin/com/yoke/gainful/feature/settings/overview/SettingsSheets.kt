package com.yoke.gainful.feature.settings.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.designsystem.theme.Green
import com.yoke.gainful.model.GainLossColorScheme
import com.yoke.gainful.ui.toColors
import gainful.core.designsystem.generated.resources.ic_check
import gainful.core.designsystem.generated.resources.ic_info
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.cancel
import gainful.feature.settings.generated.resources.color_demo_down
import gainful.feature.settings.generated.resources.color_demo_up
import gainful.feature.settings.generated.resources.color_green_up
import gainful.feature.settings.generated.resources.color_red_up
import gainful.feature.settings.generated.resources.export_confirm
import gainful.feature.settings.generated.resources.export_detail_filename
import gainful.feature.settings.generated.resources.export_detail_format
import gainful.feature.settings.generated.resources.export_detail_records
import gainful.feature.settings.generated.resources.export_done
import gainful.feature.settings.generated.resources.export_error
import gainful.feature.settings.generated.resources.export_history_error
import gainful.feature.settings.generated.resources.export_record_count_short
import gainful.feature.settings.generated.resources.export_sheet_hint
import gainful.feature.settings.generated.resources.export_sheet_subtitle
import gainful.feature.settings.generated.resources.export_sheet_success_subtitle
import gainful.feature.settings.generated.resources.export_success
import gainful.feature.settings.generated.resources.export_success_saved
import gainful.feature.settings.generated.resources.export_transactions
import gainful.feature.settings.generated.resources.gain_loss_color_title
import gainful.feature.settings.generated.resources.logout_confirm_account
import gainful.feature.settings.generated.resources.logout_confirm_clear_body
import gainful.feature.settings.generated.resources.logout_confirm_clear_title
import gainful.feature.settings.generated.resources.logout_confirm_keep_body
import gainful.feature.settings.generated.resources.logout_confirm_keep_title
import gainful.feature.settings.generated.resources.logout_confirm_pending_sync
import gainful.feature.settings.generated.resources.logout_confirm_pending_sync_unknown
import gainful.feature.settings.generated.resources.logout_confirm_sign_out_clear
import gainful.feature.settings.generated.resources.logout_confirm_sign_out_only
import gainful.feature.settings.generated.resources.logout_confirm_subtitle
import gainful.feature.settings.generated.resources.logout_confirm_title
import gainful.feature.settings.generated.resources.logout_error
import gainful.feature.settings.generated.resources.logout_in_progress
import gainful.feature.settings.generated.resources.minutes_format
import gainful.feature.settings.generated.resources.option_color_green_desc
import gainful.feature.settings.generated.resources.option_color_hint
import gainful.feature.settings.generated.resources.option_color_red_desc
import gainful.feature.settings.generated.resources.option_color_subtitle
import gainful.feature.settings.generated.resources.option_refresh_10_desc
import gainful.feature.settings.generated.resources.option_refresh_1_desc
import gainful.feature.settings.generated.resources.option_refresh_3_desc
import gainful.feature.settings.generated.resources.option_refresh_hint
import gainful.feature.settings.generated.resources.option_refresh_subtitle
import gainful.feature.settings.generated.resources.refresh_frequency_title
import gainful.feature.settings.generated.resources.user_card_default_name
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun ColorOptionSheet(
    selected: GainLossColorScheme,
    onSave: (GainLossColorScheme) -> Unit,
    onDismiss: () -> Unit,
) {
    OptionSheet(
        title = stringResource(Res.string.gain_loss_color_title),
        subtitle = stringResource(Res.string.option_color_subtitle),
        options = GainLossColorScheme.entries,
        selected = selected,
        hint = stringResource(Res.string.option_color_hint),
        onSave = onSave,
        onDismiss = onDismiss,
    ) { scheme ->
        val colors = scheme.toColors()
        val upColor = colors.gain
        val downColor = colors.loss
        val label =
            if (scheme == GainLossColorScheme.RED_UP) {
                stringResource(Res.string.color_red_up)
            } else {
                stringResource(Res.string.color_green_up)
            }
        val description =
            if (scheme == GainLossColorScheme.RED_UP) {
                stringResource(Res.string.option_color_red_desc)
            } else {
                stringResource(Res.string.option_color_green_desc)
            }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stacked = maxWidth / LocalDensity.current.fontScale < 280.dp
            val labels: @Composable () -> Unit = {
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val preview: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(Res.string.color_demo_up),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = upColor,
                    )
                    Text(
                        text = stringResource(Res.string.color_demo_down),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = downColor,
                    )
                }
            }
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    labels()
                    preview()
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) { labels() }
                    preview()
                }
            }
        }
    }
}

@Composable
internal fun RefreshOptionSheet(
    selected: Int,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    OptionSheet(
        title = stringResource(Res.string.refresh_frequency_title),
        subtitle = stringResource(Res.string.option_refresh_subtitle),
        options = listOf(1, 3, 10),
        selected = selected,
        hint = stringResource(Res.string.option_refresh_hint),
        onSave = onSave,
        onDismiss = onDismiss,
    ) { minutes ->
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.minutes_format, minutes),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text =
                    when (minutes) {
                        1 -> stringResource(Res.string.option_refresh_1_desc)
                        10 -> stringResource(Res.string.option_refresh_10_desc)
                        else -> stringResource(Res.string.option_refresh_3_desc)
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun ExportSheet(
    recordCount: Int,
    fileName: String,
    result: ExportResult?,
    inProgress: Boolean,
    error: Boolean,
    onExport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val exportResult = result
    val success = exportResult != null

    SettingsSheet(
        title = stringResource(Res.string.export_transactions),
        subtitle =
            stringResource(
                if (success) {
                    Res.string.export_sheet_success_subtitle
                } else {
                    Res.string.export_sheet_subtitle
                },
            ),
        onDismiss = onDismiss,
        footer = { requestDismiss ->
            if (success) {
                SettingsSheetFooter(
                    confirmLabel = stringResource(Res.string.export_done),
                    onConfirm = requestDismiss,
                )
            } else {
                SettingsSheetFooter(
                    cancelLabel = stringResource(Res.string.cancel),
                    confirmLabel = stringResource(Res.string.export_confirm),
                    confirmEnabled = !inProgress,
                    onCancel = requestDismiss,
                    onConfirm = onExport,
                )
            }
        },
    ) {
        if (exportResult != null) {
            ExportSuccessContent(fileName = "${exportResult.fileName}.csv")
        } else {
            ExportConfirmContent(recordCount = recordCount, fileName = "$fileName.csv")
        }
        if (error) {
            Text(
                text = stringResource(if (success) Res.string.export_history_error else Res.string.export_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
internal fun LogoutSheet(
    nickname: String?,
    userId: String?,
    pendingSyncCount: Int,
    pendingSyncUnknown: Boolean,
    inProgress: Boolean,
    error: Boolean,
    onSignOutOnly: () -> Unit,
    onSignOutAndClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accountName = nickname ?: stringResource(Res.string.user_card_default_name)
    val account =
        listOfNotNull(
            accountName,
            userId?.let { "GF-$it" },
        ).joinToString(" · ")

    SettingsSheet(
        title = stringResource(Res.string.logout_confirm_title),
        subtitle = stringResource(Res.string.logout_confirm_subtitle),
        onDismiss = { if (!inProgress) onDismiss() },
        dismissEnabled = !inProgress,
        footer = { requestDismiss ->
            LogoutSheetFooter(
                inProgress = inProgress,
                onSignOutOnly = onSignOutOnly,
                onSignOutAndClear = onSignOutAndClear,
                onCancel = requestDismiss,
            )
        },
    ) {
        Text(
            text = stringResource(Res.string.logout_confirm_account, account),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.medium,
                    )
                    .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LogoutOptionExplanation(
                title = stringResource(Res.string.logout_confirm_keep_title),
                body = stringResource(Res.string.logout_confirm_keep_body),
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
            )
            LogoutOptionExplanation(
                title = stringResource(Res.string.logout_confirm_clear_title),
                body = stringResource(Res.string.logout_confirm_clear_body),
                titleColor = MaterialTheme.colorScheme.error,
            )
        }
        if (pendingSyncUnknown || pendingSyncCount > 0) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(DsRes.drawable.ic_info),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text =
                        if (pendingSyncUnknown) {
                            stringResource(Res.string.logout_confirm_pending_sync_unknown)
                        } else {
                            stringResource(Res.string.logout_confirm_pending_sync, pendingSyncCount)
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
        if (error) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(Res.string.logout_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun LogoutOptionExplanation(
    title: String,
    body: String,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = titleColor,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LogoutSheetFooter(
    inProgress: Boolean,
    onSignOutOnly: () -> Unit,
    onSignOutAndClear: () -> Unit,
    onCancel: () -> Unit,
) {
    val density = LocalDensity.current
    val buttonHeight = maxOf(48.dp, with(density) { 24.sp.toDp() } + 16.dp)
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(modifier = Modifier.height(12.dp))
        if (inProgress) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LoadingDots()
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.logout_in_progress),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        PrimaryButton(
            label = stringResource(Res.string.logout_confirm_sign_out_only),
            modifier = Modifier.fillMaxWidth(),
            height = buttonHeight,
            enabled = !inProgress,
            onClick = onSignOutOnly,
        )
        Spacer(modifier = Modifier.height(8.dp))
        DangerButton(
            label = stringResource(Res.string.logout_confirm_sign_out_clear),
            modifier = Modifier.fillMaxWidth(),
            enabled = !inProgress,
            height = buttonHeight,
            onClick = onSignOutAndClear,
        )
        Spacer(modifier = Modifier.height(8.dp))
        SecondaryButton(
            label = stringResource(Res.string.cancel),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .alpha(if (inProgress) 0.5f else 1f),
            height = buttonHeight,
            onClick = { if (!inProgress) onCancel() },
        )
    }
}

@Composable
private fun ExportConfirmContent(
    recordCount: Int,
    fileName: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.medium,
                    ),
        ) {
            ExportDetailRow(
                label = stringResource(Res.string.export_detail_records),
                value = stringResource(Res.string.export_record_count_short, recordCount),
            )
            ExportDetailDivider()
            ExportDetailRow(
                label = stringResource(Res.string.export_detail_format),
                value = "CSV",
            )
            ExportDetailDivider()
            ExportDetailRow(
                label = stringResource(Res.string.export_detail_filename),
                value = fileName,
                mono = true,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.export_sheet_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun ExportSuccessContent(fileName: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(Green.copy(alpha = 0.12f))
                    .border(1.dp, Green.copy(alpha = 0.24f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = Green,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.export_success),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = fileName,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(Res.string.export_success_saved),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ExportDetailRow(
    label: String,
    value: String,
    mono: Boolean = false,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style =
                if (mono) {
                    MaterialTheme.typography.labelSmall
                } else {
                    MaterialTheme.typography.labelMedium
                },
            color =
                if (mono) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            textAlign = TextAlign.End,
            maxLines = if (mono) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ExportDetailDivider() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
    )
}
