package com.yoke.gainful.feature.account.register

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.ConfirmDialog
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
import com.yoke.gainful.feature.account.components.AuthSuccessScreen
import com.yoke.gainful.feature.account.components.AuthSummaryCard
import com.yoke.gainful.feature.account.components.AuthSummaryRow
import com.yoke.gainful.feature.account.components.OtpVerificationContent
import com.yoke.gainful.feature.account.components.PasswordStrengthMeter
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
import com.yoke.gainful.feature.legal.LegalDocument
import gainful.core.designsystem.generated.resources.ic_check
import gainful.core.designsystem.generated.resources.ic_mail
import gainful.core.designsystem.generated.resources.ic_user_add
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.error_agreement_required
import gainful.feature.account.generated.resources.error_password_mismatch
import gainful.feature.account.generated.resources.error_password_too_long
import gainful.feature.account.generated.resources.error_password_too_short
import gainful.feature.account.generated.resources.error_username_invalid
import gainful.feature.account.generated.resources.profile_email
import gainful.feature.account.generated.resources.profile_email_verified
import gainful.feature.account.generated.resources.profile_username
import gainful.feature.account.generated.resources.register_agreement_and
import gainful.feature.account.generated.resources.register_agreement_prefix
import gainful.feature.account.generated.resources.register_confirm_password_hint
import gainful.feature.account.generated.resources.register_confirm_password_label
import gainful.feature.account.generated.resources.register_email_hint
import gainful.feature.account.generated.resources.register_email_label
import gainful.feature.account.generated.resources.register_enter_app
import gainful.feature.account.generated.resources.register_entering_app
import gainful.feature.account.generated.resources.register_error_confirm_password_required
import gainful.feature.account.generated.resources.register_error_conflict
import gainful.feature.account.generated.resources.register_error_conflict_edit_first
import gainful.feature.account.generated.resources.register_error_email_invalid
import gainful.feature.account.generated.resources.register_error_email_required
import gainful.feature.account.generated.resources.register_error_email_taken
import gainful.feature.account.generated.resources.register_error_session_expired
import gainful.feature.account.generated.resources.register_error_username_required
import gainful.feature.account.generated.resources.register_error_username_taken
import gainful.feature.account.generated.resources.register_guest_import_body
import gainful.feature.account.generated.resources.register_guest_import_confirm
import gainful.feature.account.generated.resources.register_guest_import_skip
import gainful.feature.account.generated.resources.register_guest_import_title
import gainful.feature.account.generated.resources.register_has_account
import gainful.feature.account.generated.resources.register_hero_subtitle
import gainful.feature.account.generated.resources.register_hero_title
import gainful.feature.account.generated.resources.register_loading
import gainful.feature.account.generated.resources.register_login_link
import gainful.feature.account.generated.resources.register_nickname_hint
import gainful.feature.account.generated.resources.register_nickname_label
import gainful.feature.account.generated.resources.register_otp_change_email
import gainful.feature.account.generated.resources.register_otp_expired
import gainful.feature.account.generated.resources.register_otp_incomplete
import gainful.feature.account.generated.resources.register_otp_info
import gainful.feature.account.generated.resources.register_otp_invalid
import gainful.feature.account.generated.resources.register_otp_invalid_attempts
import gainful.feature.account.generated.resources.register_otp_locked
import gainful.feature.account.generated.resources.register_otp_step_title
import gainful.feature.account.generated.resources.register_otp_subtitle
import gainful.feature.account.generated.resources.register_otp_title
import gainful.feature.account.generated.resources.register_otp_verify
import gainful.feature.account.generated.resources.register_otp_verifying
import gainful.feature.account.generated.resources.register_password_hint
import gainful.feature.account.generated.resources.register_password_label
import gainful.feature.account.generated.resources.register_password_meta
import gainful.feature.account.generated.resources.register_privacy_policy
import gainful.feature.account.generated.resources.register_submit
import gainful.feature.account.generated.resources.register_success_message
import gainful.feature.account.generated.resources.register_success_status
import gainful.feature.account.generated.resources.register_success_step_title
import gainful.feature.account.generated.resources.register_success_title
import gainful.feature.account.generated.resources.register_terms_of_service
import gainful.feature.account.generated.resources.register_title
import gainful.feature.account.generated.resources.register_username_meta
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun RegisterScreen(
    viewModel: RegisterViewModel,
    onBack: () -> Unit,
    onNavigateToLogin: (String?) -> Unit,
    onNavigateToForgotPassword: (String) -> Unit,
    onReturnToCurrentAccount: () -> Unit,
    onNavigateToLegal: (LegalDocument) -> Unit,
    onRegisterSuccess: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    AuthFailureSnackbarEffect(
        failure = (uiState.error as? RegisterError.Failed)?.failure,
        onConsumed = { viewModel.onIntent(RegisterIntent.ClearError) },
    )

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
        onNavigateToForgotPassword = onNavigateToForgotPassword,
        onReturnToCurrentAccount = onReturnToCurrentAccount,
        onNavigateToLegal = onNavigateToLegal,
    )

    if (uiState.showGuestImportPrompt && !uiState.isLoading) {
        ConfirmDialog(
            title = stringResource(Res.string.register_guest_import_title),
            confirmText = stringResource(Res.string.register_guest_import_confirm),
            dismissText = stringResource(Res.string.register_guest_import_skip),
            onConfirm = { viewModel.onIntent(RegisterIntent.ImportGuestTransactions) },
            onDismiss = { viewModel.onIntent(RegisterIntent.SkipGuestImport) },
            confirmColor = MaterialTheme.colorScheme.primary,
            confirmContentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Text(
                text =
                    stringResource(
                        Res.string.register_guest_import_body,
                        uiState.guestTransactionCount,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RegisterScreen(
    uiState: RegisterUiState,
    onIntent: (RegisterIntent) -> Unit,
    onBack: () -> Unit,
    onNavigateToLogin: (String?) -> Unit,
    onNavigateToForgotPassword: (String) -> Unit,
    onReturnToCurrentAccount: () -> Unit,
    onNavigateToLegal: (LegalDocument) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val usernameFocus = remember { FocusRequester() }
    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val confirmPasswordFocus = remember { FocusRequester() }
    val otpFocus = remember { FocusRequester() }
    val conflictFocus = remember { FocusRequester() }
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = Clock.System.now().toEpochMilliseconds()
            delay(1000.milliseconds)
        }
    }
    LaunchedEffect(uiState.step) {
        when (uiState.step) {
            RegisterStep.FORM -> {
                val conflict = uiState.error as? RegisterError.Conflict
                if (conflict != null) {
                    val details = conflict.details
                    if (details?.usernameRegistered == true && details.emailRegistered != true) {
                        usernameFocus.requestFocus()
                    } else {
                        emailFocus.requestFocus()
                    }
                }
            }

            RegisterStep.VERIFY -> {
                otpFocus.requestFocus()
            }

            RegisterStep.CONFLICT -> {
                focusManager.clearFocus()
                conflictFocus.requestFocus()
            }

            else -> {}
        }
    }
    val backState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = backState,
        isBackEnabled = uiState.step != RegisterStep.FORM,
        onBackCompleted = { onIntent(RegisterIntent.BackToForm) },
    )

    val error = uiState.error
    val conflictDetails = (error as? RegisterError.Conflict)?.details
    val conflictEmailInvalid = error is RegisterError.Conflict && conflictDetails?.emailRegistered == true
    val conflictUsernameInvalid = error is RegisterError.Conflict && conflictDetails?.usernameRegistered == true
    val usernameInvalid =
        AccountField.Username in uiState.visibleFieldErrors || conflictUsernameInvalid
    val emailInvalid =
        AccountField.Email in uiState.visibleFieldErrors || conflictEmailInvalid
    val passwordInvalid = AccountField.NewPassword in uiState.visibleFieldErrors
    val confirmInvalid = AccountField.ConfirmPassword in uiState.visibleFieldErrors
    val agreementInvalid = AccountField.Agreement in uiState.visibleFieldErrors

    val usernameError =
        when {
            conflictUsernameInvalid -> {
                stringResource(Res.string.register_error_username_taken)
            }

            else -> {
                registerFieldErrorText(
                    AccountField.Username,
                    uiState.visibleFieldErrors[AccountField.Username],
                )
            }
        }
    val emailError =
        when {
            conflictEmailInvalid -> {
                stringResource(Res.string.register_error_email_taken)
            }

            else -> {
                registerFieldErrorText(AccountField.Email, uiState.visibleFieldErrors[AccountField.Email])
            }
        }
    val passwordError =
        registerFieldErrorText(
            AccountField.NewPassword,
            uiState.visibleFieldErrors[AccountField.NewPassword],
        )
    val confirmError =
        registerFieldErrorText(
            AccountField.ConfirmPassword,
            uiState.visibleFieldErrors[AccountField.ConfirmPassword],
        )
    val agreementError =
        registerFieldErrorText(
            AccountField.Agreement,
            uiState.visibleFieldErrors[AccountField.Agreement],
        )
    val formErrorText =
        if (uiState.conflictEditRequired) {
            stringResource(Res.string.register_error_conflict_edit_first)
        } else {
            when (error) {
                is RegisterError.Conflict -> {
                    if (conflictDetails == null) {
                        stringResource(Res.string.register_error_conflict)
                    } else {
                        null
                    }
                }

                RegisterError.SessionExpired -> {
                    stringResource(Res.string.register_error_session_expired)
                }

                is RegisterError.Failed -> {
                    null
                }

                else -> {
                    null
                }
            }
        }

    LaunchedEffect(error, uiState.step) {
        when (error) {
            RegisterError.OtpIncomplete,
            is RegisterError.OtpInvalid,
            RegisterError.OtpExpired,
            RegisterError.OtpLocked,
            -> {
                if (uiState.step == RegisterStep.VERIFY) otpFocus.requestFocus()
            }

            else -> {}
        }
    }
    LaunchedEffect(uiState.validationAttempt) {
        if (uiState.validationAttempt == 0 || uiState.step != RegisterStep.FORM) return@LaunchedEffect
        when {
            AccountField.Username in uiState.visibleFieldErrors -> usernameFocus.requestFocus()
            AccountField.Email in uiState.visibleFieldErrors -> emailFocus.requestFocus()
            AccountField.NewPassword in uiState.visibleFieldErrors -> passwordFocus.requestFocus()
            AccountField.ConfirmPassword in uiState.visibleFieldErrors -> confirmPasswordFocus.requestFocus()
        }
    }

    val stepTitle =
        when (uiState.step) {
            RegisterStep.FORM -> stringResource(Res.string.register_title)
            RegisterStep.VERIFY -> stringResource(Res.string.register_otp_step_title)
            RegisterStep.CONFLICT -> stringResource(Res.string.register_title)
            RegisterStep.SUCCESS -> stringResource(Res.string.register_success_step_title)
        }
    val navigationIcon: (@Composable () -> Unit)? =
        when (uiState.step) {
            RegisterStep.FORM -> {
                { BackNavigationIcon(onClick = onBack, enabled = !uiState.isLoading) }
            }

            RegisterStep.VERIFY -> {
                {
                    BackNavigationIcon(
                        onClick = { onIntent(RegisterIntent.BackToForm) },
                        enabled = !uiState.isLoading,
                    )
                }
            }

            RegisterStep.CONFLICT -> {
                {
                    BackNavigationIcon(
                        onClick = { onIntent(RegisterIntent.BackToForm) },
                        enabled = !uiState.isLoading,
                    )
                }
            }

            RegisterStep.SUCCESS -> {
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
                RegisterStep.FORM -> {
                    AuthHero(
                        icon = DsRes.drawable.ic_user_add,
                        title = stringResource(Res.string.register_hero_title),
                        subtitle = stringResource(Res.string.register_hero_subtitle),
                    )

                    AuthCard {
                        LabeledTextField(
                            initialText = uiState.username,
                            onTextChanged = { onIntent(RegisterIntent.SetUsername(it)) },
                            label = stringResource(Res.string.register_nickname_label),
                            placeholder = stringResource(Res.string.register_nickname_hint),
                            labelTrailing = {
                                Text(
                                    text = stringResource(Res.string.register_username_meta),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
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
                            onKeyboardAction = KeyboardActionHandler { emailFocus.requestFocus() },
                            focusRequester = usernameFocus,
                            enabled = !uiState.isLoading,
                            keyboardOptions =
                                KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    capitalization = KeyboardCapitalization.None,
                                ),
                            inputTransformation =
                                InputTransformation.maxLengthTrim(AccountRules.USERNAME_MAX_LENGTH),
                            onFocusLost = {
                                onIntent(RegisterIntent.MarkFieldTouched(AccountField.Username))
                            },
                            shape = MaterialTheme.shapes.medium,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        if (usernameError != null) {
                            AuthFieldError(text = usernameError)
                        }

                        LabeledTextField(
                            initialText = uiState.email,
                            onTextChanged = { onIntent(RegisterIntent.SetEmail(it)) },
                            label = stringResource(Res.string.register_email_label),
                            placeholder = stringResource(Res.string.register_email_hint),
                            modifier = Modifier.fillMaxWidth(),
                            focusedBorderColor =
                                if (emailInvalid) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            unfocusedBorderColor =
                                if (emailInvalid) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            imeAction = ImeAction.Next,
                            focusRequester = emailFocus,
                            onKeyboardAction = KeyboardActionHandler { passwordFocus.requestFocus() },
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
                                onIntent(RegisterIntent.MarkFieldTouched(AccountField.Email))
                            },
                            shape = MaterialTheme.shapes.medium,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        if (emailError != null) {
                            AuthFieldError(text = emailError)
                        }

                        LabeledPasswordField(
                            initialText = uiState.password,
                            onTextChanged = { onIntent(RegisterIntent.SetPassword(it)) },
                            label = stringResource(Res.string.register_password_label),
                            placeholder = stringResource(Res.string.register_password_hint),
                            labelTrailing = {
                                Text(
                                    text = stringResource(Res.string.register_password_meta),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            isPasswordVisible = uiState.isPasswordVisible,
                            onToggleVisibility = { onIntent(RegisterIntent.TogglePasswordVisibility) },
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
                            imeAction = ImeAction.Next,
                            focusRequester = passwordFocus,
                            onKeyboardAction = KeyboardActionHandler { confirmPasswordFocus.requestFocus() },
                            enabled = !uiState.isLoading,
                            inputTransformation =
                                InputTransformation.maxLengthTrim(AccountRules.PASSWORD_MAX_LENGTH),
                            onFocusLost = {
                                onIntent(RegisterIntent.MarkFieldTouched(AccountField.NewPassword))
                            },
                            shape = MaterialTheme.shapes.medium,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        if (uiState.password.isNotEmpty()) {
                            PasswordStrengthMeter(strength = uiState.passwordStrength)
                        }
                        if (passwordError != null) {
                            AuthFieldError(text = passwordError)
                        }

                        LabeledPasswordField(
                            initialText = uiState.confirmPassword,
                            onTextChanged = { onIntent(RegisterIntent.SetConfirmPassword(it)) },
                            label = stringResource(Res.string.register_confirm_password_label),
                            placeholder = stringResource(Res.string.register_confirm_password_hint),
                            isPasswordVisible = uiState.isPasswordVisible,
                            onToggleVisibility = { onIntent(RegisterIntent.TogglePasswordVisibility) },
                            modifier = Modifier.fillMaxWidth(),
                            focusedBorderColor =
                                if (confirmInvalid) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            unfocusedBorderColor =
                                if (confirmInvalid) {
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
                            enabled = !uiState.isLoading,
                            inputTransformation =
                                InputTransformation.maxLengthTrim(AccountRules.PASSWORD_MAX_LENGTH),
                            onFocusLost = {
                                onIntent(RegisterIntent.MarkFieldTouched(AccountField.ConfirmPassword))
                            },
                            shape = MaterialTheme.shapes.medium,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        if (confirmError != null) {
                            AuthFieldError(text = confirmError)
                        }

                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .gainfulClickable(
                                        shape = RectangleShape,
                                        enabled = !uiState.isLoading,
                                    ) {
                                        onIntent(RegisterIntent.ToggleAgreement)
                                    }.padding(vertical = 8.dp),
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
                                        ).border(
                                            width = 1.dp,
                                            color =
                                                when {
                                                    agreementInvalid -> MaterialTheme.colorScheme.error
                                                    uiState.agreedToTerms -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.outlineVariant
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
                                    modifier =
                                        Modifier.gainfulClickable(
                                            shape = MaterialTheme.shapes.small,
                                            enabled = !uiState.isLoading,
                                        ) {
                                            onNavigateToLegal(LegalDocument.TERMS_OF_SERVICE)
                                        },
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
                                    modifier =
                                        Modifier.gainfulClickable(
                                            shape = MaterialTheme.shapes.small,
                                            enabled = !uiState.isLoading,
                                        ) {
                                            onNavigateToLegal(LegalDocument.PRIVACY_POLICY)
                                        },
                                )
                            }
                        }
                        if (agreementError != null) {
                            AuthFieldError(text = agreementError)
                        }

                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 18.dp),
                        ) {
                            if (formErrorText != null) {
                                AuthErrorRow(text = formErrorText)
                            }
                        }

                        PrimaryButton(
                            label =
                                if (uiState.isLoading) {
                                    stringResource(Res.string.register_loading)
                                } else {
                                    stringResource(Res.string.register_submit)
                                },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !uiState.isLoading,
                            height = 48.dp,
                            shape = MaterialTheme.shapes.medium,
                            loading = uiState.isLoading,
                            onClick = { onIntent(RegisterIntent.Submit) },
                        )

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
                                        .gainfulClickable(
                                            shape = MaterialTheme.shapes.small,
                                            enabled = !uiState.isLoading,
                                        ) { onNavigateToLogin(null) }
                                        .padding(start = 4.dp),
                            )
                        }
                    }
                }

                RegisterStep.VERIFY -> {
                    RegisterOtpStep(
                        uiState = uiState,
                        now = now,
                        otpFocus = otpFocus,
                        onIntent = onIntent,
                    )
                }

                RegisterStep.CONFLICT -> {
                    RegisterConflictStep(
                        uiState = uiState,
                        onIntent = onIntent,
                        onNavigateToLogin = onNavigateToLogin,
                        onNavigateToForgotPassword = onNavigateToForgotPassword,
                        onReturnToCurrentAccount = onReturnToCurrentAccount,
                        modifier =
                            Modifier
                                .focusRequester(conflictFocus)
                                .focusable(),
                    )
                }

                RegisterStep.SUCCESS -> {
                    RegisterSuccessStep(
                        uiState = uiState,
                        onIntent = onIntent,
                    )
                }
            }
        }
    }
}

@Composable
private fun RegisterOtpStep(
    uiState: RegisterUiState,
    now: Long,
    otpFocus: FocusRequester,
    onIntent: (RegisterIntent) -> Unit,
) {
    val codeInvalid =
        uiState.error == RegisterError.OtpIncomplete ||
            uiState.error == RegisterError.OtpExpired ||
            uiState.error == RegisterError.OtpLocked ||
            uiState.error is RegisterError.OtpInvalid
    OtpVerificationContent(
        heroIcon = DsRes.drawable.ic_mail,
        heroTitle = stringResource(Res.string.register_otp_title),
        heroSubtitle =
            stringResource(
                Res.string.register_otp_subtitle,
                uiState.email,
            ),
        code = uiState.code,
        onCodeChange = { onIntent(RegisterIntent.SetOtp(it)) },
        errorText = otpErrorText(uiState.error),
        codeInvalid = codeInvalid,
        expiresAt = uiState.expiresAt,
        resendAvailableAt = uiState.resendAvailableAt,
        now = now,
        isLoading = uiState.isLoading,
        verifyLabel = stringResource(Res.string.register_otp_verify),
        verifyingLabel = stringResource(Res.string.register_otp_verifying),
        onVerify = { onIntent(RegisterIntent.SubmitOtp) },
        onResend = { onIntent(RegisterIntent.ResendOtp) },
        changeLabel = stringResource(Res.string.register_otp_change_email),
        onChange = { onIntent(RegisterIntent.BackToForm) },
        infoText = stringResource(Res.string.register_otp_info),
        focusRequester = otpFocus,
    )
}

@Composable
private fun RegisterSuccessStep(
    uiState: RegisterUiState,
    onIntent: (RegisterIntent) -> Unit,
) {
    AuthSuccessScreen(
        title = stringResource(Res.string.register_success_title),
        message = stringResource(Res.string.register_success_message),
        actionLabel =
            if (uiState.isLoading) {
                stringResource(Res.string.register_entering_app)
            } else {
                stringResource(Res.string.register_enter_app)
            },
        onAction = { onIntent(RegisterIntent.EnterApp) },
        actionEnabled = !uiState.isLoading,
    ) {
        AuthSummaryCard {
            AuthSummaryRow(
                label = stringResource(Res.string.profile_username),
                value = uiState.username,
            )
            AccountDivider()
            AuthSummaryRow(
                label = stringResource(Res.string.profile_email),
                value = uiState.email,
            )
            AccountDivider()
            AuthSummaryRow(
                label = stringResource(Res.string.register_success_status),
                value = stringResource(Res.string.profile_email_verified),
            )
        }
        uiState.error?.let { error ->
            otpErrorText(error)?.let { text -> AuthErrorRow(text = text) }
        }
    }
}

@Composable
private fun otpErrorText(error: RegisterError?): String? =
    when (error) {
        RegisterError.OtpIncomplete -> {
            stringResource(Res.string.register_otp_incomplete)
        }

        is RegisterError.OtpInvalid -> {
            val attempts = error.attemptsRemaining
            when {
                attempts == null -> stringResource(Res.string.register_otp_invalid)
                attempts <= 0 -> stringResource(Res.string.register_otp_locked)
                else -> stringResource(Res.string.register_otp_invalid_attempts, attempts)
            }
        }

        RegisterError.OtpExpired -> {
            stringResource(Res.string.register_otp_expired)
        }

        RegisterError.OtpLocked -> {
            stringResource(Res.string.register_otp_locked)
        }

        is RegisterError.Conflict -> {
            stringResource(Res.string.register_error_conflict)
        }

        RegisterError.SessionExpired -> {
            stringResource(Res.string.register_error_session_expired)
        }

        is RegisterError.Failed -> {
            null
        }

        else -> {
            null
        }
    }

@Composable
private fun registerFieldErrorText(
    field: AccountField,
    error: AccountFieldError?,
): String? =
    when (error) {
        null -> {
            null
        }

        AccountFieldError.Required -> {
            when (field) {
                AccountField.Username -> {
                    stringResource(Res.string.register_error_username_required)
                }

                AccountField.Email -> {
                    stringResource(Res.string.register_error_email_required)
                }

                AccountField.ConfirmPassword -> {
                    stringResource(Res.string.register_error_confirm_password_required)
                }

                AccountField.Agreement -> {
                    stringResource(Res.string.error_agreement_required)
                }

                else -> {
                    null
                }
            }
        }

        AccountFieldError.UsernameInvalid -> {
            stringResource(Res.string.error_username_invalid)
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
