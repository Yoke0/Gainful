package com.yoke.gainful.feature.account.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LabeledPasswordField
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.platform.platformImePadding
import com.yoke.gainful.feature.account.components.AccountDivider
import com.yoke.gainful.feature.account.components.AuthCard
import com.yoke.gainful.feature.account.components.AuthContentMaxWidth
import com.yoke.gainful.feature.account.components.AuthErrorRow
import com.yoke.gainful.feature.account.components.AuthFailureSnackbarEffect
import com.yoke.gainful.feature.account.components.AuthHero
import com.yoke.gainful.feature.account.components.AuthInfoCard
import com.yoke.gainful.feature.account.components.AuthSuccessScreen
import com.yoke.gainful.feature.account.components.AuthSummaryCard
import com.yoke.gainful.feature.account.components.AuthSummaryRow
import com.yoke.gainful.feature.account.components.PasswordStrengthMeter
import gainful.core.designsystem.generated.resources.ic_lock
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.account_session_expired
import gainful.feature.account.generated.resources.change_password_confirm_hint
import gainful.feature.account.generated.resources.change_password_confirm_label
import gainful.feature.account.generated.resources.change_password_current_hint
import gainful.feature.account.generated.resources.change_password_current_label
import gainful.feature.account.generated.resources.change_password_done
import gainful.feature.account.generated.resources.change_password_error_current_invalid
import gainful.feature.account.generated.resources.change_password_error_current_required
import gainful.feature.account.generated.resources.change_password_error_same
import gainful.feature.account.generated.resources.change_password_hero_subtitle
import gainful.feature.account.generated.resources.change_password_hero_title
import gainful.feature.account.generated.resources.change_password_hint
import gainful.feature.account.generated.resources.change_password_info
import gainful.feature.account.generated.resources.change_password_new_hint
import gainful.feature.account.generated.resources.change_password_new_label
import gainful.feature.account.generated.resources.change_password_submit
import gainful.feature.account.generated.resources.change_password_submitting
import gainful.feature.account.generated.resources.change_password_success_current
import gainful.feature.account.generated.resources.change_password_success_current_value
import gainful.feature.account.generated.resources.change_password_success_message
import gainful.feature.account.generated.resources.change_password_success_notice
import gainful.feature.account.generated.resources.change_password_success_notice_value
import gainful.feature.account.generated.resources.change_password_success_other
import gainful.feature.account.generated.resources.change_password_success_other_value
import gainful.feature.account.generated.resources.change_password_success_step_title
import gainful.feature.account.generated.resources.change_password_success_title
import gainful.feature.account.generated.resources.change_password_title
import gainful.feature.account.generated.resources.error_password_mismatch
import gainful.feature.account.generated.resources.error_password_too_long
import gainful.feature.account.generated.resources.error_password_too_short
import gainful.feature.account.generated.resources.register_password_meta
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun ChangePasswordScreen(
    viewModel: ChangePasswordViewModel,
    onBack: () -> Unit,
    onComplete: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    AuthFailureSnackbarEffect(
        failure = (uiState.error as? ChangePasswordError.Failed)?.failure,
        onConsumed = { viewModel.onIntent(ChangePasswordIntent.ClearError) },
    )
    ChangePasswordContent(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onComplete = onComplete,
    )
}

@Composable
private fun ChangePasswordContent(
    uiState: ChangePasswordUiState,
    onIntent: (ChangePasswordIntent) -> Unit,
    onBack: () -> Unit,
    onComplete: () -> Unit,
) {
    val currentInvalid =
        uiState.error == ChangePasswordError.CurrentRequired ||
            uiState.error == ChangePasswordError.CurrentPasswordInvalid
    val newInvalid =
        uiState.error == ChangePasswordError.NewTooShort ||
            uiState.error == ChangePasswordError.NewTooLong ||
            uiState.error == ChangePasswordError.SameAsCurrent
    val confirmInvalid = uiState.error == ChangePasswordError.Mismatch
    val errorText = changePasswordErrorText(uiState.error)

    GainfulScaffold(
        contentMaxWidth = AuthContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title =
                    stringResource(
                        if (uiState.success) {
                            Res.string.change_password_success_step_title
                        } else {
                            Res.string.change_password_title
                        },
                    ),
                navigationIcon =
                    if (uiState.success) {
                        null
                    } else {
                        { BackNavigationIcon(onClick = onBack, enabled = !uiState.isLoading) }
                    },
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
            if (uiState.success) {
                AuthSuccessScreen(
                    title = stringResource(Res.string.change_password_success_title),
                    message = stringResource(Res.string.change_password_success_message),
                    actionLabel = stringResource(Res.string.change_password_done),
                    onAction = onComplete,
                ) {
                    AuthSummaryCard {
                        AuthSummaryRow(
                            label = stringResource(Res.string.change_password_success_current),
                            value = stringResource(Res.string.change_password_success_current_value),
                        )
                        AccountDivider()
                        AuthSummaryRow(
                            label = stringResource(Res.string.change_password_success_other),
                            value = stringResource(Res.string.change_password_success_other_value),
                        )
                        AccountDivider()
                        AuthSummaryRow(
                            label = stringResource(Res.string.change_password_success_notice),
                            value = stringResource(Res.string.change_password_success_notice_value),
                        )
                    }
                }
            } else {
                AuthHero(
                    icon = DsRes.drawable.ic_lock,
                    title = stringResource(Res.string.change_password_hero_title),
                    subtitle = stringResource(Res.string.change_password_hero_subtitle),
                )
                AuthCard {
                    LabeledPasswordField(
                        initialText = uiState.currentPassword,
                        onTextChanged = { onIntent(ChangePasswordIntent.SetCurrentPassword(it)) },
                        label = stringResource(Res.string.change_password_current_label),
                        placeholder = stringResource(Res.string.change_password_current_hint),
                        isPasswordVisible = uiState.isCurrentVisible,
                        onToggleVisibility = { onIntent(ChangePasswordIntent.ToggleCurrentVisibility) },
                        modifier = Modifier.fillMaxWidth(),
                        focusedBorderColor =
                            if (currentInvalid) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        unfocusedBorderColor =
                            if (currentInvalid) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        enabled = !uiState.isLoading,
                        shape = MaterialTheme.shapes.medium,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    LabeledPasswordField(
                        initialText = uiState.newPassword,
                        onTextChanged = { onIntent(ChangePasswordIntent.SetNewPassword(it)) },
                        label = stringResource(Res.string.change_password_new_label),
                        labelTrailing = {
                            Text(
                                text = stringResource(Res.string.register_password_meta),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        placeholder = stringResource(Res.string.change_password_new_hint),
                        isPasswordVisible = uiState.isNewVisible,
                        onToggleVisibility = { onIntent(ChangePasswordIntent.ToggleNewVisibility) },
                        modifier = Modifier.fillMaxWidth(),
                        focusedBorderColor =
                            if (newInvalid) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        unfocusedBorderColor =
                            if (newInvalid) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        enabled = !uiState.isLoading,
                        shape = MaterialTheme.shapes.medium,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    if (uiState.newPassword.isNotEmpty()) {
                        PasswordStrengthMeter(strength = uiState.passwordStrength)
                    }
                    LabeledPasswordField(
                        initialText = uiState.confirmPassword,
                        onTextChanged = { onIntent(ChangePasswordIntent.SetConfirmPassword(it)) },
                        label = stringResource(Res.string.change_password_confirm_label),
                        placeholder = stringResource(Res.string.change_password_confirm_hint),
                        isPasswordVisible = uiState.isConfirmVisible,
                        onToggleVisibility = { onIntent(ChangePasswordIntent.ToggleConfirmVisibility) },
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
                        enabled = !uiState.isLoading,
                        shape = MaterialTheme.shapes.medium,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    Text(
                        text = stringResource(Res.string.change_password_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AuthInfoCard(text = stringResource(Res.string.change_password_info))
                    if (errorText != null) {
                        AuthErrorRow(text = errorText)
                    }
                    PrimaryButton(
                        label =
                            if (uiState.isLoading) {
                                stringResource(Res.string.change_password_submitting)
                            } else {
                                stringResource(Res.string.change_password_submit)
                            },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !uiState.isLoading,
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        loading = uiState.isLoading,
                        onClick = { onIntent(ChangePasswordIntent.Submit) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun changePasswordErrorText(error: ChangePasswordError?): String? =
    when (error) {
        ChangePasswordError.CurrentRequired -> stringResource(Res.string.change_password_error_current_required)
        ChangePasswordError.CurrentPasswordInvalid -> stringResource(Res.string.change_password_error_current_invalid)
        ChangePasswordError.NewTooShort -> stringResource(Res.string.error_password_too_short)
        ChangePasswordError.NewTooLong -> stringResource(Res.string.error_password_too_long)
        ChangePasswordError.SameAsCurrent -> stringResource(Res.string.change_password_error_same)
        ChangePasswordError.Mismatch -> stringResource(Res.string.error_password_mismatch)
        ChangePasswordError.SessionExpired -> stringResource(Res.string.account_session_expired)
        is ChangePasswordError.Failed -> null
        null -> null
    }
