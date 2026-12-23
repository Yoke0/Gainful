package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.proto.AppSettingsProto
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.UserProfileProto
import com.yoke.gainful.proto.WatchlistProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UserDataSourceTest {
    @Test
    fun missingOrEmptyIdProfile_readsAsNull() =
        runTest {
            val missing = UserDataSource(MemoryDataStore(GainfulDataProto()))
            assertNull(missing.profile.first())
            assertNull(missing.getProfile())

            val emptyId =
                UserDataSource(
                    MemoryDataStore(GainfulDataProto(user_profile = UserProfileProto(username = "alice"))),
                )
            assertNull(emptyId.profile.first())
            assertNull(emptyId.getProfile())
        }

    @Test
    fun saveProfile_persistsAllFieldsAndPreservesAvatarEmoji() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val source = UserDataSource(store)
            source.setAvatarEmoji("cat")

            source.saveProfile(
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "alice@example.com",
                    nickname = "Alice",
                    avatarUrl = "/avatars/alice.png",
                ),
            )

            val expected =
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "alice@example.com",
                    nickname = "Alice",
                    avatarUrl = "/avatars/alice.png",
                )
            assertEquals(expected, source.profile.first())
            assertEquals(expected, source.getProfile())
            assertEquals("cat", source.avatarEmoji.first())

            val reloaded = UserDataSource(MemoryDataStore(store.data.first()))
            assertEquals(expected, reloaded.getProfile())
            assertEquals("cat", reloaded.avatarEmoji.first())
        }

    @Test
    fun saveProfile_mapsEmptyOptionalFieldsToNullAndClearsPreviousValues() =
        runTest {
            val source = UserDataSource(MemoryDataStore(GainfulDataProto()))
            source.saveProfile(
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "alice@example.com",
                    nickname = "Alice",
                    avatarUrl = "/avatars/alice.png",
                ),
            )

            source.saveProfile(
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "alice@example.com",
                ),
            )

            val profile = source.getProfile()
            assertEquals(UserProfile(id = "user-1", username = "alice", email = "alice@example.com"), profile)
            assertNull(profile?.nickname)
            assertNull(profile?.avatarUrl)
        }

    @Test
    fun replaceProfile_clearsPreviousAvatarEmoji() =
        runTest {
            val source = UserDataSource(MemoryDataStore(GainfulDataProto()))
            source.saveProfile(
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "alice@example.com",
                ),
            )
            source.setAvatarEmoji("cat")

            source.replaceProfile(
                UserProfile(
                    id = "user-2",
                    username = "bob",
                    email = "bob@example.com",
                ),
            )

            assertEquals(
                UserProfile(id = "user-2", username = "bob", email = "bob@example.com"),
                source.getProfile(),
            )
            assertNull(source.avatarEmoji.first())
        }

    @Test
    fun legacyProfileWithoutEmailOrNickname_usesEmptyAndNullDefaults() =
        runTest {
            val legacy =
                UserProfileProto.ADAPTER.decode(
                    UserProfileProto.ADAPTER.encode(
                        UserProfileProto(id = "user-1", username = "alice", avatar_emoji = "cat"),
                    ),
                )
            val source = UserDataSource(MemoryDataStore(GainfulDataProto(user_profile = legacy)))

            assertEquals(
                UserProfile(id = "user-1", username = "alice", email = "", nickname = null, avatarUrl = null),
                source.getProfile(),
            )
            assertEquals("cat", source.avatarEmoji.first())
        }

    @Test
    fun clearProfile_resetsProfileIncludingAvatarEmojiAndPreservesOtherState() =
        runTest {
            val store =
                MemoryDataStore(
                    GainfulDataProto(
                        app_settings = AppSettingsProto(refresh_minutes = 10),
                        watchlist = WatchlistProto(quote_ids = listOf("600000")),
                    ),
                )
            val source = UserDataSource(store)
            source.saveProfile(
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "alice@example.com",
                    nickname = "Alice",
                    avatarUrl = "/avatars/alice.png",
                ),
            )
            source.setAvatarEmoji("cat")

            source.clearProfile()

            assertNull(source.profile.first())
            assertNull(source.getProfile())
            assertNull(source.avatarEmoji.first())
            assertEquals(10, SettingsDataSource(store).appSettings.first().refreshMinutes)
            assertEquals(listOf("600000"), WatchlistDataSource(store).quoteIds.first())
        }

    private class MemoryDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto {
            val updated = transform(state.value)
            // Exercise on-disk protobuf encoding rather than only copying in-memory values.
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }
}
