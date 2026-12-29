package com.yoke.gainful.feature.account.credential

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.account.AccountSessionController
import com.yoke.gainful.data.repository.AccountSessionResult
import io.ktor.http.HttpStatusCode

sealed interface CredentialError {
    data object InvalidCredentials : CredentialError

    data object SessionExpired : CredentialError

    data class Failed(val failure: Failure) : CredentialError
}

sealed interface CredentialOutcome {
    data object Success : CredentialOutcome

    data object SessionExpired : CredentialOutcome

    data class Failed(val error: CredentialError) : CredentialOutcome
}

internal suspend fun AccountSessionController.verifyCredentials(
    identifier: String,
    password: String,
): CredentialOutcome =
    when (val result = enterAccount(identifier, password)) {
        is AccountSessionResult.Success -> CredentialOutcome.Success
        AccountSessionResult.SessionExpired -> CredentialOutcome.SessionExpired
        is AccountSessionResult.Failed -> CredentialOutcome.Failed(result.failure.toCredentialError())
    }

internal fun Failure.toCredentialError(): CredentialError =
    if (this is Failure.Http && status == HttpStatusCode.Unauthorized) {
        CredentialError.InvalidCredentials
    } else {
        CredentialError.Failed(this)
    }
