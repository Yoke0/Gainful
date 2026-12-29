package com.yoke.gainful.feature.account.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.api.rest.EmailChangeStep
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

class ChangeEmailViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _uiState =
        MutableStateFlow(
            ChangeEmailUiState(
                currentEmail =
                    (authRepository.authState.value as? AuthState.Authenticated)
                        ?.profile
                        ?.email
                        .orEmpty(),
            ),
        )
    val uiState: StateFlow<ChangeEmailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.authState.collect { state ->
                val email = (state as? AuthState.Authenticated)?.profile?.email
                if (!email.isNullOrBlank()) {
                    _uiState.update {
                        if (it.currentEmail.isBlank()) it.copy(currentEmail = email) else it
                    }
                }
            }
        }
    }

    fun onIntent(intent: ChangeEmailIntent) {
        when (intent) {
            is ChangeEmailIntent.SetNewEmail -> {
                _uiState.update { it.copy(newEmail = intent.value, error = null) }
            }

            is ChangeEmailIntent.SetCurrentPassword -> {
                _uiState.update { it.copy(currentPassword = intent.value, error = null) }
            }

            ChangeEmailIntent.ToggleCurrentPasswordVisibility -> {
                _uiState.update {
                    it.copy(isCurrentPasswordVisible = !it.isCurrentPasswordVisible)
                }
            }

            ChangeEmailIntent.SubmitForm -> {
                submitForm()
            }

            is ChangeEmailIntent.SetOtp -> {
                _uiState.update {
                    it.copy(
                        code = intent.value.filter(Char::isDigit).take(6),
                        error = null,
                    )
                }
            }

            ChangeEmailIntent.SubmitOtpOld -> {
                submitOtpOld()
            }

            ChangeEmailIntent.SubmitOtpNew -> {
                submitOtpNew()
            }

            ChangeEmailIntent.ResendOtp -> {
                resendOtp()
            }

            ChangeEmailIntent.BackToForm -> {
                backToForm()
            }

            ChangeEmailIntent.ClearError -> {
                _uiState.update { it.copy(error = null) }
            }
        }
    }

    private fun submitForm() {
        val state = _uiState.value
        if (state.isLoading || state.step != ChangeEmailStep.FORM) return
        val newEmail = state.newEmail.trim()
        if (newEmail.isEmpty()) {
            _uiState.update { it.copy(error = ChangeEmailError.EmailRequired) }
            return
        }
        if (!AccountRules.isValidEmail(newEmail)) {
            _uiState.update { it.copy(error = ChangeEmailError.EmailInvalid) }
            return
        }
        if (state.currentEmail.isNotBlank() && newEmail.equals(state.currentEmail, ignoreCase = true)) {
            _uiState.update { it.copy(error = ChangeEmailError.SameEmail) }
            return
        }
        if (state.currentPassword.isEmpty()) {
            _uiState.update { it.copy(error = ChangeEmailError.PasswordRequired) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.startEmailChange(state.currentPassword, newEmail)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(Failure.Transport.Unknown(e))
                }
            result.fold(
                onSuccess = { response ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = null,
                            currentPassword = "",
                            step =
                                if (response.nextStep == EmailChangeStep.VERIFY_OLD_EMAIL) {
                                    ChangeEmailStep.OTP_OLD
                                } else {
                                    ChangeEmailStep.OTP_NEW
                                },
                            challengeId = response.challengeId,
                            maskedEmail = response.maskedEmail,
                            expiresAt = response.expiresAt,
                            resendAvailableAt =
                                Clock.System.now().toEpochMilliseconds() +
                                    response.resendAfterSeconds.coerceAtLeast(0) * 1000L,
                            code = "",
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = error.toFailure().toChangeEmailError(),
                        )
                    }
                },
            )
        }
    }

    private fun submitOtpOld() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.isLoading || state.step != ChangeEmailStep.OTP_OLD) return
        if (state.code.length != 6) {
            _uiState.update { it.copy(error = ChangeEmailError.OtpIncomplete) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.verifyEmailChangeOld(challengeId, state.code)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(Failure.Transport.Unknown(e))
                }
            result.fold(
                onSuccess = { response ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = null,
                            step = ChangeEmailStep.OTP_NEW,
                            challengeId = response.challengeId,
                            maskedEmail = response.maskedEmail,
                            expiresAt = response.expiresAt,
                            resendAvailableAt =
                                Clock.System.now().toEpochMilliseconds() +
                                    response.resendAfterSeconds.coerceAtLeast(0) * 1000L,
                            code = "",
                        )
                    }
                },
                onFailure = { error ->
                    val mapped = error.toFailure().toChangeEmailError()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = mapped,
                            code = if (mapped is ChangeEmailError.OtpInvalid) "" else it.code,
                        )
                    }
                },
            )
        }
    }

    private fun submitOtpNew() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.isLoading || state.step != ChangeEmailStep.OTP_NEW) return
        if (state.code.length != 6) {
            _uiState.update { it.copy(error = ChangeEmailError.OtpIncomplete) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.verifyEmailChangeNew(challengeId, state.code)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(Failure.Transport.Unknown(e))
                }
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = null,
                            step = ChangeEmailStep.SUCCESS,
                        )
                    }
                },
                onFailure = { error ->
                    val mapped = error.toFailure().toChangeEmailError()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = mapped,
                            code = if (mapped is ChangeEmailError.OtpInvalid) "" else it.code,
                        )
                    }
                },
            )
        }
    }

    private fun resendOtp() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.isLoading) return
        if (state.step != ChangeEmailStep.OTP_OLD && state.step != ChangeEmailStep.OTP_NEW) return
        val now = Clock.System.now().toEpochMilliseconds()
        if ((state.resendAvailableAt ?: 0L) > now) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.resendEmailChange(challengeId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(Failure.Transport.Unknown(e))
                }
            result.fold(
                onSuccess = { response ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = null,
                            code = "",
                            challengeId = response.challengeId,
                            maskedEmail = response.maskedEmail,
                            expiresAt = response.expiresAt,
                            resendAvailableAt =
                                now + response.resendAfterSeconds.coerceAtLeast(0) * 1000L,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = error.toFailure().toChangeEmailError(),
                        )
                    }
                },
            )
        }
    }

    private fun backToForm() {
        if (_uiState.value.isLoading) return
        _uiState.update {
            it.copy(
                step = ChangeEmailStep.FORM,
                currentPassword = "",
                challengeId = null,
                maskedEmail = null,
                expiresAt = null,
                resendAvailableAt = null,
                code = "",
                error = null,
            )
        }
    }
}

data class ChangeEmailUiState(
    val step: ChangeEmailStep = ChangeEmailStep.FORM,
    val currentEmail: String = "",
    val newEmail: String = "",
    val currentPassword: String = "",
    val isCurrentPasswordVisible: Boolean = false,
    val challengeId: String? = null,
    val maskedEmail: String? = null,
    val expiresAt: Long? = null,
    val resendAvailableAt: Long? = null,
    val code: String = "",
    val isLoading: Boolean = false,
    val error: ChangeEmailError? = null,
)

enum class ChangeEmailStep {
    FORM,
    OTP_OLD,
    OTP_NEW,
    SUCCESS,
}

sealed interface ChangeEmailIntent {
    data class SetNewEmail(val value: String) : ChangeEmailIntent

    data class SetCurrentPassword(val value: String) : ChangeEmailIntent

    data object ToggleCurrentPasswordVisibility : ChangeEmailIntent

    data object SubmitForm : ChangeEmailIntent

    data class SetOtp(val value: String) : ChangeEmailIntent

    data object SubmitOtpOld : ChangeEmailIntent

    data object SubmitOtpNew : ChangeEmailIntent

    data object ResendOtp : ChangeEmailIntent

    data object BackToForm : ChangeEmailIntent

    data object ClearError : ChangeEmailIntent
}

sealed interface ChangeEmailError {
    data object EmailRequired : ChangeEmailError

    data object EmailInvalid : ChangeEmailError

    data object SameEmail : ChangeEmailError

    data object PasswordRequired : ChangeEmailError

    data object CurrentPasswordInvalid : ChangeEmailError

    data object EmailUnavailable : ChangeEmailError

    data object OtpIncomplete : ChangeEmailError

    data class OtpInvalid(val attemptsRemaining: Int? = null) : ChangeEmailError

    data object OtpExpired : ChangeEmailError

    data object OtpLocked : ChangeEmailError

    data object SessionExpired : ChangeEmailError

    data class Failed(val failure: Failure) : ChangeEmailError
}

private fun Throwable.toFailure(): Failure = this as? Failure ?: Failure.Transport.Unknown(this)

private fun Failure.toChangeEmailError(): ChangeEmailError =
    when {
        this is Failure.Http && code == "CURRENT_PASSWORD_INVALID" -> {
            ChangeEmailError.CurrentPasswordInvalid
        }

        this is Failure.Http && code == "EMAIL_UNAVAILABLE" -> {
            ChangeEmailError.EmailUnavailable
        }

        this is Failure.Http && code == "VERIFICATION_INVALID" -> {
            ChangeEmailError.OtpInvalid(attemptsRemaining)
        }

        this is Failure.Http && code == "VERIFICATION_EXPIRED" -> {
            ChangeEmailError.OtpExpired
        }

        this is Failure.Http && code == "VERIFICATION_LOCKED" -> {
            ChangeEmailError.OtpLocked
        }

        this is Failure.Http && status == HttpStatusCode.Unauthorized -> {
            ChangeEmailError.SessionExpired
        }

        else -> {
            ChangeEmailError.Failed(this)
        }
    }
