package com.yoke.gainful.feature.account.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.api.rest.RegistrationConflictDetails
import com.yoke.gainful.data.account.AccountSessionController
import com.yoke.gainful.data.account.GuestTransactionImportSource
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.feature.account.components.calculatePasswordStrength
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
import com.yoke.gainful.feature.account.validation.AccountFormValidation
import com.yoke.gainful.feature.account.validation.OtpAutoSubmitGuard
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
    private val accountSessionController: AccountSessionController,
    private val guestTransactionImporter: GuestTransactionImportSource,
) : ViewModel() {
    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()
    private var verifiedAccountId: String? = null
    private val otpGuard = OtpAutoSubmitGuard()

    override fun onCleared() {
        super.onCleared()
        val controller = accountSessionController
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                controller.cancelVerification()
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
                            touchedFields = state.touchedFields + AccountField.Username,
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
                            touchedFields = state.touchedFields + AccountField.Email,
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
                        touchedFields = it.touchedFields + AccountField.NewPassword,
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
                            touchedFields = state.touchedFields + AccountField.ConfirmPassword,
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
                            touchedFields = state.touchedFields + AccountField.Agreement,
                            error = state.error.preserveConflict(),
                        )
                    }
                }
            }

            RegisterIntent.Submit -> {
                submitForm()
            }

            is RegisterIntent.SetOtp -> {
                val code =
                    intent.value
                        .filter(Char::isDigit)
                        .take(AccountFormValidation.OTP_CODE_LENGTH)
                _uiState.update { state ->
                    if (state.step != RegisterStep.VERIFY) {
                        state
                    } else {
                        state.copy(
                            code = code,
                            error = null,
                        )
                    }
                }
                otpGuard.onCodeChanged(code)
                autoSubmitOtpIfComplete()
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

            RegisterIntent.ImportGuestTransactions -> {
                importGuestTransactions()
            }

            RegisterIntent.SkipGuestImport -> {
                skipGuestImport()
            }

            RegisterIntent.ClearError -> {
                _uiState.update { it.copy(error = null) }
            }

            is RegisterIntent.MarkFieldTouched -> {
                _uiState.update { state ->
                    if (intent.field !in RegisterFormFields || intent.field in state.touchedFields) {
                        state
                    } else {
                        state.copy(touchedFields = state.touchedFields + intent.field)
                    }
                }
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
            state.registerSuccess
        ) {
            return
        }
        if (state.fieldErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    touchedFields = it.touchedFields + RegisterFormFields,
                    validationAttempt = it.validationAttempt + 1,
                    error = it.error as? RegisterError.Conflict,
                    conflictEditRequired = false,
                )
            }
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
                )
            }
            val result =
                try {
                    accountSessionController.startRegistration(state.username, state.email, state.password)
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
                            touchedFields = emptySet(),
                            validationAttempt = 0,
                        )
                    }
                    otpGuard.reset()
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

    private fun autoSubmitOtpIfComplete() {
        val state = _uiState.value
        val challengeId = state.challengeId ?: return
        if (state.step != RegisterStep.VERIFY || state.isLoading || state.registerSuccess) return
        if (!otpGuard.shouldAutoSubmit(challengeId, state.code)) return
        submitOtp()
    }

    private fun submitOtp() {
        val state = _uiState.value
        if (
            state.isLoading ||
            state.step != RegisterStep.VERIFY ||
            state.challengeId == null ||
            state.registerSuccess
        ) {
            return
        }
        if (state.code.length != AccountFormValidation.OTP_CODE_LENGTH) {
            _uiState.update { it.copy(error = RegisterError.OtpIncomplete) }
            return
        }
        val challengeId = state.challengeId
        otpGuard.markSubmitted(challengeId, state.code)
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val result =
                try {
                    accountSessionController.verifyRegistration(challengeId, state.code)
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
                    otpGuard.reset()
                },
                onFailure = { error ->
                    val mapped = error.toFailure().toRegisterError()
                    if (mapped is RegisterError.Conflict) {
                        enterConflict(mapped.details)
                    } else {
                        if (mapped is RegisterError.OtpInvalid) {
                            otpGuard.reset()
                        }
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
                    accountSessionController.resendRegistration(challengeId)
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
            state.showGuestImportPrompt
        ) {
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result =
                try {
                    accountSessionController.commitVerifiedAccount()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AccountSessionResult.Failed(Failure.Transport.Unknown(e))
                }
            when (result) {
                is AccountSessionResult.Success -> {
                    verifiedAccountId = result.accountId
                    val guestTransactionCount =
                        try {
                            guestTransactionImporter.guestTransactionCount()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            0
                        }
                    if (guestTransactionCount > 0) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = null,
                                guestTransactionCount = guestTransactionCount,
                                showGuestImportPrompt = true,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(isLoading = false, registerSuccess = true, error = null)
                        }
                    }
                }

                AccountSessionResult.SessionExpired -> {
                    _uiState.update {
                        it.copy(isLoading = false, error = RegisterError.SessionExpired)
                    }
                }

                is AccountSessionResult.Failed -> {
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

    private fun importGuestTransactions() {
        val state = _uiState.value
        val accountId = verifiedAccountId ?: return
        if (state.isLoading || !state.showGuestImportPrompt) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                guestTransactionImporter.importGuestTransactions(accountId)
                verifiedAccountId = null
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        showGuestImportPrompt = false,
                        guestTransactionCount = 0,
                        registerSuccess = true,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isLoading = false) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = RegisterError.Failed(Failure.Transport.Unknown(e)),
                    )
                }
            }
        }
    }

    private fun skipGuestImport() {
        val state = _uiState.value
        if (state.isLoading || !state.showGuestImportPrompt) return
        verifiedAccountId = null
        _uiState.update {
            it.copy(
                showGuestImportPrompt = false,
                guestTransactionCount = 0,
                registerSuccess = true,
                error = null,
            )
        }
    }

    private fun backToForm() {
        val state = _uiState.value
        if (state.isLoading) return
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
                    touchedFields = emptySet(),
                    validationAttempt = 0,
                )
            }
            otpGuard.reset()
            return
        }
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            try {
                accountSessionController.cancelVerification()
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
                    touchedFields = emptySet(),
                    validationAttempt = 0,
                )
            }
            otpGuard.reset()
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
                touchedFields = emptySet(),
                validationAttempt = 0,
            )
        }
        otpGuard.reset()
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
                touchedFields = emptySet(),
                validationAttempt = 0,
            )
        }
        otpGuard.reset()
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
    val showGuestImportPrompt: Boolean = false,
    val guestTransactionCount: Int = 0,
    val touchedFields: Set<AccountField> = emptySet(),
    val validationAttempt: Int = 0,
) {
    val fieldErrors: Map<AccountField, AccountFieldError>
        get() =
            buildMap {
                AccountFormValidation.registrationUsername(username)?.let {
                    put(AccountField.Username, it)
                }
                AccountFormValidation.email(email)?.let {
                    put(AccountField.Email, it)
                }
                AccountFormValidation.newPassword(password)?.let {
                    put(AccountField.NewPassword, it)
                }
                AccountFormValidation.confirmPassword(password, confirmPassword)?.let {
                    put(AccountField.ConfirmPassword, it)
                }
                AccountFormValidation.agreement(agreedToTerms)?.let {
                    put(AccountField.Agreement, it)
                }
            }

    val visibleFieldErrors: Map<AccountField, AccountFieldError>
        get() = fieldErrors.filterKeys { it in touchedFields }
}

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

private val RegisterFormFields =
    setOf(
        AccountField.Username,
        AccountField.Email,
        AccountField.NewPassword,
        AccountField.ConfirmPassword,
        AccountField.Agreement,
    )
