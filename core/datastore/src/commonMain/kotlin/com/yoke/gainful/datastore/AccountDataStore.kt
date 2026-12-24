package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.proto.AccountDataProto
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Account-scoped view of the DataStore account map. The account id is explicit so callers can
 * never accidentally read or write the active account's data through a global source.
 */
interface AccountDataStore {
    val accountId: String

    val data: Flow<AccountDataProto>

    suspend fun update(transform: suspend (AccountDataProto) -> AccountDataProto): AccountDataProto

    /** Removes the account's entry from the map; other accounts and device fields are untouched. */
    suspend fun remove()
}

/**
 * Single-file implementation of [AccountDataStore]. The map key is the server userId, which is
 * also the ownership key used by the Room tables.
 */
class MapAccountDataStore(
    private val dataStore: DataStore<GainfulDataProto>,
    override val accountId: String,
) : AccountDataStore {
    override val data: Flow<AccountDataProto> =
        dataStore.data.map { data ->
            data.accounts[accountId] ?: AccountDataProto()
        }

    override suspend fun update(
        transform: suspend (AccountDataProto) -> AccountDataProto,
    ): AccountDataProto {
        var result: AccountDataProto? = null
        dataStore.updateData { data ->
            val current = data.accounts[accountId] ?: AccountDataProto()
            val updated = transform(current)
            result = updated
            data.copy(accounts = data.accounts + (accountId to updated))
        }
        return checkNotNull(result)
    }

    override suspend fun remove() {
        dataStore.updateData { data ->
            data.copy(accounts = data.accounts - accountId)
        }
    }
}

class AccountDataStoreFactory(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    fun forAccount(accountId: String): AccountDataStore = MapAccountDataStore(dataStore, accountId)
}
