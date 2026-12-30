package com.yoke.gainful.feature.account.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
import gainful.core.designsystem.generated.resources.ic_lock
import gainful.core.designsystem.generated.resources.ic_mail
import gainful.core.designsystem.generated.resources.ic_shield
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.account_session_expired
import gainful.feature.account.generated.resources.change_email_cancel
import gainful.feature.account.generated.resources.change_email_continue
import gainful.feature.account.generated.resources.change_email_continuing
import gainful.feature.account.generated.resources.change_email_current_label
import gainful.feature.account.generated.resources.change_email_error_current_password
import gainful.feature.account.generated.resources.change_email_error_email_required
import gainful.feature.account.generated.resources.change_email_error_email_unavailable
import gainful.feature.account.generated.resources.change_email_error_password_required
import gainful.feature.account.generated.resources.change_email_error_same
import gainful.feature.account.generated.resources.change_email_hero_subtitle
import gainful.feature.account.generated.resources.change_email_hero_title
import gainful.feature.account.generated.resources.change_email_info
import gainful.feature.account.generated.resources.change_email_new_hint
import gainful.feature.account.generated.resources.change_email_new_label
import gainful.feature.account.generated.resources.change_email_otp_new_back
import gainful.feature.account.generated.resources.change_email_otp_new_hero_subtitle
import gainful.feature.account.generated.resources.change_email_otp_new_hero_title
import gainful.feature.account.generated.resources.change_email_otp_new_info
import gainful.feature.account.generated.resources.change_email_otp_new_step_title
import gainful.feature.account.generated.resources.change_email_otp_new_verify
import gainful.feature.account.generated.resources.change_email_otp_new_verifying
import gainful.feature.account.generated.resources.change_email_otp_old_change
import gainful.feature.account.generated.resources.change_email_otp_old_hero_subtitle
import gainful.feature.account.generated.resources.change_email_otp_old_hero_title
import gainful.feature.account.generated.resources.change_email_otp_old_info
import gainful.feature.account.generated.resources.change_email_otp_old_step_title
import gainful.feature.account.generated.resources.change_email_otp_old_verify
import gainful.feature.account.generated.resources.change_email_otp_old_verifying
import gainful.feature.account.generated.resources.change_email_password_hint
import gainful.feature.account.generated.resources.change_email_password_label
import gainful.feature.account.generated.resources.change_email_success_done
import gainful.feature.account.generated.resources.change_email_success_info
import gainful.feature.account.generated.resources.change_email_success_message
import gainful.feature.account.generated.resources.change_email_success_new
import gainful.feature.account.generated.resources.change_email_success_old
import gainful.feature.account.generated.resources.change_email_success_other
import gainful.feature.account.generated.resources.change_email_success_other_value
import gainful.feature.account.generated.resources.change_email_success_step_title
import gainful.feature.account.generated.resources.change_email_success_title
import gainful.feature.account.generated.resources.change_email_title
import gainful.feature.account.generated.resources.error_password_too_long
import gainful.feature.account.generated.resources.register_error_email_invalid
import gainful.feature.account.generated.resources.register_otp_expired
import gainful.feature.account.generated.resources.register_otp_incomplete
import gainful.feature.account.generated.resources.register_otp_invalid
import gainful.feature.account.generated.resources.register_otp_invalid_attempts
import gainful.feature.account.generated.resources.register_otp_locked
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun ChangeEmailScreen(
    viewModel: ChangeEmailViewModel,
    onBack: () -> Unit,
    onComplete: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    AuthFailureSnackbarEffect(
        failure = (uiState.error as? ChangeEmailError.Failed)?.failure,
        onConsumed = { viewModel.onIntent(ChangeEmailIntent.ClearError) },
    )
    ChangeEmailContent(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onComplete = onComplete,
    )
}

@Composable
private fun ChangeEmailContent(
    uiState: ChangeEmailUiState,
    onIntent: (ChangeEmailIntent) -> Unit,
    onBack: () -> Unit,
    onComplete: () -> Unit,
) {
    val otpFocus = remember { FocusRequester() }
    val newEmailFocus = remember { FocusRequester() }
    val currentPasswordFocus = remember { FocusRequester() }
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = Clock.System.now().toEpochMilliseconds()
            delay(1000.milliseconds)
        }
    }
    LaunchedEffect(uiState.step) {
        if (uiState.step == ChangeEmailStep.OTP_OLD || uiState.step == ChangeEmailStep.OTP_NEW) {
            otpFocus.requestFocus()
        }
    }
    LaunchedEffect(uiState.validationAttempt) {
        if (uiState.validationAttempt == 0 || uiState.step != ChangeEmailStep.FORM) {
            return@LaunchedEffect
        }
        when {
            AccountField.Email in uiState.visibleFieldErrors -> {
                newEmailFocus.requestFocus()
            }

            AccountField.CurrentPassword in uiState.visibleFieldErrors -> {
                currentPasswordFocus.requestFocus()
            }
        }
    }
    val backState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = backState,
        isBackEnabled = uiState.step != ChangeEmailStep.FORM,
        onBackCompleted = {
            when (uiState.step) {
                ChangeEmailStep.OTP_OLD,
                ChangeEmailStep.OTP_NEW,
                -> onIntent(ChangeEmailIntent.BackToForm)

                ChangeEmailStep.SUCCESS -> onComplete()

                ChangeEmailStep.FORM -> Unit
            }
        },
    )

    val stepTitle =
        when (uiState.step) {
            ChangeEmailStep.FORM -> stringResource(Res.string.change_email_title)
            ChangeEmailStep.OTP_OLD -> stringResource(Res.string.change_email_otp_old_step_title)
            ChangeEmailStep.OTP_NEW -> stringResource(Res.string.change_email_otp_new_step_title)
            ChangeEmailStep.SUCCESS -> stringResource(Res.string.change_email_success_step_title)
        }
    val navigationIcon: (@Composable () -> Unit)? =
        when (uiState.step) {
            ChangeEmailStep.FORM -> {
                { BackNavigationIcon(onClick = onBack, enabled = !uiState.isLoading) }
            }

            ChangeEmailStep.OTP_OLD,
            ChangeEmailStep.OTP_NEW,
            -> {
                {
                    BackNavigationIcon(
                        onClick = { onIntent(ChangeEmailIntent.BackToForm) },
                        enabled = !uiState.isLoading,
                    )
                }
            }

            ChangeEmailStep.SUCCESS -> {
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
                ChangeEmailStep.FORM -> {
                    AuthHero(
                        icon = DsRes.drawable.ic_mail,
                        title = stringResource(Res.string.change_email_hero_title),
                        subtitle = stringResource(Res.string.change_email_hero_subtitle),
                    )
                    AuthCard {
                        key(uiState.currentEmail) {
                            LabeledTextField(
                                initialText = uiState.currentEmail,
                                onTextChanged = {},
                                label = stringResource(Res.string.change_email_current_label),
                                readOnly = true,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !uiState.isLoading,
                                trailingIcon = {
                                    Icon(
                                        painter = painterResource(DsRes.drawable.ic_lock),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                shape = MaterialTheme.shapes.medium,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            )
                        }
                        LabeledTextField(
                            initialText = uiState.newEmail,
                            onTextChanged = { onIntent(ChangeEmailIntent.SetNewEmail(it)) },
                            label = stringResource(Res.string.change_email_new_label),
                            placeholder = stringResource(Res.string.change_email_new_hint),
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
                            focusRequester = newEmailFocus,
                            enabled = !uiState.isLoading,
                            keyboardOptions =
                                KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    autoCorrectEnabled = false,
                                    capitalization = KeyboardCapitalization.None,
                                ),
                            inputTransformation =
                                InputTransformation.maxLengthTrim(AccountRules.EMAIL_MAX_LENGTH),
                            onFocusLost = {
                                onIntent(ChangeEmailIntent.MarkFieldTouched(AccountField.Email))
                            },
                            shape = MaterialTheme.shapes.medium,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        changeEmailFieldErrorText(
                            AccountField.Email,
                            uiState.visibleFieldErrors[AccountField.Email],
                        )?.let { AuthFieldError(text = it) }
                        LabeledPasswordField(
                            initialText = uiState.currentPassword,
                            onTextChanged = { onIntent(ChangeEmailIntent.SetCurrentPassword(it)) },
                            label = stringResource(Res.string.change_email_password_label),
                            placeholder = stringResource(Res.string.change_email_password_hint),
                            isPasswordVisible = uiState.isCurrentPasswordVisible,
                            onToggleVisibility = { onIntent(ChangeEmailIntent.ToggleCurrentPasswordVisibility) },
                            modifier = Modifier.fillMaxWidth(),
                            focusedBorderColor =
                                if (AccountField.CurrentPassword in uiState.visibleFieldErrors ||
                                    uiState.error == ChangeEmailError.CurrentPasswordInvalid
                                ) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            unfocusedBorderColor =
                                if (AccountField.CurrentPassword in uiState.visibleFieldErrors ||
                                    uiState.error == ChangeEmailError.CurrentPasswordInvalid
                                ) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            focusRequester = currentPasswordFocus,
                            enabled = !uiState.isLoading,
                            inputTransformation =
                                InputTransformation.maxLengthTrim(AccountRules.PASSWORD_MAX_LENGTH),
                            onFocusLost = {
                                onIntent(
                                    ChangeEmailIntent.MarkFieldTouched(AccountField.CurrentPassword),
                                )
                            },
                            shape = MaterialTheme.shapes.medium,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        changeEmailFieldErrorText(
                            AccountField.CurrentPassword,
                            uiState.visibleFieldErrors[AccountField.CurrentPassword],
                        )?.let { AuthFieldError(text = it) }
                        AuthInfoCard(text = stringResource(Res.string.change_email_info))
                        changeEmailErrorText(uiState.error)?.let { AuthErrorRow(text = it) }
                        PrimaryButton(
                            label =
                                if (uiState.isLoading) {
                                    stringResource(Res.string.change_email_continuing)
                                } else {
                                    stringResource(Res.string.change_email_continue)
                                },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !uiState.isLoading,
                            height = 48.dp,
                            shape = MaterialTheme.shapes.medium,
                            loading = uiState.isLoading,
                            onClick = { onIntent(ChangeEmailIntent.SubmitForm) },
                        )
                        Text(
                            text = stringResource(Res.string.change_email_cancel),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .gainfulClickable(shape = MaterialTheme.shapes.small, enabled = !uiState.isLoading) { onBack() }
                                    .padding(4.dp),
                        )
                    }
                }

                ChangeEmailStep.OTP_OLD -> {
                    OtpVerificationContent(
                        heroIcon = DsRes.drawable.ic_shield,
                        heroTitle = stringResource(Res.string.change_email_otp_old_hero_title),
                        heroSubtitle =
                            stringResource(
                                Res.string.change_email_otp_old_hero_subtitle,
                                uiState.currentEmail,
                            ),
                        code = uiState.code,
                        onCodeChange = { onIntent(ChangeEmailIntent.SetOtp(it)) },
                        errorText = changeEmailErrorText(uiState.error),
                        codeInvalid =
                            uiState.error == ChangeEmailError.OtpIncomplete ||
                                uiState.error == ChangeEmailError.OtpExpired ||
                                uiState.error == ChangeEmailError.OtpLocked ||
                                uiState.error is ChangeEmailError.OtpInvalid,
                        expiresAt = uiState.expiresAt,
                        resendAvailableAt = uiState.resendAvailableAt,
                        now = now,
                        isLoading = uiState.isLoading,
                        verifyLabel = stringResource(Res.string.change_email_otp_old_verify),
                        verifyingLabel = stringResource(Res.string.change_email_otp_old_verifying),
                        onVerify = { onIntent(ChangeEmailIntent.SubmitOtpOld) },
                        onResend = { onIntent(ChangeEmailIntent.ResendOtp) },
                        changeLabel = stringResource(Res.string.change_email_otp_old_change),
                        onChange = { onIntent(ChangeEmailIntent.BackToForm) },
                        infoText = stringResource(Res.string.change_email_otp_old_info),
                        focusRequester = otpFocus,
                    )
                }

                ChangeEmailStep.OTP_NEW -> {
                    OtpVerificationContent(
                        heroIcon = DsRes.drawable.ic_mail,
                        heroTitle = stringResource(Res.string.change_email_otp_new_hero_title),
                        heroSubtitle =
                            stringResource(
                                Res.string.change_email_otp_new_hero_subtitle,
                                uiState.newEmail,
                            ),
                        code = uiState.code,
                        onCodeChange = { onIntent(ChangeEmailIntent.SetOtp(it)) },
                        errorText = changeEmailErrorText(uiState.error),
                        codeInvalid =
                            uiState.error == ChangeEmailError.OtpIncomplete ||
                                uiState.error == ChangeEmailError.OtpExpired ||
                                uiState.error == ChangeEmailError.OtpLocked ||
                                uiState.error is ChangeEmailError.OtpInvalid,
                        expiresAt = uiState.expiresAt,
                        resendAvailableAt = uiState.resendAvailableAt,
                        now = now,
                        isLoading = uiState.isLoading,
                        verifyLabel = stringResource(Res.string.change_email_otp_new_verify),
                        verifyingLabel = stringResource(Res.string.change_email_otp_new_verifying),
                        onVerify = { onIntent(ChangeEmailIntent.SubmitOtpNew) },
                        onResend = { onIntent(ChangeEmailIntent.ResendOtp) },
                        changeLabel = stringResource(Res.string.change_email_otp_new_back),
                        onChange = { onIntent(ChangeEmailIntent.BackToForm) },
                        infoText = stringResource(Res.string.change_email_otp_new_info),
                        focusRequester = otpFocus,
                    )
                }

                ChangeEmailStep.SUCCESS -> {
                    AuthSuccessScreen(
                        title = stringResource(Res.string.change_email_success_title),
                        message = stringResource(Res.string.change_email_success_message),
                        actionLabel = stringResource(Res.string.change_email_success_done),
                        onAction = onComplete,
                    ) {
                        AuthSummaryCard {
                            AuthSummaryRow(
                                label = stringResource(Res.string.change_email_success_old),
                                value = uiState.currentEmail,
                            )
                            AccountDivider()
                            AuthSummaryRow(
                                label = stringResource(Res.string.change_email_success_new),
                                value = uiState.newEmail,
                            )
                            AccountDivider()
                            AuthSummaryRow(
                                label = stringResource(Res.string.change_email_success_other),
                                value = stringResource(Res.string.change_email_success_other_value),
                            )
                        }
                        AuthInfoCard(text = stringResource(Res.string.change_email_success_info))
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun changeEmailErrorText(error: ChangeEmailError?): String? =
    when (error) {
        ChangeEmailError.CurrentPasswordInvalid -> {
            stringResource(Res.string.change_email_error_current_password)
        }

        ChangeEmailError.EmailUnavailable -> {
            stringResource(Res.string.change_email_error_email_unavailable)
        }

        ChangeEmailError.OtpIncomplete -> {
            stringResource(Res.string.register_otp_incomplete)
        }

        is ChangeEmailError.OtpInvalid -> {
            val attempts = error.attemptsRemaining
            when {
                attempts == null -> stringResource(Res.string.register_otp_invalid)
                attempts <= 0 -> stringResource(Res.string.register_otp_locked)
                else -> stringResource(Res.string.register_otp_invalid_attempts, attempts)
            }
        }

        ChangeEmailError.OtpExpired -> {
            stringResource(Res.string.register_otp_expired)
        }

        ChangeEmailError.OtpLocked -> {
            stringResource(Res.string.register_otp_locked)
        }

        ChangeEmailError.SessionExpired -> {
            stringResource(Res.string.account_session_expired)
        }

        is ChangeEmailError.Failed -> {
            null
        }

        null -> {
            null
        }
    }

@Composable
private fun changeEmailFieldErrorText(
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
                    stringResource(Res.string.change_email_error_email_required)
                }

                AccountField.CurrentPassword -> {
                    stringResource(Res.string.change_email_error_password_required)
                }

                else -> {
                    null
                }
            }
        }

        AccountFieldError.EmailInvalid -> {
            stringResource(Res.string.register_error_email_invalid)
        }

        AccountFieldError.EmailSameAsCurrent -> {
            stringResource(Res.string.change_email_error_same)
        }

        AccountFieldError.PasswordTooLong -> {
            stringResource(Res.string.error_password_too_long)
        }

        else -> {
            null
        }
    }
