package com.yoke.gainful.data.repository

import androidx.datastore.core.DataStore
import com.yoke.gainful.api.AuthResponse
import com.yoke.gainful.api.Failure
import com.yoke.gainful.api.LoginRequest
import com.yoke.gainful.api.RefreshTokenResponse
import com.yoke.gainful.api.RegisterRequest
import com.yoke.gainful.api.UpdateProfileRequest
import com.yoke.gainful.api.UserResponse
import com.yoke.gainful.database.dao.SyncQueueDao
import com.yoke.gainful.database.dao.TransactionDao
import com.yoke.gainful.database.model.SyncQueueEntity
import com.yoke.gainful.database.model.TransactionEntity
import com.yoke.gainful.datastore.SyncDataSource
import com.yoke.gainful.datastore.UserDataSource
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.network.exception.RefreshProfileResult
import com.yoke.gainful.network.exception.RefreshTokenExpiredException
import com.yoke.gainful.network.server.AuthenticatedApi
import com.yoke.gainful.network.server.PublicApi
import com.yoke.gainful.proto.GainfulDataProto
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthRepositoryImplTest {
    @Test
    fun `login keeps session and uses minimal profile when profile fetch fails`() =
        runTest {
            val publicApi =
                FakePublicApi(
                    loginResponse = AuthResponse("access", "refresh", "user-1", "alice"),
                )
            val authenticatedApi = FakeAuthenticatedApi(getProfileFailure = Failure.Transport.Network())
            val repository = createRepository(publicApi, authenticatedApi)

            val result = repository.login("alice", "password")

            assertTrue(result.isSuccess)
            assertEquals(
                UserProfile(id = "user-1", username = "alice", email = ""),
                repository.userProfile.value,
            )
            val userState = repository.userState.first()
            assertTrue(userState.isLoggedIn)
            assertEquals("user-1", userState.userId)
            assertEquals("alice", userState.username)
            assertEquals(0, publicApi.logoutCalls)
        }

    @Test
    fun `register keeps session and uses minimal profile when profile fetch fails`() =
        runTest {
            val publicApi =
                FakePublicApi(
                    registerResponse = AuthResponse("access", "refresh", "user-2", "bob"),
                )
            val authenticatedApi =
                FakeAuthenticatedApi(
                    getProfileFailure = Failure.Http(HttpStatusCode.InternalServerError, "Internal server error"),
                )
            val repository = createRepository(publicApi, authenticatedApi)

            val result = repository.register("bob", "bob@example.com", "password1")

            assertTrue(result.isSuccess)
            assertEquals(
                UserProfile(id = "user-2", username = "bob", email = ""),
                repository.userProfile.value,
            )
            assertEquals("bob", repository.userState.first().username)
        }

    @Test
    fun `login profile 401 returns failure and emits session expired`() =
        runTest {
            val publicApi =
                FakePublicApi(
                    loginResponse = AuthResponse("access", "refresh", "user-1", "alice"),
                )
            val authenticatedApi =
                FakeAuthenticatedApi(
                    getProfileFailure = Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized"),
                )
            val repository = createRepository(publicApi, authenticatedApi)
            val expired = async(start = CoroutineStart.UNDISPATCHED) { repository.sessionExpired.first() }

            val result = repository.login("alice", "password")

            val failure = assertIs<Failure.Http>(result.exceptionOrNull())
            assertEquals(HttpStatusCode.Unauthorized, failure.status)
            assertEquals("alice", expired.await())
            assertNull(repository.userProfile.value)
        }

    @Test
    fun `login failure from API is exposed as Failure`() =
        runTest {
            val publicApi =
                FakePublicApi(
                    loginFailure =
                        Failure.Http(HttpStatusCode.TooManyRequests, "Too many requests", retryAfter = 30),
                )
            val repository = createRepository(publicApi, FakeAuthenticatedApi())

            val result = repository.login("alice", "password")

            val failure = assertIs<Failure.Http>(result.exceptionOrNull())
            assertEquals(HttpStatusCode.TooManyRequests, failure.status)
            assertEquals(30, failure.retryAfter)
            assertTrue(!repository.userState.first().isLoggedIn)
        }

    @Test
    fun `login rethrows cancellation`() =
        runTest {
            val publicApi = FakePublicApi(loginFailure = CancellationException("cancelled"))
            val repository = createRepository(publicApi, FakeAuthenticatedApi())

            assertFailsWith<CancellationException> { repository.login("alice", "password") }
        }

    @Test
    fun `refreshProfile maps 401 to Unauthorized and notifies session expiry`() =
        runTest {
            val authenticatedApi =
                FakeAuthenticatedApi(
                    getProfileFailure = Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized"),
                )
            val repository = createRepository(FakePublicApi(), authenticatedApi)
            val expired = async(start = CoroutineStart.UNDISPATCHED) { repository.sessionExpired.first() }

            val result = repository.refreshProfile()

            val unauthorized = assertIs<RefreshProfileResult.Unauthorized>(result)
            val failure = assertIs<Failure.Http>(unauthorized.failure)
            assertEquals(HttpStatusCode.Unauthorized, failure.status)
            expired.await()
        }

    @Test
    fun `refreshProfile maps 403 to Unauthorized and notifies session expiry`() =
        runTest {
            val authenticatedApi =
                FakeAuthenticatedApi(
                    getProfileFailure = Failure.Http(HttpStatusCode.Forbidden, "Forbidden"),
                )
            val repository = createRepository(FakePublicApi(), authenticatedApi)
            val expired = async(start = CoroutineStart.UNDISPATCHED) { repository.sessionExpired.first() }

            val result = repository.refreshProfile()

            val unauthorized = assertIs<RefreshProfileResult.Unauthorized>(result)
            val failure = assertIs<Failure.Http>(unauthorized.failure)
            assertEquals(HttpStatusCode.Forbidden, failure.status)
            expired.await()
        }

    @Test
    fun `refreshProfile maps transient failures to retryable Error without expiring session`() =
        runTest {
            val authenticatedApi = FakeAuthenticatedApi(getProfileFailure = Failure.Transport.Network())
            val repository = createRepository(FakePublicApi(), authenticatedApi)
            val expired = async(start = CoroutineStart.UNDISPATCHED) { repository.sessionExpired.first() }

            val result = repository.refreshProfile()

            val error = assertIs<RefreshProfileResult.Error>(result)
            assertIs<Failure.Transport.Network>(error.cause)
            assertTrue(!expired.isCompleted)
            expired.cancel()
        }

    @Test
    fun `refreshProfile maps expired refresh token to Unauthorized`() =
        runTest {
            val authenticatedApi =
                FakeAuthenticatedApi(getProfileFailure = RefreshTokenExpiredException())
            val repository = createRepository(FakePublicApi(), authenticatedApi)

            val result = repository.refreshProfile()

            val unauthorized = assertIs<RefreshProfileResult.Unauthorized>(result)
            val failure = assertIs<Failure.Http>(unauthorized.failure)
            assertEquals(HttpStatusCode.Unauthorized, failure.status)
        }

    @Test
    fun `refreshProfile rethrows cancellation`() =
        runTest {
            val authenticatedApi =
                FakeAuthenticatedApi(getProfileFailure = CancellationException("cancelled"))
            val repository = createRepository(FakePublicApi(), authenticatedApi)

            assertFailsWith<CancellationException> { repository.refreshProfile() }
        }

    @Test
    fun `uploadAvatar exposes Failure and rethrows cancellation`() =
        runTest {
            val uploadFailure =
                FakeAuthenticatedApi(
                    uploadFailure = Failure.Http(HttpStatusCode.PayloadTooLarge, "Payload too large"),
                )
            val repository = createRepository(FakePublicApi(), uploadFailure)

            val result = repository.uploadAvatar(byteArrayOf(1), "avatar.png")

            val failure = assertIs<Failure.Http>(result.exceptionOrNull())
            assertEquals(HttpStatusCode.PayloadTooLarge, failure.status)

            val cancellation = FakeAuthenticatedApi(uploadFailure = CancellationException("cancelled"))
            val cancelledRepository = createRepository(FakePublicApi(), cancellation)

            assertFailsWith<CancellationException> {
                cancelledRepository.uploadAvatar(byteArrayOf(1), "avatar.png")
            }
        }

    private fun createRepository(
        publicApi: PublicApi,
        authenticatedApi: AuthenticatedApi,
    ): AuthRepositoryImpl {
        val dataStore = InMemoryDataStore()
        return AuthRepositoryImpl(
            publicApi = publicApi,
            authenticatedApi = authenticatedApi,
            userDataSource = UserDataSource(dataStore),
            transactionDao = FakeTransactionDao(),
            syncQueueDao = FakeSyncQueueDao(),
            syncDataSource = SyncDataSource(dataStore),
        )
    }

    private class InMemoryDataStore(
        initial: GainfulDataProto = GainfulDataProto(),
    ) : DataStore<GainfulDataProto> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<GainfulDataProto> = state

        override suspend fun updateData(
            transform: suspend (t: GainfulDataProto) -> GainfulDataProto,
        ): GainfulDataProto {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    private class FakePublicApi(
        private val loginResponse: AuthResponse? = null,
        private val registerResponse: AuthResponse? = null,
        private val loginFailure: Throwable? = null,
        private val registerFailure: Throwable? = null,
    ) : PublicApi {
        var logoutCalls = 0
            private set

        override suspend fun register(request: RegisterRequest): AuthResponse {
            registerFailure?.let { throw it }
            return checkNotNull(registerResponse)
        }

        override suspend fun login(request: LoginRequest): AuthResponse {
            loginFailure?.let { throw it }
            return checkNotNull(loginResponse)
        }

        override suspend fun refreshToken(refreshToken: String): RefreshTokenResponse =
            error("not used")

        override suspend fun logout() {
            logoutCalls++
        }
    }

    private class FakeAuthenticatedApi(
        private val getProfileFailure: Throwable? = null,
        private val uploadFailure: Throwable? = null,
    ) : AuthenticatedApi {
        override suspend fun getProfile(): UserResponse {
            getProfileFailure?.let { throw it }
            return UserResponse(
                id = "user-1",
                username = "alice",
                email = "alice@example.com",
                createdAt = "0",
            )
        }

        override suspend fun updateProfile(request: UpdateProfileRequest): UserResponse = getProfile()

        override suspend fun uploadAvatar(
            imageBytes: ByteArray,
            fileName: String,
        ): String {
            uploadFailure?.let { throw it }
            return "/avatars/avatar.png"
        }

        override suspend fun logout() = Unit

        override suspend fun clearCachedTokens() = Unit
    }

    private class FakeTransactionDao : TransactionDao {
        override fun getAll(): Flow<List<TransactionEntity>> = MutableStateFlow(emptyList())

        override fun getByAssetId(assetId: String): Flow<List<TransactionEntity>> = MutableStateFlow(emptyList())

        override suspend fun getAllList(): List<TransactionEntity> = emptyList()

        override suspend fun getAllByDateRange(
            startDate: Long,
            endDate: Long,
        ): List<TransactionEntity> = emptyList()

        override suspend fun getById(id: String): TransactionEntity? = null

        override suspend fun insert(transaction: TransactionEntity) = Unit

        override suspend fun insertAll(transactions: List<TransactionEntity>) = Unit

        override suspend fun deleteById(id: String) = Unit

        override suspend fun deleteByIds(ids: List<String>) = Unit

        override suspend fun deleteAll() = Unit

        override suspend fun updateId(
            oldId: String,
            newId: String,
        ) = Unit
    }

    private class FakeSyncQueueDao : SyncQueueDao {
        override suspend fun getAll(): List<SyncQueueEntity> = emptyList()

        override suspend fun insert(item: SyncQueueEntity) = Unit

        override suspend fun deleteById(id: Int) = Unit

        override suspend fun deleteByEntity(
            entityType: String,
            entityId: String,
            operation: String,
        ) = Unit

        override suspend fun deleteByEntityId(
            entityType: String,
            entityId: String,
        ) = Unit

        override suspend fun deleteAll() = Unit
    }
}
