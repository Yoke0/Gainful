package com.yoke.gainful.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.designsystem.components.GainfulDialog
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.session_expired_body
import gainful.shared.generated.resources.session_expired_body_with_account
import gainful.shared.generated.resources.session_expired_dismiss_action
import gainful.shared.generated.resources.session_expired_relogin_action
import gainful.shared.generated.resources.session_expired_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

internal fun shouldShowSessionExpiredPrompt(authState: AuthState, handledEventId: Long): Boolean {
    val expired = authState as? AuthState.Expired ?: return false
    return expired.sessionExpiredEventId > handledEventId
}

@Composable
internal fun SessionExpiredDialogHost(
    onRelogin: (username: String?) -> Unit,
) {
    val authRepository = koinInject<AuthRepository>()
    val authState by authRepository.authState.collectAsState()
    var handledEventId by rememberSaveable { mutableStateOf(-1L) }
    if (!shouldShowSessionExpiredPrompt(authState, handledEventId)) return
    val expired = authState as AuthState.Expired
    SessionExpiredDialog(
        username = expired.lastUsername,
        onDismiss = { handledEventId = expired.sessionExpiredEventId },
        onRelogin = {
            handledEventId = expired.sessionExpiredEventId
            onRelogin(expired.lastUsername)
        },
    )
}

@Composable
private fun SessionExpiredDialog(
    username: String?,
    onDismiss: () -> Unit,
    onRelogin: () -> Unit,
) {
    val body =
        if (username.isNullOrBlank()) {
            stringResource(Res.string.session_expired_body)
        } else {
            stringResource(Res.string.session_expired_body_with_account, username)
        }
    GainfulDialog(
        onDismiss = onDismiss,
        title = stringResource(Res.string.session_expired_title),
        content = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        buttons = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.session_expired_dismiss_action),
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss,
                )
                PrimaryButton(
                    label = stringResource(Res.string.session_expired_relogin_action),
                    modifier = Modifier.weight(1f),
                    onClick = onRelogin,
                )
            }
        },
    )
}
