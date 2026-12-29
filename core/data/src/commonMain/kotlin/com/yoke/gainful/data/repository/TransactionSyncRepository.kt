package com.yoke.gainful.data.repository

import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.api.rest.TransactionResponse

interface TransactionSyncRepository {
    suspend fun createTransaction(request: CreateTransactionRequest): TransactionResponse

    suspend fun deleteTransaction(id: String)
}
