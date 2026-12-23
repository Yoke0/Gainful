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
    fun saveProfile_persistsAllFieldsIncludingCreatedAt() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val source = UserDataSource(store)

            source.saveProfile(
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "alice@example.com",
                    nickname = "Alice",
                    avatarUrl = "/avatars/alice.png",
                    createdAt = 1_700_000_000_000L,
                ),
            )

            val expected =
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "alice@example.com",
                    nickname = "Alice",
                    avatarUrl = "/avatars/alice.png",
                    createdAt = 1_700_000_000_000L,
                )
            assertEquals(expected, source.profile.first())
            assertEquals(expected, source.getProfile())
            assertEquals(1_700_000_000_000L, store.data.first().user_profile?.created_at)

            val reloaded = UserDataSource(MemoryDataStore(store.data.first()))
            assertEquals(expected, reloaded.getProfile())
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
    fun replaceProfile_overwritesPreviousProfile() =
        runTest {
            val source = UserDataSource(MemoryDataStore(GainfulDataProto()))
            source.saveProfile(
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "alice@example.com",
                    nickname = "Alice",
                    createdAt = 100L,
                ),
            )

            source.replaceProfile(
                UserProfile(
                    id = "user-2",
                    username = "bob",
                    email = "bob@example.com",
                    createdAt = 200L,
                ),
            )

            assertEquals(
                UserProfile(
                    id = "user-2",
                    username = "bob",
                    email = "bob@example.com",
                    createdAt = 200L,
                ),
                source.getProfile(),
            )
        }

    @Test
    fun legacyProfileWithoutEmailOrNickname_usesEmptyAndNullDefaults() =
        runTest {
            val legacy =
                UserProfileProto.ADAPTER.decode(
                    UserProfileProto.ADAPTER.encode(
                        UserProfileProto(id = "user-1", username = "alice"),
                    ),
                )
            val source = UserDataSource(MemoryDataStore(GainfulDataProto(user_profile = legacy)))

            assertEquals(
                UserProfile(
                    id = "user-1",
                    username = "alice",
                    email = "",
                    nickname = null,
                    avatarUrl = null,
                    createdAt = 0L,
                ),
                source.getProfile(),
            )
        }

    @Test
    fun profileReadsCreatedAtFromProto() =
        runTest {
            val source =
                UserDataSource(
                    MemoryDataStore(
                        GainfulDataProto(
                            user_profile =
                                UserProfileProto(
                                    id = "user-1",
                                    username = "alice",
                                    email = "alice@example.com",
                                    created_at = 1_700_000_000_000L,
                                ),
                        ),
                    ),
                )

            assertEquals(1_700_000_000_000L, source.profile.first()?.createdAt)
            assertEquals(1_700_000_000_000L, source.getProfile()?.createdAt)
        }

    @Test
    fun clearProfile_resetsProfileIncludingCreatedAtAndPreservesOtherState() =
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
                    createdAt = 1_700_000_000_000L,
                ),
            )

            source.clearProfile()

            assertNull(source.profile.first())
            assertNull(source.getProfile())
            assertEquals(0L, store.data.first().user_profile?.created_at)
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
