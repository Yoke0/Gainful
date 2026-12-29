package com.yoke.gainful.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.designsystem.components.GainfulDialog
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.ui.FailureMessage
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.sync_cancel_action
import gainful.shared.generated.resources.sync_cursor_confirm_action
import gainful.shared.generated.resources.sync_cursor_confirm_body
import gainful.shared.generated.resources.sync_cursor_confirm_title
import gainful.shared.generated.resources.sync_cursor_failed_body
import gainful.shared.generated.resources.sync_cursor_failed_title
import gainful.shared.generated.resources.sync_cursor_progress_body
import gainful.shared.generated.resources.sync_cursor_progress_title
import gainful.shared.generated.resources.sync_migration_confirm_action
import gainful.shared.generated.resources.sync_migration_confirm_body
import gainful.shared.generated.resources.sync_migration_confirm_count
import gainful.shared.generated.resources.sync_migration_confirm_title
import gainful.shared.generated.resources.sync_migration_failed_body
import gainful.shared.generated.resources.sync_migration_failed_title
import gainful.shared.generated.resources.sync_migration_pending_queue_body
import gainful.shared.generated.resources.sync_migration_progress_body
import gainful.shared.generated.resources.sync_migration_progress_title
import gainful.shared.generated.resources.sync_migration_unmatched_delete_warning
import gainful.shared.generated.resources.sync_retry_action
import org.jetbrains.compose.resources.stringResource

/**
 * Blocking decision dialogs for transaction sync. Progress prompts cannot be dismissed, and
 * canceling any prompt keeps local data and pauses sync for the current session.
 */
@Composable
internal fun SyncPromptDialog(
    prompt: TransactionSyncPrompt,
    onConfirmMigration: () -> Unit,
    onRetryMigration: () -> Unit,
    onCancelMigration: () -> Unit,
    onConfirmCursorResync: () -> Unit,
    onRetryCursorResync: () -> Unit,
    onCancelCursorResync: () -> Unit,
) {
    when (prompt) {
        is TransactionSyncPrompt.MigrationConfirm -> {
            SyncConfirmDialog(
                title = stringResource(Res.string.sync_migration_confirm_title),
                body = stringResource(Res.string.sync_migration_confirm_body),
                detail =
                    if (prompt.transactionCount > 0) {
                        stringResource(Res.string.sync_migration_confirm_count, prompt.transactionCount)
                    } else {
                        null
                    },
                warning =
                    if (prompt.unmatchedDeleteCount > 0) {
                        stringResource(
                            Res.string.sync_migration_unmatched_delete_warning,
                            prompt.unmatchedDeleteCount,
                        )
                    } else {
                        null
                    },
                confirmLabel = stringResource(Res.string.sync_migration_confirm_action),
                onConfirm = onConfirmMigration,
                onCancel = onCancelMigration,
            )
        }

        TransactionSyncPrompt.MigrationInProgress -> {
            SyncProgressDialog(
                title = stringResource(Res.string.sync_migration_progress_title),
                body = stringResource(Res.string.sync_migration_progress_body),
            )
        }

        is TransactionSyncPrompt.MigrationFailed -> {
            SyncFailureDialog(
                title = stringResource(Res.string.sync_migration_failed_title),
                body =
                    if (prompt.failure == null && prompt.pendingQueueCount > 0) {
                        stringResource(Res.string.sync_migration_pending_queue_body)
                    } else {
                        stringResource(Res.string.sync_migration_failed_body)
                    },
                failure = prompt.failure,
                onRetry = onRetryMigration,
                onCancel = onCancelMigration,
            )
        }

        is TransactionSyncPrompt.InvalidCursorConfirm -> {
            SyncConfirmDialog(
                title = stringResource(Res.string.sync_cursor_confirm_title),
                body = stringResource(Res.string.sync_cursor_confirm_body),
                detail = null,
                warning = null,
                confirmLabel = stringResource(Res.string.sync_cursor_confirm_action),
                onConfirm = onConfirmCursorResync,
                onCancel = onCancelCursorResync,
            )
        }

        TransactionSyncPrompt.InvalidCursorInProgress -> {
            SyncProgressDialog(
                title = stringResource(Res.string.sync_cursor_progress_title),
                body = stringResource(Res.string.sync_cursor_progress_body),
            )
        }

        is TransactionSyncPrompt.InvalidCursorFailed -> {
            SyncFailureDialog(
                title = stringResource(Res.string.sync_cursor_failed_title),
                body = stringResource(Res.string.sync_cursor_failed_body),
                failure = prompt.failure,
                onRetry = onRetryCursorResync,
                onCancel = onCancelCursorResync,
            )
        }
    }
}

@Composable
private fun SyncConfirmDialog(
    title: String,
    body: String,
    detail: String?,
    warning: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    GainfulDialog(
        onDismiss = onCancel,
        title = title,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (detail != null) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (warning != null) {
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        buttons = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.sync_cancel_action),
                    modifier = Modifier.weight(1f),
                    onClick = onCancel,
                )
                PrimaryButton(
                    label = confirmLabel,
                    modifier = Modifier.weight(1f),
                    onClick = onConfirm,
                )
            }
        },
    )
}

@Composable
private fun SyncProgressDialog(
    title: String,
    body: String,
) {
    GainfulDialog(
        // Progress dialogs must stay visible until the operation settles.
        onDismiss = {},
        title = title,
        content = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LoadingDots()
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        },
        buttons = {},
    )
}

@Composable
private fun SyncFailureDialog(
    title: String,
    body: String,
    failure: Failure?,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    GainfulDialog(
        onDismiss = onCancel,
        title = title,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (failure != null) {
                    FailureMessage(
                        failure = failure,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        buttons = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.sync_cancel_action),
                    modifier = Modifier.weight(1f),
                    onClick = onCancel,
                )
                PrimaryButton(
                    label = stringResource(Res.string.sync_retry_action),
                    modifier = Modifier.weight(1f),
                    onClick = onRetry,
                )
            }
        },
    )
}
