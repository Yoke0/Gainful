package com.yoke.gainful.sync

import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration

/** Narrow engine surface used by [SyncScheduler]. */
interface TransactionSyncEngine {
    val syncPrompt: StateFlow<TransactionSyncPrompt?>

    suspend fun sync()

    suspend fun syncOutbox()

    suspend fun isStale(maxAge: Duration): Boolean

    suspend fun currentCursor(): String?

    /** True after the user explicitly paused sync for the current session (for example, canceled migration). */
    fun isPausedForCurrentSession(): Boolean
}

/** Narrow engine surface used by [SyncScheduler]. */
interface WatchlistSyncEngine {
    suspend fun sync()

    suspend fun isStale(maxAge: Duration): Boolean

    suspend fun currentBaseVersion(): Long

    suspend fun hasPendingChanges(): Boolean
}
