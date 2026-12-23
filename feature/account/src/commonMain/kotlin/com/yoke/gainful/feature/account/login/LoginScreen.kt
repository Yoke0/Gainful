package com.yoke.gainful.feature.account.login

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LabeledPasswordField
import com.yoke.gainful.designsystem.components.LabeledTextField
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.platformImePadding
import com.yoke.gainful.feature.account.components.AccountSwitchDialog
import com.yoke.gainful.ui.FailureMessage
import gainful.core.designsystem.generated.resources.ic_user
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.login_error_empty
import gainful.feature.account.generated.resources.login_error_invalid
import gainful.feature.account.generated.resources.login_error_session_expired
import gainful.feature.account.generated.resources.login_hero_subtitle
import gainful.feature.account.generated.resources.login_hero_title
import gainful.feature.account.generated.resources.login_loading
import gainful.feature.account.generated.resources.login_no_account
import gainful.feature.account.generated.resources.login_password_hint
import gainful.feature.account.generated.resources.login_password_label
import gainful.feature.account.generated.resources.login_register_link
import gainful.feature.account.generated.resources.login_submit
import gainful.feature.account.generated.resources.login_title
import gainful.feature.account.generated.resources.login_username_hint
import gainful.feature.account.generated.resources.login_username_label
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onBack: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onLoginSuccess: () -> Unit,
    initialUsername: String = "",
    showBack: Boolean = true,
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.loginSuccess) {
        if (uiState.loginSuccess) {
            onLoginSuccess()
        }
    }

    LoginScreen(
        uiState = uiState,
        initialUsername = initialUsername,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onNavigateToRegister = onNavigateToRegister,
        showBack = showBack,
    )
}

@Composable
private fun LoginScreen(
    uiState: LoginUiState,
    initialUsername: String,
    onIntent: (LoginIntent) -> Unit,
    onBack: () -> Unit,
    onNavigateToRegister: () -> Unit,
    showBack: Boolean,
) {
    val passwordFocus = remember { FocusRequester() }
    val navigationIcon: (@Composable () -> Unit)? =
        if (showBack) {
            { BackNavigationIcon(onClick = onBack) }
        } else {
            null
        }

    GainfulScaffold(
        contentMaxWidth = PageContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(Res.string.login_title),
                navigationIcon = navigationIcon,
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
                    painter = painterResource(DsRes.drawable.ic_user),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(Res.string.login_hero_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(Res.string.login_hero_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(32.dp))

            LabeledTextField(
                initialText = uiState.username.ifEmpty { initialUsername },
                onTextChanged = { onIntent(LoginIntent.SetUsername(it)) },
                label = stringResource(Res.string.login_username_label),
                placeholder = stringResource(Res.string.login_username_hint),
                modifier = Modifier.fillMaxWidth(),
                imeAction = ImeAction.Next,
                onKeyboardAction = KeyboardActionHandler { passwordFocus.requestFocus() },
            )

            Spacer(modifier = Modifier.height(24.dp))

            LabeledPasswordField(
                initialText = uiState.password,
                onTextChanged = { onIntent(LoginIntent.SetPassword(it)) },
                label = stringResource(Res.string.login_password_label),
                placeholder = stringResource(Res.string.login_password_hint),
                isPasswordVisible = uiState.isPasswordVisible,
                onToggleVisibility = { onIntent(LoginIntent.TogglePasswordVisibility) },
                modifier = Modifier.fillMaxWidth(),
                imeAction = ImeAction.Done,
                focusRequester = passwordFocus,
                onKeyboardAction =
                    KeyboardActionHandler { performDefaultAction ->
                        performDefaultAction()
                        if (!uiState.isLoading) {
                            onIntent(LoginIntent.Submit)
                        }
                    },
            )

            if (uiState.error != null) {
                Spacer(modifier = Modifier.height(8.dp))
                when (val error = uiState.error) {
                    LoginError.EmptyFields -> {
                        Text(
                            text = stringResource(Res.string.login_error_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    LoginError.InvalidCredentials -> {
                        Text(
                            text = stringResource(Res.string.login_error_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    LoginError.SessionExpired -> {
                        Text(
                            text = stringResource(Res.string.login_error_session_expired),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is LoginError.Failed -> {
                        FailureMessage(
                            failure = error.failure,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            PrimaryButton(
                label =
                    if (uiState.isLoading) {
                        stringResource(Res.string.login_loading)
                    } else {
                        stringResource(Res.string.login_submit)
                    },
                modifier = Modifier.fillMaxWidth(),
                enabled = !uiState.isLoading,
                height = 48.dp,
                onClick = { onIntent(LoginIntent.Submit) },
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.login_no_account),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(Res.string.login_register_link),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier
                            .clickable { onNavigateToRegister() }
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
            onConfirm = { onIntent(LoginIntent.ConfirmAccountSwitch) },
            onConfirmKeep =
                if (prompt.unownedLocalData) {
                    { onIntent(LoginIntent.KeepLocalDataAndLogin) }
                } else {
                    null
                },
            onCancel = { onIntent(LoginIntent.CancelAccountSwitch) },
        )
    }
}
