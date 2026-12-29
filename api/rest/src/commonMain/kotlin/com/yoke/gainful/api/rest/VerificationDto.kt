package com.yoke.gainful.api.rest

import kotlinx.serialization.Serializable

@Serializable
data class RegisterStartRequest(
    val username: String,
    val email: String,
    val password: String,
    val device: DeviceInfo? = null,
)

@Serializable
data class RegisterStartResponse(
    val challengeId: String,
    val maskedEmail: String,
    val expiresAt: Long,
    val resendAfterSeconds: Int,
)

@Serializable
data class VerifyCodeRequest(
    val challengeId: String,
    val code: String,
)

@Serializable
data class ResendCodeRequest(
    val challengeId: String,
)

@Serializable
enum class EmailChangeStep {
    VERIFY_OLD_EMAIL,
    VERIFY_NEW_EMAIL,
}

@Serializable
data class EmailChangeStartRequest(
    val currentPassword: String,
    val newEmail: String,
)

@Serializable
data class EmailChangeStartResponse(
    val challengeId: String,
    val maskedEmail: String,
    val expiresAt: Long,
    val resendAfterSeconds: Int,
    val nextStep: EmailChangeStep,
)

@Serializable
data class VerifyCurrentEmailStartResponse(
    val challengeId: String,
    val maskedEmail: String,
    val expiresAt: Long,
    val resendAfterSeconds: Int,
)

@Serializable
data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String,
)

@Serializable
data class ForgotPasswordRequest(
    val email: String,
)

@Serializable
data class ForgotPasswordResponse(
    val challengeId: String,
    val maskedEmail: String,
    val expiresAt: Long,
    val resendAfterSeconds: Int,
)

@Serializable
data class PasswordResetVerifyResponse(
    val resetTicket: String,
    val expiresAt: Long,
)

@Serializable
data class PasswordResetRequest(
    val resetTicket: String,
    val newPassword: String,
)
