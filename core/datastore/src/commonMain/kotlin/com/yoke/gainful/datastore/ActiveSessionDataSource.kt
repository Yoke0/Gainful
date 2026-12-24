package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.model.ActiveSession
import com.yoke.gainful.proto.ActiveSessionProto
import com.yoke.gainful.proto.GainfulDataProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class ActiveSessionDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    val activeSession: Flow<ActiveSession?> =
        dataStore.data.map { data ->
            val session = data.active_session ?: return@map null
            if (session.account_id.isEmpty()) {
                null
            } else {
                ActiveSession(
                    accountId = session.account_id,
                    verifiedAt = session.verified_at,
                )
            }
        }

    suspend fun getActiveSession(): ActiveSession? = activeSession.first()

    suspend fun setActive(
        accountId: String,
        now: Long,
    ) {
        dataStore.updateData { data ->
            data.copy(
                active_session =
                    ActiveSessionProto(
                        account_id = accountId,
                        verified_at = now,
                    ),
            )
        }
    }

    suspend fun clear() {
        dataStore.updateData { data ->
            data.copy(active_session = ActiveSessionProto())
        }
    }
}
