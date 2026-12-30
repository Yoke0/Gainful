package com.yoke.gainful.feature.account.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LabeledPasswordField
import com.yoke.gainful.designsystem.components.LabeledTextField
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.platform.platformImePadding
import com.yoke.gainful.feature.account.components.AccountDivider
import com.yoke.gainful.feature.account.components.AuthCard
import com.yoke.gainful.feature.account.components.AuthContentMaxWidth
import com.yoke.gainful.feature.account.components.AuthErrorRow
import com.yoke.gainful.feature.account.components.AuthFailureSnackbarEffect
import com.yoke.gainful.feature.account.components.AuthFieldError
import com.yoke.gainful.feature.account.components.AuthHero
import com.yoke.gainful.feature.account.components.AuthInfoCard
import com.yoke.gainful.feature.account.components.AuthSuccessScreen
import com.yoke.gainful.feature.account.components.AuthSummaryCard
import com.yoke.gainful.feature.account.components.AuthSummaryRow
import com.yoke.gainful.feature.account.components.OtpVerificationContent
import com.yoke.gainful.feature.account.components.PasswordStrengthMeter
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
import gainful.core.designsystem.generated.resources.ic_key
import gainful.core.designsystem.generated.resources.ic_lock
import gainful.core.designsystem.generated.resources.ic_mail
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.error_password_mismatch
import gainful.feature.account.generated.resources.error_password_too_long
import gainful.feature.account.generated.resources.error_password_too_short
import gainful.feature.account.generated.resources.forgot_password_back_login
import gainful.feature.account.generated.resources.forgot_password_confirm_hint
import gainful.feature.account.generated.resources.forgot_password_confirm_label
import gainful.feature.account.generated.resources.forgot_password_email_hero_subtitle
import gainful.feature.account.generated.resources.forgot_password_email_hero_title
import gainful.feature.account.generated.resources.forgot_password_email_hint
import gainful.feature.account.generated.resources.forgot_password_email_info
import gainful.feature.account.generated.resources.forgot_password_email_label
import gainful.feature.account.generated.resources.forgot_password_email_submit
import gainful.feature.account.generated.resources.forgot_password_email_submitting
import gainful.feature.account.generated.resources.forgot_password_error_confirm_required
import gainful.feature.account.generated.resources.forgot_password_error_email_required
import gainful.feature.account.generated.resources.forgot_password_error_ticket_invalid
import gainful.feature.account.generated.resources.forgot_password_go_login
import gainful.feature.account.generated.resources.forgot_password_new_hero_subtitle
import gainful.feature.account.generated.resources.forgot_password_new_hero_title
import gainful.feature.account.generated.resources.forgot_password_new_hint
import gainful.feature.account.generated.resources.forgot_password_new_info
import gainful.feature.account.generated.resources.forgot_password_new_label
import gainful.feature.account.generated.resources.forgot_password_new_submit
import gainful.feature.account.generated.resources.forgot_password_new_submitting
import gainful.feature.account.generated.resources.forgot_password_otp_change_email
import gainful.feature.account.generated.resources.forgot_password_otp_hero_subtitle
import gainful.feature.account.generated.resources.forgot_password_otp_hero_title
import gainful.feature.account.generated.resources.forgot_password_otp_info
import gainful.feature.account.generated.resources.forgot_password_otp_verify
import gainful.feature.account.generated.resources.forgot_password_otp_verifying
import gainful.feature.account.generated.resources.forgot_password_remember
import gainful.feature.account.generated.resources.forgot_password_success_email
import gainful.feature.account.generated.resources.forgot_password_success_message
import gainful.feature.account.generated.resources.forgot_password_success_notice
import gainful.feature.account.generated.resources.forgot_password_success_notice_value
import gainful.feature.account.generated.resources.forgot_password_success_session
import gainful.feature.account.generated.resources.forgot_password_success_session_value
import gainful.feature.account.generated.resources.forgot_password_success_step_title
import gainful.feature.account.generated.resources.forgot_password_success_title
import gainful.feature.account.generated.resources.forgot_password_title
import gainful.feature.account.generated.resources.register_error_email_invalid
import gainful.feature.account.generated.resources.register_otp_expired
import gainful.feature.account.generated.resources.register_otp_incomplete
import gainful.feature.account.generated.resources.register_otp_invalid
import gainful.feature.account.generated.resources.register_otp_invalid_attempts
import gainful.feature.account.generated.resources.register_otp_locked
import gainful.feature.account.generated.resources.register_password_meta
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun ForgotPasswordScreen(
    viewModel: ForgotPasswordViewModel,
    initialEmail: String = "",
    onBack: () -> Unit,
    onNavigateToLogin: (String) -> Unit,
    onDone: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    AuthFailureSnackbarEffect(
        failure = (uiState.error as? ForgotPasswordError.Failed)?.failure,
        onConsumed = { viewModel.onIntent(ForgotPasswordIntent.ClearError) },
    )
    LaunchedEffect(initialEmail) {
        if (initialEmail.isNotBlank()) {
            viewModel.onIntent(ForgotPasswordIntent.SetInitialEmail(initialEmail))
        }
    }
    ForgotPasswordContent(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onNavigateToLogin = onNavigateToLogin,
        onDone = onDone,
    )
}

@Composable
private fun ForgotPasswordContent(
    uiState: ForgotPasswordUiState,
    onIntent: (ForgotPasswordIntent) -> Unit,
    onBack: () -> Unit,
    onNavigateToLogin: (String) -> Unit,
    onDone: (String) -> Unit,
) {
    val otpFocus = remember { FocusRequester() }
    val emailFocus = remember { FocusRequester() }
    val newPasswordFocus = remember { FocusRequester() }
    val confirmPasswordFocus = remember { FocusRequester() }
    val emailState = rememberTextFieldState(uiState.email)
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    var syncInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.email) {
        val target = uiState.email
        val current = emailState.text.toString()
        if (!syncInitialized) {
            syncInitialized = true
            if (current.isNotBlank() && current != target) {
                onIntent(ForgotPasswordIntent.SetEmail(current))
                return@LaunchedEffect
            }
        }
        if (current != target) {
            emailState.edit {
                replace(0, length, target)
                selection = TextRange(target.length)
            }
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            now = Clock.System.now().toEpochMilliseconds()
            delay(1000.milliseconds)
        }
    }
    LaunchedEffect(uiState.step) {
        if (uiState.step == ForgotPasswordStep.OTP) {
            otpFocus.requestFocus()
        }
    }
    LaunchedEffect(uiState.validationAttempt) {
        if (uiState.validationAttempt == 0) return@LaunchedEffect
        when (uiState.step) {
            ForgotPasswordStep.EMAIL -> {
                if (AccountField.Email in uiState.visibleFieldErrors) {
                    emailFocus.requestFocus()
                }
            }

            ForgotPasswordStep.NEW_PASSWORD -> {
                when {
                    AccountField.NewPassword in uiState.visibleFieldErrors -> {
                        newPasswordFocus.requestFocus()
                    }

                    AccountField.ConfirmPassword in uiState.visibleFieldErrors -> {
                        confirmPasswordFocus.requestFocus()
                    }
                }
            }

            else -> {
                Unit
            }
        }
    }
    LaunchedEffect(uiState.completed) {
        if (uiState.completed) {
            onDone(uiState.email.trim())
        }
    }
    val backState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = backState,
        isBackEnabled = uiState.step != ForgotPasswordStep.EMAIL,
        onBackCompleted = {
            when (uiState.step) {
                ForgotPasswordStep.OTP,
                ForgotPasswordStep.NEW_PASSWORD,
                -> onIntent(ForgotPasswordIntent.BackToEmail)

                ForgotPasswordStep.SUCCESS -> onIntent(ForgotPasswordIntent.Complete)

                ForgotPasswordStep.EMAIL -> Unit
            }
        },
    )

    val stepTitle =
        when (uiState.step) {
            ForgotPasswordStep.SUCCESS -> stringResource(Res.string.forgot_password_success_step_title)
            else -> stringResource(Res.string.forgot_password_title)
        }
    val navigationIcon: (@Composable () -> Unit)? =
        when (uiState.step) {
            ForgotPasswordStep.EMAIL -> {
                { BackNavigationIcon(onClick = onBack, enabled = !uiState.isLoading) }
            }

            ForgotPasswordStep.OTP,
            ForgotPasswordStep.NEW_PASSWORD,
            -> {
                {
                    BackNavigationIcon(
                        onClick = { onIntent(ForgotPasswordIntent.BackToEmail) },
                        enabled = !uiState.isLoading,
                    )
                }
            }

            ForgotPasswordStep.SUCCESS -> {
                null
            }
        }

    GainfulScaffold(
        contentMaxWidth = AuthContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stepTitle,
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
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (uiState.step) {
                ForgotPasswordStep.EMAIL -> {
                    AuthHero(
                        icon = DsRes.drawable.ic_key,
                        title = stringResource(Res.string.forgot_password_email_hero_title),
                        subtitle = stringResource(Res.string.forgot_password_email_hero_subtitle),
                    )
                    AuthCard {
                        LabeledTextField(
                            initialText = uiState.email,
                            onTextChanged = { onIntent(ForgotPasswordIntent.SetEmail(it)) },
                            label = stringResource(Res.string.forgot_password_email_label),
                            placeholder = stringResource(Res.string.forgot_password_email_hint),
                            modifier = Modifier.fillMaxWidth(),
                            focusedBorderColor =
                                if (AccountField.Email in uiState.visibleFieldErrors) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            unfocusedBorderColor =
                                if (AccountField.Email in uiState.visibleFieldErrors) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            focusRequester = emailFocus,
                            enabled = !uiState.isLoading,
                            state = emailState,
                            reportInitialValue = false,
                            keyboardOptions =
                                KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    autoCorrectEnabled = false,
                                    capitalization = KeyboardCapitalization.None,
                                ),
                            inputTransformation =
                                InputTransformation.maxLengthTrim(AccountRules.EMAIL_MAX_LENGTH),
                            onFocusLost = {
                                onIntent(ForgotPasswordIntent.MarkFieldTouched(AccountField.Email))
                            },
                            shape = MaterialTheme.shapes.medium,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        forgotPasswordFieldErrorText(
                            AccountField.Email,
                            uiState.visibleFieldErrors[AccountField.Email],
                        )?.let { AuthFieldError(text = it) }
                        AuthInfoCard(text = stringResource(Res.string.forgot_password_email_info))
                        forgotPasswordErrorText(uiState.error)?.let { AuthErrorRow(text = it) }
                        PrimaryButton(
                            label =
                                if (uiState.isLoading) {
                                    stringResource(Res.string.forgot_password_email_submitting)
                                } else {
                                    stringResource(Res.string.forgot_password_email_submit)
                                },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !uiState.isLoading,
                            height = 48.dp,
                            shape = MaterialTheme.shapes.medium,
                            loading = uiState.isLoading,
                            onClick = { onIntent(ForgotPasswordIntent.SubmitEmail) },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.forgot_password_remember),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(Res.string.forgot_password_go_login),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier =
                                    Modifier
                                        .gainfulClickable(
                                            shape = MaterialTheme.shapes.small,
                                            enabled = !uiState.isLoading,
                                        ) {
                                            onNavigateToLogin(emailState.text.toString().trim())
                                        }
                                        .padding(start = 4.dp),
                            )
                        }
                    }
                }

                ForgotPasswordStep.OTP -> {
                    OtpVerificationContent(
                        heroIcon = DsRes.drawable.ic_mail,
                        heroTitle = stringResource(Res.string.forgot_password_otp_hero_title),
                        heroSubtitle =
                            stringResource(
                                Res.string.forgot_password_otp_hero_subtitle,
                                uiState.email,
                            ),
                        code = uiState.code,
                        onCodeChange = { onIntent(ForgotPasswordIntent.SetOtp(it)) },
                        errorText = forgotPasswordErrorText(uiState.error),
                        codeInvalid =
                            uiState.error == ForgotPasswordError.OtpIncomplete ||
                                uiState.error == ForgotPasswordError.OtpExpired ||
                                uiState.error == ForgotPasswordError.OtpLocked ||
                                uiState.error is ForgotPasswordError.OtpInvalid,
                        expiresAt = uiState.expiresAt,
                        resendAvailableAt = uiState.resendAvailableAt,
                        now = now,
                        isLoading = uiState.isLoading,
                        verifyLabel = stringResource(Res.string.forgot_password_otp_verify),
                        verifyingLabel = stringResource(Res.string.forgot_password_otp_verifying),
                        onVerify = { onIntent(ForgotPasswordIntent.SubmitOtp) },
                        onResend = { onIntent(ForgotPasswordIntent.ResendOtp) },
                        changeLabel = stringResource(Res.string.forgot_password_otp_change_email),
                        onChange = { onIntent(ForgotPasswordIntent.BackToEmail) },
                        infoText = stringResource(Res.string.forgot_password_otp_info),
                        focusRequester = otpFocus,
                    )
                }

                ForgotPasswordStep.NEW_PASSWORD -> {
                    AuthHero(
                        icon = DsRes.drawable.ic_lock,
                        title = stringResource(Res.string.forgot_password_new_hero_title),
                        subtitle = stringResource(Res.string.forgot_password_new_hero_subtitle),
                    )
                    AuthCard {
                        LabeledPasswordField(
                            initialText = uiState.newPassword,
                            onTextChanged = { onIntent(ForgotPasswordIntent.SetNewPassword(it)) },
                            label = stringResource(Res.string.forgot_password_new_label),
                            labelTrailing = {
                                Text(
                                    text = stringResource(Res.string.register_password_meta),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            placeholder = stringResource(Res.string.forgot_password_new_hint),
                            isPasswordVisible = uiState.isNewVisible,
                            onToggleVisibility = { onIntent(ForgotPasswordIntent.ToggleNewVisibility) },
                            modifier = Modifier.fillMaxWidth(),
                            focusedBorderColor =
                                if (AccountField.NewPassword in uiState.visibleFieldErrors) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            unfocusedBorderColor =
                                if (AccountField.NewPassword in uiState.visibleFieldErrors) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            focusRequester = newPasswordFocus,
                            enabled = !uiState.isLoading,
                            inputTransformation =
                                InputTransformation.maxLengthTrim(AccountRules.PASSWORD_MAX_LENGTH),
                            onFocusLost = {
                                onIntent(ForgotPasswordIntent.MarkFieldTouched(AccountField.NewPassword))
                            },
                            shape = MaterialTheme.shapes.medium,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        if (uiState.newPassword.isNotEmpty()) {
                            PasswordStrengthMeter(strength = uiState.passwordStrength)
                        }
                        forgotPasswordFieldErrorText(
                            AccountField.NewPassword,
                            uiState.visibleFieldErrors[AccountField.NewPassword],
                        )?.let { AuthFieldError(text = it) }
                        LabeledPasswordField(
                            initialText = uiState.confirmPassword,
                            onTextChanged = { onIntent(ForgotPasswordIntent.SetConfirmPassword(it)) },
                            label = stringResource(Res.string.forgot_password_confirm_label),
                            placeholder = stringResource(Res.string.forgot_password_confirm_hint),
                            isPasswordVisible = uiState.isConfirmVisible,
                            onToggleVisibility = { onIntent(ForgotPasswordIntent.ToggleConfirmVisibility) },
                            modifier = Modifier.fillMaxWidth(),
                            focusedBorderColor =
                                if (AccountField.ConfirmPassword in uiState.visibleFieldErrors) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            unfocusedBorderColor =
                                if (AccountField.ConfirmPassword in uiState.visibleFieldErrors) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            focusRequester = confirmPasswordFocus,
                            enabled = !uiState.isLoading,
                            inputTransformation =
                                InputTransformation.maxLengthTrim(AccountRules.PASSWORD_MAX_LENGTH),
                            onFocusLost = {
                                onIntent(ForgotPasswordIntent.MarkFieldTouched(AccountField.ConfirmPassword))
                            },
                            shape = MaterialTheme.shapes.medium,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        forgotPasswordFieldErrorText(
                            AccountField.ConfirmPassword,
                            uiState.visibleFieldErrors[AccountField.ConfirmPassword],
                        )?.let { AuthFieldError(text = it) }
                        AuthInfoCard(text = stringResource(Res.string.forgot_password_new_info))
                        forgotPasswordErrorText(uiState.error)?.let { AuthErrorRow(text = it) }
                        PrimaryButton(
                            label =
                                if (uiState.isLoading) {
                                    stringResource(Res.string.forgot_password_new_submitting)
                                } else {
                                    stringResource(Res.string.forgot_password_new_submit)
                                },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !uiState.isLoading,
                            height = 48.dp,
                            shape = MaterialTheme.shapes.medium,
                            loading = uiState.isLoading,
                            onClick = { onIntent(ForgotPasswordIntent.SubmitNewPassword) },
                        )
                    }
                }

                ForgotPasswordStep.SUCCESS -> {
                    AuthSuccessScreen(
                        title = stringResource(Res.string.forgot_password_success_title),
                        message = stringResource(Res.string.forgot_password_success_message),
                        actionLabel = stringResource(Res.string.forgot_password_back_login),
                        onAction = { onIntent(ForgotPasswordIntent.Complete) },
                        actionEnabled = !uiState.isLoading,
                    ) {
                        AuthSummaryCard {
                            AuthSummaryRow(
                                label = stringResource(Res.string.forgot_password_success_email),
                                value = uiState.email,
                            )
                            AccountDivider()
                            AuthSummaryRow(
                                label = stringResource(Res.string.forgot_password_success_session),
                                value = stringResource(Res.string.forgot_password_success_session_value),
                            )
                            AccountDivider()
                            AuthSummaryRow(
                                label = stringResource(Res.string.forgot_password_success_notice),
                                value = stringResource(Res.string.forgot_password_success_notice_value),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun forgotPasswordErrorText(error: ForgotPasswordError?): String? =
    when (error) {
        ForgotPasswordError.OtpIncomplete -> {
            stringResource(Res.string.register_otp_incomplete)
        }

        is ForgotPasswordError.OtpInvalid -> {
            val attempts = error.attemptsRemaining
            when {
                attempts == null -> stringResource(Res.string.register_otp_invalid)
                attempts <= 0 -> stringResource(Res.string.register_otp_locked)
                else -> stringResource(Res.string.register_otp_invalid_attempts, attempts)
            }
        }

        ForgotPasswordError.OtpExpired -> {
            stringResource(Res.string.register_otp_expired)
        }

        ForgotPasswordError.OtpLocked -> {
            stringResource(Res.string.register_otp_locked)
        }

        ForgotPasswordError.TicketInvalid -> {
            stringResource(Res.string.forgot_password_error_ticket_invalid)
        }

        is ForgotPasswordError.Failed -> {
            null
        }

        null -> {
            null
        }
    }

@Composable
private fun forgotPasswordFieldErrorText(
    field: AccountField,
    error: AccountFieldError?,
): String? =
    when (error) {
        null -> {
            null
        }

        AccountFieldError.Required -> {
            when (field) {
                AccountField.Email -> {
                    stringResource(Res.string.forgot_password_error_email_required)
                }

                AccountField.ConfirmPassword -> {
                    stringResource(Res.string.forgot_password_error_confirm_required)
                }

                else -> {
                    null
                }
            }
        }

        AccountFieldError.EmailInvalid -> {
            stringResource(Res.string.register_error_email_invalid)
        }

        AccountFieldError.PasswordTooShort -> {
            stringResource(Res.string.error_password_too_short)
        }

        AccountFieldError.PasswordTooLong -> {
            stringResource(Res.string.error_password_too_long)
        }

        AccountFieldError.PasswordMismatch -> {
            stringResource(Res.string.error_password_mismatch)
        }

        else -> {
            null
        }
    }
