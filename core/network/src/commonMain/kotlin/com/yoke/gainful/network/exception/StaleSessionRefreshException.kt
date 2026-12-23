package com.yoke.gainful.network.exception

/**
 * Thrown when a refresh result belongs to a session/token that is no longer current
 * (for example after logout, expiry, or a newer login). The result must be discarded
 * without expiring the newer session.
 */
class StaleSessionRefreshException(
    val refreshToken: String? = null,
) : Exception("Refresh token belongs to a stale session")
