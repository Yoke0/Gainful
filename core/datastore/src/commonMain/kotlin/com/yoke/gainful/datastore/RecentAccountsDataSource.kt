package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.model.RecentAccount
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.RecentAccountsProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Maximum number of device-local recent accounts kept for the login rail. */
internal const val MAX_RECENT_ACCOUNTS = 8

/**
 * Persists the usernames and avatar URLs shown in the login screen's recent-account rail.
 *
 * This is intentionally device-local and account-data independent: logging out or clearing
 * account data keeps the login history. Only usernames and avatar URLs are stored, never
 * credentials or emails. The images themselves are cached by Coil on disk.
 */
class RecentAccountsDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    val accounts: Flow<List<RecentAccount>> =
        dataStore.data.map { data ->
            data.recent_accounts.toRecentAccounts()
        }

    /**
     * Moves [username] to the front, de-duplicating case-insensitively, and returns the updated
     * history. A non-blank [avatarUrl] replaces the stored avatar URL; a null or blank value
     * preserves the last known one.
     */
    suspend fun record(
        username: String,
        avatarUrl: String? = null,
        userId: String? = null,
    ): List<RecentAccount> {
        val trimmed = username.trim()
        if (trimmed.isEmpty()) return accounts.first()
        val normalizedAvatar = avatarUrl?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedUserId = userId?.trim()?.takeIf { it.isNotEmpty() }
        val updated =
            dataStore.updateData { data ->
                val proto = data.recent_accounts
                val existingUsernames = proto?.usernames.orEmpty()
                val existingAvatars = proto?.avatar_urls.orEmpty()
                val existingUserIds = proto?.user_ids.orEmpty()
                val avatarByLowercaseUsername =
                    existingAvatars.entries.associate { (name, url) -> name.lowercase() to url }
                val userIdByLowercaseUsername =
                    existingUserIds.entries.associate { (name, id) -> name.lowercase() to id }
                val mergedUsernames =
                    buildList {
                        add(trimmed)
                        existingUsernames.forEach { name ->
                            if (!name.equals(trimmed, ignoreCase = true)) {
                                add(name)
                            }
                        }
                    }.take(MAX_RECENT_ACCOUNTS)
                val mergedAvatars =
                    buildMap {
                        mergedUsernames.forEach { name ->
                            val lower = name.lowercase()
                            val url =
                                if (name.equals(trimmed, ignoreCase = true)) {
                                    normalizedAvatar ?: avatarByLowercaseUsername[lower]
                                } else {
                                    avatarByLowercaseUsername[lower]
                                }
                            if (!url.isNullOrBlank()) {
                                put(name, url)
                            }
                        }
                    }
                val mergedUserIds =
                    buildMap {
                        mergedUsernames.forEach { name ->
                            val lower = name.lowercase()
                            val id =
                                if (name.equals(trimmed, ignoreCase = true)) {
                                    normalizedUserId ?: userIdByLowercaseUsername[lower]
                                } else {
                                    userIdByLowercaseUsername[lower]
                                }
                            if (!id.isNullOrBlank()) {
                                put(name, id)
                            }
                        }
                    }
                data.copy(
                    recent_accounts =
                        RecentAccountsProto(
                            usernames = mergedUsernames,
                            avatar_urls = mergedAvatars,
                            user_ids = mergedUserIds,
                        ),
                )
            }
        return updated.recent_accounts.toRecentAccounts()
    }

    /**
     * Removes all recent-history entries that belong to [userId]. Legacy entries without a
     * stored userId are left alone because username alone is not a reliable identity.
     */
    suspend fun removeByUserId(userId: String) {
        val normalizedUserId = userId.trim()
        if (normalizedUserId.isEmpty()) return
        dataStore.updateData { data ->
            val proto = data.recent_accounts ?: return@updateData data
            val idsByLowercaseUsername =
                proto.user_ids.entries.associate { (name, id) -> name.lowercase() to id }
            val removedUsernames =
                proto.usernames.filter { name ->
                    idsByLowercaseUsername[name.lowercase()] == normalizedUserId
                }
            if (removedUsernames.isEmpty()) return@updateData data
            val removedSet = removedUsernames.toSet()
            val remainingUsernames = proto.usernames.filterNot { it in removedSet }
            val remainingLowercase = remainingUsernames.map { it.lowercase() }.toSet()
            data.copy(
                recent_accounts =
                    proto.copy(
                        usernames = remainingUsernames,
                        avatar_urls =
                            proto.avatar_urls.filterKeys { it.lowercase() in remainingLowercase },
                        user_ids =
                            proto.user_ids.filterKeys { it.lowercase() in remainingLowercase },
                    ),
            )
        }
    }
}

private fun RecentAccountsProto?.toRecentAccounts(): List<RecentAccount> {
    val usernames = this?.usernames.orEmpty()
    val avatarByLowercaseUsername =
        this?.avatar_urls.orEmpty().entries.associate { (name, url) -> name.lowercase() to url }
    val userIdByLowercaseUsername =
        this?.user_ids.orEmpty().entries.associate { (name, id) -> name.lowercase() to id }
    return usernames.map { name ->
        RecentAccount(
            username = name,
            avatarUrl = avatarByLowercaseUsername[name.lowercase()]?.takeIf { it.isNotBlank() },
            userId = userIdByLowercaseUsername[name.lowercase()]?.takeIf { it.isNotBlank() },
        )
    }
}
