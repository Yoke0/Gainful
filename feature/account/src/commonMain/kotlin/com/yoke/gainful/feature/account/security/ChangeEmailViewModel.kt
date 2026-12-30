package com.yoke.gainful.feature.account.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.EmailChangeStep
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
import com.yoke.gainful.feature.account.validation.AccountFormValidation
import com.yoke.gainful.feature.account.validation.OtpAutoSubmitGuard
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
    private val otpGuard = OtpAutoSubmitGuard()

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
                _uiState.update { state ->
                    if (state.newEmail == intent.value) {
                        state
                    } else {
                        state.copy(
                            newEmail = intent.value,
                            error = null,
                            touchedFields = state.touchedFields + AccountField.Email,
                        )
                    }
                }
            }

            is ChangeEmailIntent.SetCurrentPassword -> {
                _uiState.update { state ->
                    if (state.currentPassword == intent.value) {
                        state
                    } else {
                        state.copy(
                            currentPassword = intent.value,
                            error = null,
                            touchedFields = state.touchedFields + AccountField.CurrentPassword,
                        )
                    }
                }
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
                val code =
                    intent.value
                        .filter(Char::isDigit)
                        .take(AccountFormValidation.OTP_CODE_LENGTH)
                _uiState.update {
                    it.copy(
                        code = code,
                        error = null,
                    )
                }
                otpGuard.onCodeChanged(code)
                autoSubmitOtpIfComplete()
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

            is ChangeEmailIntent.MarkFieldTouched -> {
                _uiState.update { state ->
                    if (intent.field !in ChangeEmailFields || intent.field in state.touchedFields) {
                        state
                    } else {
                        state.copy(touchedFields = state.touchedFields + intent.field)
                    }
                }
            }
        }
    }

    private fun submitForm() {
        val state = _uiState.value
        if (state.isLoading || state.step != ChangeEmailStep.FORM) return
        if (state.fieldErrors.keys.any { it in ChangeEmailFields }) {
            _uiState.update {
                it.copy(
                    touchedFields = it.touchedFields + ChangeEmailFields,
                    validationAttempt = it.validationAttempt + 1,
                    error = null,
                )
            }
            return
        }
        val newEmail = state.newEmail.trim()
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
                            touchedFields = emptySet(),
                            validationAttempt = 0,
                        )
                    }
                    otpGuard.reset()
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

    private fun autoSubmitOtpIfComplete() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.isLoading) return
        if (!otpGuard.shouldAutoSubmit(challengeId, state.code)) return
        when (state.step) {
            ChangeEmailStep.OTP_OLD -> submitOtpOld()
            ChangeEmailStep.OTP_NEW -> submitOtpNew()
            else -> Unit
        }
    }

    private fun submitOtpOld() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.isLoading || state.step != ChangeEmailStep.OTP_OLD) return
        if (state.code.length != AccountFormValidation.OTP_CODE_LENGTH) {
            _uiState.update { it.copy(error = ChangeEmailError.OtpIncomplete) }
            return
        }
        otpGuard.markSubmitted(challengeId, state.code)
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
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
                            touchedFields = emptySet(),
                            validationAttempt = 0,
                        )
                    }
                    otpGuard.reset()
                },
                onFailure = { error ->
                    val mapped = error.toFailure().toChangeEmailError()
                    if (mapped is ChangeEmailError.OtpInvalid) {
                        otpGuard.reset()
                    }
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
        if (state.code.length != AccountFormValidation.OTP_CODE_LENGTH) {
            _uiState.update { it.copy(error = ChangeEmailError.OtpIncomplete) }
            return
        }
        otpGuard.markSubmitted(challengeId, state.code)
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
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
                            touchedFields = emptySet(),
                            validationAttempt = 0,
                        )
                    }
                    otpGuard.reset()
                },
                onFailure = { error ->
                    val mapped = error.toFailure().toChangeEmailError()
                    if (mapped is ChangeEmailError.OtpInvalid) {
                        otpGuard.reset()
                    }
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
                    otpGuard.reset()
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
                touchedFields = emptySet(),
                validationAttempt = 0,
            )
        }
        otpGuard.reset()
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
    val touchedFields: Set<AccountField> = emptySet(),
    val validationAttempt: Int = 0,
) {
    val fieldErrors: Map<AccountField, AccountFieldError>
        get() =
            buildMap {
                AccountFormValidation.newEmail(newEmail, currentEmail)?.let {
                    put(AccountField.Email, it)
                }
                AccountFormValidation.currentPassword(currentPassword)?.let {
                    put(AccountField.CurrentPassword, it)
                }
            }

    val visibleFieldErrors: Map<AccountField, AccountFieldError>
        get() = fieldErrors.filterKeys { it in touchedFields }
}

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

    data class MarkFieldTouched(val field: AccountField) : ChangeEmailIntent

    data object ClearError : ChangeEmailIntent
}

sealed interface ChangeEmailError {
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

private val ChangeEmailFields =
    setOf(
        AccountField.Email,
        AccountField.CurrentPassword,
    )
