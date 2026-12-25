package com.yoke.gainful.feature.account.login

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LabeledPasswordField
import com.yoke.gainful.designsystem.components.LabeledTextField
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.platformImePadding
import com.yoke.gainful.feature.account.components.AccountSwitchDialog
import com.yoke.gainful.feature.account.components.AuthCard
import com.yoke.gainful.feature.account.components.AuthContentMaxWidth
import com.yoke.gainful.feature.account.components.AuthErrorRow
import com.yoke.gainful.feature.account.components.RecentAccountsRail
import com.yoke.gainful.ui.failureMessageText
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_lock
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.login_card_title
import gainful.feature.account.generated.resources.login_card_title_account
import gainful.feature.account.generated.resources.login_clear_username
import gainful.feature.account.generated.resources.login_error_empty
import gainful.feature.account.generated.resources.login_error_invalid
import gainful.feature.account.generated.resources.login_error_password_required
import gainful.feature.account.generated.resources.login_error_session_expired
import gainful.feature.account.generated.resources.login_error_username_required
import gainful.feature.account.generated.resources.login_forgot_password
import gainful.feature.account.generated.resources.login_hero_subtitle
import gainful.feature.account.generated.resources.login_hero_title
import gainful.feature.account.generated.resources.login_loading
import gainful.feature.account.generated.resources.login_new_account
import gainful.feature.account.generated.resources.login_no_account
import gainful.feature.account.generated.resources.login_password_hint
import gainful.feature.account.generated.resources.login_password_label
import gainful.feature.account.generated.resources.login_recent_accounts
import gainful.feature.account.generated.resources.login_register_link
import gainful.feature.account.generated.resources.login_submit
import gainful.feature.account.generated.resources.login_title
import gainful.feature.account.generated.resources.login_username_hint
import gainful.feature.account.generated.resources.login_username_label
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onBack: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    onLoginSuccess: () -> Unit,
    initialUsername: String = "",
    showBack: Boolean = true,
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(initialUsername) {
        if (initialUsername.isNotBlank()) {
            viewModel.onIntent(LoginIntent.SetInitialUsername(initialUsername))
        }
    }

    LaunchedEffect(uiState.loginSuccess) {
        if (uiState.loginSuccess) {
            onLoginSuccess()
        }
    }

    LoginScreen(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onNavigateToRegister = onNavigateToRegister,
        onNavigateToForgotPassword = onNavigateToForgotPassword,
        showBack = showBack,
    )
}

@Composable
private fun LoginScreen(
    uiState: LoginUiState,
    onIntent: (LoginIntent) -> Unit,
    onBack: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    showBack: Boolean,
) {
    val usernameFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val usernameState = rememberTextFieldState(uiState.username)
    val passwordState = rememberTextFieldState(uiState.password)

    LaunchedEffect(uiState.username) {
        if (usernameState.text.toString() != uiState.username) {
            usernameState.edit {
                replace(0, length, uiState.username)
                selection = TextRange(uiState.username.length)
            }
        }
    }
    LaunchedEffect(uiState.password) {
        if (passwordState.text.toString() != uiState.password) {
            passwordState.edit {
                replace(0, length, uiState.password)
                selection = TextRange(uiState.password.length)
            }
        }
    }
    LaunchedEffect(uiState.error) {
        when (uiState.error) {
            LoginError.EmptyFields -> {
                if (uiState.username.isBlank()) {
                    usernameFocus.requestFocus()
                } else {
                    passwordFocus.requestFocus()
                }
            }

            LoginError.InvalidCredentials -> {
                passwordFocus.requestFocus()
            }

            else -> {
                Unit
            }
        }
    }

    val selectedAccount = uiState.selectedAccount
    val cardTitle =
        if (selectedAccount != null && selectedAccount.length <= 14) {
            stringResource(Res.string.login_card_title_account, selectedAccount)
        } else {
            stringResource(Res.string.login_card_title)
        }
    val errorText = loginErrorMessage(uiState)
    val usernameInvalid = LoginField.Username in uiState.invalidFields
    val passwordInvalid = LoginField.Password in uiState.invalidFields
    val navigationIcon: (@Composable () -> Unit)? =
        if (showBack) {
            { BackNavigationIcon(onClick = onBack, enabled = !uiState.isLoading) }
        } else {
            null
        }

    GainfulScaffold(
        contentMaxWidth = AuthContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(Res.string.login_title),
                navigationIcon = navigationIcon,
            )
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .platformImePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(Res.string.login_hero_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(Res.string.login_hero_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (uiState.recentAccounts.isNotEmpty()) {
                RecentAccountsRail(
                    accounts = uiState.recentAccounts,
                    selectedUsername = selectedAccount,
                    newAccountLabel = stringResource(Res.string.login_new_account),
                    contentDescription = stringResource(Res.string.login_recent_accounts),
                    onSelectionChanged = { username ->
                        focusManager.clearFocus()
                        if (username == null) {
                            onIntent(LoginIntent.SelectNewAccount)
                        } else {
                            onIntent(LoginIntent.SelectAccount(username))
                        }
                    },
                    enabled = !uiState.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            AuthCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = cardTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier =
                            Modifier
                                .size(36.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    MaterialTheme.shapes.medium,
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_lock),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                LabeledTextField(
                    initialText = uiState.username,
                    onTextChanged = { onIntent(LoginIntent.SetUsername(it)) },
                    label = stringResource(Res.string.login_username_label),
                    placeholder = stringResource(Res.string.login_username_hint),
                    modifier = Modifier.fillMaxWidth(),
                    focusedBorderColor =
                        if (usernameInvalid) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    unfocusedBorderColor =
                        if (usernameInvalid) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    imeAction = ImeAction.Next,
                    onKeyboardAction = KeyboardActionHandler { passwordFocus.requestFocus() },
                    focusRequester = usernameFocus,
                    enabled = !uiState.isLoading,
                    state = usernameState,
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    trailingIcon =
                        if (uiState.username.isNotEmpty()) {
                            {
                                ClearUsernameButton(
                                    enabled = !uiState.isLoading,
                                    onClick = {
                                        onIntent(LoginIntent.ClearUsername)
                                        usernameFocus.requestFocus()
                                    },
                                )
                            }
                        } else {
                            null
                        },
                )

                LabeledPasswordField(
                    initialText = uiState.password,
                    onTextChanged = { onIntent(LoginIntent.SetPassword(it)) },
                    label = stringResource(Res.string.login_password_label),
                    placeholder = stringResource(Res.string.login_password_hint),
                    isPasswordVisible = uiState.isPasswordVisible,
                    onToggleVisibility = { onIntent(LoginIntent.TogglePasswordVisibility) },
                    modifier = Modifier.fillMaxWidth(),
                    focusedBorderColor =
                        if (passwordInvalid) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    unfocusedBorderColor =
                        if (passwordInvalid) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    imeAction = ImeAction.Done,
                    focusRequester = passwordFocus,
                    onKeyboardAction =
                        KeyboardActionHandler { performDefaultAction ->
                            performDefaultAction()
                            if (!uiState.isLoading) {
                                onIntent(LoginIntent.Submit)
                            }
                        },
                    enabled = !uiState.isLoading,
                    state = passwordState,
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = stringResource(Res.string.login_forgot_password),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier =
                            Modifier
                                .clickable(enabled = !uiState.isLoading) { onNavigateToForgotPassword() }
                                .padding(vertical = 4.dp),
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 18.dp),
                ) {
                    if (errorText != null) {
                        AuthErrorRow(text = errorText)
                    }
                }

                PrimaryButton(
                    label =
                        if (uiState.isLoading) {
                            stringResource(Res.string.login_loading)
                        } else {
                            stringResource(Res.string.login_submit)
                        },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !uiState.isLoading,
                    height = 48.dp,
                    shape = MaterialTheme.shapes.medium,
                    loading = uiState.isLoading,
                    onClick = { onIntent(LoginIntent.Submit) },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.login_no_account),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(Res.string.login_register_link),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier =
                            Modifier
                                .clickable(enabled = !uiState.isLoading) { onNavigateToRegister() }
                                .padding(start = 4.dp),
                    )
                }
            }
        }
    }

    uiState.accountSwitch?.let { prompt ->
        AccountSwitchDialog(
            prompt = prompt,
            inProgress = uiState.accountSwitchInProgress,
            failure = uiState.accountSwitchFailure,
            onConfirm = { onIntent(LoginIntent.ConfirmAccountSwitch) },
            onConfirmKeep =
                if (prompt.unownedLocalData) {
                    { onIntent(LoginIntent.KeepLocalDataAndLogin) }
                } else {
                    null
                },
            onCancel = { onIntent(LoginIntent.CancelAccountSwitch) },
        )
    }
}

@Composable
private fun loginErrorMessage(uiState: LoginUiState): String? =
    when (val error = uiState.error) {
        null -> {
            null
        }

        LoginError.EmptyFields -> {
            when {
                uiState.username.isBlank() && uiState.password.isBlank() -> {
                    stringResource(Res.string.login_error_empty)
                }

                uiState.username.isBlank() -> {
                    stringResource(Res.string.login_error_username_required)
                }

                else -> {
                    stringResource(Res.string.login_error_password_required)
                }
            }
        }

        LoginError.InvalidCredentials -> {
            stringResource(Res.string.login_error_invalid)
        }

        LoginError.SessionExpired -> {
            stringResource(Res.string.login_error_session_expired)
        }

        is LoginError.Failed -> {
            failureMessageText(error.failure)
        }
    }

@Composable
private fun ClearUsernameButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_close),
            contentDescription = stringResource(Res.string.login_clear_username),
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
