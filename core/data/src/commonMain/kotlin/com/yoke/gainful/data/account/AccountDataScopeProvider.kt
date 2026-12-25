package com.yoke.gainful.data.account

import com.yoke.gainful.data.repository.WatchlistSyncScopeProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Session-bound bridge for code that cannot yet receive an explicit AccountDataScope (the legacy
 * feature ViewModels and background services). The session manager is the only writer.
 *
 * New code should depend on an explicit account id/scope. This provider exists so the current
 * single-session UI can be migrated incrementally without mixing account data.
 */
class AccountDataScopeProvider : WatchlistSyncScopeProvider {
    private val _current = MutableStateFlow<AccountDataScope?>(null)
    override val current: StateFlow<AccountDataScope?> = _current.asStateFlow()

    fun set(scope: AccountDataScope) {
        _current.value = scope
    }

    fun clear() {
        _current.value = null
    }

    fun require(): AccountDataScope =
        _current.value ?: error("No active account data scope")
}
