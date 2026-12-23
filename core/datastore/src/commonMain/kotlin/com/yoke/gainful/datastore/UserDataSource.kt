package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.UserProfileProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class UserDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    val profile: Flow<UserProfile?> =
        dataStore.data.map { data ->
            data.user_profile?.toUserProfile()
        }

    val avatarEmoji: Flow<String?> =
        dataStore.data.map { data ->
            val profile = data.user_profile ?: UserProfileProto()
            profile.avatar_emoji.ifEmpty { null }
        }

    suspend fun getProfile(): UserProfile? = profile.first()

    suspend fun saveProfile(profile: UserProfile) {
        dataStore.updateData { data ->
            val existing = data.user_profile ?: UserProfileProto()
            data.copy(
                user_profile =
                    existing.copy(
                        id = profile.id,
                        username = profile.username,
                        email = profile.email,
                        nickname = profile.nickname.orEmpty(),
                        avatar_url = profile.avatarUrl.orEmpty(),
                    ),
            )
        }
    }

    /**
     * Writes the identity for a freshly authenticated session and drops any avatar emoji left
     * behind by a previous account or an interrupted write. Profile refreshes keep using
     * [saveProfile] so the current account's emoji is preserved.
     */
    suspend fun replaceProfile(profile: UserProfile) {
        dataStore.updateData { data ->
            data.copy(
                user_profile =
                    UserProfileProto(
                        id = profile.id,
                        username = profile.username,
                        email = profile.email,
                        nickname = profile.nickname.orEmpty(),
                        avatar_url = profile.avatarUrl.orEmpty(),
                    ),
            )
        }
    }

    suspend fun clearProfile() {
        dataStore.updateData { data ->
            data.copy(user_profile = UserProfileProto())
        }
    }

    suspend fun setAvatarEmoji(emoji: String) {
        dataStore.updateData { data ->
            val profile = data.user_profile ?: UserProfileProto()
            data.copy(user_profile = profile.copy(avatar_emoji = emoji))
        }
    }

    private fun UserProfileProto.toUserProfile(): UserProfile? {
        if (id.isEmpty()) return null
        return UserProfile(
            id = id,
            username = username,
            email = email,
            nickname = nickname.ifEmpty { null },
            avatarUrl = avatar_url.ifEmpty { null },
        )
    }
}
