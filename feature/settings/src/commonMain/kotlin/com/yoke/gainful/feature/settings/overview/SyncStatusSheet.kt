package com.yoke.gainful.feature.settings.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalizedMonthDayTime
import com.yoke.gainful.designsystem.components.GainfulSheetFooter
import com.yoke.gainful.sync.PushConnectionState
import com.yoke.gainful.sync.SyncStatusSnapshot
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.sync_status_age_days
import gainful.feature.settings.generated.resources.sync_status_age_hours
import gainful.feature.settings.generated.resources.sync_status_age_just_now
import gainful.feature.settings.generated.resources.sync_status_age_minutes
import gainful.feature.settings.generated.resources.sync_status_close
import gainful.feature.settings.generated.resources.sync_status_connected_legacy
import gainful.feature.settings.generated.resources.sync_status_connected_realtime
import gainful.feature.settings.generated.resources.sync_status_connection
import gainful.feature.settings.generated.resources.sync_status_count
import gainful.feature.settings.generated.resources.sync_status_disconnected
import gainful.feature.settings.generated.resources.sync_status_failed
import gainful.feature.settings.generated.resources.sync_status_heartbeat
import gainful.feature.settings.generated.resources.sync_status_heartbeat_minutes
import gainful.feature.settings.generated.resources.sync_status_heartbeat_seconds
import gainful.feature.settings.generated.resources.sync_status_last_success
import gainful.feature.settings.generated.resources.sync_status_never
import gainful.feature.settings.generated.resources.sync_status_oldest_pending
import gainful.feature.settings.generated.resources.sync_status_pending
import gainful.feature.settings.generated.resources.sync_status_retry
import gainful.feature.settings.generated.resources.sync_status_sheet_subtitle
import gainful.feature.settings.generated.resources.sync_status_summary_failed
import gainful.feature.settings.generated.resources.sync_status_summary_pending
import gainful.feature.settings.generated.resources.sync_status_summary_synced
import gainful.feature.settings.generated.resources.sync_status_summary_watchlist_pending
import gainful.feature.settings.generated.resources.sync_status_title
import gainful.feature.settings.generated.resources.sync_status_unsupported
import gainful.feature.settings.generated.resources.sync_status_watchlist
import gainful.feature.settings.generated.resources.sync_status_watchlist_pending
import gainful.feature.settings.generated.resources.sync_status_watchlist_synced
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SyncStatusSheet(
    status: SyncStatusSnapshot,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val lastSuccess =
        status.lastSuccessfulSyncAt
            .takeIf { it > 0L }
            ?.formatLocalizedMonthDayTime()
            ?: stringResource(Res.string.sync_status_never)
    val connection =
        when (val push = status.pushState) {
            is PushConnectionState.Connected -> {
                stringResource(
                    if (push.heartbeatSupported) {
                        Res.string.sync_status_connected_realtime
                    } else {
                        Res.string.sync_status_connected_legacy
                    },
                )
            }

            PushConnectionState.Disconnected -> {
                stringResource(Res.string.sync_status_disconnected)
            }

            PushConnectionState.Unsupported -> {
                stringResource(Res.string.sync_status_unsupported)
            }
        }

    SettingsSheet(
        title = stringResource(Res.string.sync_status_title),
        subtitle = stringResource(Res.string.sync_status_sheet_subtitle),
        onDismiss = onDismiss,
        footer = { requestDismiss ->
            GainfulSheetFooter(
                primaryLabel = stringResource(Res.string.sync_status_retry),
                onPrimary = onRetry,
                secondaryLabel = stringResource(Res.string.sync_status_close),
                onSecondary = requestDismiss,
            )
        },
    ) {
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
            SyncStatusDetailRow(
                label = stringResource(Res.string.sync_status_connection),
                value = connection,
            )
            SettingsDivider()
            SyncStatusDetailRow(
                label = stringResource(Res.string.sync_status_pending),
                value = stringResource(Res.string.sync_status_count, status.pendingUploads),
            )
            SettingsDivider()
            SyncStatusDetailRow(
                label = stringResource(Res.string.sync_status_failed),
                value = stringResource(Res.string.sync_status_count, status.failedUploads),
            )
            SettingsDivider()
            SyncStatusDetailRow(
                label = stringResource(Res.string.sync_status_watchlist),
                value =
                    stringResource(
                        if (status.watchlistPending) {
                            Res.string.sync_status_watchlist_pending
                        } else {
                            Res.string.sync_status_watchlist_synced
                        },
                    ),
            )
            SettingsDivider()
            SyncStatusDetailRow(
                label = stringResource(Res.string.sync_status_last_success),
                value = lastSuccess,
            )
            val oldestPendingAge = status.oldestPendingUploadAgeMs
            if (oldestPendingAge != null) {
                SettingsDivider()
                SyncStatusDetailRow(
                    label = stringResource(Res.string.sync_status_oldest_pending),
                    value = queueAgeText(oldestPendingAge),
                )
            }
            val heartbeatAge = status.lastHeartbeatAgeMs
            if (heartbeatAge != null) {
                SettingsDivider()
                SyncStatusDetailRow(
                    label = stringResource(Res.string.sync_status_heartbeat),
                    value = heartbeatAgeText(heartbeatAge),
                )
            }
        }
    }
}

@Composable
internal fun syncStatusSummary(status: SyncStatusSnapshot): String =
    when {
        status.failedUploads > 0 -> {
            stringResource(Res.string.sync_status_summary_failed, status.failedUploads)
        }

        status.pendingUploads > 0 -> {
            stringResource(Res.string.sync_status_summary_pending, status.pendingUploads)
        }

        status.watchlistPending -> {
            stringResource(Res.string.sync_status_summary_watchlist_pending)
        }

        status.lastSuccessfulSyncAt <= 0L -> {
            stringResource(Res.string.sync_status_never)
        }

        else -> {
            stringResource(Res.string.sync_status_summary_synced)
        }
    }

@Composable
private fun queueAgeText(ageMillis: Long): String =
    when {
        ageMillis < 60_000L -> {
            stringResource(Res.string.sync_status_age_just_now)
        }

        ageMillis < 3_600_000L -> {
            stringResource(Res.string.sync_status_age_minutes, (ageMillis / 60_000L).toInt())
        }

        ageMillis < 86_400_000L -> {
            stringResource(Res.string.sync_status_age_hours, (ageMillis / 3_600_000L).toInt())
        }

        else -> {
            stringResource(Res.string.sync_status_age_days, (ageMillis / 86_400_000L).toInt())
        }
    }

@Composable
private fun heartbeatAgeText(ageMillis: Long): String =
    when {
        ageMillis < 5_000L -> {
            stringResource(Res.string.sync_status_age_just_now)
        }

        ageMillis < 60_000L -> {
            stringResource(Res.string.sync_status_heartbeat_seconds, (ageMillis / 1_000L).toInt())
        }

        else -> {
            stringResource(Res.string.sync_status_heartbeat_minutes, (ageMillis / 60_000L).toInt())
        }
    }

@Composable
private fun SyncStatusDetailRow(
    label: String,
    value: String,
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
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}
