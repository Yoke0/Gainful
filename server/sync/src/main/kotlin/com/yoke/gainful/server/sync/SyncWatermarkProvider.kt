package com.yoke.gainful.server.sync

import kotlin.uuid.Uuid

data class SyncWatermark(
    val transactionCursor: String?,
    val watchlistVersion: Long,
)

/** Reads the authoritative REST sync watermarks for a user. */
fun interface SyncWatermarkProvider {
    suspend fun current(userId: Uuid): SyncWatermark
}
