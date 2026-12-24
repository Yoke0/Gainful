package com.yoke.gainful.database

/**
 * Temporary owner assigned to rows that existed before account-aware storage. The app-level
 * migration moves these rows to the resolved account; new code must never use this value.
 */
const val LEGACY_ACCOUNT_ID = "__legacy__"
