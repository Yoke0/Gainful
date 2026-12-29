package com.yoke.gainful.api.rest

import kotlinx.serialization.Serializable

/**
 * Post-verification or pre-send registration conflict details. Returned only for
 * `REGISTRATION_CONFLICT` responses and never contains account identifiers.
 */
@Serializable
data class RegistrationConflictDetails(
    val emailRegistered: Boolean,
    val usernameRegistered: Boolean,
)
