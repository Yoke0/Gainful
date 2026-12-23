package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.AccountStateProto
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Persists which account owns the locally stored business data. It is independent of the
 * auth profile so ownership survives logout and session expiry.
 */
class AccountStateDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    val lastUserId: Flow<String?> =
        dataStore.data.map { data ->
            data.account_state?.last_user_id?.ifEmpty { null }
        }

    suspend fun getLastUserId(): String? = lastUserId.first()

    suspend fun setLastUserId(userId: String) {
        dataStore.updateData { data ->
            val state = data.account_state ?: AccountStateProto()
            data.copy(account_state = state.copy(last_user_id = userId))
        }
    }

    suspend fun clearLastUserId() {
        dataStore.updateData { data ->
            data.copy(account_state = AccountStateProto())
        }
    }
}
