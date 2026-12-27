package com.yoke.gainful.feature.account.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.register_code_content_description
import gainful.feature.account.generated.resources.register_otp_expired
import gainful.feature.account.generated.resources.register_otp_expires
import gainful.feature.account.generated.resources.register_otp_label
import gainful.feature.account.generated.resources.register_otp_resend_hint
import gainful.feature.account.generated.resources.register_resend_now
import gainful.feature.account.generated.resources.register_resend_waiting
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun OtpVerificationContent(
    heroIcon: DrawableResource,
    heroTitle: String,
    heroSubtitle: String,
    code: String,
    onCodeChange: (String) -> Unit,
    errorText: String?,
    codeInvalid: Boolean,
    expiresAt: Long?,
    resendAvailableAt: Long?,
    now: Long,
    isLoading: Boolean,
    verifyLabel: String,
    verifyingLabel: String,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    changeLabel: String,
    onChange: () -> Unit,
    infoText: String,
    focusRequester: FocusRequester? = null,
) {
    val expiresRemaining = remainingSeconds(expiresAt, now)
    val resendRemaining = remainingSeconds(resendAvailableAt, now)
    val expiryText =
        if (expiresRemaining > 0L) {
            stringResource(Res.string.register_otp_expires, formatCountdown(expiresRemaining))
        } else {
            stringResource(Res.string.register_otp_expired)
        }
    val canResend = resendRemaining <= 0L && !isLoading

    AuthHero(
        icon = heroIcon,
        title = heroTitle,
        subtitle = heroSubtitle,
    )
    AuthCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.register_otp_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = expiryText,
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (expiresRemaining > 0L) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
            )
        }
        VerificationCodeField(
            value = code,
            onValueChange = onCodeChange,
            isError = codeInvalid,
            enabled = !isLoading,
            focusRequester = focusRequester,
            contentDescription = stringResource(Res.string.register_code_content_description),
        )
        if (errorText != null) {
            AuthErrorRow(text = errorText)
        }
        PrimaryButton(
            label = if (isLoading) verifyingLabel else verifyLabel,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading,
            height = 48.dp,
            shape = MaterialTheme.shapes.medium,
            loading = isLoading,
            onClick = onVerify,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.register_otp_resend_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text =
                    if (resendRemaining > 0L) {
                        stringResource(Res.string.register_resend_waiting, resendRemaining.toInt())
                    } else {
                        stringResource(Res.string.register_resend_now)
                    },
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (canResend) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier =
                    Modifier
                        .gainfulClickable(shape = MaterialTheme.shapes.small, enabled = canResend) { onResend() }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = changeLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier
                        .gainfulClickable(shape = MaterialTheme.shapes.small, enabled = !isLoading) { onChange() }
                        .padding(4.dp),
            )
        }
    }
    AuthInfoCard(text = infoText)
}

private fun remainingSeconds(target: Long?, now: Long): Long =
    if (target == null) {
        0L
    } else {
        ((target - now) / 1000L).coerceAtLeast(0L)
    }

private fun formatCountdown(seconds: Long): String {
    val clamped = seconds.coerceAtLeast(0L)
    val minutes = (clamped / 60L).toString().padStart(2, '0')
    val secondsPart = (clamped % 60L).toString().padStart(2, '0')
    return "$minutes:$secondsPart"
}
