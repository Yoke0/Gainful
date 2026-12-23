package com.yoke.gainful.navigation

import androidx.lifecycle.ViewModelStore

/**
 * Retains auth-flow ViewModels across configuration changes for one auth session, and
 * clears them when the auth session key changes or the user becomes authenticated.
 */
class SessionViewModelStoreRegistry {
    private var sessionKey: Any? = null
    private var store: ViewModelStore? = null

    fun storeFor(key: Any): ViewModelStore {
        val current = store
        if (current != null && sessionKey == key) return current
        current?.clear()
        return ViewModelStore().also {
            sessionKey = key
            store = it
        }
    }

    fun clear() {
        store?.clear()
        store = null
        sessionKey = null
    }
}
