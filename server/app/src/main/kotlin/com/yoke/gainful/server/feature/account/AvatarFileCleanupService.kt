package com.yoke.gainful.server.feature.account

import com.yoke.gainful.server.infra.database.Files
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.storage.FileStorage
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.slf4j.LoggerFactory
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.uuid.Uuid

internal const val MAX_AVATAR_HISTORY = 10

class AvatarFileCleanupService(private val fileStorage: FileStorage) {
    private val log = LoggerFactory.getLogger(AvatarFileCleanupService::class.java)

    suspend fun cleanup(now: Instant, orphanRetention: Duration): Int {
        val removedHistory = pruneAvatarHistory()
        val removedOrphans = cleanupOrphans(now, orphanRetention)
        return removedHistory + removedOrphans
    }

    private suspend fun pruneAvatarHistory(): Int {
        val removedRows =
            transaction {
                val currentKeys =
                    Users.selectAll().associate { row ->
                        row[Users.id] to avatarStorageKey(row[Users.avatarUrl])
                    }
                val rowsToDelete = mutableListOf<Pair<Uuid, String>>()
                val grouped =
                    Files.selectAll()
                        .where { Files.purpose eq AVATAR_PURPOSE }
                        .groupBy { it[Files.userId] }
                for ((userId, rows) in grouped) {
                    val currentKey = currentKeys[userId]
                    var keptHistory = 0
                    for (row in rows.sortedByDescending { avatarLastUsedAt(it) }) {
                        val key = row[Files.storageKey]
                        if (key == currentKey) continue
                        if (keptHistory < MAX_AVATAR_HISTORY) {
                            keptHistory++
                            continue
                        }
                        rowsToDelete += row[Files.id] to key
                    }
                }
                rowsToDelete.forEach { (id, _) ->
                    Files.deleteWhere { Files.id eq id }
                }
                rowsToDelete
            }

        var removed = 0
        for ((_, key) in removedRows) {
            try {
                if (fileStorage.delete(key)) removed++
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                log.warn("Failed to remove retired avatar history file {}", key, cause)
            }
        }
        return removed
    }

    private suspend fun cleanupOrphans(now: Instant, retention: Duration): Int {
        val referencedKeys =
            transaction {
                buildSet {
                    Files.selectAll().forEach { row -> add(row[Files.storageKey]) }
                    Users.selectAll().forEach { row ->
                        avatarStorageKey(row[Users.avatarUrl])?.let(::add)
                    }
                }
            }
        val cutoff = now - retention
        var removed = 0
        for (file in fileStorage.list()) {
            if (file.key in referencedKeys || file.lastModified >= cutoff) continue
            try {
                if (fileStorage.delete(file.key)) removed++
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                log.warn("Failed to remove orphaned avatar file {}", file.key, cause)
            }
        }
        return removed
    }
}
