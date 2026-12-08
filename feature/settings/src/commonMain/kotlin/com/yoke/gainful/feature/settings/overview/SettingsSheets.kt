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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.GainGreen
import com.yoke.gainful.designsystem.theme.GainRed
import com.yoke.gainful.designsystem.theme.GreenDim
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.model.GainLossColorScheme
import gainful.core.designsystem.generated.resources.ic_check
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
import gainful.feature.settings.generated.resources.logout_confirm_action
import gainful.feature.settings.generated.resources.logout_confirm_body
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
        val upColor = if (scheme == GainLossColorScheme.RED_UP) GainRed else GainGreen
        val downColor = if (scheme == GainLossColorScheme.RED_UP) GainGreen else GainRed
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
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = description,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = TextSecondary,
                    )
                }
            }
            val preview: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(Res.string.color_demo_up),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        color = upColor,
                    )
                    Text(
                        text = stringResource(Res.string.color_demo_down),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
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
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text =
                    when (minutes) {
                        1 -> stringResource(Res.string.option_refresh_1_desc)
                        10 -> stringResource(Res.string.option_refresh_10_desc)
                        else -> stringResource(Res.string.option_refresh_3_desc)
                    },
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = TextSecondary,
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
                color = GainRed,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
internal fun LogoutSheet(
    nickname: String?,
    userId: String?,
    inProgress: Boolean,
    error: Boolean,
    onConfirm: () -> Unit,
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
        onDismiss = onDismiss,
        footer = { requestDismiss ->
            SettingsSheetFooter(
                cancelLabel = stringResource(Res.string.cancel),
                confirmLabel = stringResource(if (inProgress) Res.string.logout_in_progress else Res.string.logout_confirm_action),
                confirmEnabled = !inProgress,
                danger = true,
                onCancel = { if (!inProgress) requestDismiss() },
                onConfirm = onConfirm,
            )
        },
    ) {
        Text(
            text = stringResource(Res.string.logout_confirm_body),
            fontSize = 12.sp,
            lineHeight = 21.sp,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(Res.string.logout_confirm_account, account),
            fontSize = 10.sp,
            lineHeight = 13.sp,
            color = TextSecondary,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        if (error) {
            Text(
                text = stringResource(Res.string.logout_error),
                color = GainRed,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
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
                    .clip(RoundedCornerShape(12.dp))
                    .background(Surface)
                    .border(1.dp, Border, RoundedCornerShape(12.dp)),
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
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(Res.string.export_sheet_hint),
            fontSize = 11.sp,
            lineHeight = 17.sp,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 2.dp),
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
                    .background(GreenDim)
                    .border(1.dp, GainGreen.copy(alpha = 0.24f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = GainGreen,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.export_success),
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = fileName,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = stringResource(Res.string.export_success_saved),
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = TextSecondary,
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
                .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = TextSecondary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontSize = if (mono) 11.sp else 12.sp,
            lineHeight = if (mono) 15.sp else 16.sp,
            fontWeight = if (mono) FontWeight.Normal else FontWeight.SemiBold,
            color = if (mono) TextSecondary else TextPrimary,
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
                .background(Border.copy(alpha = 0.64f)),
    )
}
