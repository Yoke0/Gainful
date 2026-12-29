package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.api.rest.TransactionPageResponse
import com.yoke.gainful.api.rest.TransactionResponse
import com.yoke.gainful.network.server.TransactionApi
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class ServerTransactionRepositoryTest {
    @Test
    fun createTransaction_forwardsLocalIdAndReturnsServerResponse() =
        runTest {
            val api = FakeTransactionApi()
            val repository = ServerTransactionRepository(api)
            val request =
                CreateTransactionRequest(
                    id = "local-id",
                    assetCode = "600519",
                    type = 0,
                    quantity = 10.0,
                    price = 100.0,
                    amount = 1000.0,
                    tradeDate = 111L,
                )

            val response = repository.createTransaction(request)

            assertEquals(listOf(request), api.created)
            assertSame(api.createResponse, response)
            assertEquals(555L, response.updatedAt)
        }

    @Test
    fun deleteTransaction_forwardsId() =
        runTest {
            val api = FakeTransactionApi()
            val repository = ServerTransactionRepository(api)

            repository.deleteTransaction("tx-1")

            assertEquals(listOf("tx-1"), api.deleted)
        }

    private class FakeTransactionApi : TransactionApi {
        val created = mutableListOf<CreateTransactionRequest>()
        val deleted = mutableListOf<String>()
        val createResponse =
            TransactionResponse(
                id = "local-id",
                assetCode = "600519",
                type = 0,
                quantity = 10.0,
                price = 100.0,
                amount = 1000.0,
                tradeDate = 111L,
                createdAt = 222L,
                updatedAt = 555L,
            )

        override suspend fun getTransactions(cursor: String?, limit: Int?): TransactionPageResponse =
            TransactionPageResponse(items = emptyList(), nextCursor = null)

        override suspend fun createTransaction(request: CreateTransactionRequest): TransactionResponse {
            created += request
            return createResponse
        }

        override suspend fun deleteTransaction(id: String) {
            deleted += id
        }
    }
}
