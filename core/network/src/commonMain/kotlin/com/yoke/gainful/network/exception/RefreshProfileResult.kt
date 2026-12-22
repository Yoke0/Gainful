package com.yoke.gainful.network.exception

import com.yoke.gainful.api.Failure

sealed class RefreshProfileResult {
    data object Success : RefreshProfileResult()

    data class Unauthorized(val failure: Failure) : RefreshProfileResult()

    data class Error(val cause: Failure) : RefreshProfileResult()
}
