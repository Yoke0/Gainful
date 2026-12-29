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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.platform.platformImePadding
import com.yoke.gainful.feature.account.components.AuthCard
import com.yoke.gainful.feature.account.components.AuthContentMaxWidth
import com.yoke.gainful.feature.account.components.AuthErrorRow
import com.yoke.gainful.feature.account.components.AuthFailureSnackbarEffect
import com.yoke.gainful.feature.account.components.AuthHero
import com.yoke.gainful.feature.account.components.AuthSuccessScreen
import com.yoke.gainful.feature.account.components.AuthSummaryCard
import com.yoke.gainful.feature.account.components.AuthSummaryRow
import com.yoke.gainful.feature.account.components.OtpVerificationContent
import gainful.core.designsystem.generated.resources.ic_mail
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.account_security_cancel
import gainful.feature.account.generated.resources.account_session_expired
import gainful.feature.account.generated.resources.profile_email
import gainful.feature.account.generated.resources.register_otp_expired
import gainful.feature.account.generated.resources.register_otp_incomplete
import gainful.feature.account.generated.resources.register_otp_invalid
import gainful.feature.account.generated.resources.register_otp_invalid_attempts
import gainful.feature.account.generated.resources.register_otp_locked
import gainful.feature.account.generated.resources.verify_email_done
import gainful.feature.account.generated.resources.verify_email_hero_subtitle
import gainful.feature.account.generated.resources.verify_email_hero_title
import gainful.feature.account.generated.resources.verify_email_info
import gainful.feature.account.generated.resources.verify_email_retry
import gainful.feature.account.generated.resources.verify_email_success_message
import gainful.feature.account.generated.resources.verify_email_success_title
import gainful.feature.account.generated.resources.verify_email_title
import gainful.feature.account.generated.resources.verify_email_verify
import gainful.feature.account.generated.resources.verify_email_verifying
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun VerifyEmailScreen(
    viewModel: VerifyEmailViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    AuthFailureSnackbarEffect(
        failure = (uiState.error as? VerifyEmailError.Failed)?.failure,
        onConsumed = { viewModel.onIntent(VerifyEmailIntent.ClearError) },
    )
    VerifyEmailContent(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onDone = onDone,
    )
}

@Composable
private fun VerifyEmailContent(
    uiState: VerifyEmailUiState,
    onIntent: (VerifyEmailIntent) -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val otpFocus = remember { FocusRequester() }
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = Clock.System.now().toEpochMilliseconds()
            delay(1000.milliseconds)
        }
    }
    LaunchedEffect(uiState.challengeId) {
        if (uiState.challengeId != null) {
            otpFocus.requestFocus()
        }
    }

    val navigationIcon: (@Composable () -> Unit)? =
        if (uiState.step == VerifyEmailStep.SUCCESS) {
            null
        } else {
            { BackNavigationIcon(onClick = onBack, enabled = !uiState.isLoading) }
        }

    GainfulScaffold(
        contentMaxWidth = AuthContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(Res.string.verify_email_title),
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
            if (uiState.step == VerifyEmailStep.SUCCESS) {
                AuthSuccessScreen(
                    title = stringResource(Res.string.verify_email_success_title),
                    message = stringResource(Res.string.verify_email_success_message),
                    actionLabel = stringResource(Res.string.verify_email_done),
                    onAction = onDone,
                ) {
                    AuthSummaryCard {
                        AuthSummaryRow(
                            label = stringResource(Res.string.profile_email),
                            value = uiState.email.ifBlank { uiState.maskedEmail ?: "—" },
                        )
                    }
                }
            } else if (uiState.challengeId == null) {
                AuthHero(
                    icon = DsRes.drawable.ic_mail,
                    title = stringResource(Res.string.verify_email_hero_title),
                    subtitle =
                        stringResource(
                            Res.string.verify_email_hero_subtitle,
                            uiState.email.ifBlank { uiState.maskedEmail ?: "—" },
                        ),
                )
                AuthCard {
                    verifyEmailErrorText(uiState.error)?.let { AuthErrorRow(text = it) }
                    PrimaryButton(
                        label = stringResource(Res.string.verify_email_retry),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !uiState.isLoading,
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        loading = uiState.isLoading,
                        onClick = { onIntent(VerifyEmailIntent.Start) },
                    )
                }
            } else {
                OtpVerificationContent(
                    heroIcon = DsRes.drawable.ic_mail,
                    heroTitle = stringResource(Res.string.verify_email_hero_title),
                    heroSubtitle =
                        stringResource(
                            Res.string.verify_email_hero_subtitle,
                            uiState.email.ifBlank { uiState.maskedEmail ?: "—" },
                        ),
                    code = uiState.code,
                    onCodeChange = { onIntent(VerifyEmailIntent.SetOtp(it)) },
                    errorText = verifyEmailErrorText(uiState.error),
                    codeInvalid =
                        uiState.error == VerifyEmailError.OtpIncomplete ||
                            uiState.error == VerifyEmailError.OtpExpired ||
                            uiState.error == VerifyEmailError.OtpLocked ||
                            uiState.error is VerifyEmailError.OtpInvalid,
                    expiresAt = uiState.expiresAt,
                    resendAvailableAt = uiState.resendAvailableAt,
                    now = now,
                    isLoading = uiState.isLoading,
                    verifyLabel = stringResource(Res.string.verify_email_verify),
                    verifyingLabel = stringResource(Res.string.verify_email_verifying),
                    onVerify = { onIntent(VerifyEmailIntent.SubmitOtp) },
                    onResend = { onIntent(VerifyEmailIntent.ResendOtp) },
                    changeLabel = stringResource(Res.string.account_security_cancel),
                    onChange = onBack,
                    infoText = stringResource(Res.string.verify_email_info),
                    focusRequester = otpFocus,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun verifyEmailErrorText(error: VerifyEmailError?): String? =
    when (error) {
        VerifyEmailError.OtpIncomplete -> {
            stringResource(Res.string.register_otp_incomplete)
        }

        is VerifyEmailError.OtpInvalid -> {
            val attempts = error.attemptsRemaining
            when {
                attempts == null -> stringResource(Res.string.register_otp_invalid)
                attempts <= 0 -> stringResource(Res.string.register_otp_locked)
                else -> stringResource(Res.string.register_otp_invalid_attempts, attempts)
            }
        }

        VerifyEmailError.OtpExpired -> {
            stringResource(Res.string.register_otp_expired)
        }

        VerifyEmailError.OtpLocked -> {
            stringResource(Res.string.register_otp_locked)
        }

        VerifyEmailError.SessionExpired -> {
            stringResource(Res.string.account_session_expired)
        }

        is VerifyEmailError.Failed -> {
            null
        }

        null -> {
            null
        }
    }
