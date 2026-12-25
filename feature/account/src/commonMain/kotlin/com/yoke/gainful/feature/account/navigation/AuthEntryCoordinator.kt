package com.yoke.gainful.feature.account.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Carries a pending login destination across the authenticated-to-local content switch that
 * happens when the currently signed-in account resets its password.
 */
class AuthEntryCoordinator {
    private val _pendingLoginEmail = MutableStateFlow<String?>(null)
    val pendingLoginEmail: StateFlow<String?> = _pendingLoginEmail.asStateFlow()

    fun requestLogin(email: String) {
        _pendingLoginEmail.value = email.trim().takeIf { it.isNotEmpty() }
    }

    fun consumeLoginRequest() {
        _pendingLoginEmail.value = null
    }
}
