package com.yoke.gainful.feature.account.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.RegistrationConflictDetails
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
                        val changed =
                            AccountRules.normalizeUsername(state.username) !=
                                AccountRules.normalizeUsername(intent.value)
                        state.copy(
                            username = intent.value,
                            error =
                                if (changed) {
                                    state.error.afterFieldEdit(RegisterConflictField.Username)
                                } else {
                                    state.error
                                },
                            conflictEditRequired = if (changed) false else state.conflictEditRequired,
                        )
                    }
                }
            }

            is RegisterIntent.SetEmail -> {
                _uiState.update { state ->
                    if (state.step != RegisterStep.FORM || state.email == intent.value) {
                        state
                    } else {
                        val changed =
                            AccountRules.normalizeEmail(state.email) !=
                                AccountRules.normalizeEmail(intent.value)
                        state.copy(
                            email = intent.value,
                            error =
                                if (changed) {
                                    state.error.afterFieldEdit(RegisterConflictField.Email)
                                } else {
                                    state.error
                                },
                            conflictEditRequired = if (changed) false else state.conflictEditRequired,
                        )
                    }
                }
            }

            is RegisterIntent.SetPassword -> {
                val state = _uiState.value
                if (state.step != RegisterStep.FORM || state.password == intent.value) return
                val changed = state.password != intent.value
                _uiState.update {
                    it.copy(
                        password = intent.value,
                        error = it.error.preserveConflict(),
                    )
                }
                if (changed) updatePasswordStrength(intent.value)
            }

            is RegisterIntent.SetConfirmPassword -> {
                _uiState.update { state ->
                    if (state.step != RegisterStep.FORM || state.confirmPassword == intent.value) {
                        state
                    } else {
                        state.copy(
                            confirmPassword = intent.value,
                            error = state.error.preserveConflict(),
                        )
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
                        state.copy(
                            agreedToTerms = !state.agreedToTerms,
                            error = state.error.preserveConflict(),
                        )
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

            RegisterIntent.EditRegistration -> {
                editRegistration()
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
            _uiState.update { it.copy(error = RegisterError.EmptyFields, conflictEditRequired = false) }
            return
        }
        if (!AccountRules.isValidRegistrationUsername(state.username)) {
            _uiState.update { it.copy(error = RegisterError.UsernameInvalid, conflictEditRequired = false) }
            return
        }
        if (!AccountRules.isValidEmail(state.email)) {
            _uiState.update { it.copy(error = RegisterError.EmailInvalid, conflictEditRequired = false) }
            return
        }
        if (state.password.length < AccountRules.PASSWORD_MIN_LENGTH) {
            _uiState.update { it.copy(error = RegisterError.PasswordTooShort, conflictEditRequired = false) }
            return
        }
        if (state.password.length > AccountRules.PASSWORD_MAX_LENGTH) {
            _uiState.update { it.copy(error = RegisterError.PasswordTooLong, conflictEditRequired = false) }
            return
        }
        if (state.password != state.confirmPassword) {
            _uiState.update { it.copy(error = RegisterError.PasswordMismatch, conflictEditRequired = false) }
            return
        }
        if (!state.agreedToTerms) {
            _uiState.update { it.copy(error = RegisterError.AgreementRequired, conflictEditRequired = false) }
            return
        }
        val conflictSnapshot = state.conflictSnapshot
        if (conflictSnapshot != null && !state.hasResolvedConflict(conflictSnapshot)) {
            _uiState.update { it.copy(conflictEditRequired = true) }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    conflictSnapshot = null,
                    conflictEditRequired = false,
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
                            conflict = null,
                            conflictMatchesCurrentEmail = false,
                            conflictSnapshot = null,
                            conflictEditRequired = false,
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
                    val mapped = error.toFailure().toRegisterError()
                    if (mapped is RegisterError.Conflict) {
                        enterConflict(mapped.details)
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = mapped,
                            )
                        }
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
                            conflict = null,
                            conflictMatchesCurrentEmail = false,
                            conflictSnapshot = null,
                            conflictEditRequired = false,
                            registerSuccess = false,
                        )
                    }
                },
                onFailure = { error ->
                    val mapped = error.toFailure().toRegisterError()
                    if (mapped is RegisterError.Conflict) {
                        enterConflict(mapped.details)
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = mapped,
                                code = if (mapped is RegisterError.OtpInvalid) "" else it.code,
                            )
                        }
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
                    val mapped = error.toFailure().toRegisterError()
                    if (mapped is RegisterError.Conflict) {
                        enterConflict(mapped.details)
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = mapped,
                            )
                        }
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
        if (state.step == RegisterStep.CONFLICT) {
            _uiState.update {
                it.copy(
                    step = RegisterStep.FORM,
                    conflict = null,
                    conflictMatchesCurrentEmail = false,
                    error = null,
                    conflictSnapshot = null,
                    conflictEditRequired = false,
                    challengeId = null,
                    maskedEmail = null,
                    expiresAt = null,
                    resendAvailableAt = null,
                    code = "",
                    registerSuccess = false,
                    accountSwitch = null,
                    accountSwitchInProgress = false,
                    accountSwitchFailure = null,
                )
            }
            return
        }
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
                    conflictSnapshot = null,
                    conflictEditRequired = false,
                    registerSuccess = false,
                    accountSwitch = null,
                    accountSwitchInProgress = false,
                    accountSwitchFailure = null,
                )
            }
        }
    }

    private fun editRegistration() {
        val state = _uiState.value
        if (state.isLoading || state.step != RegisterStep.CONFLICT) return
        val details = state.conflict
        _uiState.update {
            it.copy(
                step = RegisterStep.FORM,
                conflict = null,
                conflictMatchesCurrentEmail = false,
                error = RegisterError.Conflict(details),
                conflictEditRequired = false,
                challengeId = null,
                maskedEmail = null,
                expiresAt = null,
                resendAvailableAt = null,
                code = "",
                registerSuccess = false,
                accountSwitch = null,
                accountSwitchInProgress = false,
                accountSwitchFailure = null,
            )
        }
    }

    private suspend fun enterConflict(details: RegistrationConflictDetails?) {
        val state = _uiState.value
        val currentEmail = currentAccountEmail()
        val matchesCurrentEmail =
            details?.emailRegistered == true &&
                !currentEmail.isNullOrBlank() &&
                AccountRules.normalizeEmail(state.email) == AccountRules.normalizeEmail(currentEmail)
        _uiState.update {
            it.copy(
                isLoading = false,
                step = RegisterStep.CONFLICT,
                conflict = details,
                conflictMatchesCurrentEmail = matchesCurrentEmail,
                conflictSnapshot =
                    RegisterConflictSnapshot(
                        username = state.username,
                        email = state.email,
                        details = details,
                    ),
                conflictEditRequired = false,
                error = null,
                challengeId = null,
                maskedEmail = null,
                expiresAt = null,
                resendAvailableAt = null,
                code = "",
            )
        }
    }

    private suspend fun currentAccountEmail(): String? {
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
        return authRepository.userProfile.value?.email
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
                    conflictSnapshot = null,
                    conflictEditRequired = false,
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
    val conflict: RegistrationConflictDetails? = null,
    val conflictMatchesCurrentEmail: Boolean = false,
    val conflictSnapshot: RegisterConflictSnapshot? = null,
    val conflictEditRequired: Boolean = false,
    val registerSuccess: Boolean = false,
    val accountSwitch: AccountSwitchPrompt? = null,
    val accountSwitchInProgress: Boolean = false,
    val accountSwitchFailure: Failure? = null,
)

data class RegisterConflictSnapshot(
    val username: String,
    val email: String,
    val details: RegistrationConflictDetails?,
)

enum class RegisterStep {
    FORM,
    VERIFY,
    CONFLICT,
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

    data class Conflict(val details: RegistrationConflictDetails? = null) : RegisterError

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

        this is Failure.Http && code == "REGISTRATION_CONFLICT" -> {
            RegisterError.Conflict(conflict)
        }

        this is Failure.Http && status == HttpStatusCode.Unauthorized -> {
            RegisterError.SessionExpired
        }

        else -> {
            RegisterError.Failed(this)
        }
    }

private enum class RegisterConflictField {
    Username,
    Email,
}

private fun RegisterError?.afterFieldEdit(field: RegisterConflictField): RegisterError? {
    if (this !is RegisterError.Conflict || details == null) return null
    val updated =
        when (field) {
            RegisterConflictField.Username -> details.copy(usernameRegistered = false)
            RegisterConflictField.Email -> details.copy(emailRegistered = false)
        }
    return if (updated.emailRegistered || updated.usernameRegistered) {
        RegisterError.Conflict(updated)
    } else {
        null
    }
}

private fun RegisterError?.preserveConflict(): RegisterError? = if (this is RegisterError.Conflict) this else null

private fun RegisterUiState.hasResolvedConflict(snapshot: RegisterConflictSnapshot): Boolean {
    val usernameChanged =
        AccountRules.normalizeUsername(username) != AccountRules.normalizeUsername(snapshot.username)
    val emailChanged =
        AccountRules.normalizeEmail(email) != AccountRules.normalizeEmail(snapshot.email)
    val details = snapshot.details
    return if (details == null) {
        usernameChanged || emailChanged
    } else {
        (!details.usernameRegistered || usernameChanged) &&
            (!details.emailRegistered || emailChanged)
    }
}
