package com.yoke.gainful.server.feature.account

import com.yoke.gainful.server.infra.database.Files
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import org.jetbrains.exposed.v1.core.ResultRow

internal const val AVATAR_PURPOSE = "avatar"
internal const val AVATAR_URL_PREFIX = "/avatars/"

internal fun avatarStorageKey(url: String?): String? {
    if (url == null || !url.startsWith(AVATAR_URL_PREFIX)) return null
    val key = url.removePrefix(AVATAR_URL_PREFIX)
    if (
        key.isBlank() ||
        key == "." ||
        key == ".." ||
        key.contains('/') ||
        key.contains('\\')
    ) {
        return null
    }
    return key
}

internal fun avatarUrl(key: String): String = "$AVATAR_URL_PREFIX$key"

/** A retired version's last use is when it stopped being current; fall back to creation time. */
internal fun avatarLastUsedAt(row: ResultRow): LocalDateTime =
    row[Files.supersededAt] ?: row[Files.createdAt]

internal fun avatarLastUsedAtMillis(row: ResultRow): Long =
    avatarLastUsedAt(row)
        .toInstant(
            TimeZoneContext.System.currentTimeZone(),
            TransitionHandler.USE_OFFSET_BEFORE,
        ).toEpochMilliseconds()
