package com.yoke.gainful.server.util

import com.yoke.gainful.api.PasswordStrength

/**
 * Mirrors the client-side strength heuristic used by registration. Only the
 * coarse result is stored and returned; the password itself is never persisted.
 */
object PasswordStrengthEvaluator {
    fun evaluate(password: String): PasswordStrength {
        var score = 0
        if (password.length >= 8) score++
        if (password.length >= 10) score++
        if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) score++
        if (password.any { it.isDigit() }) score++
        if (password.any { !it.isLetterOrDigit() }) score++
        return when {
            score <= 1 -> PasswordStrength.WEAK
            score <= 2 -> PasswordStrength.FAIR
            score <= 3 -> PasswordStrength.MEDIUM
            else -> PasswordStrength.STRONG
        }
    }
}
