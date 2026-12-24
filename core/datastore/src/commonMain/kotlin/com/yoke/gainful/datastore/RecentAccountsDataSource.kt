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
    ): List<RecentAccount> {
        val trimmed = username.trim()
        if (trimmed.isEmpty()) return accounts.first()
        val normalizedAvatar = avatarUrl?.trim()?.takeIf { it.isNotEmpty() }
        val updated =
            dataStore.updateData { data ->
                val proto = data.recent_accounts
                val existingUsernames = proto?.usernames.orEmpty()
                val existingAvatars = proto?.avatar_urls.orEmpty()
                val avatarByLowercaseUsername =
                    existingAvatars.entries.associate { (name, url) -> name.lowercase() to url }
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
                data.copy(
                    recent_accounts =
                        RecentAccountsProto(
                            usernames = mergedUsernames,
                            avatar_urls = mergedAvatars,
                        ),
                )
            }
        return updated.recent_accounts.toRecentAccounts()
    }
}

private fun RecentAccountsProto?.toRecentAccounts(): List<RecentAccount> {
    val usernames = this?.usernames.orEmpty()
    val avatarByLowercaseUsername =
        this?.avatar_urls.orEmpty().entries.associate { (name, url) -> name.lowercase() to url }
    return usernames.map { name ->
        RecentAccount(
            username = name,
            avatarUrl = avatarByLowercaseUsername[name.lowercase()]?.takeIf { it.isNotBlank() },
        )
    }
}
