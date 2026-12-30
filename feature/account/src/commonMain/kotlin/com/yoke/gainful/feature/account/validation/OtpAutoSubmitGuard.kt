package com.yoke.gainful.feature.account.validation

internal class OtpAutoSubmitGuard {
    private var lastSubmitted: SubmittedOtp? = null

    fun onCodeChanged(code: String) {
        if (code.length < AccountFormValidation.OTP_CODE_LENGTH) {
            lastSubmitted = null
        }
    }

    fun shouldAutoSubmit(challengeId: String, code: String): Boolean =
        code.length == AccountFormValidation.OTP_CODE_LENGTH &&
            lastSubmitted != SubmittedOtp(challengeId, code)

    fun markSubmitted(challengeId: String, code: String) {
        lastSubmitted = SubmittedOtp(challengeId, code)
    }

    fun reset() {
        lastSubmitted = null
    }

    private data class SubmittedOtp(val challengeId: String, val code: String)
}
