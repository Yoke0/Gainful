package com.yoke.gainful.feature.account.security

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulAdaptiveSheet
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.designsystem.components.platformImePadding
import com.yoke.gainful.feature.account.components.AccountDivider
import com.yoke.gainful.feature.account.components.AccountRow
import com.yoke.gainful.feature.account.components.AccountSection
import com.yoke.gainful.feature.account.components.AccountStatusBadge
import com.yoke.gainful.feature.account.components.AccountStatusTone
import com.yoke.gainful.feature.account.components.formatAccountTimeAgo
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.SnackbarTone
import com.yoke.gainful.ui.failureMessageText
import com.yoke.gainful.ui.showGainfulSnackbar
import gainful.core.designsystem.generated.resources.ic_edit_pen
import gainful.core.designsystem.generated.resources.ic_lock
import gainful.core.designsystem.generated.resources.ic_mail
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.account_security_cancel
import gainful.feature.account.generated.resources.account_security_change_email
import gainful.feature.account.generated.resources.account_security_change_email_desc
import gainful.feature.account.generated.resources.account_security_email_options_subtitle
import gainful.feature.account.generated.resources.account_security_email_options_title
import gainful.feature.account.generated.resources.account_security_password
import gainful.feature.account.generated.resources.account_security_password_updated
import gainful.feature.account.generated.resources.account_security_protection
import gainful.feature.account.generated.resources.account_security_strength_fair
import gainful.feature.account.generated.resources.account_security_strength_medium
import gainful.feature.account.generated.resources.account_security_strength_strong
import gainful.feature.account.generated.resources.account_security_strength_weak
import gainful.feature.account.generated.resources.account_security_title
import gainful.feature.account.generated.resources.account_security_verify_email
import gainful.feature.account.generated.resources.account_security_verify_email_desc
import gainful.feature.account.generated.resources.profile_email
import gainful.feature.account.generated.resources.profile_email_pending
import gainful.feature.account.generated.resources.profile_email_verified
import gainful.feature.account.generated.resources.profile_retry
import gainful.feature.account.generated.resources.profile_session_revoked
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun AccountSecurityScreen(
    viewModel: AccountSecurityViewModel,
    onBack: () -> Unit,
    onChangeEmail: () -> Unit,
    onChangePassword: () -> Unit,
    onVerifyEmail: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = LocalSnackbarHostState.current
    val sessionRevoked = stringResource(Res.string.profile_session_revoked)
    val retry = stringResource(Res.string.profile_retry)
    val sessionsErrorText = failureMessageText(uiState.sessionsError)
    var showEmailOptions by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.onIntent(AccountSecurityIntent.Refresh)
        viewModel.events.collect { event ->
            when (event) {
                AccountSecurityEvent.SessionRevoked -> {
                    snackbarHostState.showGainfulSnackbar(
                        message = sessionRevoked,
                        tone = SnackbarTone.Success,
                    )
                }
            }
        }
    }
    LaunchedEffect(uiState.sessionsErrorId) {
        if (uiState.sessionsErrorId > 0L) {
            val result =
                snackbarHostState.showGainfulSnackbar(
                    message = sessionsErrorText,
                    tone = SnackbarTone.Error,
                    actionLabel = retry,
                )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.onIntent(AccountSecurityIntent.RefreshSessions)
            }
        }
    }

    AccountSecurityContent(
        uiState = uiState,
        onBack = onBack,
        onOpenEmailOptions = { showEmailOptions = true },
        onChangeEmail = onChangeEmail,
        onChangePassword = onChangePassword,
        onRevokeSession = { viewModel.onIntent(AccountSecurityIntent.RevokeSession(it)) },
    )

    if (showEmailOptions) {
        GainfulAdaptiveSheet(
            onDismissRequest = { showEmailOptions = false },
            header = {
                Column {
                    Text(
                        text = stringResource(Res.string.account_security_email_options_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(Res.string.account_security_email_options_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            footer = {
                SecondaryButton(
                    label = stringResource(Res.string.account_security_cancel),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { showEmailOptions = false },
                )
            },
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            MaterialTheme.shapes.large,
                        ),
            ) {
                AccountRow(
                    icon = DsRes.drawable.ic_mail,
                    title = stringResource(Res.string.account_security_verify_email),
                    subtitle = stringResource(Res.string.account_security_verify_email_desc),
                    showChevron = true,
                    onClick = {
                        showEmailOptions = false
                        onVerifyEmail()
                    },
                )
                AccountDivider()
                AccountRow(
                    icon = DsRes.drawable.ic_edit_pen,
                    title = stringResource(Res.string.account_security_change_email),
                    subtitle = stringResource(Res.string.account_security_change_email_desc),
                    showChevron = true,
                    onClick = {
                        showEmailOptions = false
                        onChangeEmail()
                    },
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AccountSecurityContent(
    uiState: AccountSecurityUiState,
    onBack: () -> Unit,
    onOpenEmailOptions: () -> Unit,
    onChangeEmail: () -> Unit,
    onChangePassword: () -> Unit,
    onRevokeSession: (String) -> Unit,
) {
    GainfulScaffold(
        contentMaxWidth = PageContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(Res.string.account_security_title),
                navigationIcon = {
                    BackNavigationIcon(onClick = onBack)
                },
            )
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .platformImePadding()
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AccountSection(title = stringResource(Res.string.account_security_protection)) {
                AccountRow(
                    icon = DsRes.drawable.ic_mail,
                    title = stringResource(Res.string.profile_email),
                    subtitle = uiState.profile?.email?.ifBlank { "—" } ?: "—",
                    badge = {
                        val verified = uiState.profile?.emailVerifiedAt != null
                        AccountStatusBadge(
                            text =
                                stringResource(
                                    if (verified) {
                                        Res.string.profile_email_verified
                                    } else {
                                        Res.string.profile_email_pending
                                    },
                                ),
                            tone = if (verified) AccountStatusTone.SUCCESS else AccountStatusTone.PENDING,
                        )
                    },
                    showChevron = true,
                    onClick = {
                        if (uiState.profile?.emailVerifiedAt != null) {
                            onChangeEmail()
                        } else {
                            onOpenEmailOptions()
                        }
                    },
                )
                AccountDivider()
                AccountRow(
                    icon = DsRes.drawable.ic_lock,
                    title = stringResource(Res.string.account_security_password),
                    subtitle = passwordSubtitle(uiState.profile?.passwordUpdatedAt, uiState.profile?.passwordStrength),
                    showChevron = true,
                    onClick = onChangePassword,
                )
            }
            SessionSection(
                sessions = uiState.sessions,
                loading = uiState.sessionsLoading,
                revokingSessionIds = uiState.revokingSessionIds,
                onRevoke = onRevokeSession,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun passwordSubtitle(
    passwordUpdatedAt: Long?,
    passwordStrength: String?,
): String {
    val updated = passwordUpdatedAt?.let { formatAccountTimeAgo(it) }
    val strength = passwordStrengthText(passwordStrength)
    return when {
        updated != null && strength != null -> {
            stringResource(Res.string.account_security_password_updated, updated) + " · " + strength
        }

        updated != null -> {
            stringResource(Res.string.account_security_password_updated, updated)
        }

        strength != null -> {
            stringResource(Res.string.account_security_password_updated, "—") + " · " + strength
        }

        else -> {
            stringResource(Res.string.account_security_password_updated, "—")
        }
    }
}

@Composable
private fun passwordStrengthText(strength: String?): String? =
    when (strength) {
        "WEAK" -> stringResource(Res.string.account_security_strength_weak)
        "FAIR" -> stringResource(Res.string.account_security_strength_fair)
        "MEDIUM" -> stringResource(Res.string.account_security_strength_medium)
        "STRONG" -> stringResource(Res.string.account_security_strength_strong)
        else -> null
    }
