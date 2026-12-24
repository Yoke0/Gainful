package com.yoke.gainful.model

/** The single verified account session marker; tokens are kept in secure storage. */
data class ActiveSession(
    val accountId: String,
    val verifiedAt: Long = 0L,
)
