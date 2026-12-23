package com.yoke.gainful.data.repository

import kotlin.concurrent.Volatile

interface SyncLifecycle {
    fun startPeriodicSync()

    fun stopPeriodicSync()

    /** Cancels sync and waits until any in-flight sync has actually stopped. */
    suspend fun stopAndAwait() {
        stopPeriodicSync()
    }
}

/**
 * Breaks the DI cycle between [AuthRepository] (which stops sync on logout/expiry) and
 * the sync service (which depends on [AuthRepository] for session expiry).
 */
class SyncLifecycleRegistry {
    @Volatile
    var lifecycle: SyncLifecycle? = null

    fun stop() {
        lifecycle?.stopPeriodicSync()
    }

    suspend fun stopAndAwait() {
        lifecycle?.stopAndAwait()
    }
}
