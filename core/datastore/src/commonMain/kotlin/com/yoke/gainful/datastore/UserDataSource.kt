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
                        created_at = profile.createdAt,
                        email_verified_at = profile.emailVerifiedAt ?: 0L,
                        password_updated_at = profile.passwordUpdatedAt ?: 0L,
                        password_strength = profile.passwordStrength.orEmpty(),
                    ),
            )
        }
    }

    /**
     * Writes the identity for a freshly authenticated session. Profile refreshes keep using
     * [saveProfile] so the current account's profile fields are preserved.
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
                        created_at = profile.createdAt,
                        email_verified_at = profile.emailVerifiedAt ?: 0L,
                        password_updated_at = profile.passwordUpdatedAt ?: 0L,
                        password_strength = profile.passwordStrength.orEmpty(),
                    ),
            )
        }
    }

    suspend fun clearProfile() {
        dataStore.updateData { data ->
            data.copy(user_profile = UserProfileProto())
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
            createdAt = created_at,
            emailVerifiedAt = email_verified_at.takeIf { it > 0L },
            passwordUpdatedAt = password_updated_at.takeIf { it > 0L },
            passwordStrength = password_strength.ifEmpty { null },
        )
    }
}
