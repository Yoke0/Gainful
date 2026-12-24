package com.yoke.gainful.data.repository

import androidx.datastore.core.DataStore
import com.yoke.gainful.datastore.LocalAccountsDataSource
import com.yoke.gainful.model.LocalAccountState
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LocalAccountRepositoryTest {
    @Test
    fun accountsExposeDisplaySnapshotsAndRemovalState() =
        runTest {
            val store = MemoryDataStore(GainfulDataProto())
            val repository = OfflineLocalAccountRepository(LocalAccountsDataSource(store))
            repository.upsert(profile("a", "alice"), now = 10L)
            repository.upsert(profile("b", "bob"), now = 20L)

            assertEquals(listOf("b", "a"), repository.accounts.first().map { it.id })
            repository.touchLastUsed("a", now = 30L)
            assertEquals(listOf("a", "b"), repository.accounts.first().map { it.id })

            repository.markRemoving("a", now = 40L)
            assertEquals(listOf("b"), repository.accounts.first().map { it.id })
            assertEquals(LocalAccountState.REMOVING, repository.get("a")?.state)

            repository.remove("a")
            assertNull(repository.get("a"))
            assertEquals(listOf("b"), repository.allAccounts.first().map { it.id })
        }

    private fun profile(
        id: String,
        username: String,
    ) = UserProfile(
        id = id,
        username = username,
        email = "$username@example.com",
        createdAt = 1L,
    )

    private class MemoryDataStore(initial: GainfulDataProto) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(
            transform: suspend (GainfulDataProto) -> GainfulDataProto,
        ): GainfulDataProto {
            val updated = transform(state.value)
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }
}
