package com.yoke.gainful.feature.account.register

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.KeyboardActionHandler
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LabeledPasswordField
import com.yoke.gainful.designsystem.components.LabeledTextField
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.platformImePadding
import com.yoke.gainful.designsystem.theme.Green
import com.yoke.gainful.feature.account.components.AccountSwitchDialog
import com.yoke.gainful.ui.FailureMessage
import gainful.core.designsystem.generated.resources.ic_check
import gainful.core.designsystem.generated.resources.ic_user_add
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.error_agreement_required
import gainful.feature.account.generated.resources.error_password_mismatch
import gainful.feature.account.generated.resources.error_password_too_long
import gainful.feature.account.generated.resources.error_password_too_short
import gainful.feature.account.generated.resources.error_username_invalid
import gainful.feature.account.generated.resources.register_agreement_and
import gainful.feature.account.generated.resources.register_agreement_prefix
import gainful.feature.account.generated.resources.register_confirm_password_hint
import gainful.feature.account.generated.resources.register_confirm_password_label
import gainful.feature.account.generated.resources.register_email_hint
import gainful.feature.account.generated.resources.register_email_label
import gainful.feature.account.generated.resources.register_error_conflict
import gainful.feature.account.generated.resources.register_error_empty
import gainful.feature.account.generated.resources.register_error_session_expired
import gainful.feature.account.generated.resources.register_has_account
import gainful.feature.account.generated.resources.register_hero_subtitle
import gainful.feature.account.generated.resources.register_hero_title
import gainful.feature.account.generated.resources.register_loading
import gainful.feature.account.generated.resources.register_login_link
import gainful.feature.account.generated.resources.register_nickname_hint
import gainful.feature.account.generated.resources.register_nickname_label
import gainful.feature.account.generated.resources.register_nickname_length
import gainful.feature.account.generated.resources.register_password_hint
import gainful.feature.account.generated.resources.register_password_label
import gainful.feature.account.generated.resources.register_privacy_policy
import gainful.feature.account.generated.resources.register_submit
import gainful.feature.account.generated.resources.register_terms_of_service
import gainful.feature.account.generated.resources.register_title
import gainful.feature.account.generated.resources.strength_fair
import gainful.feature.account.generated.resources.strength_label
import gainful.feature.account.generated.resources.strength_medium
import gainful.feature.account.generated.resources.strength_strong
import gainful.feature.account.generated.resources.strength_weak
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

private const val TERMS_URL = "https://gainful.app/terms"
private const val PRIVACY_URL = "https://gainful.app/privacy"

@Composable
fun RegisterScreen(
    viewModel: RegisterViewModel,
    onBack: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onRegisterSuccess: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.registerSuccess) {
        if (uiState.registerSuccess) {
            onRegisterSuccess()
        }
    }

    RegisterScreen(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onNavigateToLogin = onNavigateToLogin,
    )
}

@Composable
private fun RegisterScreen(
    uiState: RegisterUiState,
    onIntent: (RegisterIntent) -> Unit,
    onBack: () -> Unit,
    onNavigateToLogin: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val confirmPasswordFocus = remember { FocusRequester() }

    GainfulScaffold(
        contentMaxWidth = PageContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(Res.string.register_title),
                navigationIcon = { BackNavigationIcon(onClick = onBack) },
            )
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    // Keep the scroll viewport above the keyboard so the focused field can be
                    // brought fully into view instead of being clipped by the IME.
                    .platformImePadding()
                    .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(32.dp))

            Box(
                modifier =
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(DsRes.drawable.ic_user_add),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(Res.string.register_hero_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(Res.string.register_hero_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(32.dp))

            LabeledTextField(
                initialText = uiState.username,
                onTextChanged = { onIntent(RegisterIntent.SetUsername(it)) },
                label = stringResource(Res.string.register_nickname_label),
                placeholder = stringResource(Res.string.register_nickname_hint),
                modifier = Modifier.fillMaxWidth(),
                imeAction = ImeAction.Next,
                onKeyboardAction = KeyboardActionHandler { emailFocus.requestFocus() },
            )
            Text(
                text = stringResource(Res.string.register_nickname_length),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
            )

            Spacer(modifier = Modifier.height(16.dp))

            LabeledTextField(
                initialText = uiState.email,
                onTextChanged = { onIntent(RegisterIntent.SetEmail(it)) },
                label = stringResource(Res.string.register_email_label),
                placeholder = stringResource(Res.string.register_email_hint),
                modifier = Modifier.fillMaxWidth(),
                imeAction = ImeAction.Next,
                focusRequester = emailFocus,
                onKeyboardAction = KeyboardActionHandler { passwordFocus.requestFocus() },
            )

            Spacer(modifier = Modifier.height(16.dp))

            LabeledPasswordField(
                initialText = uiState.password,
                onTextChanged = { onIntent(RegisterIntent.SetPassword(it)) },
                label = stringResource(Res.string.register_password_label),
                placeholder = stringResource(Res.string.register_password_hint),
                isPasswordVisible = uiState.isPasswordVisible,
                onToggleVisibility = { onIntent(RegisterIntent.TogglePasswordVisibility) },
                modifier = Modifier.fillMaxWidth(),
                imeAction = ImeAction.Next,
                focusRequester = passwordFocus,
                onKeyboardAction = KeyboardActionHandler { confirmPasswordFocus.requestFocus() },
            )

            if (uiState.password.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                PasswordStrengthIndicator(strength = uiState.passwordStrength)
            }

            Spacer(modifier = Modifier.height(16.dp))

            LabeledPasswordField(
                initialText = uiState.confirmPassword,
                onTextChanged = { onIntent(RegisterIntent.SetConfirmPassword(it)) },
                label = stringResource(Res.string.register_confirm_password_label),
                placeholder = stringResource(Res.string.register_confirm_password_hint),
                isPasswordVisible = uiState.isPasswordVisible,
                onToggleVisibility = { onIntent(RegisterIntent.TogglePasswordVisibility) },
                modifier = Modifier.fillMaxWidth(),
                focusedBorderColor =
                    if (uiState.passwordMismatch) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                unfocusedBorderColor =
                    if (uiState.passwordMismatch) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                imeAction = ImeAction.Done,
                focusRequester = confirmPasswordFocus,
                onKeyboardAction =
                    KeyboardActionHandler { performDefaultAction ->
                        performDefaultAction()
                        if (!uiState.isLoading) {
                            onIntent(RegisterIntent.Submit)
                        }
                    },
            )
            if (uiState.passwordMismatch) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.error_password_mismatch),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onIntent(RegisterIntent.ToggleAgreement) }
                        .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(24.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(
                                if (uiState.agreedToTerms) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.Transparent
                                },
                            )
                            .border(
                                width = 1.dp,
                                color =
                                    if (uiState.agreedToTerms) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                shape = MaterialTheme.shapes.extraSmall,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (uiState.agreedToTerms) {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.register_agreement_prefix),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(Res.string.register_terms_of_service),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { uriHandler.openUri(TERMS_URL) },
                    )
                    Text(
                        text = stringResource(Res.string.register_agreement_and),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(Res.string.register_privacy_policy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { uriHandler.openUri(PRIVACY_URL) },
                    )
                }
            }

            if (uiState.error != null) {
                Spacer(modifier = Modifier.height(8.dp))
                when (val error = uiState.error) {
                    RegisterError.EmptyFields -> {
                        Text(
                            text = stringResource(Res.string.register_error_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    RegisterError.UsernameInvalid -> {
                        Text(
                            text = stringResource(Res.string.error_username_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    RegisterError.PasswordMismatch -> {
                        Text(
                            text = stringResource(Res.string.error_password_mismatch),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    RegisterError.PasswordTooShort -> {
                        Text(
                            text = stringResource(Res.string.error_password_too_short),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    RegisterError.PasswordTooLong -> {
                        Text(
                            text = stringResource(Res.string.error_password_too_long),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    RegisterError.AgreementRequired -> {
                        Text(
                            text = stringResource(Res.string.error_agreement_required),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    RegisterError.Conflict -> {
                        Text(
                            text = stringResource(Res.string.register_error_conflict),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    RegisterError.SessionExpired -> {
                        Text(
                            text = stringResource(Res.string.register_error_session_expired),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is RegisterError.Failed -> {
                        FailureMessage(
                            failure = error.failure,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            PrimaryButton(
                label =
                    if (uiState.isLoading) {
                        stringResource(
                            Res.string.register_loading,
                        )
                    } else {
                        stringResource(Res.string.register_submit)
                    },
                modifier = Modifier.fillMaxWidth(),
                enabled = !uiState.isLoading,
                height = 48.dp,
                onClick = { onIntent(RegisterIntent.Submit) },
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.register_has_account),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(Res.string.register_login_link),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier
                            .clickable { onNavigateToLogin() }
                            .padding(start = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    uiState.accountSwitch?.let { prompt ->
        AccountSwitchDialog(
            prompt = prompt,
            inProgress = uiState.accountSwitchInProgress,
            failure = uiState.accountSwitchFailure,
            onConfirm = { onIntent(RegisterIntent.ConfirmAccountSwitch) },
            onConfirmKeep =
                if (prompt.unownedLocalData) {
                    { onIntent(RegisterIntent.KeepLocalDataAndLogin) }
                } else {
                    null
                },
            onCancel = { onIntent(RegisterIntent.CancelAccountSwitch) },
        )
    }
}

@Composable
private fun PasswordStrengthIndicator(strength: PasswordStrength) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(4) { index ->
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(
                                if (index < strength.level) {
                                    when (strength) {
                                        PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
                                        PasswordStrength.FAIR -> MaterialTheme.colorScheme.error
                                        PasswordStrength.MEDIUM -> MaterialTheme.colorScheme.primary
                                        PasswordStrength.STRONG -> Green
                                    }
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text =
                stringResource(Res.string.strength_label) +
                    stringResource(
                        when (strength) {
                            PasswordStrength.WEAK -> Res.string.strength_weak
                            PasswordStrength.FAIR -> Res.string.strength_fair
                            PasswordStrength.MEDIUM -> Res.string.strength_medium
                            PasswordStrength.STRONG -> Res.string.strength_strong
                        },
                    ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
