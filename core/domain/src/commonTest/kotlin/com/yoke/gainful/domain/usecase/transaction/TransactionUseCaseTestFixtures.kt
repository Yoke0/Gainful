package com.yoke.gainful.domain.usecase.transaction

import com.yoke.gainful.api.CreateTransactionRequest
import com.yoke.gainful.data.repository.AccountSwitchCancelResult
import com.yoke.gainful.data.repository.AccountSwitchResult
import com.yoke.gainful.data.repository.AuthActionResult
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.data.repository.SyncQueueItem
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.data.repository.TransactionSyncRepository
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

internal data class EnqueuedOperation(
    val entityType: String,
    val entityId: String,
    val operation: String,
)

internal fun sampleTransaction(id: String = "tx-1"): Transaction =
    Transaction(
        id = id,
        assetId = "600519",
        type = TransactionType.BUY,
        quantity = 1.0,
        price = 10.0,
        amount = 10.0,
        tradeDate = 1_000L,
        timestamp = 2_000L,
    )

internal class FakeAuthRepository(
    initial: AuthState = AuthState.Authenticated(profile = null),
) : AuthRepository {
    override val authState = MutableStateFlow(initial)
    override val userState = MutableStateFlow(UserState())
    override val userProfile = MutableStateFlow<UserProfile?>(null)
    override val avatarEmoji = MutableStateFlow<String?>(null)
    override val notice = MutableStateFlow<AuthNotice?>(null)
    override var accountDataGeneration: Long = 0L
    override val isSessionRestored = true
    var notifySessionExpiredCalls = 0
        private set

    override suspend fun restoreSession() = Unit

    override suspend fun login(
        username: String,
        password: String,
    ): AuthActionResult = AuthActionResult.Success

    override suspend fun register(
        nickname: String,
        email: String,
        password: String,
    ): AuthActionResult = AuthActionResult.Success

    override suspend fun confirmAccountSwitch(clearLocalData: Boolean): AccountSwitchResult =
        AccountSwitchResult.Confirmed

    override suspend fun cancelAccountSwitch(): AccountSwitchCancelResult =
        AccountSwitchCancelResult(serverRevoked = true)

    override suspend fun logout(clearLocalData: Boolean): LogoutResult =
        LogoutResult(serverRevoked = true, localDataCleared = false)

    override suspend fun refreshProfile() = Unit

    override suspend fun notifySessionExpired(
        failedRefreshToken: String?,
        expectedSessionEpoch: Long?,
    ) {
        notifySessionExpiredCalls++
    }

    override suspend fun setAvatarEmoji(emoji: String) {
        avatarEmoji.value = emoji
    }

    override suspend fun uploadAvatar(
        imageBytes: ByteArray,
        fileName: String,
    ): Result<Unit> = Result.success(Unit)

    override fun consumeNotice(noticeId: Long?) = Unit
}

internal class FakeTransactionRepository : TransactionRepository {
    val inserted = mutableListOf<Transaction>()
    val deleted = mutableListOf<String>()
    var onInsert: (suspend () -> Unit)? = null
    var onDelete: (suspend () -> Unit)? = null

    override fun getTransactions(): Flow<List<Transaction>> = flowOf(inserted)

    override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> = flowOf(inserted)

    override suspend fun getAllTransactions(): List<Transaction> = inserted

    override suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long): List<Transaction> = emptyList()

    override suspend fun getTransactionById(id: String): Transaction? = inserted.firstOrNull { it.id == id }

    override suspend fun insertTransaction(transaction: Transaction) {
        onInsert?.invoke()
        inserted += transaction
    }

    override suspend fun insertTransactions(transactions: List<Transaction>) {
        onInsert?.invoke()
        inserted += transactions
    }

    override suspend fun deleteTransaction(id: String) {
        onDelete?.invoke()
        deleted += id
        inserted.removeAll { it.id == id }
    }

    override suspend fun deleteByIds(ids: List<String>) {
        deleted += ids
        inserted.removeAll { it.id in ids }
    }

    override suspend fun mergeServerTransactions(transactions: List<Transaction>) {
        inserted += transactions
    }

    override suspend fun updateId(oldId: String, newId: String) {
        val index = inserted.indexOfFirst { it.id == oldId }
        if (index >= 0) {
            inserted[index] = inserted[index].copy(id = newId)
        }
    }
}

internal class FakeSyncQueueRepository : SyncQueueRepository {
    val enqueued = mutableListOf<EnqueuedOperation>()

    override suspend fun getAll(): List<SyncQueueItem> = emptyList()

    override suspend fun enqueue(entityType: String, entityId: String, operation: String) {
        enqueued += EnqueuedOperation(entityType, entityId, operation)
    }

    override suspend fun remove(id: Int) = Unit

    override suspend fun removeByEntityId(entityType: String, entityId: String) = Unit

    override suspend fun deleteAll() = Unit
}

internal class FakeTransactionSyncRepository : TransactionSyncRepository {
    var createFailure: Throwable? = null
    var deleteFailure: Throwable? = null
    var onCreate: (suspend () -> Unit)? = null
    var onDelete: (suspend () -> Unit)? = null
    val created = mutableListOf<CreateTransactionRequest>()
    val deleted = mutableListOf<String>()

    override suspend fun createTransaction(request: CreateTransactionRequest) {
        created += request
        onCreate?.invoke()
        createFailure?.let { throw it }
    }

    override suspend fun deleteTransaction(id: String) {
        deleted += id
        onDelete?.invoke()
        deleteFailure?.let { throw it }
    }
}
