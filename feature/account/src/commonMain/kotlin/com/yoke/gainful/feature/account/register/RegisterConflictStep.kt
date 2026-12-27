package com.yoke.gainful.feature.account.register

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.feature.account.components.AuthCard
import com.yoke.gainful.feature.account.components.AuthHero
import gainful.core.designsystem.generated.resources.ic_alert
import gainful.core.designsystem.generated.resources.ic_user
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.register_conflict_action_change_username
import gainful.feature.account.generated.resources.register_conflict_action_current
import gainful.feature.account.generated.resources.register_conflict_action_edit
import gainful.feature.account.generated.resources.register_conflict_action_login
import gainful.feature.account.generated.resources.register_conflict_action_login_username
import gainful.feature.account.generated.resources.register_conflict_action_reset
import gainful.feature.account.generated.resources.register_conflict_action_use_other_email
import gainful.feature.account.generated.resources.register_conflict_body_both
import gainful.feature.account.generated.resources.register_conflict_body_current
import gainful.feature.account.generated.resources.register_conflict_body_email
import gainful.feature.account.generated.resources.register_conflict_body_generic
import gainful.feature.account.generated.resources.register_conflict_body_username
import gainful.feature.account.generated.resources.register_conflict_title_both
import gainful.feature.account.generated.resources.register_conflict_title_current
import gainful.feature.account.generated.resources.register_conflict_title_email
import gainful.feature.account.generated.resources.register_conflict_title_generic
import gainful.feature.account.generated.resources.register_conflict_title_username
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun RegisterConflictStep(
    uiState: RegisterUiState,
    onIntent: (RegisterIntent) -> Unit,
    onNavigateToLogin: (String?) -> Unit,
    onNavigateToForgotPassword: (String) -> Unit,
    onReturnToCurrentAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val conflict = uiState.conflict
    val emailRegistered = conflict?.emailRegistered == true
    val usernameRegistered = conflict?.usernameRegistered == true
    val isCurrentAccount = uiState.conflictMatchesCurrentEmail && emailRegistered
    val isBoth = emailRegistered && usernameRegistered
    val isEmailOnly = emailRegistered && !usernameRegistered
    val isUsernameOnly = usernameRegistered && !emailRegistered
    val email = uiState.email
    val username = uiState.username

    val heroIcon =
        if (isCurrentAccount) {
            DsRes.drawable.ic_user
        } else {
            DsRes.drawable.ic_alert
        }
    val heroTitle =
        when {
            isCurrentAccount -> stringResource(Res.string.register_conflict_title_current)
            isBoth -> stringResource(Res.string.register_conflict_title_both)
            isEmailOnly -> stringResource(Res.string.register_conflict_title_email)
            isUsernameOnly -> stringResource(Res.string.register_conflict_title_username)
            else -> stringResource(Res.string.register_conflict_title_generic)
        }
    val heroBody =
        when {
            isCurrentAccount -> stringResource(Res.string.register_conflict_body_current, email)
            isBoth -> stringResource(Res.string.register_conflict_body_both, email, username)
            isEmailOnly -> stringResource(Res.string.register_conflict_body_email, email)
            isUsernameOnly -> stringResource(Res.string.register_conflict_body_username, username)
            else -> stringResource(Res.string.register_conflict_body_generic)
        }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier =
                modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Assertive },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AuthHero(
                icon = heroIcon,
                title = heroTitle,
                subtitle = heroBody,
            )
        }
        AuthCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                isCurrentAccount -> {
                    PrimaryButton(
                        label = stringResource(Res.string.register_conflict_action_current),
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        onClick = onReturnToCurrentAccount,
                    )
                    ConflictTextLink(
                        label = stringResource(Res.string.register_conflict_action_use_other_email),
                        onClick = { onIntent(RegisterIntent.EditRegistration) },
                    )
                }

                isBoth -> {
                    PrimaryButton(
                        label = stringResource(Res.string.register_conflict_action_login),
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        onClick = { onNavigateToLogin(email) },
                    )
                    SecondaryButton(
                        label = stringResource(Res.string.register_conflict_action_edit),
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        onClick = { onIntent(RegisterIntent.EditRegistration) },
                    )
                    ConflictTextLink(
                        label = stringResource(Res.string.register_conflict_action_reset),
                        onClick = { onNavigateToForgotPassword(email) },
                    )
                }

                isEmailOnly -> {
                    PrimaryButton(
                        label = stringResource(Res.string.register_conflict_action_login),
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        onClick = { onNavigateToLogin(email) },
                    )
                    SecondaryButton(
                        label = stringResource(Res.string.register_conflict_action_reset),
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        onClick = { onNavigateToForgotPassword(email) },
                    )
                    ConflictTextLink(
                        label = stringResource(Res.string.register_conflict_action_use_other_email),
                        onClick = { onIntent(RegisterIntent.EditRegistration) },
                    )
                }

                isUsernameOnly -> {
                    PrimaryButton(
                        label = stringResource(Res.string.register_conflict_action_change_username),
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        onClick = { onIntent(RegisterIntent.EditRegistration) },
                    )
                    SecondaryButton(
                        label = stringResource(Res.string.register_conflict_action_login_username),
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        onClick = { onNavigateToLogin(username) },
                    )
                }

                else -> {
                    val loginIdentifier = email.ifBlank { username }
                    PrimaryButton(
                        label = stringResource(Res.string.register_conflict_action_login),
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        onClick = { onNavigateToLogin(loginIdentifier) },
                    )
                    SecondaryButton(
                        label = stringResource(Res.string.register_conflict_action_edit),
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                        onClick = { onIntent(RegisterIntent.EditRegistration) },
                    )
                    ConflictTextLink(
                        label = stringResource(Res.string.register_conflict_action_reset),
                        onClick = { onNavigateToForgotPassword(email) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ConflictTextLink(
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .gainfulClickable(shape = MaterialTheme.shapes.small, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}
