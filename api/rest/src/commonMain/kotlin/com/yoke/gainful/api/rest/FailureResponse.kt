package com.yoke.gainful.api.rest

import kotlinx.serialization.Serializable

@Serializable
data class FailureResponse(
    val code: String,
    val message: String,
    val requestId: String,
    val attemptsRemaining: Int? = null,
    val conflict: RegistrationConflictDetails? = null,
)
