package com.yoke.gainful.feature.account.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import com.yoke.gainful.api.Failure
import com.yoke.gainful.designsystem.components.GainfulDialog
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.ui.FailureMessage
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.account_switch_account
import gainful.feature.account.generated.resources.account_switch_body
import gainful.feature.account.generated.resources.account_switch_cancel
import gainful.feature.account.generated.resources.account_switch_confirm
import gainful.feature.account.generated.resources.account_switch_in_progress
import gainful.feature.account.generated.resources.account_switch_title
import gainful.feature.account.generated.resources.account_switch_unowned_body
import gainful.feature.account.generated.resources.account_switch_unowned_confirm_clear
import gainful.feature.account.generated.resources.account_switch_unowned_confirm_keep
import gainful.feature.account.generated.resources.account_switch_unowned_title
import org.jetbrains.compose.resources.stringResource

data class AccountSwitchPrompt(
    val userId: String,
    val username: String,
    val unownedLocalData: Boolean = false,
)

/**
 * Confirmation shown when signing in would switch to a different account while local account
 * data from the previous account still exists. The user must explicitly choose whether to
 * clear the old account data or cancel the sign-in.
 */
@Composable
fun AccountSwitchDialog(
    prompt: AccountSwitchPrompt,
    inProgress: Boolean,
    failure: Failure?,
    onConfirm: () -> Unit,
    onConfirmKeep: (() -> Unit)? = null,
    onCancel: () -> Unit,
) {
    val unowned = prompt.unownedLocalData
    GainfulDialog(
        onDismiss = { if (!inProgress) onCancel() },
        title =
            stringResource(
                if (unowned) {
                    Res.string.account_switch_unowned_title
                } else {
                    Res.string.account_switch_title
                },
            ),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.account_switch_account, prompt.username, "GF-${prompt.userId}"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text =
                        stringResource(
                            if (unowned) {
                                Res.string.account_switch_unowned_body
                            } else {
                                Res.string.account_switch_body
                            },
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (inProgress) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LoadingDots()
                        Text(
                            text = stringResource(Res.string.account_switch_in_progress),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (failure != null) {
                    FailureMessage(
                        failure = failure,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        buttons = {
            if (unowned && onConfirmKeep != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        label = stringResource(Res.string.account_switch_unowned_confirm_keep),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !inProgress,
                        onClick = onConfirmKeep,
                    )
                    PrimaryButton(
                        label = stringResource(Res.string.account_switch_unowned_confirm_clear),
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                        enabled = !inProgress,
                        onClick = onConfirm,
                    )
                    SecondaryButton(
                        label = stringResource(Res.string.account_switch_cancel),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .alpha(if (inProgress) 0.4f else 1f),
                        onClick = { if (!inProgress) onCancel() },
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // SecondaryButton does not expose an enabled flag; keep it non-interactive and
                    // visually dimmed while an account switch request is in flight.
                    SecondaryButton(
                        label = stringResource(Res.string.account_switch_cancel),
                        modifier =
                            Modifier
                                .weight(1f)
                                .alpha(if (inProgress) 0.4f else 1f),
                        onClick = { if (!inProgress) onCancel() },
                    )
                    PrimaryButton(
                        label = stringResource(Res.string.account_switch_confirm),
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                        enabled = !inProgress,
                        onClick = onConfirm,
                    )
                }
            }
        },
    )
}
