package com.yoke.gainful.feature.account.entry

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.api.Failure
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.FormContentMaxWidth
import com.yoke.gainful.designsystem.components.GainfulDialog
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LabeledPasswordField
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.feature.account.components.AccountAvatar
import com.yoke.gainful.model.LocalAccount
import com.yoke.gainful.ui.FailureMessage
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.account_entry_add
import gainful.feature.account.generated.resources.account_entry_cancel
import gainful.feature.account.generated.resources.account_entry_loading
import gainful.feature.account.generated.resources.account_entry_password_hint
import gainful.feature.account.generated.resources.account_entry_password_label
import gainful.feature.account.generated.resources.account_entry_remove
import gainful.feature.account.generated.resources.account_entry_remove_body
import gainful.feature.account.generated.resources.account_entry_remove_cancel
import gainful.feature.account.generated.resources.account_entry_remove_confirm
import gainful.feature.account.generated.resources.account_entry_remove_loading
import gainful.feature.account.generated.resources.account_entry_remove_password_hint
import gainful.feature.account.generated.resources.account_entry_remove_password_label
import gainful.feature.account.generated.resources.account_entry_remove_title
import gainful.feature.account.generated.resources.account_entry_submit
import gainful.feature.account.generated.resources.account_entry_subtitle
import gainful.feature.account.generated.resources.account_entry_title
import gainful.feature.account.generated.resources.account_entry_verify_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun AccountEntryScreen(
    viewModel: AccountEntryViewModel,
    onAddAccount: () -> Unit,
    onBack: (() -> Unit)? = null,
    onAccountEntered: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(uiState.loginSuccess) {
        if (uiState.loginSuccess) onAccountEntered()
    }
    AccountEntryScreen(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onAddAccount = onAddAccount,
        onBack = onBack,
    )
}

@Composable
private fun AccountEntryScreen(
    uiState: AccountEntryUiState,
    onIntent: (AccountEntryIntent) -> Unit,
    onAddAccount: () -> Unit,
    onBack: (() -> Unit)?,
) {
    GainfulScaffold(
        contentMaxWidth = FormContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(Res.string.account_entry_title),
                navigationIcon = onBack?.let { { BackNavigationIcon(onClick = it) } },
            )
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(Res.string.account_entry_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            uiState.accounts.forEach { account ->
                AccountRow(
                    account = account,
                    onClick = { onIntent(AccountEntryIntent.SelectAccount(account)) },
                    onRemove = { onIntent(AccountEntryIntent.RequestRemove(account)) },
                )
            }
            PrimaryButton(
                label = stringResource(Res.string.account_entry_add),
                modifier = Modifier.fillMaxWidth(),
                onClick = onAddAccount,
            )
        }
    }

    uiState.selectedAccount?.let { account ->
        VerifyAccountDialog(
            account = account,
            password = uiState.password,
            isPasswordVisible = uiState.isPasswordVisible,
            isLoading = uiState.isLoading,
            error = uiState.error,
            onIntent = onIntent,
        )
    }
    uiState.removeCandidate?.let { account ->
        RemoveAccountDialog(
            account = account,
            password = uiState.removePassword,
            isPasswordVisible = uiState.removePasswordVisible,
            isLoading = uiState.removeLoading,
            error = uiState.removeError,
            onIntent = onIntent,
        )
    }
}

@Composable
private fun AccountRow(
    account: LocalAccount,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccountAvatar(
                username = account.username,
                avatarUrl = account.avatarUrl,
                selected = false,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = account.nickname ?: account.username,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "@${account.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(
                onClick = onRemove,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(
                    text = stringResource(Res.string.account_entry_remove),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun VerifyAccountDialog(
    account: LocalAccount,
    password: String,
    isPasswordVisible: Boolean,
    isLoading: Boolean,
    error: Failure?,
    onIntent: (AccountEntryIntent) -> Unit,
) {
    GainfulDialog(
        onDismiss = {
            if (!isLoading) onIntent(AccountEntryIntent.DismissSelection)
        },
        title = stringResource(Res.string.account_entry_verify_title, account.username),
        content = {
            LabeledPasswordField(
                initialText = password,
                onTextChanged = { onIntent(AccountEntryIntent.SetPassword(it)) },
                label = stringResource(Res.string.account_entry_password_label),
                isPasswordVisible = isPasswordVisible,
                onToggleVisibility = { onIntent(AccountEntryIntent.TogglePasswordVisibility) },
                placeholder = stringResource(Res.string.account_entry_password_hint),
                enabled = !isLoading,
            )
            error?.let {
                FailureMessage(
                    failure = it,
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
                    label = stringResource(Res.string.account_entry_cancel),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (!isLoading) onIntent(AccountEntryIntent.DismissSelection)
                    },
                )
                PrimaryButton(
                    label =
                        stringResource(
                            if (isLoading) {
                                Res.string.account_entry_loading
                            } else {
                                Res.string.account_entry_submit
                            },
                        ),
                    modifier = Modifier.weight(1f),
                    enabled = !isLoading && password.isNotBlank(),
                    onClick = { onIntent(AccountEntryIntent.Submit) },
                )
            }
        },
    )
}

@Composable
private fun RemoveAccountDialog(
    account: LocalAccount,
    password: String,
    isPasswordVisible: Boolean,
    isLoading: Boolean,
    error: Failure?,
    onIntent: (AccountEntryIntent) -> Unit,
) {
    GainfulDialog(
        onDismiss = {
            if (!isLoading) onIntent(AccountEntryIntent.DismissRemove)
        },
        title = stringResource(Res.string.account_entry_remove_title, account.username),
        content = {
            Text(
                text = stringResource(Res.string.account_entry_remove_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
            LabeledPasswordField(
                initialText = password,
                onTextChanged = { onIntent(AccountEntryIntent.SetRemovePassword(it)) },
                label = stringResource(Res.string.account_entry_remove_password_label),
                isPasswordVisible = isPasswordVisible,
                onToggleVisibility = { onIntent(AccountEntryIntent.ToggleRemovePasswordVisibility) },
                placeholder = stringResource(Res.string.account_entry_remove_password_hint),
                enabled = !isLoading,
            )
            error?.let {
                FailureMessage(
                    failure = it,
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
                    label = stringResource(Res.string.account_entry_remove_cancel),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (!isLoading) onIntent(AccountEntryIntent.DismissRemove)
                    },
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
                    enabled = !isLoading && password.isNotBlank(),
                    onClick = { onIntent(AccountEntryIntent.SubmitRemove) },
                )
            }
        },
    )
}
