package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import io.ktor.http.HttpStatusCode

/** True when a failure means the session cannot be renewed and requires re-authentication. */
fun Throwable.isSessionExpiryFailure(): Boolean =
    this is RefreshTokenExpiredException ||
        (this is Failure.Http && (status == HttpStatusCode.Unauthorized || status == HttpStatusCode.Forbidden))

/** Refresh token associated with a deterministic refresh failure, when available. */
fun Throwable.sessionExpiryRefreshToken(): String? = (this as? RefreshTokenExpiredException)?.refreshToken

/** True when a refresh result belonged to a stale session and must not expire the current one. */
fun Throwable.isStaleSessionFailure(): Boolean = this is StaleSessionRefreshException
