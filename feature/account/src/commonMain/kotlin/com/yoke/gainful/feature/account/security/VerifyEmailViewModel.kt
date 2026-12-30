package com.yoke.gainful.feature.account.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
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

class VerifyEmailViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(VerifyEmailUiState(email = currentEmail()))
    val uiState: StateFlow<VerifyEmailUiState> = _uiState.asStateFlow()
    private val otpGuard = OtpAutoSubmitGuard()

    private fun currentEmail(): String =
        (authRepository.authState.value as? AuthState.Authenticated)?.profile?.email.orEmpty()

    init {
        start()
    }

    fun onIntent(intent: VerifyEmailIntent) {
        when (intent) {
            VerifyEmailIntent.Start -> {
                start()
            }

            is VerifyEmailIntent.SetOtp -> {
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

            VerifyEmailIntent.SubmitOtp -> {
                submitOtp()
            }

            VerifyEmailIntent.ResendOtp -> {
                resendOtp()
            }

            VerifyEmailIntent.ClearError -> {
                _uiState.update { it.copy(error = null) }
            }
        }
    }

    private fun start() {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    email = currentEmail(),
                    step = VerifyEmailStep.OTP,
                    challengeId = null,
                    maskedEmail = null,
                    expiresAt = null,
                    resendAvailableAt = null,
                    code = "",
                )
            }
            val result =
                try {
                    authRepository.startVerifyCurrentEmail()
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
                            challengeId = response.challengeId,
                            maskedEmail = response.maskedEmail,
                            expiresAt = response.expiresAt,
                            resendAvailableAt =
                                Clock.System.now().toEpochMilliseconds() +
                                    response.resendAfterSeconds.coerceAtLeast(0) * 1000L,
                            code = "",
                        )
                    }
                    otpGuard.reset()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = error.toFailure().toVerifyEmailError(),
                        )
                    }
                },
            )
        }
    }

    private fun autoSubmitOtpIfComplete() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.step != VerifyEmailStep.OTP || state.isLoading) return
        if (!otpGuard.shouldAutoSubmit(challengeId, state.code)) return
        submitOtp()
    }

    private fun submitOtp() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.isLoading || state.step != VerifyEmailStep.OTP) return
        if (state.code.length != AccountFormValidation.OTP_CODE_LENGTH) {
            _uiState.update { it.copy(error = VerifyEmailError.OtpIncomplete) }
            return
        }
        otpGuard.markSubmitted(challengeId, state.code)
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val result =
                try {
                    authRepository.verifyCurrentEmail(challengeId, state.code)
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
                            step = VerifyEmailStep.SUCCESS,
                        )
                    }
                    otpGuard.reset()
                },
                onFailure = { error ->
                    val mapped = error.toFailure().toVerifyEmailError()
                    if (mapped is VerifyEmailError.OtpInvalid) {
                        otpGuard.reset()
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = mapped,
                            code = if (mapped is VerifyEmailError.OtpInvalid) "" else it.code,
                        )
                    }
                },
            )
        }
    }

    private fun resendOtp() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.isLoading || state.step != VerifyEmailStep.OTP) return
        val now = Clock.System.now().toEpochMilliseconds()
        if ((state.resendAvailableAt ?: 0L) > now) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.resendVerifyCurrentEmail(challengeId)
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
                            error = error.toFailure().toVerifyEmailError(),
                        )
                    }
                },
            )
        }
    }
}

data class VerifyEmailUiState(
    val step: VerifyEmailStep = VerifyEmailStep.OTP,
    val challengeId: String? = null,
    val email: String = "",
    val maskedEmail: String? = null,
    val expiresAt: Long? = null,
    val resendAvailableAt: Long? = null,
    val code: String = "",
    val isLoading: Boolean = false,
    val error: VerifyEmailError? = null,
)

enum class VerifyEmailStep {
    OTP,
    SUCCESS,
}

sealed interface VerifyEmailIntent {
    data object Start : VerifyEmailIntent

    data class SetOtp(val value: String) : VerifyEmailIntent

    data object SubmitOtp : VerifyEmailIntent

    data object ResendOtp : VerifyEmailIntent

    data object ClearError : VerifyEmailIntent
}

sealed interface VerifyEmailError {
    data object OtpIncomplete : VerifyEmailError

    data class OtpInvalid(val attemptsRemaining: Int? = null) : VerifyEmailError

    data object OtpExpired : VerifyEmailError

    data object OtpLocked : VerifyEmailError

    data object SessionExpired : VerifyEmailError

    data class Failed(val failure: Failure) : VerifyEmailError
}

private fun Throwable.toFailure(): Failure = this as? Failure ?: Failure.Transport.Unknown(this)

private fun Failure.toVerifyEmailError(): VerifyEmailError =
    when {
        this is Failure.Http && code == "VERIFICATION_INVALID" -> {
            VerifyEmailError.OtpInvalid(attemptsRemaining)
        }

        this is Failure.Http && code == "VERIFICATION_EXPIRED" -> {
            VerifyEmailError.OtpExpired
        }

        this is Failure.Http && code == "VERIFICATION_LOCKED" -> {
            VerifyEmailError.OtpLocked
        }

        this is Failure.Http && status == HttpStatusCode.Unauthorized -> {
            VerifyEmailError.SessionExpired
        }

        else -> {
            VerifyEmailError.Failed(this)
        }
    }
