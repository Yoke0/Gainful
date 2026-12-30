package com.yoke.gainful.feature.account.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulAdaptiveSheet
import com.yoke.gainful.designsystem.components.GainfulDialog
import com.yoke.gainful.designsystem.components.GainfulSheetFooter
import com.yoke.gainful.designsystem.components.GainfulTextButton
import com.yoke.gainful.designsystem.components.LabeledPasswordField
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.feature.account.components.AccountAvatar
import com.yoke.gainful.feature.account.components.AccountStatusBadge
import com.yoke.gainful.feature.account.components.AccountStatusTone
import com.yoke.gainful.feature.account.components.credentialErrorMessage
import com.yoke.gainful.feature.account.credential.CredentialError
import com.yoke.gainful.model.LocalAccount
import com.yoke.gainful.ui.GainfulModalSnackbarHost
import com.yoke.gainful.ui.SnackbarTone
import com.yoke.gainful.ui.failureMessageText
import com.yoke.gainful.ui.showGainfulSnackbar
import gainful.core.ui.generated.resources.cancel
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.account_entry_add
import gainful.feature.account.generated.resources.account_entry_current
import gainful.feature.account.generated.resources.account_entry_error_password_required
import gainful.feature.account.generated.resources.account_entry_error_remove_failed
import gainful.feature.account.generated.resources.account_entry_loading
import gainful.feature.account.generated.resources.account_entry_password_hint
import gainful.feature.account.generated.resources.account_entry_password_label
import gainful.feature.account.generated.resources.account_entry_remove
import gainful.feature.account.generated.resources.account_entry_remove_body
import gainful.feature.account.generated.resources.account_entry_remove_confirm
import gainful.feature.account.generated.resources.account_entry_remove_loading
import gainful.feature.account.generated.resources.account_entry_remove_title
import gainful.feature.account.generated.resources.account_entry_submit
import gainful.feature.account.generated.resources.account_entry_title
import gainful.feature.account.generated.resources.account_entry_verify_title
import gainful.feature.account.generated.resources.error_password_too_long
import org.jetbrains.compose.resources.stringResource
import gainful.core.ui.generated.resources.Res as UiRes

private enum class AccountEntryStep {
    List,
    Verify,
}

@Composable
internal fun AccountEntrySheet(
    uiState: AccountEntryUiState,
    onIntent: (AccountEntryIntent) -> Unit,
    onAddAccount: () -> Unit,
) {
    val step =
        if (uiState.selectedAccount != null) {
            AccountEntryStep.Verify
        } else {
            AccountEntryStep.List
        }
    val inProgress = uiState.isLoading || uiState.removeLoading
    val snackbarHostState = remember { SnackbarHostState() }
    val genericFailure =
        when (val error = uiState.error) {
            is AccountEntryError.Failed -> error.failure
            is AccountEntryError.Credential -> (error.error as? CredentialError.Failed)?.failure
            else -> null
        }
    val genericFailureText = genericFailure?.let { failureMessageText(it) }
    val account =
        when (step) {
            AccountEntryStep.Verify -> uiState.selectedAccount
            AccountEntryStep.List -> null
        }

    LaunchedEffect(uiState.error) {
        if (genericFailure != null && genericFailureText != null) {
            snackbarHostState.showGainfulSnackbar(
                message = genericFailureText,
                tone = SnackbarTone.Error,
            )
            onIntent(AccountEntryIntent.ClearError)
        }
    }

    GainfulAdaptiveSheet(
        onDismissRequest = { onIntent(AccountEntryIntent.Close) },
        dismissEnabled = !inProgress,
        feedback = { GainfulModalSnackbarHost(snackbarHostState) },
        header = {
            AccountEntryHeader(
                step = step,
                account = account,
                inProgress = inProgress,
                onIntent = onIntent,
            )
        },
        footer = {
            AccountEntryFooter(
                step = step,
                uiState = uiState,
                onIntent = onIntent,
                onAddAccount = onAddAccount,
            )
        },
    ) {
        when (step) {
            AccountEntryStep.List -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    uiState.accounts.forEach { account ->
                        AccountRow(
                            account = account,
                            isCurrent = account.id == uiState.currentAccountId,
                            onSelect = { onIntent(AccountEntryIntent.SelectAccount(account)) },
                            onRemove = { onIntent(AccountEntryIntent.RequestRemove(account)) },
                        )
                    }
                }
            }

            AccountEntryStep.Verify -> {
                VerifyAccountContent(
                    password = uiState.password,
                    isPasswordVisible = uiState.isPasswordVisible,
                    isLoading = uiState.isLoading,
                    error = uiState.error,
                    onIntent = onIntent,
                )
            }
        }
    }

    uiState.removeCandidate?.let { candidate ->
        RemoveAccountDialog(
            account = candidate,
            isLoading = uiState.removeLoading,
            error = uiState.removeError,
            onConfirm = { onIntent(AccountEntryIntent.SubmitRemove) },
            onDismiss = { onIntent(AccountEntryIntent.DismissRemove) },
        )
    }
}

@Composable
private fun AccountEntryHeader(
    step: AccountEntryStep,
    account: LocalAccount?,
    inProgress: Boolean,
    onIntent: (AccountEntryIntent) -> Unit,
) {
    when (step) {
        AccountEntryStep.List -> {
            Text(
                text = stringResource(Res.string.account_entry_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        AccountEntryStep.Verify -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BackNavigationIcon(
                    onClick = { onIntent(AccountEntryIntent.DismissSelection) },
                    enabled = !inProgress,
                )
                Text(
                    text = stringResource(Res.string.account_entry_verify_title, account?.username.orEmpty()),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AccountEntryFooter(
    step: AccountEntryStep,
    uiState: AccountEntryUiState,
    onIntent: (AccountEntryIntent) -> Unit,
    onAddAccount: () -> Unit,
) {
    when (step) {
        AccountEntryStep.List -> {
            GainfulSheetFooter(
                secondaryLabel = stringResource(Res.string.account_entry_add),
                onSecondary = {
                    onIntent(AccountEntryIntent.Close)
                    onAddAccount()
                },
            )
        }

        AccountEntryStep.Verify -> {
            GainfulSheetFooter(
                primaryLabel =
                    stringResource(
                        if (uiState.isLoading) {
                            Res.string.account_entry_loading
                        } else {
                            Res.string.account_entry_submit
                        },
                    ),
                onPrimary = { onIntent(AccountEntryIntent.Submit) },
                primaryEnabled = !uiState.isLoading,
                primaryLoading = uiState.isLoading,
            )
        }
    }
}

@Composable
private fun AccountRow(
    account: LocalAccount,
    isCurrent: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(
                    if (isCurrent) {
                        Modifier
                    } else {
                        Modifier.gainfulClickable(shape = MaterialTheme.shapes.medium, onClick = onSelect)
                    },
                ),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccountAvatar(
                username = account.username,
                avatarUrl = account.avatarUrl,
                accountId = account.id,
                selected = false,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = account.nickname ?: account.username,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isCurrent) {
                        AccountStatusBadge(
                            text = stringResource(Res.string.account_entry_current),
                            tone = AccountStatusTone.NEUTRAL,
                        )
                    }
                }
                Text(
                    text = "@${account.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GainfulTextButton(
                label = stringResource(Res.string.account_entry_remove),
                color = MaterialTheme.colorScheme.error,
                textStyle = MaterialTheme.typography.labelMedium,
                onClick = onRemove,
            )
        }
    }
}

@Composable
private fun VerifyAccountContent(
    password: String,
    isPasswordVisible: Boolean,
    isLoading: Boolean,
    error: AccountEntryError?,
    onIntent: (AccountEntryIntent) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LabeledPasswordField(
            initialText = password,
            onTextChanged = { onIntent(AccountEntryIntent.SetPassword(it)) },
            label = stringResource(Res.string.account_entry_password_label),
            isPasswordVisible = isPasswordVisible,
            onToggleVisibility = { onIntent(AccountEntryIntent.TogglePasswordVisibility) },
            placeholder = stringResource(Res.string.account_entry_password_hint),
            enabled = !isLoading,
            inputTransformation = InputTransformation.maxLengthTrim(AccountRules.PASSWORD_MAX_LENGTH),
        )
        AccountEntryErrorMessage(error = error)
    }
}

@Composable
private fun RemoveAccountDialog(
    account: LocalAccount,
    isLoading: Boolean,
    error: AccountEntryError?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText =
        when (error) {
            null -> null

            AccountEntryError.RemoveFailed -> stringResource(Res.string.account_entry_error_remove_failed)

            AccountEntryError.PasswordRequired,
            AccountEntryError.PasswordTooLong,
            -> null

            is AccountEntryError.Failed -> failureMessageText(error.failure)

            is AccountEntryError.Credential -> credentialErrorMessage(error.error)
        }

    LaunchedEffect(error) {
        if (error != null && errorText != null) {
            snackbarHostState.showGainfulSnackbar(
                message = errorText,
                tone = SnackbarTone.Error,
            )
        }
    }

    GainfulDialog(
        onDismiss = { if (!isLoading) onDismiss() },
        title = stringResource(Res.string.account_entry_remove_title, account.username),
        feedback = { GainfulModalSnackbarHost(snackbarHostState) },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.account_entry_remove_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        buttons = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(UiRes.string.cancel),
                    modifier =
                        Modifier
                            .weight(1f)
                            .alpha(if (isLoading) 0.4f else 1f),
                    onClick = { if (!isLoading) onDismiss() },
                )
                PrimaryButton(
                    label =
                        stringResource(
                            if (isLoading) {
                                Res.string.account_entry_remove_loading
                            } else {
                                Res.string.account_entry_remove_confirm
                            },
                        ),
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                    enabled = !isLoading,
                    loading = isLoading,
                    onClick = onConfirm,
                )
            }
        },
    )
}

@Composable
private fun AccountEntryErrorMessage(error: AccountEntryError?) {
    when (error) {
        null -> {}

        is AccountEntryError.Credential -> {
            if (error.error !is CredentialError.Failed) {
                Text(
                    text = credentialErrorMessage(error.error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        AccountEntryError.PasswordRequired -> {
            Text(
                text = stringResource(Res.string.account_entry_error_password_required),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        AccountEntryError.PasswordTooLong -> {
            Text(
                text = stringResource(Res.string.error_password_too_long),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        AccountEntryError.RemoveFailed -> {
            Unit
        }

        is AccountEntryError.Failed -> {
            Unit
        }
    }
}
