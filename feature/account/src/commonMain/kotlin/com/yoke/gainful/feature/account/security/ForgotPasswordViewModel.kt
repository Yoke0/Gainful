package com.yoke.gainful.feature.account.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.account.AccountSessionController
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.feature.account.components.calculatePasswordStrength
import com.yoke.gainful.feature.account.navigation.AuthEntryCoordinator
import com.yoke.gainful.feature.account.register.PasswordStrength
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

class ForgotPasswordViewModel(
    private val authRepository: AuthRepository,
    private val accountSessionController: AccountSessionController,
    private val authEntryCoordinator: AuthEntryCoordinator? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ForgotPasswordUiState())
    val uiState: StateFlow<ForgotPasswordUiState> = _uiState.asStateFlow()

    fun onIntent(intent: ForgotPasswordIntent) {
        when (intent) {
            is ForgotPasswordIntent.SetEmail -> {
                _uiState.update { it.copy(email = intent.value, error = null) }
            }

            is ForgotPasswordIntent.SetInitialEmail -> {
                _uiState.update { state ->
                    if (intent.value.isBlank() || state.email.isNotBlank()) {
                        state
                    } else {
                        state.copy(email = intent.value, error = null)
                    }
                }
            }

            ForgotPasswordIntent.SubmitEmail -> {
                submitEmail()
            }

            is ForgotPasswordIntent.SetOtp -> {
                _uiState.update {
                    it.copy(
                        code = intent.value.filter(Char::isDigit).take(6),
                        error = null,
                    )
                }
            }

            ForgotPasswordIntent.SubmitOtp -> {
                submitOtp()
            }

            ForgotPasswordIntent.ResendOtp -> {
                resendOtp()
            }

            ForgotPasswordIntent.BackToEmail -> {
                backToEmail()
            }

            is ForgotPasswordIntent.SetNewPassword -> {
                val changed = _uiState.value.newPassword != intent.value
                _uiState.update {
                    it.copy(
                        newPassword = intent.value,
                        passwordStrength = if (changed) calculatePasswordStrength(intent.value) else it.passwordStrength,
                        error = null,
                    )
                }
            }

            is ForgotPasswordIntent.SetConfirmPassword -> {
                _uiState.update { it.copy(confirmPassword = intent.value, error = null) }
            }

            ForgotPasswordIntent.ToggleNewVisibility -> {
                _uiState.update { it.copy(isNewVisible = !it.isNewVisible) }
            }

            ForgotPasswordIntent.ToggleConfirmVisibility -> {
                _uiState.update { it.copy(isConfirmVisible = !it.isConfirmVisible) }
            }

            ForgotPasswordIntent.SubmitNewPassword -> {
                submitNewPassword()
            }

            ForgotPasswordIntent.Complete -> {
                complete()
            }

            ForgotPasswordIntent.ClearError -> {
                _uiState.update { it.copy(error = null) }
            }
        }
    }

    private fun submitEmail() {
        val state = _uiState.value
        if (state.isLoading || state.step != ForgotPasswordStep.EMAIL) return
        val email = state.email.trim()
        if (email.isEmpty()) {
            _uiState.update { it.copy(error = ForgotPasswordError.EmailRequired) }
            return
        }
        if (!AccountRules.isValidEmail(email)) {
            _uiState.update { it.copy(error = ForgotPasswordError.EmailInvalid) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.forgotPassword(email)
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
                            step = ForgotPasswordStep.OTP,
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
                            error = error.toFailure().toForgotPasswordError(),
                        )
                    }
                },
            )
        }
    }

    private fun submitOtp() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.isLoading || state.step != ForgotPasswordStep.OTP) return
        if (state.code.length != 6) {
            _uiState.update { it.copy(error = ForgotPasswordError.OtpIncomplete) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.verifyPasswordReset(challengeId, state.code)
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
                            step = ForgotPasswordStep.NEW_PASSWORD,
                            resetTicket = response.resetTicket,
                            resetTicketExpiresAt = response.expiresAt,
                        )
                    }
                },
                onFailure = { error ->
                    val mapped = error.toFailure().toForgotPasswordError()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = mapped,
                            code = if (mapped is ForgotPasswordError.OtpInvalid) "" else it.code,
                        )
                    }
                },
            )
        }
    }

    private fun resendOtp() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.isLoading || state.step != ForgotPasswordStep.OTP) return
        val now = Clock.System.now().toEpochMilliseconds()
        if ((state.resendAvailableAt ?: 0L) > now) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.resendPasswordReset(challengeId)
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
                            error = error.toFailure().toForgotPasswordError(),
                        )
                    }
                },
            )
        }
    }

    private fun submitNewPassword() {
        val state = _uiState.value
        val resetTicket = state.resetTicket ?: return
        if (state.isLoading || state.step != ForgotPasswordStep.NEW_PASSWORD) return
        if (state.newPassword.length < AccountRules.PASSWORD_MIN_LENGTH) {
            _uiState.update { it.copy(error = ForgotPasswordError.NewTooShort) }
            return
        }
        if (state.newPassword.length > AccountRules.PASSWORD_MAX_LENGTH) {
            _uiState.update { it.copy(error = ForgotPasswordError.NewTooLong) }
            return
        }
        if (state.newPassword != state.confirmPassword) {
            _uiState.update { it.copy(error = ForgotPasswordError.Mismatch) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val resetCurrentAccount = isCurrentAccountAfterRefresh(state.email)
            val result =
                try {
                    authRepository.resetPassword(resetTicket, state.newPassword)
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
                            step = ForgotPasswordStep.SUCCESS,
                            currentAccountReset = resetCurrentAccount,
                            completed = false,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = error.toFailure().toForgotPasswordError(),
                        )
                    }
                },
            )
        }
    }

    private fun complete() {
        val state = _uiState.value
        if (state.step != ForgotPasswordStep.SUCCESS || state.isLoading || state.completed) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            if (state.currentAccountReset) {
                authEntryCoordinator?.requestLogin(state.email)
                try {
                    accountSessionController.endSessionWithoutClearingData()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The server already revoked all sessions; the local auth state is still cleared.
                }
                if (authRepository.authState.value is AuthState.Authenticated) {
                    authEntryCoordinator?.consumeLoginRequest()
                }
            }
            _uiState.update { it.copy(isLoading = false, completed = true) }
        }
    }

    private suspend fun isCurrentAccountAfterRefresh(targetEmail: String): Boolean {
        val cached = authRepository.userProfile.value?.email
        try {
            if (cached.isNullOrBlank()) {
                authRepository.refreshProfile()
            } else {
                authRepository.refreshProfileIfStale()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fall back to the cached profile when the refresh cannot complete.
        }
        val currentEmail = authRepository.userProfile.value?.email
        return !currentEmail.isNullOrBlank() &&
            AccountRules.normalizeEmail(currentEmail) == AccountRules.normalizeEmail(targetEmail)
    }

    private fun backToEmail() {
        if (_uiState.value.isLoading) return
        _uiState.update {
            it.copy(
                step = ForgotPasswordStep.EMAIL,
                challengeId = null,
                maskedEmail = null,
                expiresAt = null,
                resendAvailableAt = null,
                code = "",
                resetTicket = null,
                resetTicketExpiresAt = null,
                error = null,
                currentAccountReset = false,
                completed = false,
            )
        }
    }
}

data class ForgotPasswordUiState(
    val step: ForgotPasswordStep = ForgotPasswordStep.EMAIL,
    val email: String = "",
    val challengeId: String? = null,
    val maskedEmail: String? = null,
    val expiresAt: Long? = null,
    val resendAvailableAt: Long? = null,
    val code: String = "",
    val resetTicket: String? = null,
    val resetTicketExpiresAt: Long? = null,
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isNewVisible: Boolean = false,
    val isConfirmVisible: Boolean = false,
    val passwordStrength: PasswordStrength = PasswordStrength.WEAK,
    val isLoading: Boolean = false,
    val error: ForgotPasswordError? = null,
    val currentAccountReset: Boolean = false,
    val completed: Boolean = false,
)

enum class ForgotPasswordStep {
    EMAIL,
    OTP,
    NEW_PASSWORD,
    SUCCESS,
}

sealed interface ForgotPasswordIntent {
    data class SetEmail(val value: String) : ForgotPasswordIntent

    data class SetInitialEmail(val value: String) : ForgotPasswordIntent

    data object SubmitEmail : ForgotPasswordIntent

    data class SetOtp(val value: String) : ForgotPasswordIntent

    data object SubmitOtp : ForgotPasswordIntent

    data object ResendOtp : ForgotPasswordIntent

    data object BackToEmail : ForgotPasswordIntent

    data class SetNewPassword(val value: String) : ForgotPasswordIntent

    data class SetConfirmPassword(val value: String) : ForgotPasswordIntent

    data object ToggleNewVisibility : ForgotPasswordIntent

    data object ToggleConfirmVisibility : ForgotPasswordIntent

    data object SubmitNewPassword : ForgotPasswordIntent

    data object Complete : ForgotPasswordIntent

    data object ClearError : ForgotPasswordIntent
}

sealed interface ForgotPasswordError {
    data object EmailRequired : ForgotPasswordError

    data object EmailInvalid : ForgotPasswordError

    data object OtpIncomplete : ForgotPasswordError

    data class OtpInvalid(val attemptsRemaining: Int? = null) : ForgotPasswordError

    data object OtpExpired : ForgotPasswordError

    data object OtpLocked : ForgotPasswordError

    data object TicketInvalid : ForgotPasswordError

    data object NewTooShort : ForgotPasswordError

    data object NewTooLong : ForgotPasswordError

    data object Mismatch : ForgotPasswordError

    data class Failed(val failure: Failure) : ForgotPasswordError
}

private fun Throwable.toFailure(): Failure = this as? Failure ?: Failure.Transport.Unknown(this)

private fun Failure.toForgotPasswordError(): ForgotPasswordError =
    when {
        this is Failure.Http && code == "VERIFICATION_INVALID" -> {
            ForgotPasswordError.OtpInvalid(attemptsRemaining)
        }

        this is Failure.Http && code == "VERIFICATION_EXPIRED" -> {
            ForgotPasswordError.OtpExpired
        }

        this is Failure.Http && code == "VERIFICATION_LOCKED" -> {
            ForgotPasswordError.OtpLocked
        }

        this is Failure.Http && code == "RESET_TICKET_INVALID" -> {
            ForgotPasswordError.TicketInvalid
        }

        else -> {
            ForgotPasswordError.Failed(this)
        }
    }
