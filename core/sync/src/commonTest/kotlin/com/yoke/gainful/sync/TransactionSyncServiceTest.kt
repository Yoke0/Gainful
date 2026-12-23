package com.yoke.gainful.sync

import androidx.datastore.core.DataStore
import com.yoke.gainful.api.CreateTransactionRequest
import com.yoke.gainful.api.Failure
import com.yoke.gainful.api.TransactionResponse
import com.yoke.gainful.data.repository.AccountSwitchCancelResult
import com.yoke.gainful.data.repository.AccountSwitchResult
import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.AuthActionResult
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.LogoutResult
import com.yoke.gainful.data.repository.MarketRepository
import com.yoke.gainful.data.repository.SyncQueueItem
import com.yoke.gainful.data.repository.SyncQueueRepository
import com.yoke.gainful.data.repository.TransactionRepository
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.domain.usecase.asset.SearchAssetsUseCase
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.FqType
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.KLinePeriod
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.model.UserState
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.exception.StaleSessionRefreshException
import com.yoke.gainful.network.server.TransactionApi
import com.yoke.gainful.proto.GainfulDataProto
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionSyncServiceTest {
    @Test
    fun `sync no-ops when logged out`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, authState = AuthState.LoggedOut)
            val errors = collectSyncErrors(fixture.service)

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `sync no-ops when session expired`() =
        runTest {
            val fixture =
                Fixture(scope = backgroundScope, authState = AuthState.Expired(lastUsername = "alice"))
            val errors = collectSyncErrors(fixture.service)

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `startPeriodicSync runs immediately and repeats on the configured interval until stopped`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, periodicInterval = 1.seconds)

            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(2, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(3, fixture.transactionApi.getTransactionsCalls)

            fixture.service.stopPeriodicSync()
            advanceTimeBy(5_000)
            runCurrent()
            assertEquals(3, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `startPeriodicSync does not sync while logged out`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, authState = AuthState.LoggedOut)

            fixture.service.startPeriodicSync()
            runCurrent()
            advanceTimeBy(5_000)
            runCurrent()

            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `stopPeriodicSync cancels an in-flight sync`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val started = CompletableDeferred<Unit>()
            var cancelled = false
            fixture.transactionApi.onGetTransactions = {
                started.complete(Unit)
                try {
                    awaitCancellation()
                } catch (e: CancellationException) {
                    cancelled = true
                    throw e
                }
            }

            fixture.service.startPeriodicSync()
            runCurrent()
            assertTrue(started.isCompleted)

            fixture.service.stopPeriodicSync()
            runCurrent()

            assertTrue(cancelled)
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
            advanceTimeBy(5_000)
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `triggerSync runs a one-shot sync that stopPeriodicSync can cancel`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)

            fixture.service.triggerSync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            val started = CompletableDeferred<Unit>()
            var cancelled = false
            fixture.transactionApi.onGetTransactions = {
                started.complete(Unit)
                try {
                    awaitCancellation()
                } catch (e: CancellationException) {
                    cancelled = true
                    throw e
                }
            }
            val job = fixture.service.triggerSync()
            runCurrent()
            assertTrue(started.isCompleted)

            fixture.service.stopPeriodicSync()
            runCurrent()

            assertTrue(cancelled)
            assertTrue(job.isCancelled)
            assertEquals(2, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `overlapping syncs are serialized`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val firstStarted = CompletableDeferred<Unit>()
            val releaseFirst = CompletableDeferred<Unit>()
            var calls = 0
            fixture.transactionApi.onGetTransactions = {
                calls++
                if (calls == 1) {
                    firstStarted.complete(Unit)
                    releaseFirst.await()
                }
            }

            val first = launch { fixture.service.sync() }
            runCurrent()
            assertTrue(firstStarted.isCompleted)

            val second = launch { fixture.service.sync() }
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            releaseFirst.complete(Unit)
            runCurrent()

            assertEquals(2, fixture.transactionApi.getTransactionsCalls)
            first.join()
            second.join()
        }

    @Test
    fun `session expiry failures notify the auth repository without emitting a sync error`() =
        runTest {
            val failures =
                listOf(
                    RefreshTokenExpiredException(),
                    Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized"),
                    Failure.Http(HttpStatusCode.Forbidden, "Forbidden"),
                )
            for (failure in failures) {
                val fixture = Fixture(scope = backgroundScope)
                val errors = collectSyncErrors(fixture.service)
                fixture.transactionApi.getFailure = failure

                fixture.service.sync()
                runCurrent()

                assertEquals(1, fixture.authRepository.notifySessionExpiredCalls)
                assertTrue(errors.isEmpty())
            }
        }

    @Test
    fun `queue push session expiry notifies the auth repository and keeps the queue item`() =
        runTest {
            val cases =
                listOf(
                    "CREATE" to RefreshTokenExpiredException(),
                    "DELETE" to Failure.Http(HttpStatusCode.Forbidden, "Forbidden"),
                )
            for ((operation, failure) in cases) {
                val fixture = Fixture(scope = backgroundScope)
                val errors = collectSyncErrors(fixture.service)
                val item = fixture.syncQueueRepository.seed(entityId = "tx-1", operation = operation)
                fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
                if (operation == "CREATE") {
                    fixture.transactionApi.createFailure = failure
                } else {
                    fixture.transactionApi.deleteFailure = failure
                }

                fixture.service.sync()
                runCurrent()

                assertEquals(1, fixture.authRepository.notifySessionExpiredCalls)
                assertTrue(errors.isEmpty())
                assertEquals(listOf(item), fixture.syncQueueRepository.items)
                assertTrue(fixture.transactionRepository.idUpdates.isEmpty())
            }
        }

    @Test
    fun `queue push transient failure emits a sync error and keeps the item and continues`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            val createItem = fixture.syncQueueRepository.seed(entityId = "tx-create", operation = "CREATE")
            val deleteItem = fixture.syncQueueRepository.seed(entityId = "tx-delete", operation = "DELETE")
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-create"))
            fixture.transactionApi.createFailure = Failure.Transport.Network()

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertEquals(listOf("Network request failed"), errors)
            assertEquals(listOf(createItem), fixture.syncQueueRepository.items)
            assertEquals(listOf("tx-delete"), fixture.transactionApi.deletedIds)
            assertEquals(listOf(deleteItem.id), fixture.syncQueueRepository.removedIds)
        }

    @Test
    fun `pull transient failure emits a sync error and does not push the queue`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            val item = fixture.syncQueueRepository.seed(entityId = "tx-1", operation = "DELETE")
            fixture.transactionApi.getFailure =
                Failure.Http(HttpStatusCode.InternalServerError, "Internal server error")

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertEquals(listOf("Internal server error"), errors)
            assertEquals(listOf(item), fixture.syncQueueRepository.items)
            assertTrue(fixture.transactionApi.deletedIds.isEmpty())
        }

    @Test
    fun `periodic sync stops when expiry handling stops the lifecycle`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, periodicInterval = 1.seconds)
            val errors = collectSyncErrors(fixture.service)
            fixture.authRepository.onNotifySessionExpired = {
                fixture.authRepository.authState.value = AuthState.Expired(lastUsername = "alice")
                fixture.service.stopPeriodicSync()
            }
            fixture.transactionApi.getFailure = Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized")

            fixture.service.startPeriodicSync()
            runCurrent()

            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
            assertEquals(1, fixture.authRepository.notifySessionExpiredCalls)
            assertTrue(errors.isEmpty())

            advanceTimeBy(5_000)
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `profile-less authenticated state does not start or run sync`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, authState = AuthState.Authenticated(profile = null))

            fixture.service.startPeriodicSync()
            runCurrent()
            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `stale refresh failure is ignored without notifying expiry or emitting an error`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val errors = collectSyncErrors(fixture.service)
            fixture.transactionApi.getFailure = StaleSessionRefreshException("old-refresh")

            fixture.service.sync()
            runCurrent()

            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
            assertTrue(errors.isEmpty())
        }

    @Test
    fun `session expiry failure passes the failed refresh token and session epoch`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.authRepository.authState.value =
                AuthState.Authenticated(profile = sampleProfile(), sessionEpoch = 7L)
            fixture.transactionApi.getFailure = RefreshTokenExpiredException("refresh-7")

            fixture.service.sync()
            runCurrent()

            assertEquals(1, fixture.authRepository.notifySessionExpiredCalls)
            assertEquals(listOf<String?>("refresh-7"), fixture.authRepository.notifySessionExpiredRefreshTokens)
            assertEquals(listOf<Long?>(7L), fixture.authRepository.notifySessionExpiredEpochs)
        }

    @Test
    fun `generation change during pull prevents local merge and cursor update`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.authRepository.accountDataGeneration = 0L
            fixture.transactionApi.serverTransactions = listOf(serverTransaction(id = "s-1", deletedAt = null))
            fixture.transactionApi.onGetTransactions = {
                fixture.authRepository.accountDataGeneration = 1L
            }

            fixture.service.sync()
            runCurrent()

            assertTrue(fixture.transactionRepository.merged.isEmpty())
            assertEquals(0L, fixture.syncDataSource.getLastTransactionSyncTime())
        }

    @Test
    fun `generation change during queue push keeps the item and stops the upload`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.authRepository.accountDataGeneration = 0L
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))
            fixture.syncQueueRepository.seed("tx-1", "CREATE")
            fixture.transactionApi.onCreate = {
                fixture.authRepository.accountDataGeneration = 1L
            }

            fixture.service.sync()
            runCurrent()

            assertEquals(1, fixture.transactionApi.createRequests.size)
            assertEquals(1, fixture.syncQueueRepository.items.size)
            assertTrue(fixture.transactionRepository.idUpdates.isEmpty())
        }

    @Test
    fun `stopAndAwait waits for an in-flight sync to cancel`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val started = CompletableDeferred<Unit>()
            var cancelled = false
            fixture.transactionApi.onGetTransactions = {
                started.complete(Unit)
                try {
                    awaitCancellation()
                } catch (e: CancellationException) {
                    cancelled = true
                    throw e
                }
            }
            fixture.service.startPeriodicSync()
            runCurrent()
            assertTrue(started.isCompleted)

            val stopJob = launch { fixture.service.stopAndAwait() }
            runCurrent()

            assertTrue(stopJob.isCompleted)
            assertTrue(cancelled)
        }

    @Test
    fun `sync resumes after stop and re-authentication`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope, periodicInterval = 1.seconds)
            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(1, fixture.transactionApi.getTransactionsCalls)

            fixture.service.stopPeriodicSync()
            fixture.authRepository.authState.value = AuthState.Expired(lastUsername = "alice")
            runCurrent()
            fixture.authRepository.authState.value = AuthState.Authenticated(profile = sampleProfile())
            fixture.service.startPeriodicSync()
            runCurrent()
            assertEquals(2, fixture.transactionApi.getTransactionsCalls)

            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(3, fixture.transactionApi.getTransactionsCalls)
        }

    @Test
    fun `sync merges server transactions and deletes tombstones and passes the last sync time`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.transactionApi.serverTransactions =
                listOf(
                    serverTransaction(id = "s-1", deletedAt = null),
                    serverTransaction(id = "s-2", deletedAt = 10L),
                )

            fixture.service.sync()
            runCurrent()

            assertEquals(listOf("s-1"), fixture.transactionRepository.merged.map { it.id })
            assertEquals(listOf("s-2"), fixture.transactionRepository.deletedIds)
            val lastSync = fixture.syncDataSource.getLastTransactionSyncTime()
            assertTrue(lastSync > 0)
            assertEquals(listOf<Long?>(null), fixture.transactionApi.sinceValues)

            fixture.service.sync()
            runCurrent()

            assertEquals(listOf(null, lastSync), fixture.transactionApi.sinceValues)
        }

    @Test
    fun `queue push uploads create and delete then removes the items`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            val createItem = fixture.syncQueueRepository.seed(entityId = "tx-1", operation = "CREATE")
            val deleteItem = fixture.syncQueueRepository.seed(entityId = "tx-2", operation = "DELETE")
            fixture.transactionRepository.insertTransaction(sampleTransaction("tx-1"))

            fixture.service.sync()
            runCurrent()

            assertEquals(1, fixture.transactionApi.createRequests.size)
            assertEquals(listOf("tx-2"), fixture.transactionApi.deletedIds)
            assertEquals(listOf("tx-1" to "server-600519"), fixture.transactionRepository.idUpdates)
            assertEquals(listOf(createItem.id, deleteItem.id), fixture.syncQueueRepository.removedIds)
            assertTrue(fixture.syncQueueRepository.items.isEmpty())
        }

    @Test
    fun `sync rethrows cancellation`() =
        runTest {
            val fixture = Fixture(scope = backgroundScope)
            fixture.transactionApi.onGetTransactions = { throw CancellationException("cancelled") }

            assertFailsWith<CancellationException> {
                fixture.service.sync()
            }

            assertEquals(0, fixture.authRepository.notifySessionExpiredCalls)
        }

    private fun TestScope.collectSyncErrors(service: TransactionSyncService): MutableList<String> {
        val errors = mutableListOf<String>()
        backgroundScope.launch {
            service.syncErrors.collect { errors += it }
        }
        runCurrent()
        return errors
    }

    private class Fixture(
        scope: CoroutineScope,
        authState: AuthState = AuthState.Authenticated(profile = sampleProfile()),
        periodicInterval: Duration = 1.seconds,
    ) {
        val authRepository = FakeAuthRepository(authState)
        val transactionApi = FakeTransactionApi()
        val transactionRepository = FakeTransactionRepository()
        val syncQueueRepository = FakeSyncQueueRepository()
        val assetRepository = FakeAssetRepository()
        val syncDataSource = SyncDataSource(MemoryDataStore(GainfulDataProto()))
        val service =
            TransactionSyncService(
                transactionApi = transactionApi,
                transactionRepository = transactionRepository,
                syncQueueRepository = syncQueueRepository,
                syncDataSource = syncDataSource,
                assetRepository = assetRepository,
                searchAssetsUseCase = SearchAssetsUseCase(FakeMarketRepository()),
                authRepository = authRepository,
                scope = scope,
                periodicInterval = periodicInterval,
            )
    }

    private class FakeTransactionApi : TransactionApi {
        var serverTransactions: List<TransactionResponse> = emptyList()
        var getFailure: Throwable? = null
        var createFailure: Throwable? = null
        var deleteFailure: Throwable? = null
        var onGetTransactions: suspend () -> Unit = {}
        var onCreate: suspend () -> Unit = {}
        var getTransactionsCalls = 0
            private set
        val sinceValues = mutableListOf<Long?>()
        val createRequests = mutableListOf<CreateTransactionRequest>()
        val deletedIds = mutableListOf<String>()

        override suspend fun getTransactions(since: Long?): List<TransactionResponse> {
            getTransactionsCalls++
            sinceValues += since
            onGetTransactions()
            getFailure?.let { throw it }
            return serverTransactions
        }

        override suspend fun createTransaction(request: CreateTransactionRequest): TransactionResponse {
            createRequests += request
            onCreate()
            createFailure?.let { throw it }
            return TransactionResponse(
                id = "server-${request.assetCode}",
                assetCode = request.assetCode,
                type = request.type,
                quantity = request.quantity,
                price = request.price,
                amount = request.amount,
                tradeDate = request.tradeDate,
                createdAt = 0L,
                updatedAt = 0L,
            )
        }

        override suspend fun deleteTransaction(id: String) {
            deletedIds += id
            deleteFailure?.let { throw it }
        }
    }

    private class FakeTransactionRepository : TransactionRepository {
        private val transactions = MutableStateFlow<List<Transaction>>(emptyList())
        val merged = mutableListOf<Transaction>()
        val deletedIds = mutableListOf<String>()
        val idUpdates = mutableListOf<Pair<String, String>>()

        override fun getTransactions(): Flow<List<Transaction>> = transactions

        override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> = transactions

        override suspend fun getAllTransactions(): List<Transaction> = transactions.value

        override suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long): List<Transaction> = emptyList()

        override suspend fun getTransactionById(id: String): Transaction? = transactions.value.firstOrNull { it.id == id }

        override suspend fun insertTransaction(transaction: Transaction) {
            transactions.value += transaction
        }

        override suspend fun insertTransactions(transactions: List<Transaction>) {
            this.transactions.value += transactions
        }

        override suspend fun deleteTransaction(id: String) {
            deletedIds += id
            transactions.value = transactions.value.filterNot { it.id == id }
        }

        override suspend fun deleteByIds(ids: List<String>) {
            deletedIds += ids
            transactions.value = transactions.value.filterNot { it.id in ids }
        }

        override suspend fun mergeServerTransactions(transactions: List<Transaction>) {
            merged += transactions
            this.transactions.value = (this.transactions.value + transactions).distinctBy { it.id }
        }

        override suspend fun updateId(oldId: String, newId: String) {
            idUpdates += oldId to newId
        }
    }

    private class FakeSyncQueueRepository : SyncQueueRepository {
        private var nextId = 1
        val items = mutableListOf<SyncQueueItem>()
        val removedIds = mutableListOf<Int>()

        fun seed(entityId: String, operation: String): SyncQueueItem {
            val item =
                SyncQueueItem(
                    id = nextId++,
                    entityType = "transaction",
                    entityId = entityId,
                    operation = operation,
                    createdAt = 0L,
                )
            items += item
            return item
        }

        override suspend fun getAll(): List<SyncQueueItem> = items.toList()

        override suspend fun enqueue(entityType: String, entityId: String, operation: String) {
            items +=
                SyncQueueItem(
                    id = nextId++,
                    entityType = entityType,
                    entityId = entityId,
                    operation = operation,
                    createdAt = 0L,
                )
        }

        override suspend fun remove(id: Int) {
            removedIds += id
            items.removeAll { it.id == id }
        }

        override suspend fun removeByEntityId(entityType: String, entityId: String) {
            items.removeAll { it.entityType == entityType && it.entityId == entityId }
        }

        override suspend fun deleteAll() {
            items.clear()
        }
    }

    private class FakeAssetRepository : AssetRepository {
        val inserted = mutableListOf<Asset>()

        override fun getAssets(): Flow<List<Asset>> = flowOf(emptyList())

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? = null

        override suspend fun searchAssets(keyword: String): List<Asset> = emptyList()

        override suspend fun insertAssets(assets: List<Asset>) {
            inserted += assets
        }

        override suspend fun insertAsset(asset: Asset) {
            inserted += asset
        }
    }

    private class FakeMarketRepository : MarketRepository {
        override suspend fun search(query: String, count: Int): List<Asset> = emptyList()

        override suspend fun getQuote(secId: String): StockQuote? = null

        override suspend fun getBatchQuotes(secIds: List<String>): List<StockQuote> = emptyList()

        override suspend fun getTrends(secId: String): List<StockTrend> = emptyList()

        override suspend fun getKLines(
            secId: String,
            period: KLinePeriod,
            fqType: FqType,
            startDate: String,
            endDate: String,
        ): List<KLine> = emptyList()
    }

    private class FakeAuthRepository(
        initial: AuthState,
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
        val notifySessionExpiredRefreshTokens = mutableListOf<String?>()
        val notifySessionExpiredEpochs = mutableListOf<Long?>()
        var onNotifySessionExpired: () -> Unit = {}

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
            notifySessionExpiredRefreshTokens += failedRefreshToken
            notifySessionExpiredEpochs += expectedSessionEpoch
            onNotifySessionExpired()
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

    private class MemoryDataStore(
        initial: GainfulDataProto,
    ) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(transform: suspend (GainfulDataProto) -> GainfulDataProto): GainfulDataProto {
            val updated = transform(state.value)
            state.value = GainfulDataProto.ADAPTER.decode(GainfulDataProto.ADAPTER.encode(updated))
            return state.value
        }
    }

    private companion object {
        fun sampleProfile(): UserProfile =
            UserProfile(
                id = "user-1",
                username = "alice",
                email = "alice@example.com",
            )

        fun sampleTransaction(id: String): Transaction =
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

        fun serverTransaction(
            id: String,
            deletedAt: Long?,
        ): TransactionResponse =
            TransactionResponse(
                id = id,
                assetCode = "600519",
                type = TransactionType.BUY.value,
                quantity = 1.0,
                price = 10.0,
                amount = 10.0,
                tradeDate = 1_000L,
                createdAt = 2_000L,
                updatedAt = 3_000L,
                deletedAt = deletedAt,
            )
    }
}
