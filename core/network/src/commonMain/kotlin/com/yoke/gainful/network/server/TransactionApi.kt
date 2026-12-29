package com.yoke.gainful.network.server

import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.api.rest.TransactionPageResponse
import com.yoke.gainful.api.rest.TransactionResponse

interface TransactionApi {
    suspend fun getTransactions(cursor: String? = null, limit: Int? = null): TransactionPageResponse

    suspend fun createTransaction(request: CreateTransactionRequest): TransactionResponse

    suspend fun deleteTransaction(id: String)
}
