package com.yoke.gainful.feature.account.components

import androidx.compose.runtime.Composable
import com.yoke.gainful.feature.account.credential.CredentialError
import com.yoke.gainful.ui.failureMessageText
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.login_error_invalid
import gainful.feature.account.generated.resources.login_error_session_expired
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun credentialErrorMessage(error: CredentialError): String =
    when (error) {
        CredentialError.InvalidCredentials -> {
            stringResource(Res.string.login_error_invalid)
        }

        CredentialError.SessionExpired -> {
            stringResource(Res.string.login_error_session_expired)
        }

        is CredentialError.Failed -> {
            failureMessageText(error.failure)
        }
    }
