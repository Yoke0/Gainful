package com.yoke.gainful.feature.account.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.AccountRules
import com.yoke.gainful.api.Failure
import com.yoke.gainful.data.account.AccountSessionManager
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.AccountSwitchResult
import com.yoke.gainful.data.repository.AuthActionResult
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.feature.account.components.AccountSwitchPrompt
import com.yoke.gainful.feature.account.components.calculatePasswordStrength
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

class RegisterViewModel(
    private val authRepository: AuthRepository,
    private val accountSessionManager: AccountSessionManager? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    override fun onCleared() {
        super.onCleared()
        val manager = accountSessionManager
        val repository = authRepository
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                if (manager != null) {
                    manager.cancelVerification()
                } else {
                    repository.cancelPendingRegistration()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort cleanup of an abandoned staged registration.
            }
        }
    }

    fun onIntent(intent: RegisterIntent) {
        when (intent) {
            is RegisterIntent.SetUsername -> {
                _uiState.update { state ->
                    if (state.step != RegisterStep.FORM || state.username == intent.value) {
                        state
                    } else {
                        state.copy(username = intent.value, error = null)
                    }
                }
            }

            is RegisterIntent.SetEmail -> {
                _uiState.update { state ->
                    if (state.step != RegisterStep.FORM || state.email == intent.value) {
                        state
                    } else {
                        state.copy(email = intent.value, error = null)
                    }
                }
            }

            is RegisterIntent.SetPassword -> {
                val state = _uiState.value
                if (state.step != RegisterStep.FORM || state.password == intent.value) return
                val changed = state.password != intent.value
                _uiState.update { it.copy(password = intent.value, error = null) }
                if (changed) updatePasswordStrength(intent.value)
            }

            is RegisterIntent.SetConfirmPassword -> {
                _uiState.update { state ->
                    if (state.step != RegisterStep.FORM || state.confirmPassword == intent.value) {
                        state
                    } else {
                        state.copy(confirmPassword = intent.value, error = null)
                    }
                }
            }

            RegisterIntent.TogglePasswordVisibility -> {
                _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
            }

            RegisterIntent.ToggleAgreement -> {
                _uiState.update { state ->
                    if (state.step != RegisterStep.FORM) {
                        state
                    } else {
                        state.copy(agreedToTerms = !state.agreedToTerms, error = null)
                    }
                }
            }

            RegisterIntent.Submit -> {
                submitForm()
            }

            is RegisterIntent.SetOtp -> {
                _uiState.update { state ->
                    if (state.step != RegisterStep.VERIFY) {
                        state
                    } else {
                        state.copy(
                            code = intent.value.filter(Char::isDigit).take(6),
                            error = null,
                        )
                    }
                }
            }

            RegisterIntent.SubmitOtp -> {
                submitOtp()
            }

            RegisterIntent.ResendOtp -> {
                resendOtp()
            }

            RegisterIntent.BackToForm -> {
                backToForm()
            }

            RegisterIntent.EnterApp -> {
                enterApp()
            }

            RegisterIntent.ClearError -> {
                _uiState.update { it.copy(error = null) }
            }

            RegisterIntent.ConfirmAccountSwitch -> {
                confirmAccountSwitch(clearLocalData = true)
            }

            RegisterIntent.KeepLocalDataAndLogin -> {
                confirmAccountSwitch(clearLocalData = false)
            }

            RegisterIntent.CancelAccountSwitch -> {
                cancelAccountSwitch()
            }
        }
    }

    private fun updatePasswordStrength(password: String) {
        _uiState.update { it.copy(passwordStrength = calculatePasswordStrength(password)) }
    }

    private fun submitForm() {
        val state = _uiState.value
        if (
            state.isLoading ||
            state.step != RegisterStep.FORM ||
            state.accountSwitch != null ||
            state.accountSwitchInProgress ||
            state.registerSuccess
        ) {
            return
        }
        if (
            state.username.isBlank() ||
            state.email.isBlank() ||
            state.password.isBlank() ||
            state.confirmPassword.isBlank()
        ) {
            _uiState.update { it.copy(error = RegisterError.EmptyFields) }
            return
        }
        if (!AccountRules.isValidRegistrationUsername(state.username)) {
            _uiState.update { it.copy(error = RegisterError.UsernameInvalid) }
            return
        }
        if (!AccountRules.isValidEmail(state.email)) {
            _uiState.update { it.copy(error = RegisterError.EmailInvalid) }
            return
        }
        if (state.password.length < AccountRules.PASSWORD_MIN_LENGTH) {
            _uiState.update { it.copy(error = RegisterError.PasswordTooShort) }
            return
        }
        if (state.password.length > AccountRules.PASSWORD_MAX_LENGTH) {
            _uiState.update { it.copy(error = RegisterError.PasswordTooLong) }
            return
        }
        if (state.password != state.confirmPassword) {
            _uiState.update { it.copy(error = RegisterError.PasswordMismatch) }
            return
        }
        if (!state.agreedToTerms) {
            _uiState.update { it.copy(error = RegisterError.AgreementRequired) }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    accountSwitch = null,
                    accountSwitchInProgress = false,
                    accountSwitchFailure = null,
                )
            }
            val result =
                try {
                    authRepository.startRegistration(state.username, state.email, state.password)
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
                            step = RegisterStep.VERIFY,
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
                            error = error.toFailure().toRegisterError(),
                        )
                    }
                },
            )
        }
    }

    private fun submitOtp() {
        val state = _uiState.value
        if (
            state.isLoading ||
            state.step != RegisterStep.VERIFY ||
            state.challengeId == null ||
            state.accountSwitch != null ||
            state.accountSwitchInProgress ||
            state.registerSuccess
        ) {
            return
        }
        if (state.code.length != 6) {
            _uiState.update { it.copy(error = RegisterError.OtpIncomplete) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.verifyRegistration(state.challengeId, state.code)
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
                            step = RegisterStep.SUCCESS,
                            registerSuccess = false,
                        )
                    }
                },
                onFailure = { error ->
                    val mapped = error.toFailure().toRegisterError()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = mapped,
                            code = if (mapped is RegisterError.OtpInvalid) "" else it.code,
                        )
                    }
                },
            )
        }
    }

    private fun resendOtp() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.isLoading || state.step != RegisterStep.VERIFY) return
        val now = Clock.System.now().toEpochMilliseconds()
        if ((state.resendAvailableAt ?: 0L) > now) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    authRepository.resendRegistration(challengeId)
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
                            error = error.toFailure().toRegisterError(),
                        )
                    }
                },
            )
        }
    }

    private fun enterApp() {
        val state = _uiState.value
        if (
            state.isLoading ||
            state.step != RegisterStep.SUCCESS ||
            state.registerSuccess ||
            state.accountSwitch != null ||
            state.accountSwitchInProgress
        ) {
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    if (accountSessionManager != null) {
                        when (val session = accountSessionManager.commitVerifiedAccount()) {
                            is AccountSessionResult.Success -> AuthActionResult.Success
                            AccountSessionResult.SessionExpired -> AuthActionResult.SessionExpired
                            is AccountSessionResult.Failed -> AuthActionResult.Failed(session.failure)
                        }
                    } else {
                        authRepository.commitRegistration()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AuthActionResult.Failed(Failure.Transport.Unknown(e))
                }
            when (result) {
                AuthActionResult.Success -> {
                    _uiState.update {
                        it.copy(isLoading = false, registerSuccess = true, error = null)
                    }
                }

                is AuthActionResult.AccountSwitchRequired -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            accountSwitch =
                                AccountSwitchPrompt(
                                    username = result.username,
                                    unownedLocalData = result.unownedLocalData,
                                ),
                            error = null,
                        )
                    }
                }

                AuthActionResult.SessionExpired -> {
                    _uiState.update {
                        it.copy(isLoading = false, error = RegisterError.SessionExpired)
                    }
                }

                is AuthActionResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = result.failure.toRegisterError(),
                        )
                    }
                }
            }
        }
    }

    private fun backToForm() {
        val state = _uiState.value
        if (state.isLoading || state.accountSwitch != null || state.accountSwitchInProgress) return
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            try {
                if (accountSessionManager != null) {
                    accountSessionManager.cancelVerification()
                } else {
                    authRepository.cancelPendingRegistration()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Leaving the verification step must still reset the local form.
            }
            _uiState.update {
                it.copy(
                    step = RegisterStep.FORM,
                    challengeId = null,
                    maskedEmail = null,
                    expiresAt = null,
                    resendAvailableAt = null,
                    code = "",
                    error = null,
                    isLoading = false,
                    registerSuccess = false,
                    accountSwitch = null,
                    accountSwitchInProgress = false,
                    accountSwitchFailure = null,
                )
            }
        }
    }

    private fun confirmAccountSwitch(clearLocalData: Boolean) {
        val state = _uiState.value
        if (state.accountSwitch == null || state.accountSwitchInProgress) return
        _uiState.update {
            it.copy(accountSwitchInProgress = true, accountSwitchFailure = null)
        }
        viewModelScope.launch {
            val result =
                try {
                    authRepository.confirmAccountSwitch(clearLocalData)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            accountSwitchFailure = Failure.Transport.Unknown(e),
                            accountSwitchInProgress = false,
                        )
                    }
                    return@launch
                }
            when (result) {
                AccountSwitchResult.Confirmed -> {
                    _uiState.update {
                        it.copy(
                            accountSwitch = null,
                            accountSwitchFailure = null,
                            accountSwitchInProgress = false,
                            registerSuccess = true,
                            error = null,
                        )
                    }
                }

                AccountSwitchResult.SessionExpired -> {
                    _uiState.update {
                        it.copy(
                            accountSwitch = null,
                            accountSwitchFailure = null,
                            accountSwitchInProgress = false,
                            error = RegisterError.SessionExpired,
                        )
                    }
                }

                is AccountSwitchResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            accountSwitchFailure = result.failure,
                            accountSwitchInProgress = false,
                        )
                    }
                }
            }
        }
    }

    private fun cancelAccountSwitch() {
        val state = _uiState.value
        if (state.accountSwitch == null || state.accountSwitchInProgress) return
        _uiState.update { it.copy(accountSwitchInProgress = true, accountSwitchFailure = null) }
        viewModelScope.launch {
            try {
                authRepository.cancelAccountSwitch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        accountSwitchFailure = Failure.Transport.Unknown(e),
                        accountSwitchInProgress = false,
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    step = RegisterStep.FORM,
                    challengeId = null,
                    maskedEmail = null,
                    expiresAt = null,
                    resendAvailableAt = null,
                    code = "",
                    accountSwitch = null,
                    accountSwitchFailure = null,
                    accountSwitchInProgress = false,
                    registerSuccess = false,
                    error = null,
                )
            }
        }
    }
}

data class RegisterUiState(
    val username: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isPasswordVisible: Boolean = false,
    val agreedToTerms: Boolean = false,
    val passwordStrength: PasswordStrength = PasswordStrength.WEAK,
    val step: RegisterStep = RegisterStep.FORM,
    val challengeId: String? = null,
    val maskedEmail: String? = null,
    val expiresAt: Long? = null,
    val resendAvailableAt: Long? = null,
    val code: String = "",
    val isLoading: Boolean = false,
    val error: RegisterError? = null,
    val registerSuccess: Boolean = false,
    val accountSwitch: AccountSwitchPrompt? = null,
    val accountSwitchInProgress: Boolean = false,
    val accountSwitchFailure: Failure? = null,
)

enum class RegisterStep {
    FORM,
    VERIFY,
    SUCCESS,
}

enum class PasswordStrength(val level: Int) {
    WEAK(1),
    FAIR(2),
    MEDIUM(3),
    STRONG(4),
}

sealed interface RegisterError {
    data object EmptyFields : RegisterError

    data object UsernameInvalid : RegisterError

    data object EmailInvalid : RegisterError

    data object PasswordMismatch : RegisterError

    data object PasswordTooShort : RegisterError

    data object PasswordTooLong : RegisterError

    data object AgreementRequired : RegisterError

    data object Conflict : RegisterError

    data object SessionExpired : RegisterError

    data object OtpIncomplete : RegisterError

    data class OtpInvalid(val attemptsRemaining: Int? = null) : RegisterError

    data object OtpExpired : RegisterError

    data object OtpLocked : RegisterError

    data class Failed(val failure: Failure) : RegisterError
}

private fun Throwable.toFailure(): Failure = this as? Failure ?: Failure.Transport.Unknown(this)

internal fun Failure.toRegisterError(): RegisterError =
    when {
        this is Failure.Http && code == "VERIFICATION_INVALID" -> {
            RegisterError.OtpInvalid(attemptsRemaining)
        }

        this is Failure.Http && code == "VERIFICATION_EXPIRED" -> {
            RegisterError.OtpExpired
        }

        this is Failure.Http && code == "VERIFICATION_LOCKED" -> {
            RegisterError.OtpLocked
        }

        this is Failure.Http && (code == "REGISTRATION_CONFLICT" || status == HttpStatusCode.Conflict) -> {
            RegisterError.Conflict
        }

        this is Failure.Http && status == HttpStatusCode.Unauthorized -> {
            RegisterError.SessionExpired
        }

        else -> {
            RegisterError.Failed(this)
        }
    }
