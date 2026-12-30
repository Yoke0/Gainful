package com.yoke.gainful.feature.account.login

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LabeledPasswordField
import com.yoke.gainful.designsystem.components.LabeledTextField
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.platform.platformImePadding
import com.yoke.gainful.feature.account.components.AuthCard
import com.yoke.gainful.feature.account.components.AuthContentMaxWidth
import com.yoke.gainful.feature.account.components.AuthErrorRow
import com.yoke.gainful.feature.account.components.AuthFailureSnackbarEffect
import com.yoke.gainful.feature.account.components.AuthFieldError
import com.yoke.gainful.feature.account.components.SavedAccountsRail
import com.yoke.gainful.feature.account.components.credentialErrorMessage
import com.yoke.gainful.feature.account.credential.CredentialError
import com.yoke.gainful.feature.account.navigation.LoginEntryMode
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_lock
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.error_password_too_long
import gainful.feature.account.generated.resources.login_add_card_title
import gainful.feature.account.generated.resources.login_add_hero_subtitle
import gainful.feature.account.generated.resources.login_add_hero_title
import gainful.feature.account.generated.resources.login_add_title
import gainful.feature.account.generated.resources.login_card_title
import gainful.feature.account.generated.resources.login_card_title_account
import gainful.feature.account.generated.resources.login_clear_username
import gainful.feature.account.generated.resources.login_error_already_signed_in
import gainful.feature.account.generated.resources.login_error_password_required
import gainful.feature.account.generated.resources.login_error_username_required
import gainful.feature.account.generated.resources.login_forgot_password
import gainful.feature.account.generated.resources.login_hero_subtitle
import gainful.feature.account.generated.resources.login_hero_title
import gainful.feature.account.generated.resources.login_loading
import gainful.feature.account.generated.resources.login_new_account
import gainful.feature.account.generated.resources.login_no_account
import gainful.feature.account.generated.resources.login_password_hint
import gainful.feature.account.generated.resources.login_password_label
import gainful.feature.account.generated.resources.login_register_link
import gainful.feature.account.generated.resources.login_saved_accounts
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
    onNavigateToForgotPassword: (String?) -> Unit,
    onLoginSuccess: () -> Unit,
    initialIdentifier: String = "",
    showBack: Boolean = true,
    mode: LoginEntryMode = LoginEntryMode.SignIn,
) {
    val uiState by viewModel.uiState.collectAsState()
    val genericFailure =
        ((uiState.error as? LoginError.Credential)?.error as? CredentialError.Failed)?.failure
    AuthFailureSnackbarEffect(
        failure = genericFailure,
        onConsumed = { viewModel.onIntent(LoginIntent.ClearError) },
    )

    LaunchedEffect(initialIdentifier) {
        if (initialIdentifier.isNotBlank()) {
            viewModel.onIntent(LoginIntent.SetInitialIdentifier(initialIdentifier))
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
        mode = mode,
    )
}

@Composable
private fun LoginScreen(
    uiState: LoginUiState,
    onIntent: (LoginIntent) -> Unit,
    onBack: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToForgotPassword: (String?) -> Unit,
    showBack: Boolean,
    mode: LoginEntryMode,
) {
    val identifierFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val identifierState = rememberTextFieldState(uiState.identifier)
    val passwordState = rememberTextFieldState(uiState.password)
    var syncInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.identifier) {
        val target = uiState.identifier
        val current = identifierState.text.toString()
        if (!syncInitialized) {
            syncInitialized = true
            if (current.isNotBlank() && current != target) {
                onIntent(LoginIntent.SetIdentifier(current))
                return@LaunchedEffect
            }
        }
        if (current != target) {
            identifierState.edit {
                replace(0, length, target)
                selection = TextRange(target.length)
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
        val error = uiState.error
        if (error is LoginError.Credential && error.error == CredentialError.InvalidCredentials) {
            passwordFocus.requestFocus()
        }
    }
    LaunchedEffect(uiState.validationAttempt) {
        if (uiState.validationAttempt == 0) return@LaunchedEffect
        when {
            AccountField.Identifier in uiState.visibleFieldErrors -> identifierFocus.requestFocus()
            AccountField.Password in uiState.visibleFieldErrors -> passwordFocus.requestFocus()
        }
    }

    val showSavedAccounts = mode == LoginEntryMode.SignIn
    val selectedAccount = if (showSavedAccounts) uiState.selectedAccount else null
    val cardTitle =
        if (selectedAccount != null && selectedAccount.length <= 14) {
            stringResource(Res.string.login_card_title_account, selectedAccount)
        } else {
            stringResource(
                if (mode == LoginEntryMode.AddAccount) {
                    Res.string.login_add_card_title
                } else {
                    Res.string.login_card_title
                },
            )
        }
    val errorText = loginErrorMessage(uiState)
    val serverInvalidCredentials =
        (uiState.error as? LoginError.Credential)?.error == CredentialError.InvalidCredentials
    val identifierInvalid =
        AccountField.Identifier in uiState.visibleFieldErrors || serverInvalidCredentials
    val passwordInvalid =
        AccountField.Password in uiState.visibleFieldErrors || serverInvalidCredentials
    val identifierError =
        loginFieldErrorText(AccountField.Identifier, uiState.visibleFieldErrors[AccountField.Identifier])
    val passwordError =
        loginFieldErrorText(AccountField.Password, uiState.visibleFieldErrors[AccountField.Password])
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
                title =
                    stringResource(
                        if (mode == LoginEntryMode.AddAccount) {
                            Res.string.login_add_title
                        } else {
                            Res.string.login_title
                        },
                    ),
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
                    text =
                        stringResource(
                            if (mode == LoginEntryMode.AddAccount) {
                                Res.string.login_add_hero_title
                            } else {
                                Res.string.login_hero_title
                            },
                        ),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text =
                        stringResource(
                            if (mode == LoginEntryMode.AddAccount) {
                                Res.string.login_add_hero_subtitle
                            } else {
                                Res.string.login_hero_subtitle
                            },
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (showSavedAccounts && uiState.savedAccounts.isNotEmpty()) {
                SavedAccountsRail(
                    accounts = uiState.savedAccounts,
                    selectedUsername = selectedAccount,
                    newAccountSelected = identifierState.text.isBlank(),
                    newAccountLabel = stringResource(Res.string.login_new_account),
                    contentDescription = stringResource(Res.string.login_saved_accounts),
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
                    initialText = uiState.identifier,
                    onTextChanged = { onIntent(LoginIntent.SetIdentifier(it)) },
                    label = stringResource(Res.string.login_username_label),
                    placeholder = stringResource(Res.string.login_username_hint),
                    modifier = Modifier.fillMaxWidth(),
                    focusedBorderColor =
                        if (identifierInvalid) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    unfocusedBorderColor =
                        if (identifierInvalid) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    imeAction = ImeAction.Next,
                    onKeyboardAction = KeyboardActionHandler { passwordFocus.requestFocus() },
                    focusRequester = identifierFocus,
                    enabled = !uiState.isLoading,
                    state = identifierState,
                    reportInitialValue = false,
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            capitalization = KeyboardCapitalization.None,
                        ),
                    onFocusLost = { onIntent(LoginIntent.MarkFieldTouched(AccountField.Identifier)) },
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    trailingIcon =
                        if (uiState.identifier.isNotEmpty()) {
                            {
                                ClearUsernameButton(
                                    enabled = !uiState.isLoading,
                                    onClick = {
                                        onIntent(LoginIntent.ClearIdentifier)
                                        identifierFocus.requestFocus()
                                    },
                                )
                            }
                        } else {
                            null
                        },
                )
                if (identifierError != null) {
                    AuthFieldError(text = identifierError)
                }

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
                    inputTransformation = InputTransformation.maxLengthTrim(AccountRules.PASSWORD_MAX_LENGTH),
                    onFocusLost = { onIntent(LoginIntent.MarkFieldTouched(AccountField.Password)) },
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
                if (passwordError != null) {
                    AuthFieldError(text = passwordError)
                }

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
                                .gainfulClickable(shape = MaterialTheme.shapes.small, enabled = !uiState.isLoading) {
                                    onNavigateToForgotPassword(
                                        identifierState.text.toString().trim().takeIf { AccountRules.isValidEmail(it) },
                                    )
                                }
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
                                .gainfulClickable(
                                    shape = MaterialTheme.shapes.small,
                                    enabled = !uiState.isLoading,
                                ) { onNavigateToRegister() }
                                .padding(start = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun loginErrorMessage(uiState: LoginUiState): String? =
    when (val error = uiState.error) {
        null -> {
            null
        }

        LoginError.AlreadySignedIn -> {
            stringResource(Res.string.login_error_already_signed_in)
        }

        is LoginError.Credential -> {
            if (error.error is CredentialError.Failed) {
                null
            } else {
                credentialErrorMessage(error.error)
            }
        }
    }

@Composable
private fun loginFieldErrorText(
    field: AccountField,
    error: AccountFieldError?,
): String? =
    when (error) {
        null -> {
            null
        }

        AccountFieldError.Required -> {
            when (field) {
                AccountField.Identifier -> {
                    stringResource(Res.string.login_error_username_required)
                }

                AccountField.Password -> {
                    stringResource(Res.string.login_error_password_required)
                }

                else -> {
                    null
                }
            }
        }

        AccountFieldError.PasswordTooLong -> {
            stringResource(Res.string.error_password_too_long)
        }

        else -> {
            null
        }
    }

@Composable
private fun ClearUsernameButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val clearLabel = stringResource(Res.string.login_clear_username)
    GainfulPlainTooltip(text = clearLabel) {
        Box(
            modifier =
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .gainfulClickable(shape = CircleShape, enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_close),
                contentDescription = clearLabel,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
